package com.jwwhangbo.tossfront_custom_launcher.ha.internal

import com.jwwhangbo.tossfront_custom_launcher.core.log.AppLogger
import com.jwwhangbo.tossfront_custom_launcher.core.log.w
import com.jwwhangbo.tossfront_custom_launcher.ha.api.HaWeatherRepository
import com.jwwhangbo.tossfront_custom_launcher.ha.model.ConnectionState
import com.jwwhangbo.tossfront_custom_launcher.ha.model.EntityDisplayMetadata
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaControlException
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaDomainPolicy
import com.jwwhangbo.tossfront_custom_launcher.ha.model.Weather
import com.jwwhangbo.tossfront_custom_launcher.ha.model.WeatherCondition
import com.jwwhangbo.tossfront_custom_launcher.ha.model.WeatherForecast
import com.jwwhangbo.tossfront_custom_launcher.ha.model.WeatherForecastEntry
import com.jwwhangbo.tossfront_custom_launcher.ha.model.WeatherForecastType
import com.jwwhangbo.tossfront_custom_launcher.ha.store.HaLocalStore
import com.jwwhangbo.tossfront_custom_launcher.ha.ws.HaStateDto
import com.jwwhangbo.tossfront_custom_launcher.ha.ws.HaWeatherAttributesDto
import com.jwwhangbo.tossfront_custom_launcher.ha.ws.HaWeatherForecastEntryDto
import com.jwwhangbo.tossfront_custom_launcher.ha.ws.HaWebSocketSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put

internal class DefaultHaWeatherRepository(
    private val wsSession: HaWebSocketSession,
    private val localStore: HaLocalStore,
    private val scope: CoroutineScope,
    private val logger: AppLogger,
    private val refreshIntervalMs: Long = DEFAULT_REFRESH_INTERVAL_MS,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) : HaWeatherRepository {

    private val json = Json { ignoreUnknownKeys = true }

    private val forecastCache =
        MutableStateFlow<Map<String, Map<WeatherForecastType, WeatherForecast>>>(emptyMap())

    private val inFlightMutex = Mutex()
    private val inFlightForecasts = mutableMapOf<ForecastKey, Deferred<Result<WeatherForecast>>>()

    init {
        startPeriodicRefreshLoop()
    }

    override fun observePinnedWeather(): Flow<List<Weather>> {
        return combine(localStore.data, wsSession.states, forecastCache) { persisted, liveStates, cache ->
            val serverId = persisted.activeSession?.serverId ?: return@combine emptyList()
            val profile = persisted.serverProfiles[serverId] ?: return@combine emptyList()

            profile.pinnedEntityIds
                .filter { HaDomainPolicy.domainOf(it) == WEATHER_DOMAIN }
                .map { entityId ->
                    val savedMeta = profile.entityMetadata[entityId]
                    val liveState = liveStates[entityId]
                    val cachedForecasts = cache[entityId].orEmpty()
                    if (liveState != null) {
                        mapStateToWeather(liveState, savedMeta, cachedForecasts)
                    } else {
                        offlinePlaceholderWeather(entityId, savedMeta, cachedForecasts)
                    }
                }
        }
    }

    override fun observeWeather(entityId: String): Flow<Weather?> {
        return combine(localStore.data, wsSession.states, forecastCache) { persisted, liveStates, cache ->
            if (HaDomainPolicy.domainOf(entityId) != WEATHER_DOMAIN) return@combine null
            val serverId = persisted.activeSession?.serverId
            val profile = serverId?.let { persisted.serverProfiles[it] }
            val savedMeta = profile?.entityMetadata?.get(entityId)
            val liveState = liveStates[entityId]
            val cachedForecasts = cache[entityId].orEmpty()

            when {
                liveState != null -> mapStateToWeather(liveState, savedMeta, cachedForecasts)
                profile != null && entityId in profile.pinnedEntityIds ->
                    offlinePlaceholderWeather(entityId, savedMeta, cachedForecasts)
                else -> null
            }
        }
    }

    override suspend fun getForecast(
        entityId: String,
        type: WeatherForecastType,
    ): Result<WeatherForecast> {
        val weather = requireAvailableWeather(entityId).getOrElse { return Result.failure(it) }
        if (type !in weather.supportedForecastTypes) {
            return Result.failure(
                HaControlException.UnsupportedCapability(entityId, "forecast_${type.wireValue}"),
            )
        }
        return fetchForecastDeduplicated(entityId, type)
    }

    override suspend fun refreshWeather(entityId: String): Result<Weather> {
        val weather = requireAvailableWeather(entityId).getOrElse { return Result.failure(it) }
        var firstError: Throwable? = null
        for (type in weather.supportedForecastTypes) {
            val result = fetchForecastDeduplicated(entityId, type)
            if (result.isFailure && firstError == null) {
                firstError = result.exceptionOrNull()
            }
        }
        if (firstError != null) {
            return Result.failure(firstError)
        }

        val persisted = localStore.readSnapshot()
        val serverId = persisted.activeSession?.serverId
        val savedMeta = serverId?.let { persisted.serverProfiles[it]?.entityMetadata?.get(entityId) }
        val latestState = wsSession.states.value[entityId]
            ?: return Result.failure(HaControlException.EntityNotFound(entityId))
        return Result.success(
            mapStateToWeather(
                state = latestState,
                savedMeta = savedMeta,
                cachedForecasts = forecastCache.value[entityId].orEmpty(),
            ),
        )
    }

    override suspend fun refreshPinnedWeather(): Result<Unit> {
        val connected = wsSession.connectionState.value as? ConnectionState.Connected
            ?: return Result.failure(HaControlException.Disconnected())
        val persisted = localStore.readSnapshot()
        val pinnedWeatherIds = persisted.serverProfiles[connected.server.serverId]
            ?.pinnedEntityIds
            ?.filter { HaDomainPolicy.domainOf(it) == WEATHER_DOMAIN }
            .orEmpty()

        var firstError: Throwable? = null
        for (entityId in pinnedWeatherIds) {
            val liveState = wsSession.states.value[entityId] ?: continue
            val weather = mapStateToWeather(liveState, savedMeta = null, cachedForecasts = emptyMap())
            if (!weather.isAvailable) continue
            for (type in weather.supportedForecastTypes) {
                val result = fetchForecastDeduplicated(entityId, type)
                if (result.isFailure && firstError == null) {
                    firstError = result.exceptionOrNull()
                }
            }
        }
        return if (firstError != null) Result.failure(firstError) else Result.success(Unit)
    }

    private fun startPeriodicRefreshLoop() {
        scope.launch {
            var lastServerId: String? = null
            combine(wsSession.connectionState, localStore.data) { connState, persisted ->
                val activeServerId = persisted.activeSession?.serverId
                if (activeServerId != lastServerId) {
                    if (lastServerId != null) {
                        forecastCache.value = emptyMap()
                    }
                    lastServerId = activeServerId
                }

                val connectedServerId = (connState as? ConnectionState.Connected)?.server?.serverId
                val pinnedWeatherIds = if (connectedServerId != null) {
                    persisted.serverProfiles[connectedServerId]
                        ?.pinnedEntityIds
                        ?.filter { HaDomainPolicy.domainOf(it) == WEATHER_DOMAIN }
                        .orEmpty()
                } else {
                    emptyList()
                }
                PeriodicRefreshKey(connectedServerId, pinnedWeatherIds)
            }
                .distinctUntilChanged()
                .collectLatest { key ->
                    if (key.connectedServerId == null || key.pinnedWeatherIds.isEmpty()) {
                        return@collectLatest
                    }
                    while (currentCoroutineContext().isActive) {
                        refreshEntitiesBestEffort(key.pinnedWeatherIds)
                        delay(refreshIntervalMs)
                    }
                }
        }
    }

    private suspend fun refreshEntitiesBestEffort(entityIds: List<String>) {
        for (entityId in entityIds) {
            val liveState = wsSession.states.value[entityId] ?: continue
            val weather = mapStateToWeather(liveState, savedMeta = null, cachedForecasts = emptyMap())
            if (!weather.isAvailable) continue
            for (type in weather.supportedForecastTypes) {
                val result = fetchForecastDeduplicated(entityId, type)
                result.onFailure { error ->
                    logger.w(TAG, "Periodic forecast refresh failed for $entityId (${type.wireValue})", error)
                }
            }
        }
    }

    private suspend fun fetchForecastDeduplicated(
        entityId: String,
        type: WeatherForecastType,
    ): Result<WeatherForecast> {
        val key = ForecastKey(entityId, type)
        val deferred = inFlightMutex.withLock {
            inFlightForecasts[key]?.takeIf { it.isActive }
                ?: scope.async {
                    try {
                        executeForecastRequest(entityId, type)
                    } finally {
                        val self = coroutineContext[Job]
                        inFlightMutex.withLock {
                            if (inFlightForecasts[key] === self) {
                                inFlightForecasts.remove(key)
                            }
                        }
                    }
                }.also { inFlightForecasts[key] = it }
        }
        return deferred.await()
    }

    private suspend fun executeForecastRequest(
        entityId: String,
        type: WeatherForecastType,
    ): Result<WeatherForecast> {
        val connectedBefore = wsSession.connectionState.value as? ConnectionState.Connected
            ?: return Result.failure(HaControlException.Disconnected())
        val serverIdBefore = connectedBefore.server.serverId

        val responseResult = wsSession.callServiceWithResponse(
            domain = WEATHER_DOMAIN,
            service = "get_forecasts",
            serviceData = buildJsonObject {
                put("entity_id", entityId)
                put("type", type.wireValue)
            },
        )
        val resultElement = responseResult.getOrElse { return Result.failure(it) }

        val entries = try {
            decodeForecastEntries(entityId, resultElement)
        } catch (e: Exception) {
            logger.w(TAG, "Failed decoding weather.get_forecasts response for $entityId", e)
            return Result.failure(e)
        }

        val forecast = WeatherForecast(
            entries = entries,
            fetchedAtEpochMs = clockMs(),
        )

        val currentServerId = (wsSession.connectionState.value as? ConnectionState.Connected)?.server?.serverId
        if (currentServerId == serverIdBefore) {
            forecastCache.update { current ->
                val existing = current[entityId].orEmpty()
                current + (entityId to (existing + (type to forecast)))
            }
        }

        return Result.success(forecast)
    }

    private fun decodeForecastEntries(
        entityId: String,
        resultElement: JsonElement?,
    ): List<WeatherForecastEntry> {
        val rootObj = resultElement as? JsonObject ?: return emptyList()
        val responseObj = rootObj["response"] as? JsonObject ?: return emptyList()
        val entityObj = responseObj[entityId] as? JsonObject ?: return emptyList()
        val forecastArray = entityObj["forecast"] as? JsonArray ?: return emptyList()
        val dtos = json.decodeFromJsonElement(
            ListSerializer(HaWeatherForecastEntryDto.serializer()),
            forecastArray,
        )
        return dtos.map { dto ->
            WeatherForecastEntry(
                datetime = dto.datetime,
                condition = WeatherCondition.fromHaState(dto.condition),
                rawCondition = dto.condition,
                temperature = dto.temperature,
                temperatureLow = dto.templow,
                apparentTemperature = dto.apparentTemperature,
                precipitation = dto.precipitation,
                precipitationProbability = dto.precipitationProbability,
                humidity = dto.humidity,
                pressure = dto.pressure,
                windSpeed = dto.windSpeed,
                windBearing = dto.windBearing?.doubleOrNull,
                windGustSpeed = dto.windGustSpeed,
                cloudCoverage = dto.cloudCoverage,
                uvIndex = dto.uvIndex,
                isDaytime = dto.isDaytime,
            )
        }
    }

    private fun requireAvailableWeather(entityId: String): Result<Weather> {
        if (wsSession.connectionState.value !is ConnectionState.Connected) {
            return Result.failure(HaControlException.Disconnected())
        }
        if (HaDomainPolicy.domainOf(entityId) != WEATHER_DOMAIN) {
            return Result.failure(HaControlException.EntityNotFound(entityId))
        }
        val state = wsSession.states.value[entityId]
            ?: return Result.failure(HaControlException.EntityNotFound(entityId))
        val weather = mapStateToWeather(state, savedMeta = null, cachedForecasts = emptyMap())
        if (!weather.isAvailable) {
            return Result.failure(HaControlException.EntityUnavailable(entityId))
        }
        return Result.success(weather)
    }

    private fun mapStateToWeather(
        state: HaStateDto,
        savedMeta: EntityDisplayMetadata?,
        cachedForecasts: Map<WeatherForecastType, WeatherForecast>,
    ): Weather {
        val attrs = try {
            json.decodeFromJsonElement(HaWeatherAttributesDto.serializer(), state.attributes)
        } catch (_: Exception) {
            HaWeatherAttributesDto()
        }

        val condition = WeatherCondition.fromHaState(state.state)
        val isAvailable = condition != WeatherCondition.UNAVAILABLE
        val displayName = savedMeta?.name
            ?: attrs.friendlyName?.trim()?.takeIf { it.isNotEmpty() }
            ?: state.entityId

        return Weather(
            entityId = state.entityId,
            name = displayName,
            area = savedMeta?.area,
            condition = condition,
            rawCondition = state.state,
            isAvailable = isAvailable,
            temperature = attrs.temperature,
            temperatureUnit = attrs.temperatureUnit,
            apparentTemperature = attrs.apparentTemperature,
            dewPoint = attrs.dewPoint,
            humidity = attrs.humidity,
            pressure = attrs.pressure,
            pressureUnit = attrs.pressureUnit,
            windSpeed = attrs.windSpeed,
            windSpeedUnit = attrs.windSpeedUnit,
            windBearing = attrs.windBearing?.doubleOrNull,
            windGustSpeed = attrs.windGustSpeed,
            cloudCoverage = attrs.cloudCoverage,
            uvIndex = attrs.uvIndex,
            visibility = attrs.visibility,
            visibilityUnit = attrs.visibilityUnit,
            precipitationUnit = attrs.precipitationUnit,
            ozone = attrs.ozone,
            supportedForecastTypes = WeatherForecastType.fromSupportedFeatures(attrs.supportedFeatures),
            forecasts = cachedForecasts,
        )
    }

    private fun offlinePlaceholderWeather(
        entityId: String,
        savedMeta: EntityDisplayMetadata?,
        cachedForecasts: Map<WeatherForecastType, WeatherForecast>,
    ): Weather = Weather(
        entityId = entityId,
        name = savedMeta?.name ?: entityId,
        area = savedMeta?.area,
        condition = WeatherCondition.UNAVAILABLE,
        rawCondition = "unavailable",
        isAvailable = false,
        temperature = null,
        temperatureUnit = null,
        apparentTemperature = null,
        dewPoint = null,
        humidity = null,
        pressure = null,
        pressureUnit = null,
        windSpeed = null,
        windSpeedUnit = null,
        windBearing = null,
        windGustSpeed = null,
        cloudCoverage = null,
        uvIndex = null,
        visibility = null,
        visibilityUnit = null,
        precipitationUnit = null,
        ozone = null,
        supportedForecastTypes = emptySet(),
        forecasts = cachedForecasts,
    )

    private data class ForecastKey(
        val entityId: String,
        val type: WeatherForecastType,
    )

    private data class PeriodicRefreshKey(
        val connectedServerId: String?,
        val pinnedWeatherIds: List<String>,
    )

    companion object {
        private const val TAG = "HaWeatherRepository"
        private const val WEATHER_DOMAIN = "weather"
        const val DEFAULT_REFRESH_INTERVAL_MS = 600_000L
    }
}

package com.jwwhangbo.tossfront_custom_launcher.ui.model

import com.jwwhangbo.tossfront_custom_launcher.ha.api.HaConnectionManager
import com.jwwhangbo.tossfront_custom_launcher.ha.api.HaEntityRegistryRepository
import com.jwwhangbo.tossfront_custom_launcher.ha.api.HaLightController
import com.jwwhangbo.tossfront_custom_launcher.ha.api.HaWeatherRepository
import com.jwwhangbo.tossfront_custom_launcher.ha.model.ConnectionState
import com.jwwhangbo.tossfront_custom_launcher.ha.model.DiscoveryState
import com.jwwhangbo.tossfront_custom_launcher.ha.model.EntityDisplayMetadata
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaControlException
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaDiscoveredEntity
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaDiscoveryFilterLists
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaInvalidFilterPatternException
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaPinnedEntitySummary
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HsColor
import com.jwwhangbo.tossfront_custom_launcher.ha.model.Light
import com.jwwhangbo.tossfront_custom_launcher.ha.model.LightColorMode
import com.jwwhangbo.tossfront_custom_launcher.ha.model.LightPowerState
import com.jwwhangbo.tossfront_custom_launcher.ha.model.OAuthPrompt
import com.jwwhangbo.tossfront_custom_launcher.ha.model.RgbColor
import com.jwwhangbo.tossfront_custom_launcher.ha.model.SavedServer
import com.jwwhangbo.tossfront_custom_launcher.ha.model.SavedServerProfileSummary
import com.jwwhangbo.tossfront_custom_launcher.ha.model.Weather
import com.jwwhangbo.tossfront_custom_launcher.ha.model.WeatherCondition
import com.jwwhangbo.tossfront_custom_launcher.ha.model.WeatherForecast
import com.jwwhangbo.tossfront_custom_launcher.ha.model.WeatherForecastEntry
import com.jwwhangbo.tossfront_custom_launcher.ha.model.WeatherForecastType
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HaLauncherStateHolderTest {

    @Test
    fun `merges pinned entities and lights preserving order and unavailable state`() = runTest {
        val conn = FakeHaConnectionManager()
        val repo = FakeHaEntityRegistryRepository()
        val lightCtrl = FakeHaLightController()

        val errors = mutableListOf<Throwable>()
        val testScope = CoroutineScope(
            SupervisorJob() + UnconfinedTestDispatcher(testScheduler) + CoroutineExceptionHandler { _, e -> errors.add(e) },
        )
        val holder = HaLauncherStateHolder(
            connectionManager = conn,
            entityRegistryRepository = repo,
            lightController = lightCtrl,
            weatherRepository = FakeHaWeatherRepository(),
            scope = testScope,
        )

        repo.pinnedSummariesFlow.value = listOf(
            HaPinnedEntitySummary("light.living", "light", "거실등", "거실", "on", isAvailable = true, isSupported = true),
            HaPinnedEntitySummary("switch.tv", "switch", "TV 플러그", "거실", "on", isAvailable = true, isSupported = false),
            HaPinnedEntitySummary("light.offline", "light", "현관등", "현관", "unavailable", isAvailable = false, isSupported = true),
        )
        lightCtrl.pinnedLightsFlow.value = listOf(
            Light(
                entityId = "light.living",
                name = "거실등",
                area = "거실",
                powerState = LightPowerState.ON,
                supportsBrightness = true,
                brightnessPercent = 75,
                supportsColorTemp = true,
                colorTempKelvin = 3500,
                minColorTempKelvin = 2200,
                maxColorTempKelvin = 6000,
                supportsColor = true,
                hsColor = HsColor(120f, 50f),
                rgbColor = RgbColor(128, 255, 128),
                activeColorMode = LightColorMode.COLOR_TEMP,
            ),
            Light(
                entityId = "light.offline",
                name = "현관등",
                area = "현관",
                powerState = LightPowerState.UNAVAILABLE,
                supportsBrightness = false,
                brightnessPercent = null,
                supportsColorTemp = false,
                colorTempKelvin = null,
                minColorTempKelvin = null,
                maxColorTempKelvin = null,
                supportsColor = false,
                hsColor = null,
                rgbColor = null,
                activeColorMode = LightColorMode.ON_OFF,
            ),
        )
        advanceUntilIdle()

        assertTrue("Unexpected errors: $errors", errors.isEmpty())
        assertEquals(listOf("light.living", "switch.tv", "light.offline"), holder.pinnedEntities.map { it.entityId })
        assertTrue(holder.pinnedEntities[0].isAvailable)
        assertEquals(75, holder.pinnedEntities[0].brightnessPercent)
        assertEquals(2200, holder.pinnedEntities[0].minColorTempKelvin)
        assertFalse(holder.pinnedEntities[1].isSupported)
        assertFalse(holder.pinnedEntities[2].isAvailable)
        testScope.cancel()
    }

    @Test
    fun `dispatches all light controls and surfaces HaControlException via snackbar`() = runTest {
        val conn = FakeHaConnectionManager()
        val repo = FakeHaEntityRegistryRepository()
        val lightCtrl = FakeHaLightController()

        val errors = mutableListOf<Throwable>()
        val testScope = CoroutineScope(
            SupervisorJob() + UnconfinedTestDispatcher(testScheduler) + CoroutineExceptionHandler { _, e -> errors.add(e) },
        )
        val holder = HaLauncherStateHolder(
            connectionManager = conn,
            entityRegistryRepository = repo,
            lightController = lightCtrl,
            weatherRepository = FakeHaWeatherRepository(),
            scope = testScope,
        )

        val snackbars = mutableListOf<String>()
        val collectJob = testScope.launch {
            holder.snackbarEvents.collect { snackbars.add(it) }
        }
        advanceUntilIdle()

        holder.toggleEntityPower("light.a")
        holder.turnOnLight("light.a")
        holder.turnOffLight("light.a")
        holder.setLightBrightness("light.a", 0)
        holder.setLightColorTemperature("light.a", 3000)
        holder.setLightHsColor("light.a", 180f, 60f)
        holder.setLightRgbColor("light.a", 255, 128, 64)
        advanceUntilIdle()

        assertEquals(
            listOf(
                "toggle:light.a",
                "turnOn:light.a",
                "turnOff:light.a",
                "brightness:light.a:0",
                "kelvin:light.a:3000",
                "hs:light.a:180.0:60.0",
                "rgb:light.a:255:128:64",
            ),
            lightCtrl.recordedCalls,
        )

        lightCtrl.nextError = HaControlException.CommandTimeout()
        holder.toggleEntityPower("light.a")
        advanceUntilIdle()

        assertTrue("Unexpected errors: $errors", errors.isEmpty())
        assertTrue(snackbars.any { it.contains("시간이 초과") })
        collectJob.cancel()
        testScope.cancel()
    }

    @Test
    fun `wires discovery, oauth, signOut, purge, clearAll, filters, pin, and metadata reimport`() = runTest {
        val conn = FakeHaConnectionManager()
        val repo = FakeHaEntityRegistryRepository()
        val lightCtrl = FakeHaLightController()

        val errors = mutableListOf<Throwable>()
        val testScope = CoroutineScope(
            SupervisorJob() + UnconfinedTestDispatcher(testScheduler) + CoroutineExceptionHandler { _, e -> errors.add(e) },
        )
        val holder = HaLauncherStateHolder(
            connectionManager = conn,
            entityRegistryRepository = repo,
            lightController = lightCtrl,
            weatherRepository = FakeHaWeatherRepository(),
            scope = testScope,
        )
        advanceUntilIdle()

        holder.startDiscovery(10)
        assertEquals(1, conn.startDiscoveryCalls)
        holder.stopDiscovery()
        assertEquals(1, conn.stopDiscoveryCalls)

        val promptResult = holder.startOAuthSignIn("http://192.168.1.10:8123", "uuid-1", "Home")
        assertTrue(promptResult.isSuccess)
        assertEquals(2, conn.stopDiscoveryCalls) // stops discovery before sign-in

        val completed = holder.completeOAuthFromCallbackUri("http://127.0.0.1:8765/callback?code=abc&state=s")
        assertTrue(completed.isSuccess)

        holder.cancelOAuthSignIn()
        assertEquals(1, conn.cancelOAuthCalls)

        // Filter save & invalid regex propagation
        repo.nextFilterError = HaInvalidFilterPatternException("/[bad/", "Invalid regex")
        val failedSave = holder.saveDiscoveryRules("/[bad/", "")
        assertTrue(failedSave.isFailure)

        repo.nextFilterError = null
        val okSave = holder.saveDiscoveryRules("light.*", "sensor.*")
        assertTrue(okSave.isSuccess)
        val loaded = holder.loadDiscoveryFilterLists()
        assertEquals("light.*", loaded.whitelistText)
        assertEquals("sensor.*", loaded.blacklistText)

        // Pin / unpin / reorder / metadata / reimport
        holder.pinEntity("light.a")
        holder.unpinEntity("light.a")
        holder.applyPinnedEntityIds(listOf("light.b", "light.a"))
        holder.updateEntityMetadata("light.a", "거실 메인", "거실")
        val reimported = holder.reimportEntityMetadataFromServer("light.a")
        advanceUntilIdle()

        assertTrue(reimported.isSuccess)
        assertEquals(listOf("light.b", "light.a"), repo.lastSetPinnedIds)
        assertEquals("거실 메인" to "거실", repo.lastUpdatedMeta)

        // Observe single light
        lightCtrl.pinnedLightsFlow.value = listOf(
            Light(
                entityId = "light.a",
                name = "거실 메인",
                area = "거실",
                powerState = LightPowerState.ON,
                supportsBrightness = true,
                brightnessPercent = 50,
                supportsColorTemp = false,
                colorTempKelvin = null,
                minColorTempKelvin = null,
                maxColorTempKelvin = null,
                supportsColor = false,
                hsColor = null,
                rgbColor = null,
                activeColorMode = LightColorMode.BRIGHTNESS,
            ),
        )
        val observed = holder.observeLightEntity("light.a").first()
        assertNotNull(observed)
        assertEquals("거실 메인", observed?.name)

        // Sign out, purge, clear all
        holder.signOut()
        holder.purgeServerProfile("srv-1")
        holder.clearAllData()
        advanceUntilIdle()

        assertTrue("Unexpected errors: $errors", errors.isEmpty())
        assertEquals(1, conn.signOutCalls)
        assertEquals(listOf("srv-1"), conn.purgedServerIds)
        assertEquals(1, conn.clearAllCalls)
        testScope.cancel()
    }

    @Test
    fun `merges pinned weather entity with forecasts and dispatches refreshWeather`() = runTest {
        val conn = FakeHaConnectionManager()
        val repo = FakeHaEntityRegistryRepository()
        val lightCtrl = FakeHaLightController()
        val weatherRepo = FakeHaWeatherRepository()

        val errors = mutableListOf<Throwable>()
        val testScope = CoroutineScope(
            SupervisorJob() + UnconfinedTestDispatcher(testScheduler) + CoroutineExceptionHandler { _, e -> errors.add(e) },
        )
        val holder = HaLauncherStateHolder(
            connectionManager = conn,
            entityRegistryRepository = repo,
            lightController = lightCtrl,
            weatherRepository = weatherRepo,
            scope = testScope,
        )

        val snackbarMessages = mutableListOf<String>()
        val snackbarJob = launch { holder.snackbarEvents.collect { snackbarMessages.add(it) } }

        val sampleWeather = Weather(
            entityId = "weather.forecast_home",
            name = "우리 집 날씨",
            area = "서울 강남구",
            condition = WeatherCondition.SUNNY,
            rawCondition = "sunny",
            isAvailable = true,
            temperature = 2.4,
            temperatureUnit = "°C",
            apparentTemperature = -1.8,
            dewPoint = null,
            humidity = 42.0,
            pressure = null,
            pressureUnit = null,
            windSpeed = 3.0,
            windSpeedUnit = "m/s",
            windBearing = null,
            windGustSpeed = null,
            cloudCoverage = null,
            uvIndex = 2.0,
            visibility = null,
            visibilityUnit = null,
            precipitationUnit = null,
            ozone = null,
            supportedForecastTypes = setOf(WeatherForecastType.DAILY, WeatherForecastType.HOURLY),
            forecasts = mapOf(
                WeatherForecastType.DAILY to WeatherForecast(
                    entries = listOf(
                        WeatherForecastEntry(
                            datetime = "2026-12-17T00:00:00",
                            condition = WeatherCondition.SUNNY,
                            rawCondition = "sunny",
                            temperature = 4.0,
                            temperatureLow = -3.0,
                            apparentTemperature = null,
                            precipitation = null,
                            precipitationProbability = null,
                            humidity = null,
                            pressure = null,
                            windSpeed = null,
                            windBearing = null,
                            windGustSpeed = null,
                            cloudCoverage = null,
                            uvIndex = null,
                            isDaytime = true,
                        ),
                    ),
                    fetchedAtEpochMs = 1_000L,
                ),
                WeatherForecastType.HOURLY to WeatherForecast(
                    entries = listOf(
                        WeatherForecastEntry(
                            datetime = "2026-12-17T13:00:00",
                            condition = WeatherCondition.SUNNY,
                            rawCondition = "sunny",
                            temperature = 3.0,
                            temperatureLow = null,
                            apparentTemperature = null,
                            precipitation = null,
                            precipitationProbability = 5.0,
                            humidity = null,
                            pressure = null,
                            windSpeed = null,
                            windBearing = null,
                            windGustSpeed = null,
                            cloudCoverage = null,
                            uvIndex = null,
                            isDaytime = true,
                        ),
                        WeatherForecastEntry(
                            datetime = "2026-12-17T15:00:00",
                            condition = WeatherCondition.RAINY,
                            rawCondition = "rainy",
                            temperature = 4.0,
                            temperatureLow = null,
                            apparentTemperature = null,
                            precipitation = null,
                            precipitationProbability = 80.0,
                            humidity = null,
                            pressure = null,
                            windSpeed = null,
                            windBearing = null,
                            windGustSpeed = null,
                            cloudCoverage = null,
                            uvIndex = null,
                            isDaytime = true,
                        ),
                    ),
                    fetchedAtEpochMs = 1_000L,
                ),
            ),
        )

        repo.pinnedSummariesFlow.value = listOf(
            HaPinnedEntitySummary("weather.forecast_home", "weather", "우리 집 날씨", "서울 강남구", "sunny", isAvailable = true, isSupported = true),
        )
        repo.pinnedIdsFlow.value = listOf("weather.forecast_home")
        weatherRepo.pinnedWeatherFlow.value = listOf(sampleWeather)
        advanceUntilIdle()

        assertEquals(1, holder.pinnedEntities.size)
        val uiWeatherEntity = holder.pinnedEntities.first()
        assertEquals(UiEntityDomain.Weather, uiWeatherEntity.domain)
        assertTrue(uiWeatherEntity.isSupported)
        assertFalse(uiWeatherEntity.isOn)
        val info = uiWeatherEntity.weatherInfo
        assertNotNull(info)
        assertEquals("☀️", info!!.emoji)
        assertEquals("맑음", info.conditionLabel)
        assertEquals("2°", info.temperatureText)
        assertEquals("서울 강남구 · 최고 4° / 최저 -3°", info.metaText)
        assertEquals("자외선 낮음", info.statusBadgeText)
        assertEquals(UiWeatherBadgeTone.Good, info.statusBadgeTone)
        assertEquals("체감 -2° · 습도 42%", info.subMetricText)
        assertEquals(2, info.hourlyForecast.size)
        assertEquals("13시", info.hourlyForecast[0].timeLabel)
        assertEquals(null, info.hourlyForecast[0].precipitationText)
        assertEquals("15시", info.hourlyForecast[1].timeLabel)
        assertEquals("80%", info.hourlyForecast[1].precipitationText)

        val observed = holder.observeWeatherEntity("weather.forecast_home").first()
        assertEquals(uiWeatherEntity, observed)

        holder.refreshWeather("weather.forecast_home")
        advanceUntilIdle()
        assertEquals(listOf("weather.forecast_home"), weatherRepo.refreshedEntityIds)

        weatherRepo.nextRefreshError = HaControlException.Disconnected()
        holder.refreshWeather("weather.forecast_home")
        advanceUntilIdle()
        assertEquals(1, snackbarMessages.size)
        assertTrue(snackbarMessages.first().contains("연결되어 있지 않아요"))

        assertTrue("Unexpected errors: $errors", errors.isEmpty())
        snackbarJob.cancel()
        testScope.cancel()
    }

    private class FakeHaConnectionManager : HaConnectionManager {
        override val discoveryState = MutableStateFlow<DiscoveryState>(DiscoveryState.Idle)
        override val connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
        override val activeServer = MutableStateFlow<SavedServer?>(null)
        override val savedServerProfiles = MutableStateFlow<List<SavedServerProfileSummary>>(emptyList())

        var startDiscoveryCalls = 0
        var stopDiscoveryCalls = 0
        var cancelOAuthCalls = 0
        var signOutCalls = 0
        val purgedServerIds = mutableListOf<String>()
        var clearAllCalls = 0

        private val sampleServer = SavedServer("srv-1", "uuid-1", "http://192.168.1.10:8123", "Home", "2026.2.0")

        override fun initialize() {}
        override fun startDiscovery(timeoutSeconds: Int) { startDiscoveryCalls++ }
        override fun stopDiscovery() { stopDiscoveryCalls++ }

        override suspend fun startOAuthSignIn(
            serverUrl: String,
            mdnsUuid: String?,
            initialName: String?,
        ): Result<OAuthPrompt> = Result.success(
            OAuthPrompt("$serverUrl/auth/authorize", "http://127.0.0.1:8765/callback", "s"),
        )

        override suspend fun awaitOAuthCompletion(): Result<SavedServer> = Result.success(sampleServer)
        override suspend fun completeOAuthFromCallbackUri(callbackUri: String): Result<SavedServer> = Result.success(sampleServer)
        override fun cancelOAuthSignIn() { cancelOAuthCalls++ }
        override suspend fun signOut() { signOutCalls++ }
        override suspend fun purgeServerProfile(serverId: String) { purgedServerIds.add(serverId) }
        override suspend fun clearAllData() { clearAllCalls++ }
    }

    private class FakeHaEntityRegistryRepository : HaEntityRegistryRepository {
        val filterFlow = MutableStateFlow(HaDiscoveryFilterLists(emptyList(), emptyList()))
        val pinnedSummariesFlow = MutableStateFlow<List<HaPinnedEntitySummary>>(emptyList())
        val pinnedIdsFlow = MutableStateFlow<List<String>>(emptyList())
        val knownAreasFlow = MutableStateFlow<List<String>>(emptyList())

        var nextFilterError: Throwable? = null
        var lastSetPinnedIds: List<String> = emptyList()
        var lastUpdatedMeta: Pair<String, String?>? = null

        override suspend fun fetchDiscoveredEntities(): Result<List<HaDiscoveredEntity>> = Result.success(emptyList())
        override suspend fun getDiscoveryFilterLists(): HaDiscoveryFilterLists = filterFlow.value
        override fun observeDiscoveryFilterLists(): Flow<HaDiscoveryFilterLists> = filterFlow

        override suspend fun setDiscoveryWhitelist(patterns: List<String>): Result<Unit> {
            nextFilterError?.let { return Result.failure(it) }
            filterFlow.value = filterFlow.value.copy(whitelist = patterns)
            return Result.success(Unit)
        }

        override suspend fun setDiscoveryBlacklist(patterns: List<String>): Result<Unit> {
            nextFilterError?.let { return Result.failure(it) }
            filterFlow.value = filterFlow.value.copy(blacklist = patterns)
            return Result.success(Unit)
        }

        override fun observePinnedEntities(): Flow<List<HaPinnedEntitySummary>> = pinnedSummariesFlow
        override fun observePinnedEntityIds(): Flow<List<String>> = pinnedIdsFlow
        override fun observeKnownAreas(): Flow<List<String>> = knownAreasFlow

        override suspend fun setPinnedEntityIds(entityIds: List<String>) {
            lastSetPinnedIds = entityIds
            pinnedIdsFlow.value = entityIds
        }

        override suspend fun pinEntity(entityId: String) {
            pinnedIdsFlow.value = (pinnedIdsFlow.value + entityId).distinct()
        }

        override suspend fun unpinEntity(entityId: String) {
            pinnedIdsFlow.value = pinnedIdsFlow.value.filterNot { it == entityId }
        }

        override suspend fun updateEntityMetadata(entityId: String, name: String, area: String?) {
            lastUpdatedMeta = name to area
        }

        override suspend fun reimportEntityMetadataFromServer(entityId: String): Result<EntityDisplayMetadata> =
            Result.success(EntityDisplayMetadata("Server Default", "Living Room"))
    }

    private class FakeHaLightController : HaLightController {
        val pinnedLightsFlow = MutableStateFlow<List<Light>>(emptyList())
        val recordedCalls = mutableListOf<String>()
        var nextError: Throwable? = null

        override fun observePinnedLights(): Flow<List<Light>> = pinnedLightsFlow
        override fun observeLight(entityId: String): Flow<Light?> =
            pinnedLightsFlow.map { list -> list.find { it.entityId == entityId } }

        private fun record(call: String): Result<Unit> {
            recordedCalls.add(call)
            val err = nextError
            nextError = null
            return if (err != null) Result.failure(err) else Result.success(Unit)
        }

        override suspend fun turnOn(entityId: String) = record("turnOn:$entityId")
        override suspend fun turnOff(entityId: String) = record("turnOff:$entityId")
        override suspend fun toggle(entityId: String) = record("toggle:$entityId")
        override suspend fun setBrightness(entityId: String, percent: Int) = record("brightness:$entityId:$percent")
        override suspend fun setColorTemperature(entityId: String, kelvin: Int, brightnessPercent: Int?) =
            record("kelvin:$entityId:$kelvin")
        override suspend fun setHsColor(entityId: String, hue: Float, saturation: Float, brightnessPercent: Int?) =
            record("hs:$entityId:$hue:$saturation")
        override suspend fun setRgbColor(entityId: String, red: Int, green: Int, blue: Int, brightnessPercent: Int?) =
            record("rgb:$entityId:$red:$green:$blue")
    }

    private class FakeHaWeatherRepository : HaWeatherRepository {
        val pinnedWeatherFlow = MutableStateFlow<List<Weather>>(emptyList())
        val refreshedEntityIds = mutableListOf<String>()
        var nextRefreshError: Throwable? = null

        override fun observePinnedWeather(): Flow<List<Weather>> = pinnedWeatherFlow

        override fun observeWeather(entityId: String): Flow<Weather?> =
            pinnedWeatherFlow.map { list -> list.find { it.entityId == entityId } }

        override suspend fun getForecast(entityId: String, type: WeatherForecastType): Result<WeatherForecast> {
            val weather = pinnedWeatherFlow.value.find { it.entityId == entityId }
            val forecast = weather?.forecasts?.get(type)
            return if (forecast != null) {
                Result.success(forecast)
            } else {
                Result.failure(HaControlException.UnsupportedCapability(entityId, type.wireValue))
            }
        }

        override suspend fun refreshWeather(entityId: String): Result<Weather> {
            refreshedEntityIds.add(entityId)
            nextRefreshError?.let { err ->
                nextRefreshError = null
                return Result.failure(err)
            }
            val weather = pinnedWeatherFlow.value.find { it.entityId == entityId }
                ?: return Result.failure(HaControlException.EntityNotFound(entityId))
            return Result.success(weather)
        }

        override suspend fun refreshPinnedWeather(): Result<Unit> = Result.success(Unit)
    }
}

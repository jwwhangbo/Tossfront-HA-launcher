package com.jwwhangbo.tossfront_custom_launcher.ui.model

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.jwwhangbo.tossfront_custom_launcher.AppContainer
import com.jwwhangbo.tossfront_custom_launcher.ha.api.HaConnectionManager
import com.jwwhangbo.tossfront_custom_launcher.ha.api.HaEntityRegistryRepository
import com.jwwhangbo.tossfront_custom_launcher.ha.api.HaLightController
import com.jwwhangbo.tossfront_custom_launcher.ha.api.HaWeatherRepository
import com.jwwhangbo.tossfront_custom_launcher.ha.model.ConnectionState
import com.jwwhangbo.tossfront_custom_launcher.ha.model.DiscoveryState
import com.jwwhangbo.tossfront_custom_launcher.ha.model.EntityDisplayMetadata
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaAuthException
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaControlException
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaDiscoveredEntity
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaDomainPolicy
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaPinnedEntitySummary
import com.jwwhangbo.tossfront_custom_launcher.ha.model.Light
import com.jwwhangbo.tossfront_custom_launcher.ha.model.LightColorMode
import com.jwwhangbo.tossfront_custom_launcher.ha.model.LightPowerState
import com.jwwhangbo.tossfront_custom_launcher.ha.model.OAuthPrompt
import com.jwwhangbo.tossfront_custom_launcher.ha.model.SavedServer
import com.jwwhangbo.tossfront_custom_launcher.ha.model.SavedServerProfileSummary
import com.jwwhangbo.tossfront_custom_launcher.ha.model.Weather
import com.jwwhangbo.tossfront_custom_launcher.ha.model.WeatherCondition
import com.jwwhangbo.tossfront_custom_launcher.ha.model.WeatherForecastType
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIconAsset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.roundToInt

/**
 * Production [LauncherStateHolder] backed by [HaConnectionManager],
 * [HaEntityRegistryRepository], [HaLightController], and [HaWeatherRepository].
 */
@Stable
class HaLauncherStateHolder(
    private val connectionManager: HaConnectionManager,
    private val entityRegistryRepository: HaEntityRegistryRepository,
    private val lightController: HaLightController,
    private val weatherRepository: HaWeatherRepository,
    private val scope: CoroutineScope,
    initialTheme: UiThemePreference = UiThemePreference.Light,
) : LauncherStateHolder {

    override var connectionState by mutableStateOf(connectionManager.connectionState.value)
        private set

    override var activeServer by mutableStateOf(connectionManager.activeServer.value)
        private set

    override var discoveryState by mutableStateOf(connectionManager.discoveryState.value)
        private set

    override var savedServerProfiles by mutableStateOf(connectionManager.savedServerProfiles.value)
        private set

    override val serverSummary: UiServerSummary
        get() {
            val server = activeServer
            val connectedServer = (connectionState as? ConnectionState.Connected)?.server
            val resolvedServer = connectedServer ?: server
            return UiServerSummary(
                isConnected = connectionState is ConnectionState.Connected,
                serverName = resolvedServer?.locationName?.takeIf { it.isNotBlank() } ?: "Home Assistant",
                serverUrl = resolvedServer?.baseUrl ?: "",
            )
        }

    override var pinnedEntities by mutableStateOf<List<UiEntity>>(emptyList())
        private set

    override var pinnedEntityIds by mutableStateOf<List<String>>(emptyList())
        private set

    override var knownAreas by mutableStateOf<List<String>>(emptyList())
        private set

    private var rawDiscoveredEntities by mutableStateOf<List<HaDiscoveredEntity>>(emptyList())

    override val discoveredEntities: List<UiEntity>
        get() {
            val pinnedSet = pinnedEntityIds.toSet()
            return rawDiscoveredEntities.map { it.toUiEntity(isPinnedOverride = it.entityId in pinnedSet) }
        }

    override var isLoadingDiscovered by mutableStateOf(false)
        private set

    override var discoveredError by mutableStateOf<String?>(null)
        private set

    override var discoveryRules by mutableStateOf(UiDiscoveryRules(whitelistText = "", blacklistText = ""))
        private set

    override var themePreference by mutableStateOf(initialTheme)
        private set

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    override val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    init {
        scope.launch {
            connectionManager.connectionState.collect { state ->
                val wasConnected = connectionState is ConnectionState.Connected
                connectionState = state
                if (state is ConnectionState.Connected && !wasConnected) {
                    refreshDiscoveredEntities()
                } else if (state is ConnectionState.Disconnected) {
                    rawDiscoveredEntities = emptyList()
                    discoveredError = null
                }
            }
        }

        scope.launch {
            connectionManager.activeServer.collect { server ->
                activeServer = server
            }
        }

        scope.launch {
            connectionManager.discoveryState.collect { state ->
                discoveryState = state
            }
        }

        scope.launch {
            connectionManager.savedServerProfiles.collect { profiles ->
                savedServerProfiles = profiles
            }
        }

        scope.launch {
            entityRegistryRepository.observeDiscoveryFilterLists().collect { lists ->
                discoveryRules = UiDiscoveryRules(
                    whitelistText = lists.whitelist.joinToString("\n"),
                    blacklistText = lists.blacklist.joinToString("\n"),
                )
            }
        }

        scope.launch {
            entityRegistryRepository.observePinnedEntityIds().collect { ids ->
                pinnedEntityIds = ids
            }
        }

        scope.launch {
            entityRegistryRepository.observeKnownAreas().collect { areas ->
                knownAreas = areas
            }
        }

        scope.launch {
            combine(
                entityRegistryRepository.observePinnedEntities(),
                lightController.observePinnedLights(),
                weatherRepository.observePinnedWeather(),
            ) { pinnedSummaries, pinnedLights, pinnedWeather ->
                val lightsById = pinnedLights.associateBy { it.entityId }
                val weatherById = pinnedWeather.associateBy { it.entityId }
                pinnedSummaries.map { summary ->
                    lightsById[summary.entityId]?.toUiEntity(isPinned = true)
                        ?: weatherById[summary.entityId]?.toUiEntity(isPinned = true)
                        ?: summary.toUiEntity()
                }
            }.distinctUntilChanged().collect { merged ->
                pinnedEntities = merged
            }
        }
    }

    override fun startDiscovery(timeoutSeconds: Int) {
        connectionManager.startDiscovery(timeoutSeconds)
    }

    override fun stopDiscovery() {
        connectionManager.stopDiscovery()
    }

    override suspend fun startOAuthSignIn(
        serverUrl: String,
        mdnsUuid: String?,
        initialName: String?,
    ): Result<OAuthPrompt> {
        connectionManager.stopDiscovery()
        return connectionManager.startOAuthSignIn(
            serverUrl = serverUrl,
            mdnsUuid = mdnsUuid,
            initialName = initialName,
        )
    }

    override suspend fun awaitOAuthCompletion(): Result<SavedServer> {
        return connectionManager.awaitOAuthCompletion()
    }

    override suspend fun completeOAuthFromCallbackUri(callbackUri: String): Result<SavedServer> {
        return connectionManager.completeOAuthFromCallbackUri(callbackUri)
    }

    override fun cancelOAuthSignIn() {
        connectionManager.cancelOAuthSignIn()
    }

    override fun signOut() {
        scope.launch {
            connectionManager.signOut()
            emitFeedback("Home Assistant 연결을 해제했어요.")
        }
    }

    override fun purgeServerProfile(serverId: String) {
        scope.launch {
            connectionManager.purgeServerProfile(serverId)
            emitFeedback("저장된 서버 프로필을 삭제했어요.")
        }
    }

    override fun clearAllData() {
        scope.launch {
            connectionManager.clearAllData()
            rawDiscoveredEntities = emptyList()
            discoveredError = null
            emitFeedback("Home Assistant 데이터를 모두 초기화했어요.")
        }
    }

    override fun refreshDiscoveredEntities() {
        if (connectionState !is ConnectionState.Connected) return
        scope.launch {
            isLoadingDiscovered = true
            discoveredError = null
            entityRegistryRepository.fetchDiscoveredEntities()
                .onSuccess { entities ->
                    rawDiscoveredEntities = entities
                }
                .onFailure { error ->
                    discoveredError = formatControlError(error)
                }
            isLoadingDiscovered = false
        }
    }

    override suspend fun loadDiscoveryFilterLists(): UiDiscoveryRules {
        val lists = entityRegistryRepository.getDiscoveryFilterLists()
        val rules = UiDiscoveryRules(
            whitelistText = lists.whitelist.joinToString("\n"),
            blacklistText = lists.blacklist.joinToString("\n"),
        )
        discoveryRules = rules
        return rules
    }

    override suspend fun saveDiscoveryRules(whitelistText: String, blacklistText: String): Result<Unit> {
        val whitelist = parseRuleLines(whitelistText)
        val blacklist = parseRuleLines(blacklistText)

        entityRegistryRepository.setDiscoveryWhitelist(whitelist)
            .onFailure { return Result.failure(it) }
        entityRegistryRepository.setDiscoveryBlacklist(blacklist)
            .onFailure { return Result.failure(it) }

        if (connectionState is ConnectionState.Connected) {
            refreshDiscoveredEntities()
        }
        return Result.success(Unit)
    }

    override fun pinEntity(entityId: String) {
        scope.launch {
            entityRegistryRepository.pinEntity(entityId)
        }
    }

    override fun unpinEntity(entityId: String) {
        scope.launch {
            entityRegistryRepository.unpinEntity(entityId)
        }
    }

    override fun applyPinnedEntityIds(orderedPinnedIds: List<String>) {
        scope.launch {
            entityRegistryRepository.setPinnedEntityIds(orderedPinnedIds)
        }
    }

    override fun updateEntityMetadata(entityId: String, name: String, area: String) {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) return
        val normalizedArea = area.trim().ifEmpty { null }
        scope.launch {
            entityRegistryRepository.updateEntityMetadata(
                entityId = entityId,
                name = trimmedName,
                area = normalizedArea,
            )
            emitFeedback("디바이스 정보를 저장했어요.")
        }
    }

    override suspend fun reimportEntityMetadataFromServer(entityId: String): Result<EntityDisplayMetadata> {
        return entityRegistryRepository.reimportEntityMetadataFromServer(entityId)
            .onSuccess {
                emitFeedback("서버 기본 정보로 초기화했어요.")
            }
            .onFailure { error ->
                emitFeedback(formatControlError(error))
            }
    }

    override fun observeEntity(entityId: String): Flow<UiEntity?> {
        return when (HaDomainPolicy.domainOf(entityId)) {
            "light" -> observeLightEntity(entityId)
            "weather" -> observeWeatherEntity(entityId)
            else -> entityRegistryRepository.observePinnedEntities()
                .map { summaries -> summaries.find { it.entityId == entityId }?.toUiEntity() }
                .distinctUntilChanged()
        }
    }

    override fun observeLightEntity(entityId: String): Flow<UiEntity?> {
        return combine(
            lightController.observeLight(entityId),
            entityRegistryRepository.observePinnedEntityIds(),
        ) { light, pinnedIds ->
            light?.toUiEntity(isPinned = entityId in pinnedIds)
        }.distinctUntilChanged()
    }

    override fun observeWeatherEntity(entityId: String): Flow<UiEntity?> {
        return combine(
            weatherRepository.observeWeather(entityId),
            entityRegistryRepository.observePinnedEntityIds(),
        ) { weather, pinnedIds ->
            weather?.toUiEntity(isPinned = entityId in pinnedIds)
        }.distinctUntilChanged()
    }

    override fun refreshWeather(entityId: String) {
        scope.launch {
            weatherRepository.refreshWeather(entityId)
                .onFailure { error ->
                    emitFeedback(formatControlError(error))
                }
        }
    }

    override fun toggleEntityPower(entityId: String) {
        dispatchLightCommand { lightController.toggle(entityId) }
    }

    override fun turnOnLight(entityId: String) {
        dispatchLightCommand { lightController.turnOn(entityId) }
    }

    override fun turnOffLight(entityId: String) {
        dispatchLightCommand { lightController.turnOff(entityId) }
    }

    override fun setLightBrightness(entityId: String, percent: Int) {
        dispatchLightCommand { lightController.setBrightness(entityId, percent.coerceIn(0, 100)) }
    }

    override fun setLightColorTemperature(entityId: String, kelvin: Int, brightnessPercent: Int?) {
        dispatchLightCommand {
            lightController.setColorTemperature(
                entityId = entityId,
                kelvin = kelvin,
                brightnessPercent = brightnessPercent,
            )
        }
    }

    override fun setLightHsColor(entityId: String, hue: Float, saturation: Float, brightnessPercent: Int?) {
        dispatchLightCommand {
            lightController.setHsColor(
                entityId = entityId,
                hue = hue.coerceIn(0f, 360f),
                saturation = saturation.coerceIn(0f, 100f),
                brightnessPercent = brightnessPercent,
            )
        }
    }

    override fun setLightRgbColor(entityId: String, red: Int, green: Int, blue: Int, brightnessPercent: Int?) {
        dispatchLightCommand {
            lightController.setRgbColor(
                entityId = entityId,
                red = red.coerceIn(0, 255),
                green = green.coerceIn(0, 255),
                blue = blue.coerceIn(0, 255),
                brightnessPercent = brightnessPercent,
            )
        }
    }

    override fun cycleThemePreference() {
        themePreference = when (themePreference) {
            UiThemePreference.Light -> UiThemePreference.Dark
            UiThemePreference.Dark -> UiThemePreference.System
            UiThemePreference.System -> UiThemePreference.Light
        }
    }

    private fun dispatchLightCommand(block: suspend () -> Result<Unit>) {
        scope.launch {
            block().onFailure { error ->
                emitFeedback(formatControlError(error))
            }
        }
    }

    private fun emitFeedback(message: String) {
        _snackbarEvents.tryEmit(message)
    }
}

@Composable
fun rememberHaLauncherStateHolder(appContainer: AppContainer): HaLauncherStateHolder {
    val scope = remember(appContainer) { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }
    val holder = remember(appContainer) {
        HaLauncherStateHolder(
            connectionManager = appContainer.haConnectionManager,
            entityRegistryRepository = appContainer.haEntityRegistryRepository,
            lightController = appContainer.haLightController,
            weatherRepository = appContainer.haWeatherRepository,
            scope = scope,
        )
    }
    DisposableEffect(scope) {
        onDispose { scope.cancel() }
    }
    return holder
}

internal fun Light.toUiEntity(isPinned: Boolean): UiEntity {
    val isAvailable = powerState != LightPowerState.UNAVAILABLE
    val isOn = powerState == LightPowerState.ON
    val minK = minColorTempKelvin ?: 2700
    val maxK = maxColorTempKelvin ?: 6500
    val resolvedKelvin = (colorTempKelvin ?: 4000).coerceIn(minK, maxK)
    val resolvedBrightness = (brightnessPercent ?: if (isOn) 100 else 0).coerceIn(0, 100)
    val resolvedHue = hsColor?.hue?.coerceIn(0f, 360f) ?: 38f
    val resolvedSat = hsColor?.saturation?.coerceIn(0f, 100f) ?: 29f

    val (moodColor, moodColorLabel) = when {
        activeColorMode == LightColorMode.COLOR && rgbColor != null -> {
            val rgb = Color(
                red = rgbColor.red.coerceIn(0, 255),
                green = rgbColor.green.coerceIn(0, 255),
                blue = rgbColor.blue.coerceIn(0, 255),
            )
            val matchedPreset = UiLightPresets.MoodColors.find { it.color == rgb }
            rgb to (matchedPreset?.label ?: "컬러")
        }
        activeColorMode == LightColorMode.COLOR && hsColor != null -> {
            Color.hsv(resolvedHue, (resolvedSat / 100f).coerceIn(0f, 1f), 1f) to "컬러"
        }
        resolvedKelvin <= 3200 -> Color(0xFFFFE4B5) to "따뜻한 백색"
        resolvedKelvin <= 4800 -> Color(0xFFFFF5E1) to "자연 주백색"
        else -> Color(0xFFF4F8FF) to "맑은 주광"
    }

    return UiEntity(
        entityId = entityId,
        domain = UiEntityDomain.Light,
        icon = TdsIconAsset.Bulb,
        categoryLabel = "조명",
        name = name,
        area = area.orEmpty(),
        isPinned = isPinned,
        isOn = isOn,
        isAvailable = isAvailable,
        isSupportedOverride = true,
        supportsBrightness = supportsBrightness,
        brightnessPercent = resolvedBrightness,
        supportsColorTemp = supportsColorTemp,
        kelvin = resolvedKelvin,
        minColorTempKelvin = minK,
        maxColorTempKelvin = maxK,
        supportsColor = supportsColor,
        hue = resolvedHue,
        saturation = resolvedSat,
        activeColorMode = activeColorMode,
        moodColor = moodColor,
        moodColorLabel = moodColorLabel,
        onSubtitle = if (supportsBrightness) {
            if (supportsColorTemp) {
                "${UiLightPresets.kelvinLabel(resolvedKelvin)} · ${resolvedBrightness}%"
            } else {
                "밝기 ${resolvedBrightness}%"
            }
        } else {
            "켜짐"
        },
        offSubtitle = if (isAvailable) "꺼짐" else "연결 불가",
    )
}

internal fun Weather.toUiEntity(isPinned: Boolean): UiEntity {
    val (emoji, conditionLabel) = condition.toEmojiAndLabel()
    val unitSuffix = temperatureUnit?.trim()?.takeIf { it == "°F" || it == "°C" }?.let {
        if (it == "°F") "°F" else "°"
    } ?: "°"
    val tempText = formatWeatherTemp(temperature, unitSuffix)

    val dailyToday = forecasts[WeatherForecastType.DAILY]?.entries?.firstOrNull()
    val highLowText = if (dailyToday?.temperature != null && dailyToday.temperatureLow != null) {
        "최고 ${formatWeatherTemp(dailyToday.temperature, unitSuffix)} / 최저 ${formatWeatherTemp(dailyToday.temperatureLow, unitSuffix)}"
    } else if (dailyToday?.temperature != null) {
        "최고 ${formatWeatherTemp(dailyToday.temperature, unitSuffix)}"
    } else {
        null
    }

    val metaParts = listOfNotNull(
        area?.takeIf { it.isNotBlank() },
        highLowText,
    )
    val metaText = if (metaParts.isNotEmpty()) {
        metaParts.joinToString(" · ")
    } else if (!isAvailable) {
        "연결 상태를 확인해 주세요"
    } else {
        entityId
    }

    val hourlyEntries = forecasts[WeatherForecastType.HOURLY]?.entries.orEmpty()
    val hourlySlots = hourlyEntries.take(4).map { entry ->
        val (slotEmoji, _) = entry.condition.toEmojiAndLabel()
        val pop = entry.precipitationProbability?.roundToInt()?.takeIf { it >= 10 }?.let { "$it%" }
        UiWeatherHourlySlot(
            timeLabel = formatForecastHour(entry.datetime),
            emoji = slotEmoji,
            tempText = formatWeatherTemp(entry.temperature, unitSuffix),
            precipitationText = pop,
        )
    }

    val (badgeText, badgeTone) = resolveWeatherBadge(
        isAvailable = isAvailable,
        condition = condition,
        windSpeed = windSpeed,
        uvIndex = uvIndex,
        firstHourlyPop = hourlyEntries.firstOrNull()?.precipitationProbability,
    )

    val subMetricParts = buildList {
        apparentTemperature?.let { add("체감 ${formatWeatherTemp(it, unitSuffix)}") }
        humidity?.let { add("습도 ${it.roundToInt()}%") }
        if (size < 2) {
            windSpeed?.let { speed ->
                val speedUnit = windSpeedUnit?.takeIf { it.isNotBlank() } ?: "m/s"
                add("풍속 ${speed.roundToInt()}$speedUnit")
            }
        }
    }.take(2)
    val subMetricText = subMetricParts.joinToString(" · ")

    val weatherInfo = UiWeatherInfo(
        emoji = emoji,
        conditionLabel = conditionLabel,
        temperatureText = tempText,
        metaText = metaText,
        statusBadgeText = badgeText,
        statusBadgeTone = badgeTone,
        subMetricText = subMetricText,
        hourlyForecast = hourlySlots,
    )

    val subtitle = if (!isAvailable) {
        "연결 불가"
    } else if (temperature != null) {
        "$conditionLabel · $tempText"
    } else {
        conditionLabel
    }

    return UiEntity(
        entityId = entityId,
        domain = UiEntityDomain.Weather,
        icon = TdsIconAsset.Sun,
        categoryLabel = "날씨",
        name = name,
        area = area.orEmpty(),
        isPinned = isPinned,
        isOn = false,
        isAvailable = isAvailable,
        isSupportedOverride = true,
        supportsBrightness = false,
        supportsColorTemp = false,
        supportsColor = false,
        onSubtitle = subtitle,
        offSubtitle = subtitle,
        weatherInfo = weatherInfo,
    )
}

private fun formatWeatherTemp(value: Double?, unitSuffix: String): String {
    if (value == null) return "--$unitSuffix"
    return "${value.roundToInt()}$unitSuffix"
}

private fun formatForecastHour(rawDatetime: String): String {
    val hour = runCatching {
        ZonedDateTime.parse(rawDatetime)
            .withZoneSameInstant(ZoneId.systemDefault())
            .hour
    }.recoverCatching {
        OffsetDateTime.parse(rawDatetime)
            .atZoneSameInstant(ZoneId.systemDefault())
            .hour
    }.recoverCatching {
        LocalDateTime.parse(rawDatetime).hour
    }.getOrNull()

    return if (hour != null) {
        "%02d시".format(hour)
    } else {
        rawDatetime.take(5)
    }
}

private fun resolveWeatherBadge(
    isAvailable: Boolean,
    condition: WeatherCondition,
    windSpeed: Double?,
    uvIndex: Double?,
    firstHourlyPop: Double?,
): Pair<String, UiWeatherBadgeTone> {
    if (!isAvailable) {
        return "연결 불가" to UiWeatherBadgeTone.Danger
    }
    if (condition in setOf(
            WeatherCondition.LIGHTNING,
            WeatherCondition.LIGHTNING_RAINY,
            WeatherCondition.POURING,
            WeatherCondition.EXCEPTIONAL,
            WeatherCondition.HAIL,
        )
    ) {
        return "기상 주의" to UiWeatherBadgeTone.Danger
    }
    if (condition == WeatherCondition.WINDY ||
        condition == WeatherCondition.WINDY_VARIANT ||
        (windSpeed != null && windSpeed >= 9.0)
    ) {
        return "강풍 주의" to UiWeatherBadgeTone.Warning
    }
    if (firstHourlyPop != null && firstHourlyPop >= 50.0) {
        return "강수 ${firstHourlyPop.roundToInt()}%" to UiWeatherBadgeTone.Brand
    }
    if (uvIndex != null) {
        return when {
            uvIndex >= 6.0 -> "자외선 높음" to UiWeatherBadgeTone.Warning
            uvIndex >= 3.0 -> "자외선 보통" to UiWeatherBadgeTone.Brand
            else -> "자외선 낮음" to UiWeatherBadgeTone.Good
        }
    }
    return "실시간" to UiWeatherBadgeTone.Good
}

private fun WeatherCondition.toEmojiAndLabel(): Pair<String, String> = when (this) {
    WeatherCondition.SUNNY -> "☀️" to "맑음"
    WeatherCondition.CLEAR_NIGHT -> "🌙" to "맑은 밤"
    WeatherCondition.PARTLY_CLOUDY -> "⛅" to "구름 많음"
    WeatherCondition.CLOUDY -> "☁️" to "흐림"
    WeatherCondition.RAINY -> "🌧️" to "비"
    WeatherCondition.POURING -> "🌧️" to "폭우"
    WeatherCondition.LIGHTNING -> "🌩️" to "낙뢰"
    WeatherCondition.LIGHTNING_RAINY -> "⛈️" to "뇌우"
    WeatherCondition.SNOWY -> "🌨️" to "눈"
    WeatherCondition.SNOWY_RAINY -> "🌨️" to "비/눈"
    WeatherCondition.FOG -> "🌫️" to "안개"
    WeatherCondition.HAIL -> "🌨️" to "우박"
    WeatherCondition.WINDY, WeatherCondition.WINDY_VARIANT -> "💨" to "강풍"
    WeatherCondition.EXCEPTIONAL -> "⚠️" to "특보"
    WeatherCondition.UNAVAILABLE, WeatherCondition.UNKNOWN -> "🌤️" to "정보 없음"
}

internal fun HaDiscoveredEntity.toUiEntity(isPinnedOverride: Boolean = isPinned): UiEntity {
    val uiDomain = domain.toUiEntityDomain()
    return UiEntity(
        entityId = entityId,
        domain = uiDomain,
        icon = domain.toTdsIconAsset(),
        categoryLabel = domain.toCategoryLabel(),
        name = serverName,
        area = serverArea.orEmpty().ifBlank { "미지정 공간" },
        isPinned = isPinnedOverride,
        isOn = rawState.equals("on", ignoreCase = true),
        isAvailable = isAvailable,
        isSupportedOverride = isSupported,
        onSubtitle = rawState,
        offSubtitle = if (isAvailable) "꺼짐" else "연결 불가",
    )
}

internal fun HaPinnedEntitySummary.toUiEntity(): UiEntity {
    val uiDomain = domain.toUiEntityDomain()
    return UiEntity(
        entityId = entityId,
        domain = uiDomain,
        icon = domain.toTdsIconAsset(),
        categoryLabel = domain.toCategoryLabel(),
        name = name,
        area = area.orEmpty(),
        isPinned = true,
        isOn = rawState.equals("on", ignoreCase = true),
        isAvailable = isAvailable,
        isSupportedOverride = isSupported,
        onSubtitle = if (isSupported) rawState else "지원 예정",
        offSubtitle = if (!isAvailable) "연결 불가" else if (isSupported) "꺼짐" else "지원 예정",
    )
}

private fun String.toUiEntityDomain(): UiEntityDomain = when (lowercase()) {
    "light" -> UiEntityDomain.Light
    "weather" -> UiEntityDomain.Weather
    "climate", "fan", "humidifier" -> UiEntityDomain.Climate
    "switch", "input_boolean" -> UiEntityDomain.Switch
    else -> UiEntityDomain.Other
}

private fun String.toTdsIconAsset(): TdsIconAsset = when (lowercase()) {
    "light" -> TdsIconAsset.Bulb
    "weather" -> TdsIconAsset.Sun
    "fan" -> TdsIconAsset.Fan
    "switch", "input_boolean" -> TdsIconAsset.Plug
    else -> TdsIconAsset.Generic
}

private fun String.toCategoryLabel(): String = when (lowercase()) {
    "light" -> "조명"
    "weather" -> "날씨"
    "climate" -> "냉난방"
    "fan" -> "공기청정기 · 팬"
    "switch", "input_boolean" -> "스위치"
    "cover" -> "커튼 · 블라인드"
    "media_player" -> "미디어"
    "lock" -> "도어락"
    "vacuum" -> "로봇청소기"
    else -> this
}

internal fun formatControlError(error: Throwable): String = when (error) {
    is HaControlException.Disconnected -> "Home Assistant와 연결되어 있지 않아요. 연결 상태를 확인해 주세요."
    is HaControlException.EntityNotFound -> "기기를 찾을 수 없어요 (${error.entityId})."
    is HaControlException.EntityUnavailable -> "기기가 현재 오프라인 상태예요."
    is HaControlException.UnsupportedCapability -> "이 기기에서 지원하지 않는 기능이에요."
    is HaControlException.CommandTimeout -> "응답 시간이 초과되었어요. 잠시 후 다시 시도해 주세요."
    is HaControlException.ServerRejected -> "서버가 요청을 거부했어요: ${error.remoteMessage}"
    else -> error.message?.takeIf { it.isNotBlank() } ?: "요청을 처리하지 못했어요."
}

internal fun formatAuthError(error: Throwable): String = when (error) {
    is HaAuthException.InvalidUrl -> "올바른 서버 주소(http:// 또는 https://)를 입력해 주세요."
    is HaAuthException.NonLocalUrl -> "로컬 네트워크(LAN) 주소만 연결할 수 있어요."
    is HaAuthException.CallbackTimeout -> "로그인 응답 시간이 초과되었어요. 다시 시도해 주세요."
    is HaAuthException.StateMismatch -> "보안 검증에 실패했어요. 로그인을 다시 시작해 주세요."
    is HaAuthException.AuthorizationDenied -> "권한 승인이 거부되었어요."
    is HaAuthException.TokenExchangeFailed -> "인증 토큰 발급에 실패했어요 (${error.httpCode ?: "오류"})."
    is HaAuthException.Cancelled -> "로그인이 취소되었어요."
    is HaAuthException.NetworkError -> "서버에 연결할 수 없어요. 주소와 Wi-Fi를 확인해 주세요."
    else -> error.message?.takeIf { it.isNotBlank() } ?: "로그인 중 오류가 발생했어요."
}

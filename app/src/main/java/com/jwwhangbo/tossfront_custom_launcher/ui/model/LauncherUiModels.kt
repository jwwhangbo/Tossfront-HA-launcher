package com.jwwhangbo.tossfront_custom_launcher.ui.model

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.jwwhangbo.tossfront_custom_launcher.ha.model.ConnectionState
import com.jwwhangbo.tossfront_custom_launcher.ha.model.DiscoveryState
import com.jwwhangbo.tossfront_custom_launcher.ha.model.EntityDisplayMetadata
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaDomainPolicy
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaInvalidFilterPatternException
import com.jwwhangbo.tossfront_custom_launcher.ha.model.LightColorMode
import com.jwwhangbo.tossfront_custom_launcher.ha.model.OAuthPrompt
import com.jwwhangbo.tossfront_custom_launcher.ha.model.SavedServer
import com.jwwhangbo.tossfront_custom_launcher.ha.model.SavedServerProfileSummary
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIconAsset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map

enum class UiEntityDomain(val isSupported: Boolean) {
    Light(isSupported = true),
    Weather(isSupported = true),
    Climate(isSupported = false),
    Switch(isSupported = false),
    Other(isSupported = false),
}

enum class UiWeatherBadgeTone {
    Good,
    Brand,
    Warning,
    Danger,
    Neutral,
}

@Immutable
data class UiWeatherHourlySlot(
    val timeLabel: String,
    val emoji: String,
    val tempText: String,
    val precipitationText: String? = null,
)

@Immutable
data class UiWeatherInfo(
    val emoji: String,
    val conditionLabel: String,
    val temperatureText: String,
    val metaText: String,
    val statusBadgeText: String,
    val statusBadgeTone: UiWeatherBadgeTone,
    val subMetricText: String,
    val hourlyForecast: List<UiWeatherHourlySlot>,
)

enum class UiThemePreference {
    Light,
    Dark,
    System,
}

@Immutable
data class UiMoodColorPreset(
    val label: String,
    val color: Color,
    val kelvin: Int,
)

@Immutable
data class UiEntity(
    val entityId: String,
    val domain: UiEntityDomain,
    val icon: TdsIconAsset,
    val categoryLabel: String,
    val name: String,
    val area: String,
    val isPinned: Boolean,
    val isOn: Boolean,
    val isAvailable: Boolean = true,
    val isSupportedOverride: Boolean? = null,
    val supportsBrightness: Boolean = domain == UiEntityDomain.Light,
    val brightnessPercent: Int = 80,
    val supportsColorTemp: Boolean = domain == UiEntityDomain.Light,
    val kelvin: Int = 4000,
    val minColorTempKelvin: Int = 2700,
    val maxColorTempKelvin: Int = 6500,
    val supportsColor: Boolean = domain == UiEntityDomain.Light,
    val hue: Float = 38f,
    val saturation: Float = 29f,
    val activeColorMode: LightColorMode = LightColorMode.COLOR_TEMP,
    val moodColor: Color = Color(0xFFFFE4B5),
    val moodColorLabel: String = "따뜻한 백색",
    val onSubtitle: String = "켜짐",
    val offSubtitle: String = "꺼짐",
    val weatherInfo: UiWeatherInfo? = null,
) {
    val isSupported: Boolean get() = isSupportedOverride ?: domain.isSupported
}

@Immutable
data class UiServerSummary(
    val isConnected: Boolean,
    val serverName: String,
    val serverUrl: String,
)

@Immutable
data class UiDiscoveryRules(
    val whitelistText: String,
    val blacklistText: String,
) {
    val ruleCount: Int
        get() = parseRuleLines(whitelistText).size + parseRuleLines(blacklistText).size
}

@Immutable
data class UiDiscoveryEvaluation(
    val matchedEntities: List<UiEntity>,
    val totalCount: Int,
    val syntaxError: String? = null,
)

object UiLightPresets {
    val BrightnessPresets: List<Int> = listOf(25, 50, 75, 100)
    val KelvinPresets: List<Int> = listOf(2700, 4000, 6500)
    val AreaPresets: List<String> = listOf("거실", "서재", "안방", "주방", "현관")

    val MoodColors: List<UiMoodColorPreset> = listOf(
        UiMoodColorPreset("따뜻한 백색", Color(0xFFFFE4B5), 3000),
        UiMoodColorPreset("맑은 주광", Color(0xFFF4F8FF), 6000),
        UiMoodColorPreset("노을 앰버", Color(0xFFFFAD5A), 2700),
        UiMoodColorPreset("코지 로즈", Color(0xFFFF768A), 2700),
        UiMoodColorPreset("차분한 블루", Color(0xFF64A8FF), 5500),
        UiMoodColorPreset("릴랙스 민트", Color(0xFF4CD995), 4500),
    )

    fun kelvinLabel(kelvin: Int): String = when {
        kelvin <= 3200 -> "전구색"
        kelvin <= 4800 -> "주백색"
        else -> "주광색"
    }
}

fun parseRuleLines(text: String): List<String> = text
    .lineSequence()
    .map { it.trim() }
    .filter { it.isNotEmpty() }
    .toList()

fun evaluateDiscoveryRules(
    entities: List<UiEntity>,
    whitelistText: String,
    blacklistText: String,
): UiDiscoveryEvaluation {
    val whitelistLines = parseRuleLines(whitelistText)
    val blacklistLines = parseRuleLines(blacklistText)

    val whitelistRegexes = try {
        whitelistLines.map(HaDomainPolicy::compilePattern)
    } catch (e: HaInvalidFilterPatternException) {
        return UiDiscoveryEvaluation(
            matchedEntities = emptyList(),
            totalCount = entities.size,
            syntaxError = e.message ?: "Invalid regex",
        )
    }

    val blacklistRegexes = try {
        blacklistLines.map(HaDomainPolicy::compilePattern)
    } catch (e: HaInvalidFilterPatternException) {
        return UiDiscoveryEvaluation(
            matchedEntities = emptyList(),
            totalCount = entities.size,
            syntaxError = e.message ?: "Invalid regex",
        )
    }

    val matched = entities.filter { entity ->
        if (whitelistRegexes.any { it.containsMatchIn(entity.entityId) }) return@filter true
        if (blacklistRegexes.any { it.containsMatchIn(entity.entityId) }) return@filter false
        true
    }

    return UiDiscoveryEvaluation(
        matchedEntities = matched,
        totalCount = entities.size,
        syntaxError = null,
    )
}

/**
 * Sample wireframe data used for UI-only state and Compose `@Preview`s.
 */
object WireframeSampleData {
    const val DefaultServerName = "Home Assistant"
    const val DefaultServerUrl = "http://homeassistant.local:8123"

    val DefaultDiscoveryRules = UiDiscoveryRules(
        whitelistText = "light.*\nclimate.*\nswitch.*\nfan.*",
        blacklistText = "light.*_indicator\n/^light\\.test_/",
    )

    val Entities: List<UiEntity> = listOf(
        UiEntity(
            entityId = "weather.forecast_home",
            domain = UiEntityDomain.Weather,
            icon = TdsIconAsset.Sun,
            categoryLabel = "날씨",
            name = "우리 집 날씨",
            area = "서울 강남구",
            isPinned = true,
            isOn = false,
            onSubtitle = "맑음 · 2°",
            offSubtitle = "맑음 · 2°",
            weatherInfo = UiWeatherInfo(
                emoji = "☀️",
                conditionLabel = "맑음",
                temperatureText = "2°",
                metaText = "서울 강남구 · 최고 4° / 최저 -3°",
                statusBadgeText = "미세 좋음",
                statusBadgeTone = UiWeatherBadgeTone.Good,
                subMetricText = "체감 -2° · 습도 42%",
                hourlyForecast = listOf(
                    UiWeatherHourlySlot("13시", "☀️", "3°"),
                    UiWeatherHourlySlot("15시", "🌤️", "4°"),
                    UiWeatherHourlySlot("18시", "⛅", "1°"),
                    UiWeatherHourlySlot("21시", "🌙", "-1°"),
                ),
            ),
        ),
        UiEntity(
            entityId = "light.living_room_main",
            domain = UiEntityDomain.Light,
            icon = TdsIconAsset.Bulb,
            categoryLabel = "조명",
            name = "거실 조명",
            area = "거실",
            isPinned = true,
            isOn = true,
            brightnessPercent = 80,
            kelvin = 4000,
            moodColor = Color(0xFFFFE4B5),
            moodColorLabel = "따뜻한 백색",
        ),
        UiEntity(
            entityId = "light.desk_lamp",
            domain = UiEntityDomain.Light,
            icon = TdsIconAsset.Sun,
            categoryLabel = "조명",
            name = "책상 조명",
            area = "서재",
            isPinned = true,
            isOn = true,
            brightnessPercent = 60,
            kelvin = 2700,
            moodColor = Color(0xFFFFAD5A),
            moodColorLabel = "노을 앰버",
        ),
        UiEntity(
            entityId = "light.bedroom_ceiling",
            domain = UiEntityDomain.Light,
            icon = TdsIconAsset.Moon,
            categoryLabel = "조명",
            name = "안방 조명",
            area = "안방",
            isPinned = true,
            isOn = false,
            brightnessPercent = 50,
            kelvin = 3000,
            moodColor = Color(0xFFFFE4B5),
            moodColorLabel = "따뜻한 백색",
        ),
        UiEntity(
            entityId = "climate.living_room_ac",
            domain = UiEntityDomain.Climate,
            icon = TdsIconAsset.Generic,
            categoryLabel = "냉난방",
            name = "에어컨",
            area = "거실",
            isPinned = false,
            isOn = false,
            onSubtitle = "냉방 · 24°C",
            offSubtitle = "희망 24°C",
        ),
        UiEntity(
            entityId = "fan.living_air_purifier",
            domain = UiEntityDomain.Climate,
            icon = TdsIconAsset.Fan,
            categoryLabel = "공기청정기",
            name = "거실 공기청정기",
            area = "거실",
            isPinned = false,
            isOn = true,
            onSubtitle = "자동 · 좋음",
        ),
        UiEntity(
            entityId = "switch.living_tv_plug",
            domain = UiEntityDomain.Switch,
            icon = TdsIconAsset.Plug,
            categoryLabel = "스위치",
            name = "TV 스마트 플러그",
            area = "거실",
            isPinned = false,
            isOn = true,
            onSubtitle = "전력 42W",
        ),
        UiEntity(
            entityId = "light.desk_monitor_bar",
            domain = UiEntityDomain.Light,
            icon = TdsIconAsset.Sun,
            categoryLabel = "조명",
            name = "모니터 라이트바",
            area = "서재",
            isPinned = false,
            isOn = true,
            brightnessPercent = 75,
            kelvin = 4500,
            moodColor = Color(0xFFFFF5E1),
            moodColorLabel = "자연 주백색",
        ),
        UiEntity(
            entityId = "light.bedroom_stand",
            domain = UiEntityDomain.Light,
            icon = TdsIconAsset.Moon,
            categoryLabel = "조명",
            name = "침대 무드등",
            area = "안방",
            isPinned = false,
            isOn = false,
            brightnessPercent = 35,
            kelvin = 2700,
            moodColor = Color(0xFFFFAD5A),
            moodColorLabel = "노을 앰버",
        ),
        UiEntity(
            entityId = "light.kitchen_pendant",
            domain = UiEntityDomain.Light,
            icon = TdsIconAsset.Bulb,
            categoryLabel = "조명",
            name = "식탁 펜던트",
            area = "주방",
            isPinned = false,
            isOn = false,
            brightnessPercent = 90,
            kelvin = 3000,
            moodColor = Color(0xFFFFE4B5),
            moodColorLabel = "따뜻한 백색",
        ),
    )
}

/**
 * Unified UI state holder contract implemented by both [HaLauncherStateHolder] (production)
 * and [FakeLauncherStateHolder] (Compose previews).
 */
@Stable
interface LauncherStateHolder {
    val connectionState: ConnectionState
    val activeServer: SavedServer?
    val discoveryState: DiscoveryState
    val savedServerProfiles: List<SavedServerProfileSummary>
    val serverSummary: UiServerSummary

    val pinnedEntities: List<UiEntity>
    val pinnedEntityIds: List<String>
    val knownAreas: List<String>
    val discoveredEntities: List<UiEntity>
    val isLoadingDiscovered: Boolean
    val discoveredError: String?
    val discoveryRules: UiDiscoveryRules

    val themePreference: UiThemePreference
    val snackbarEvents: SharedFlow<String>

    fun startDiscovery(timeoutSeconds: Int = 10)
    fun stopDiscovery()
    suspend fun startOAuthSignIn(
        serverUrl: String,
        mdnsUuid: String? = null,
        initialName: String? = null,
    ): Result<OAuthPrompt>
    suspend fun awaitOAuthCompletion(): Result<SavedServer>
    suspend fun completeOAuthFromCallbackUri(callbackUri: String): Result<SavedServer>
    fun cancelOAuthSignIn()

    fun signOut()
    fun purgeServerProfile(serverId: String)
    fun clearAllData()

    fun refreshDiscoveredEntities()
    suspend fun loadDiscoveryFilterLists(): UiDiscoveryRules
    suspend fun saveDiscoveryRules(whitelistText: String, blacklistText: String): Result<Unit>

    fun pinEntity(entityId: String)
    fun unpinEntity(entityId: String)
    fun applyPinnedEntityIds(orderedPinnedIds: List<String>)
    fun updateEntityMetadata(entityId: String, name: String, area: String)
    suspend fun reimportEntityMetadataFromServer(entityId: String): Result<EntityDisplayMetadata>

    fun observeEntity(entityId: String): Flow<UiEntity?>
    fun observeLightEntity(entityId: String): Flow<UiEntity?>
    fun observeWeatherEntity(entityId: String): Flow<UiEntity?>
    fun refreshWeather(entityId: String)
    fun toggleEntityPower(entityId: String)
    fun turnOnLight(entityId: String)
    fun turnOffLight(entityId: String)
    fun setLightBrightness(entityId: String, percent: Int)
    fun setLightColorTemperature(entityId: String, kelvin: Int, brightnessPercent: Int? = null)
    fun setLightHsColor(entityId: String, hue: Float, saturation: Float, brightnessPercent: Int? = null)
    fun setLightRgbColor(entityId: String, red: Int, green: Int, blue: Int, brightnessPercent: Int? = null)

    fun cycleThemePreference()
}

/**
 * In-memory UI state holder used for Compose `@Preview`s.
 */
@Stable
class FakeLauncherStateHolder(
    initialConnected: Boolean = true,
    initialEntities: List<UiEntity> = WireframeSampleData.Entities,
    initialTheme: UiThemePreference = UiThemePreference.Light,
) : LauncherStateHolder {
    private val initialServer = SavedServer(
        serverId = "preview-server",
        mdnsUuid = "preview-uuid",
        baseUrl = WireframeSampleData.DefaultServerUrl,
        locationName = WireframeSampleData.DefaultServerName,
        version = "2026.2.0",
    )

    override var connectionState by mutableStateOf<ConnectionState>(
        if (initialConnected) ConnectionState.Connected(initialServer) else ConnectionState.Disconnected,
    )
        private set

    override var activeServer by mutableStateOf<SavedServer?>(
        if (initialConnected) initialServer else null,
    )
        private set

    override var discoveryState by mutableStateOf<DiscoveryState>(DiscoveryState.Idle)
        private set

    override var savedServerProfiles by mutableStateOf(
        listOf(
            SavedServerProfileSummary(
                serverId = initialServer.serverId,
                lastKnownName = initialServer.locationName,
                lastKnownUrl = initialServer.baseUrl,
                pinnedCount = initialEntities.count { it.isPinned },
                savedEntityMetadataCount = initialEntities.size,
                isActiveServer = initialConnected,
            ),
        ),
    )
        private set

    override val serverSummary: UiServerSummary
        get() = UiServerSummary(
            isConnected = connectionState is ConnectionState.Connected,
            serverName = activeServer?.locationName ?: WireframeSampleData.DefaultServerName,
            serverUrl = activeServer?.baseUrl ?: WireframeSampleData.DefaultServerUrl,
        )

    private val entitiesFlow = MutableStateFlow(initialEntities)

    var entities by mutableStateOf(initialEntities)
        private set

    override var discoveryRules by mutableStateOf(WireframeSampleData.DefaultDiscoveryRules)
        private set

    override var themePreference by mutableStateOf(initialTheme)
        private set

    override val isLoadingDiscovered: Boolean = false
    override val discoveredError: String? = null

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    override val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    override val discoveredEntities: List<UiEntity>
        get() = evaluateDiscoveryRules(
            entities = entities,
            whitelistText = discoveryRules.whitelistText,
            blacklistText = discoveryRules.blacklistText,
        ).let { eval -> if (eval.syntaxError == null) eval.matchedEntities else entities }

    override val pinnedEntities: List<UiEntity>
        get() = entities.filter { it.isPinned }

    override val pinnedEntityIds: List<String>
        get() = entities.filter { it.isPinned }.map { it.entityId }

    override val knownAreas: List<String>
        get() = entities.map { it.area }.filter { it.isNotBlank() }.distinct()

    override fun startDiscovery(timeoutSeconds: Int) {}
    override fun stopDiscovery() {}

    override suspend fun startOAuthSignIn(
        serverUrl: String,
        mdnsUuid: String?,
        initialName: String?,
    ): Result<OAuthPrompt> {
        val trimmed = serverUrl.trim().ifEmpty { WireframeSampleData.DefaultServerUrl }
        return Result.success(
            OAuthPrompt(
                authorizeUrl = "$trimmed/auth/authorize",
                redirectUri = "http://127.0.0.1:8765/auth/callback",
                state = "preview-state",
            ),
        )
    }

    override suspend fun awaitOAuthCompletion(): Result<SavedServer> {
        connectionState = ConnectionState.Connected(initialServer)
        activeServer = initialServer
        return Result.success(initialServer)
    }

    override suspend fun completeOAuthFromCallbackUri(callbackUri: String): Result<SavedServer> {
        return awaitOAuthCompletion()
    }

    override fun cancelOAuthSignIn() {}

    override fun signOut() {
        connectionState = ConnectionState.Disconnected
        activeServer = null
    }

    override fun purgeServerProfile(serverId: String) {
        savedServerProfiles = savedServerProfiles.filterNot { it.serverId == serverId }
        if (activeServer?.serverId == serverId) {
            signOut()
        }
    }

    override fun clearAllData() {
        savedServerProfiles = emptyList()
        signOut()
    }

    override fun refreshDiscoveredEntities() {}

    override suspend fun loadDiscoveryFilterLists(): UiDiscoveryRules = discoveryRules

    override suspend fun saveDiscoveryRules(whitelistText: String, blacklistText: String): Result<Unit> {
        discoveryRules = UiDiscoveryRules(
            whitelistText = whitelistText,
            blacklistText = blacklistText,
        )
        return Result.success(Unit)
    }

    override fun pinEntity(entityId: String) {
        updateEntity(entityId) { it.copy(isPinned = true) }
    }

    override fun unpinEntity(entityId: String) {
        updateEntity(entityId) { it.copy(isPinned = false) }
    }

    override fun applyPinnedEntityIds(orderedPinnedIds: List<String>) {
        val pinnedSet = orderedPinnedIds.toSet()
        entities = entities.map { entity ->
            entity.copy(isPinned = entity.isSupported && entity.entityId in pinnedSet)
        }
        entitiesFlow.value = entities
    }

    override fun updateEntityMetadata(entityId: String, name: String, area: String) {
        val trimmedName = name.trim()
        val trimmedArea = area.trim()
        updateEntity(entityId) {
            it.copy(
                name = trimmedName.ifEmpty { it.name },
                area = trimmedArea.ifEmpty { it.area },
            )
        }
    }

    override suspend fun reimportEntityMetadataFromServer(entityId: String): Result<EntityDisplayMetadata> {
        val existing = entities.find { it.entityId == entityId }
            ?: return Result.failure(IllegalStateException("Entity not found"))
        return Result.success(EntityDisplayMetadata(name = existing.name, area = existing.area))
    }

    override fun observeEntity(entityId: String): Flow<UiEntity?> =
        entitiesFlow.map { list -> list.find { it.entityId == entityId } }

    override fun observeLightEntity(entityId: String): Flow<UiEntity?> =
        entitiesFlow.map { list -> list.find { it.entityId == entityId } }

    override fun observeWeatherEntity(entityId: String): Flow<UiEntity?> =
        entitiesFlow.map { list -> list.find { it.entityId == entityId && it.domain == UiEntityDomain.Weather } }

    override fun refreshWeather(entityId: String) {
        _snackbarEvents.tryEmit("날씨 정보를 새로고침했어요.")
    }

    override fun toggleEntityPower(entityId: String) {
        if (!serverSummary.isConnected) return
        updateEntity(entityId) { it.copy(isOn = !it.isOn) }
    }

    override fun turnOnLight(entityId: String) {
        updateEntity(entityId) { it.copy(isOn = true) }
    }

    override fun turnOffLight(entityId: String) {
        updateEntity(entityId) { it.copy(isOn = false) }
    }

    override fun setLightBrightness(entityId: String, percent: Int) {
        updateEntity(entityId) {
            if (percent <= 0) {
                it.copy(isOn = false, brightnessPercent = 0)
            } else {
                it.copy(isOn = true, brightnessPercent = percent.coerceIn(1, 100))
            }
        }
    }

    override fun setLightColorTemperature(entityId: String, kelvin: Int, brightnessPercent: Int?) {
        val (color, label) = when {
            kelvin <= 3200 -> Color(0xFFFFE4B5) to "따뜻한 백색"
            kelvin <= 4800 -> Color(0xFFFFF5E1) to "자연 주백색"
            else -> Color(0xFFF4F8FF) to "맑은 주광"
        }
        updateEntity(entityId) {
            it.copy(
                isOn = true,
                kelvin = kelvin.coerceIn(it.minColorTempKelvin, it.maxColorTempKelvin),
                brightnessPercent = brightnessPercent ?: it.brightnessPercent,
                moodColor = color,
                moodColorLabel = label,
                activeColorMode = LightColorMode.COLOR_TEMP,
            )
        }
    }

    override fun setLightHsColor(entityId: String, hue: Float, saturation: Float, brightnessPercent: Int?) {
        val color = Color.hsv(hue.coerceIn(0f, 360f), (saturation / 100f).coerceIn(0f, 1f), 1f)
        updateEntity(entityId) {
            it.copy(
                isOn = true,
                hue = hue.coerceIn(0f, 360f),
                saturation = saturation.coerceIn(0f, 100f),
                brightnessPercent = brightnessPercent ?: it.brightnessPercent,
                moodColor = color,
                moodColorLabel = "HS 색상",
                activeColorMode = LightColorMode.COLOR,
            )
        }
    }

    override fun setLightRgbColor(entityId: String, red: Int, green: Int, blue: Int, brightnessPercent: Int?) {
        val color = Color(red.coerceIn(0, 255), green.coerceIn(0, 255), blue.coerceIn(0, 255))
        val matchingPreset = UiLightPresets.MoodColors.find { it.color == color }
        updateEntity(entityId) {
            it.copy(
                isOn = true,
                brightnessPercent = brightnessPercent ?: it.brightnessPercent,
                moodColor = color,
                moodColorLabel = matchingPreset?.label ?: "RGB 색상",
                activeColorMode = LightColorMode.COLOR,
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

    private fun updateEntity(entityId: String, transform: (UiEntity) -> UiEntity) {
        entities = entities.map { if (it.entityId == entityId) transform(it) else it }
        entitiesFlow.value = entities
    }
}

@Composable
fun rememberFakeLauncherStateHolder(): FakeLauncherStateHolder = remember {
    FakeLauncherStateHolder()
}

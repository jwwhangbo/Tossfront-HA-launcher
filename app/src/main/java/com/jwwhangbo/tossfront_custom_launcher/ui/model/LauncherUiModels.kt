package com.jwwhangbo.tossfront_custom_launcher.ui.model

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIconAsset
import java.util.regex.PatternSyntaxException

enum class UiEntityDomain(val isSupported: Boolean) {
    Light(isSupported = true),
    Climate(isSupported = false),
    Switch(isSupported = false),
}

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
    val brightnessPercent: Int = 80,
    val kelvin: Int = 4000,
    val moodColor: Color = Color(0xFFFFE4B5),
    val moodColorLabel: String = "따뜻한 백색",
    val onSubtitle: String = "켜짐",
    val offSubtitle: String = "꺼짐",
) {
    val isSupported: Boolean get() = domain.isSupported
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
        whitelistLines.map(::compileDiscoveryPattern)
    } catch (e: PatternSyntaxException) {
        return UiDiscoveryEvaluation(
            matchedEntities = emptyList(),
            totalCount = entities.size,
            syntaxError = e.description ?: e.message ?: "Invalid regex",
        )
    }

    val blacklistRegexes = try {
        blacklistLines.map(::compileDiscoveryPattern)
    } catch (e: PatternSyntaxException) {
        return UiDiscoveryEvaluation(
            matchedEntities = emptyList(),
            totalCount = entities.size,
            syntaxError = e.description ?: e.message ?: "Invalid regex",
        )
    }

    val matched = entities.filter { entity ->
        val inWhitelist = whitelistRegexes.isEmpty() ||
            whitelistRegexes.any { it.containsMatchIn(entity.entityId) }
        if (!inWhitelist) return@filter false
        val inBlacklist = blacklistRegexes.any { it.containsMatchIn(entity.entityId) }
        !inBlacklist
    }

    return UiDiscoveryEvaluation(
        matchedEntities = matched,
        totalCount = entities.size,
        syntaxError = null,
    )
}

private fun compileDiscoveryPattern(rule: String): Regex {
    if (rule.length >= 2 && rule.startsWith("/") && rule.endsWith("/")) {
        val inner = rule.substring(1, rule.length - 1)
        return Regex(inner, RegexOption.IGNORE_CASE)
    }
    val regexString = buildString {
        append('^')
        for (ch in rule) {
            when (ch) {
                '*' -> append(".*")
                '?' -> append('.')
                else -> append(Regex.escape(ch.toString()))
            }
        }
        append('$')
    }
    return Regex(regexString, RegexOption.IGNORE_CASE)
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
 * In-memory UI state holder for the UI-only phase.
 * Replaced by real Home Assistant repository adapters when connections are wired.
 */
@Stable
class FakeLauncherStateHolder(
    initialConnected: Boolean = true,
    initialEntities: List<UiEntity> = WireframeSampleData.Entities,
    initialTheme: UiThemePreference = UiThemePreference.Light,
) {
    var serverSummary by mutableStateOf(
        UiServerSummary(
            isConnected = initialConnected,
            serverName = WireframeSampleData.DefaultServerName,
            serverUrl = WireframeSampleData.DefaultServerUrl,
        ),
    )
        private set

    var entities by mutableStateOf(initialEntities)
        private set

    var discoveryRules by mutableStateOf(WireframeSampleData.DefaultDiscoveryRules)
        private set

    var themePreference by mutableStateOf(initialTheme)
        private set

    val discoveredEntities: List<UiEntity>
        get() = evaluateDiscoveryRules(
            entities = entities,
            whitelistText = discoveryRules.whitelistText,
            blacklistText = discoveryRules.blacklistText,
        ).let { eval -> if (eval.syntaxError == null) eval.matchedEntities else entities }

    val pinnedLights: List<UiEntity>
        get() = entities.filter { it.isPinned && it.isSupported }

    fun findEntity(entityId: String): UiEntity? = entities.find { it.entityId == entityId }

    fun toggleEntityPower(entityId: String) {
        if (!serverSummary.isConnected) return
        updateEntity(entityId) { it.copy(isOn = !it.isOn) }
    }

    fun updateLightBrightness(entityId: String, brightnessPercent: Int) {
        updateEntity(entityId) {
            it.copy(
                isOn = true,
                brightnessPercent = brightnessPercent.coerceIn(1, 100),
            )
        }
    }

    fun updateLightKelvin(entityId: String, kelvin: Int) {
        val (color, label) = when {
            kelvin <= 3200 -> Color(0xFFFFE4B5) to "따뜻한 백색"
            kelvin <= 4800 -> Color(0xFFFFF5E1) to "자연 주백색"
            else -> Color(0xFFF4F8FF) to "맑은 주광"
        }
        updateEntity(entityId) {
            it.copy(
                isOn = true,
                kelvin = kelvin.coerceIn(2700, 6500),
                moodColor = color,
                moodColorLabel = label,
            )
        }
    }

    fun updateLightMoodColor(entityId: String, preset: UiMoodColorPreset) {
        updateEntity(entityId) {
            it.copy(
                isOn = true,
                moodColor = preset.color,
                moodColorLabel = preset.label,
                kelvin = preset.kelvin,
            )
        }
    }

    fun updateEntityMetadata(entityId: String, name: String, area: String) {
        val trimmedName = name.trim()
        val trimmedArea = area.trim()
        updateEntity(entityId) {
            it.copy(
                name = trimmedName.ifEmpty { it.name },
                area = trimmedArea.ifEmpty { it.area },
            )
        }
    }

    fun applyPinnedEntityIds(pinnedIds: Set<String>) {
        entities = entities.map { entity ->
            entity.copy(isPinned = entity.isSupported && entity.entityId in pinnedIds)
        }
    }

    fun saveDiscoveryRules(whitelistText: String, blacklistText: String) {
        discoveryRules = UiDiscoveryRules(
            whitelistText = whitelistText,
            blacklistText = blacklistText,
        )
    }

    fun completeMockLogin(serverUrl: String) {
        val trimmed = serverUrl.trim().ifEmpty { WireframeSampleData.DefaultServerUrl }
        serverSummary = serverSummary.copy(
            isConnected = true,
            serverUrl = trimmed,
        )
    }

    fun cycleThemePreference() {
        themePreference = when (themePreference) {
            UiThemePreference.Light -> UiThemePreference.Dark
            UiThemePreference.Dark -> UiThemePreference.System
            UiThemePreference.System -> UiThemePreference.Light
        }
    }

    private fun updateEntity(entityId: String, transform: (UiEntity) -> UiEntity) {
        entities = entities.map { if (it.entityId == entityId) transform(it) else it }
    }
}

@Composable
fun rememberFakeLauncherStateHolder(): FakeLauncherStateHolder = remember {
    FakeLauncherStateHolder()
}

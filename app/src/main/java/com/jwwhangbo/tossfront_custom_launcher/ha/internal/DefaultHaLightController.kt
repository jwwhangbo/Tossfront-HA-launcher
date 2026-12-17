package com.jwwhangbo.tossfront_custom_launcher.ha.internal

import com.jwwhangbo.tossfront_custom_launcher.ha.api.HaLightController
import com.jwwhangbo.tossfront_custom_launcher.ha.model.ConnectionState
import com.jwwhangbo.tossfront_custom_launcher.ha.model.EntityDisplayMetadata
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaControlException
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaDomainPolicy
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HsColor
import com.jwwhangbo.tossfront_custom_launcher.ha.model.Light
import com.jwwhangbo.tossfront_custom_launcher.ha.model.LightColorMode
import com.jwwhangbo.tossfront_custom_launcher.ha.model.LightPowerState
import com.jwwhangbo.tossfront_custom_launcher.ha.model.RgbColor
import com.jwwhangbo.tossfront_custom_launcher.ha.model.haBrightnessToPercent
import com.jwwhangbo.tossfront_custom_launcher.ha.model.miredsToKelvin
import com.jwwhangbo.tossfront_custom_launcher.ha.model.percentToHaBrightness
import com.jwwhangbo.tossfront_custom_launcher.ha.store.HaLocalStore
import com.jwwhangbo.tossfront_custom_launcher.ha.ws.HaLightAttributesDto
import com.jwwhangbo.tossfront_custom_launcher.ha.ws.HaStateDto
import com.jwwhangbo.tossfront_custom_launcher.ha.ws.HaWebSocketSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal class DefaultHaLightController(
    private val wsSession: HaWebSocketSession,
    private val localStore: HaLocalStore,
) : HaLightController {

    private val json = Json { ignoreUnknownKeys = true }

    override fun observePinnedLights(): Flow<List<Light>> {
        return combine(localStore.data, wsSession.states) { persisted, liveStates ->
            val serverId = persisted.activeSession?.serverId ?: return@combine emptyList()
            val profile = persisted.serverProfiles[serverId] ?: return@combine emptyList()

            profile.pinnedEntityIds
                .filter { HaDomainPolicy.domainOf(it) == LIGHT_DOMAIN }
                .map { entityId ->
                    val savedMeta = profile.entityMetadata[entityId]
                    val liveState = liveStates[entityId]
                    if (liveState != null) {
                        mapStateToLight(liveState, savedMeta)
                    } else {
                        offlinePlaceholderLight(entityId, savedMeta)
                    }
                }
        }
    }

    override fun observeLight(entityId: String): Flow<Light?> {
        return combine(localStore.data, wsSession.states) { persisted, liveStates ->
            if (HaDomainPolicy.domainOf(entityId) != LIGHT_DOMAIN) return@combine null
            val serverId = persisted.activeSession?.serverId
            val profile = serverId?.let { persisted.serverProfiles[it] }
            val savedMeta = profile?.entityMetadata?.get(entityId)
            val liveState = liveStates[entityId]

            when {
                liveState != null -> mapStateToLight(liveState, savedMeta)
                profile != null && entityId in profile.pinnedEntityIds ->
                    offlinePlaceholderLight(entityId, savedMeta)
                else -> null
            }
        }
    }

    override suspend fun turnOn(entityId: String): Result<Unit> {
        requireControllableLight(entityId).getOrElse { return Result.failure(it) }
        return wsSession.callService(
            domain = LIGHT_DOMAIN,
            service = "turn_on",
            serviceData = buildJsonObject { put("entity_id", entityId) },
        )
    }

    override suspend fun turnOff(entityId: String): Result<Unit> {
        requireControllableLight(entityId).getOrElse { return Result.failure(it) }
        return wsSession.callService(
            domain = LIGHT_DOMAIN,
            service = "turn_off",
            serviceData = buildJsonObject { put("entity_id", entityId) },
        )
    }

    override suspend fun toggle(entityId: String): Result<Unit> {
        requireControllableLight(entityId).getOrElse { return Result.failure(it) }
        return wsSession.callService(
            domain = LIGHT_DOMAIN,
            service = "toggle",
            serviceData = buildJsonObject { put("entity_id", entityId) },
        )
    }

    override suspend fun setBrightness(entityId: String, percent: Int): Result<Unit> {
        val light = requireControllableLight(entityId).getOrElse { return Result.failure(it) }
        if (!light.supportsBrightness) {
            return Result.failure(HaControlException.UnsupportedCapability(entityId, "brightness"))
        }
        val clamped = percent.coerceIn(0, 100)
        if (clamped == 0) {
            return wsSession.callService(
                domain = LIGHT_DOMAIN,
                service = "turn_off",
                serviceData = buildJsonObject { put("entity_id", entityId) },
            )
        }
        return wsSession.callService(
            domain = LIGHT_DOMAIN,
            service = "turn_on",
            serviceData = buildJsonObject {
                put("entity_id", entityId)
                put("brightness", percentToHaBrightness(clamped))
            },
        )
    }

    override suspend fun setColorTemperature(
        entityId: String,
        kelvin: Int,
        brightnessPercent: Int?,
    ): Result<Unit> {
        val light = requireControllableLight(entityId).getOrElse { return Result.failure(it) }
        if (!light.supportsColorTemp) {
            return Result.failure(HaControlException.UnsupportedCapability(entityId, "color_temp"))
        }
        if (brightnessPercent != null && !light.supportsBrightness) {
            return Result.failure(HaControlException.UnsupportedCapability(entityId, "brightness"))
        }
        if (brightnessPercent != null && brightnessPercent.coerceIn(0, 100) == 0) {
            return wsSession.callService(
                domain = LIGHT_DOMAIN,
                service = "turn_off",
                serviceData = buildJsonObject { put("entity_id", entityId) },
            )
        }

        val minK = light.minColorTempKelvin
        val maxK = light.maxColorTempKelvin
        val clampedKelvin = when {
            minK != null && maxK != null && minK <= maxK -> kelvin.coerceIn(minK, maxK)
            minK != null -> kelvin.coerceAtLeast(minK)
            maxK != null -> kelvin.coerceAtMost(maxK)
            else -> kelvin.coerceAtLeast(1)
        }

        return wsSession.callService(
            domain = LIGHT_DOMAIN,
            service = "turn_on",
            serviceData = buildJsonObject {
                put("entity_id", entityId)
                put("color_temp_kelvin", clampedKelvin)
                if (brightnessPercent != null) {
                    put("brightness", percentToHaBrightness(brightnessPercent.coerceIn(1, 100)))
                }
            },
        )
    }

    override suspend fun setHsColor(
        entityId: String,
        hue: Float,
        saturation: Float,
        brightnessPercent: Int?,
    ): Result<Unit> {
        val light = requireControllableLight(entityId).getOrElse { return Result.failure(it) }
        if (!light.supportsColor) {
            return Result.failure(HaControlException.UnsupportedCapability(entityId, "color"))
        }
        if (brightnessPercent != null && !light.supportsBrightness) {
            return Result.failure(HaControlException.UnsupportedCapability(entityId, "brightness"))
        }
        if (brightnessPercent != null && brightnessPercent.coerceIn(0, 100) == 0) {
            return wsSession.callService(
                domain = LIGHT_DOMAIN,
                service = "turn_off",
                serviceData = buildJsonObject { put("entity_id", entityId) },
            )
        }

        val clampedHue = hue.coerceIn(0f, 360f)
        val clampedSat = saturation.coerceIn(0f, 100f)

        return wsSession.callService(
            domain = LIGHT_DOMAIN,
            service = "turn_on",
            serviceData = buildJsonObject {
                put("entity_id", entityId)
                put(
                    "hs_color",
                    buildJsonArray {
                        add(JsonPrimitive(clampedHue))
                        add(JsonPrimitive(clampedSat))
                    },
                )
                if (brightnessPercent != null) {
                    put("brightness", percentToHaBrightness(brightnessPercent.coerceIn(1, 100)))
                }
            },
        )
    }

    override suspend fun setRgbColor(
        entityId: String,
        red: Int,
        green: Int,
        blue: Int,
        brightnessPercent: Int?,
    ): Result<Unit> {
        val light = requireControllableLight(entityId).getOrElse { return Result.failure(it) }
        if (!light.supportsColor) {
            return Result.failure(HaControlException.UnsupportedCapability(entityId, "color"))
        }
        if (brightnessPercent != null && !light.supportsBrightness) {
            return Result.failure(HaControlException.UnsupportedCapability(entityId, "brightness"))
        }
        if (brightnessPercent != null && brightnessPercent.coerceIn(0, 100) == 0) {
            return wsSession.callService(
                domain = LIGHT_DOMAIN,
                service = "turn_off",
                serviceData = buildJsonObject { put("entity_id", entityId) },
            )
        }

        val clampedR = red.coerceIn(0, 255)
        val clampedG = green.coerceIn(0, 255)
        val clampedB = blue.coerceIn(0, 255)

        return wsSession.callService(
            domain = LIGHT_DOMAIN,
            service = "turn_on",
            serviceData = buildJsonObject {
                put("entity_id", entityId)
                put(
                    "rgb_color",
                    buildJsonArray {
                        add(JsonPrimitive(clampedR))
                        add(JsonPrimitive(clampedG))
                        add(JsonPrimitive(clampedB))
                    },
                )
                if (brightnessPercent != null) {
                    put("brightness", percentToHaBrightness(brightnessPercent.coerceIn(1, 100)))
                }
            },
        )
    }

    private fun requireControllableLight(entityId: String): Result<Light> {
        if (wsSession.connectionState.value !is ConnectionState.Connected) {
            return Result.failure(HaControlException.Disconnected())
        }
        if (HaDomainPolicy.domainOf(entityId) != LIGHT_DOMAIN) {
            return Result.failure(HaControlException.EntityNotFound(entityId))
        }
        val state = wsSession.states.value[entityId]
            ?: return Result.failure(HaControlException.EntityNotFound(entityId))
        val light = mapStateToLight(state, savedMeta = null)
        if (light.powerState == LightPowerState.UNAVAILABLE) {
            return Result.failure(HaControlException.EntityUnavailable(entityId))
        }
        return Result.success(light)
    }

    private fun mapStateToLight(
        state: HaStateDto,
        savedMeta: EntityDisplayMetadata?,
    ): Light {
        val attrs = try {
            json.decodeFromJsonElement(HaLightAttributesDto.serializer(), state.attributes)
        } catch (_: Exception) {
            HaLightAttributesDto()
        }

        val supportedModes = attrs.supportedColorModes.orEmpty().map { it.lowercase() }.toSet()
        val powerState = when (state.state.lowercase()) {
            "on" -> LightPowerState.ON
            "off" -> LightPowerState.OFF
            else -> LightPowerState.UNAVAILABLE
        }

        val supportsBrightness = supportedModes.any { it in BRIGHTNESS_MODES }
        val supportsColorTemp = "color_temp" in supportedModes
        val supportsColor = supportedModes.any { it in COLOR_MODES }

        val colorTempKelvin = attrs.colorTempKelvin ?: miredsToKelvin(attrs.colorTemp)
        val minColorTempKelvin = attrs.minColorTempKelvin ?: miredsToKelvin(attrs.maxMireds)
        val maxColorTempKelvin = attrs.maxColorTempKelvin ?: miredsToKelvin(attrs.minMireds)

        val hsColor = attrs.hsColor?.takeIf { it.size >= 2 }?.let {
            HsColor(hue = it[0].coerceIn(0f, 360f), saturation = it[1].coerceIn(0f, 100f))
        }
        val rgbColor = attrs.rgbColor?.takeIf { it.size >= 3 }?.let {
            RgbColor(
                red = it[0].coerceIn(0, 255),
                green = it[1].coerceIn(0, 255),
                blue = it[2].coerceIn(0, 255),
            )
        }

        val activeColorMode = when (attrs.colorMode?.lowercase()) {
            "onoff" -> LightColorMode.ON_OFF
            "brightness", "white" -> LightColorMode.BRIGHTNESS
            "color_temp" -> LightColorMode.COLOR_TEMP
            "hs", "rgb", "rgbw", "rgbww", "xy" -> LightColorMode.COLOR
            else -> LightColorMode.UNKNOWN
        }

        val displayName = savedMeta?.name
            ?: attrs.friendlyName?.trim()?.takeIf { it.isNotEmpty() }
            ?: state.entityId

        return Light(
            entityId = state.entityId,
            name = displayName,
            area = savedMeta?.area,
            powerState = powerState,
            supportsBrightness = supportsBrightness,
            brightnessPercent = haBrightnessToPercent(attrs.brightness),
            supportsColorTemp = supportsColorTemp,
            colorTempKelvin = colorTempKelvin,
            minColorTempKelvin = minColorTempKelvin,
            maxColorTempKelvin = maxColorTempKelvin,
            supportsColor = supportsColor,
            hsColor = hsColor,
            rgbColor = rgbColor,
            activeColorMode = activeColorMode,
        )
    }

    private fun offlinePlaceholderLight(
        entityId: String,
        savedMeta: EntityDisplayMetadata?,
    ): Light = Light(
        entityId = entityId,
        name = savedMeta?.name ?: entityId,
        area = savedMeta?.area,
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
        activeColorMode = LightColorMode.UNKNOWN,
    )

    private companion object {
        private const val LIGHT_DOMAIN = "light"
        private val BRIGHTNESS_MODES = setOf(
            "brightness",
            "color_temp",
            "hs",
            "xy",
            "rgb",
            "rgbw",
            "rgbww",
            "white",
        )
        private val COLOR_MODES = setOf("hs", "rgb", "rgbw", "rgbww", "xy")
    }
}

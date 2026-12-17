package com.jwwhangbo.tossfront_custom_launcher.ha.model

enum class LightPowerState {
    ON,
    OFF,
    UNAVAILABLE,
}

enum class LightColorMode {
    ON_OFF,
    BRIGHTNESS,
    COLOR_TEMP,
    COLOR,
    UNKNOWN,
}

data class HsColor(
    val hue: Float,
    val saturation: Float,
)

data class RgbColor(
    val red: Int,
    val green: Int,
    val blue: Int,
)

data class Light(
    val entityId: String,
    val name: String,
    val area: String?,
    val powerState: LightPowerState,
    val supportsBrightness: Boolean,
    val brightnessPercent: Int?,
    val supportsColorTemp: Boolean,
    val colorTempKelvin: Int?,
    val minColorTempKelvin: Int?,
    val maxColorTempKelvin: Int?,
    val supportsColor: Boolean,
    val hsColor: HsColor?,
    val rgbColor: RgbColor?,
    val activeColorMode: LightColorMode,
)

fun percentToHaBrightness(percent: Int): Int {
    val clamped = percent.coerceIn(0, 100)
    if (clamped == 0) return 0
    return ((clamped * 255 + 50) / 100).coerceIn(1, 255)
}

fun haBrightnessToPercent(rawBrightness: Int?): Int? {
    if (rawBrightness == null) return null
    if (rawBrightness <= 0) return 0
    return ((rawBrightness * 100 + 127) / 255).coerceIn(1, 100)
}

fun miredsToKelvin(mireds: Int?): Int? {
    if (mireds == null || mireds <= 0) return null
    return 1_000_000 / mireds
}

sealed class HaControlException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class Disconnected(message: String = "Home Assistant is not connected") : HaControlException(message)
    class EntityNotFound(val entityId: String) : HaControlException("Entity not found: $entityId")
    class EntityUnavailable(val entityId: String) : HaControlException("Entity is unavailable: $entityId")
    class UnsupportedCapability(
        val entityId: String,
        val capability: String,
    ) : HaControlException("Entity $entityId does not support $capability")
    class CommandTimeout(message: String = "Home Assistant command timed out") : HaControlException(message)
    class ServerRejected(
        val code: String,
        val remoteMessage: String,
    ) : HaControlException("Home Assistant rejected command ($code): $remoteMessage")
}

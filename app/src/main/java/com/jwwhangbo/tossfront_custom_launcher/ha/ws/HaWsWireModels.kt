package com.jwwhangbo.tossfront_custom_launcher.ha.ws

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

@Serializable
internal data class HaWsIncomingEnvelope(
    val type: String,
    val id: Int? = null,
    val success: Boolean? = null,
    val result: JsonElement? = null,
    val error: HaWsErrorDto? = null,
    val message: String? = null,
    val event: HaWsEventDto? = null,
)

@Serializable
internal data class HaWsErrorDto(
    val code: String = "unknown",
    val message: String = "",
)

@Serializable
internal data class HaWsEventDto(
    @SerialName("event_type") val eventType: String = "",
    val data: JsonObject? = null,
)

@Serializable
internal data class HaStateChangedDataDto(
    @SerialName("entity_id") val entityId: String,
    @SerialName("new_state") val newState: HaStateDto? = null,
    @SerialName("old_state") val oldState: HaStateDto? = null,
)

@Serializable
internal data class HaConfigDto(
    @SerialName("location_name") val locationName: String = "",
    val version: String? = null,
)

@Serializable
internal data class HaStateDto(
    @SerialName("entity_id") val entityId: String,
    val state: String,
    val attributes: JsonObject = JsonObject(emptyMap()),
) {
    fun friendlyNameOrNull(): String? =
        attributes["friendly_name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
}

@Serializable
internal data class HaLightAttributesDto(
    @SerialName("friendly_name") val friendlyName: String? = null,
    @SerialName("supported_color_modes") val supportedColorModes: List<String>? = null,
    @SerialName("color_mode") val colorMode: String? = null,
    val brightness: Int? = null,
    @SerialName("color_temp_kelvin") val colorTempKelvin: Int? = null,
    @SerialName("color_temp") val colorTemp: Int? = null,
    @SerialName("min_color_temp_kelvin") val minColorTempKelvin: Int? = null,
    @SerialName("max_color_temp_kelvin") val maxColorTempKelvin: Int? = null,
    @SerialName("min_mireds") val minMireds: Int? = null,
    @SerialName("max_mireds") val maxMireds: Int? = null,
    @SerialName("hs_color") val hsColor: List<Float>? = null,
    @SerialName("rgb_color") val rgbColor: List<Int>? = null,
)

@Serializable
internal data class HaWeatherAttributesDto(
    @SerialName("friendly_name") val friendlyName: String? = null,
    val temperature: Double? = null,
    @SerialName("temperature_unit") val temperatureUnit: String? = null,
    @SerialName("apparent_temperature") val apparentTemperature: Double? = null,
    @SerialName("dew_point") val dewPoint: Double? = null,
    val humidity: Double? = null,
    val pressure: Double? = null,
    @SerialName("pressure_unit") val pressureUnit: String? = null,
    @SerialName("wind_speed") val windSpeed: Double? = null,
    @SerialName("wind_speed_unit") val windSpeedUnit: String? = null,
    @SerialName("wind_bearing") val windBearing: JsonPrimitive? = null,
    @SerialName("wind_gust_speed") val windGustSpeed: Double? = null,
    @SerialName("cloud_coverage") val cloudCoverage: Double? = null,
    @SerialName("uv_index") val uvIndex: Double? = null,
    val visibility: Double? = null,
    @SerialName("visibility_unit") val visibilityUnit: String? = null,
    @SerialName("precipitation_unit") val precipitationUnit: String? = null,
    val ozone: Double? = null,
    @SerialName("supported_features") val supportedFeatures: Int? = null,
)

@Serializable
internal data class HaWeatherForecastEntryDto(
    val datetime: String = "",
    val condition: String? = null,
    val temperature: Double? = null,
    val templow: Double? = null,
    @SerialName("apparent_temperature") val apparentTemperature: Double? = null,
    val precipitation: Double? = null,
    @SerialName("precipitation_probability") val precipitationProbability: Double? = null,
    val humidity: Double? = null,
    val pressure: Double? = null,
    @SerialName("wind_speed") val windSpeed: Double? = null,
    @SerialName("wind_bearing") val windBearing: JsonPrimitive? = null,
    @SerialName("wind_gust_speed") val windGustSpeed: Double? = null,
    @SerialName("cloud_coverage") val cloudCoverage: Double? = null,
    @SerialName("uv_index") val uvIndex: Double? = null,
    @SerialName("is_daytime") val isDaytime: Boolean? = null,
)

@Serializable
internal data class HaAreaRegistryDto(
    @SerialName("area_id") val areaId: String,
    val name: String,
)

@Serializable
internal data class HaDeviceRegistryDto(
    val id: String,
    @SerialName("area_id") val areaId: String? = null,
)

@Serializable
internal data class HaEntityRegistryDto(
    @SerialName("entity_id") val entityId: String,
    @SerialName("device_id") val deviceId: String? = null,
    @SerialName("area_id") val areaId: String? = null,
    @SerialName("disabled_by") val disabledBy: String? = null,
    @SerialName("hidden_by") val hiddenBy: String? = null,
    @SerialName("entity_category") val entityCategory: String? = null,
    val name: String? = null,
    @SerialName("original_name") val originalName: String? = null,
)

internal data class HaRegistrySnapshot(
    val states: Map<String, HaStateDto>,
    val areas: List<HaAreaRegistryDto>,
    val devices: List<HaDeviceRegistryDto>,
    val entities: List<HaEntityRegistryDto>,
)

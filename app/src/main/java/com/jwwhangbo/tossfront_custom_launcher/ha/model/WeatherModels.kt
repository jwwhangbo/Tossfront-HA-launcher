package com.jwwhangbo.tossfront_custom_launcher.ha.model

enum class WeatherCondition {
    CLEAR_NIGHT,
    CLOUDY,
    EXCEPTIONAL,
    FOG,
    HAIL,
    LIGHTNING,
    LIGHTNING_RAINY,
    PARTLY_CLOUDY,
    POURING,
    RAINY,
    SNOWY,
    SNOWY_RAINY,
    SUNNY,
    WINDY,
    WINDY_VARIANT,
    UNAVAILABLE,
    UNKNOWN,
    ;

    companion object {
        fun fromHaState(raw: String?): WeatherCondition {
            val normalized = raw?.trim()?.lowercase()
            if (normalized.isNullOrEmpty() || normalized == "unavailable" || normalized == "unknown") {
                return UNAVAILABLE
            }
            return when (normalized) {
                "clear-night" -> CLEAR_NIGHT
                "cloudy" -> CLOUDY
                "exceptional" -> EXCEPTIONAL
                "fog" -> FOG
                "hail" -> HAIL
                "lightning" -> LIGHTNING
                "lightning-rainy" -> LIGHTNING_RAINY
                "partlycloudy" -> PARTLY_CLOUDY
                "pouring" -> POURING
                "rainy" -> RAINY
                "snowy" -> SNOWY
                "snowy-rainy" -> SNOWY_RAINY
                "sunny" -> SUNNY
                "windy" -> WINDY
                "windy-variant" -> WINDY_VARIANT
                else -> UNKNOWN
            }
        }
    }
}

enum class WeatherForecastType(
    val wireValue: String,
    val featureBit: Int,
) {
    DAILY("daily", 1),
    HOURLY("hourly", 2),
    TWICE_DAILY("twice_daily", 4),
    ;

    companion object {
        fun fromSupportedFeatures(supportedFeatures: Int?): Set<WeatherForecastType> {
            if (supportedFeatures == null || supportedFeatures <= 0) return emptySet()
            return entries.filterTo(LinkedHashSet()) { (supportedFeatures and it.featureBit) != 0 }
        }
    }
}

data class WeatherForecastEntry(
    val datetime: String,
    val condition: WeatherCondition,
    val rawCondition: String?,
    val temperature: Double?,
    val temperatureLow: Double?,
    val apparentTemperature: Double?,
    val precipitation: Double?,
    val precipitationProbability: Double?,
    val humidity: Double?,
    val pressure: Double?,
    val windSpeed: Double?,
    val windBearing: Double?,
    val windGustSpeed: Double?,
    val cloudCoverage: Double?,
    val uvIndex: Double?,
    val isDaytime: Boolean?,
)

data class WeatherForecast(
    val entries: List<WeatherForecastEntry>,
    val fetchedAtEpochMs: Long,
)

data class Weather(
    val entityId: String,
    val name: String,
    val area: String?,
    val condition: WeatherCondition,
    val rawCondition: String,
    val isAvailable: Boolean,
    val temperature: Double?,
    val temperatureUnit: String?,
    val apparentTemperature: Double?,
    val dewPoint: Double?,
    val humidity: Double?,
    val pressure: Double?,
    val pressureUnit: String?,
    val windSpeed: Double?,
    val windSpeedUnit: String?,
    val windBearing: Double?,
    val windGustSpeed: Double?,
    val cloudCoverage: Double?,
    val uvIndex: Double?,
    val visibility: Double?,
    val visibilityUnit: String?,
    val precipitationUnit: String?,
    val ozone: Double?,
    val supportedForecastTypes: Set<WeatherForecastType>,
    val forecasts: Map<WeatherForecastType, WeatherForecast>,
)

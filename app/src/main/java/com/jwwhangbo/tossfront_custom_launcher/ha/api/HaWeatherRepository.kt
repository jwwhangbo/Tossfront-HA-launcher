package com.jwwhangbo.tossfront_custom_launcher.ha.api

import com.jwwhangbo.tossfront_custom_launcher.ha.model.Weather
import com.jwwhangbo.tossfront_custom_launcher.ha.model.WeatherForecast
import com.jwwhangbo.tossfront_custom_launcher.ha.model.WeatherForecastType
import kotlinx.coroutines.flow.Flow

interface HaWeatherRepository {
    fun observePinnedWeather(): Flow<List<Weather>>
    fun observeWeather(entityId: String): Flow<Weather?>
    suspend fun getForecast(entityId: String, type: WeatherForecastType): Result<WeatherForecast>
    suspend fun refreshWeather(entityId: String): Result<Weather>
    suspend fun refreshPinnedWeather(): Result<Unit>
}

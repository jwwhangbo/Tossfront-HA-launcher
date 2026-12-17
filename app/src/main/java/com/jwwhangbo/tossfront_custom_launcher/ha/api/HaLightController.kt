package com.jwwhangbo.tossfront_custom_launcher.ha.api

import com.jwwhangbo.tossfront_custom_launcher.ha.model.Light
import kotlinx.coroutines.flow.Flow

interface HaLightController {
    fun observePinnedLights(): Flow<List<Light>>
    fun observeLight(entityId: String): Flow<Light?>

    suspend fun turnOn(entityId: String): Result<Unit>
    suspend fun turnOff(entityId: String): Result<Unit>
    suspend fun toggle(entityId: String): Result<Unit>
    suspend fun setBrightness(entityId: String, percent: Int): Result<Unit>
    suspend fun setColorTemperature(
        entityId: String,
        kelvin: Int,
        brightnessPercent: Int? = null,
    ): Result<Unit>
    suspend fun setHsColor(
        entityId: String,
        hue: Float,
        saturation: Float,
        brightnessPercent: Int? = null,
    ): Result<Unit>
    suspend fun setRgbColor(
        entityId: String,
        red: Int,
        green: Int,
        blue: Int,
        brightnessPercent: Int? = null,
    ): Result<Unit>
}

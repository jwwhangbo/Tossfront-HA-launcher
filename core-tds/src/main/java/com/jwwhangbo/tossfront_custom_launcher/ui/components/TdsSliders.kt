package com.jwwhangbo.tossfront_custom_launcher.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import kotlin.math.roundToInt

private val KelvinGradientColors = listOf(
    Color(0xFFFFB347),
    Color(0xFFFFE4B5),
    Color(0xFFFFFDF8),
    Color(0xFFCFE6FF),
)

private val HueGradientColors = listOf(
    Color(0xFFFF3B30),
    Color(0xFFFFCC00),
    Color(0xFF34C759),
    Color(0xFF00C7BE),
    Color(0xFF007AFF),
    Color(0xFFAF52DE),
    Color(0xFFFF2D55),
    Color(0xFFFF3B30),
)

/**
 * Countertop-friendly TDS brightness slider (`12dp` pill track, `28dp` bordered white thumb).
 * Supports `0..100` where `0` turns the light off.
 */
@Composable
fun TdsBrightnessSlider(
    valuePercent: Int,
    isOn: Boolean,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onValueChangeFinished: ((Int) -> Unit)? = null,
) {
    val activeTrackColor = if (isOn) TdsTheme.colors.brand else TdsTheme.colors.inkMuted
    val inactiveTrackColor = TdsTheme.colors.chip
    val thumbBorderColor = if (enabled) TdsTheme.colors.brand else TdsTheme.colors.inkMuted
    val fraction = if (isOn) valuePercent.coerceIn(0, 100) / 100f else 0f

    TdsCustomSliderTrack(
        fraction = fraction,
        onFractionChange = { f ->
            val pct = (f * 100f).roundToInt().coerceIn(0, 100)
            onValueChange(pct)
        },
        onFractionChangeFinished = onValueChangeFinished?.let { callback ->
            { f ->
                val pct = (f * 100f).roundToInt().coerceIn(0, 100)
                callback(pct)
            }
        },
        thumbBorderColor = thumbBorderColor,
        enabled = enabled,
        modifier = modifier,
        drawTrack = { left, top, trackWidth, trackHeight, thumbX ->
            val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            drawRoundRect(
                color = inactiveTrackColor,
                topLeft = Offset(left, top),
                size = Size(trackWidth, trackHeight),
                cornerRadius = corner,
            )
            val fillWidth = (thumbX - left).coerceAtLeast(0f)
            if (fillWidth > 0f) {
                drawRoundRect(
                    color = activeTrackColor,
                    topLeft = Offset(left, top),
                    size = Size(fillWidth, trackHeight),
                    cornerRadius = corner,
                )
            }
        },
    )
}

/**
 * Countertop-friendly TDS Kelvin slider with warm-to-cool gradient track (`minKelvin`–`maxKelvin`).
 */
@Composable
fun TdsKelvinSlider(
    kelvin: Int,
    onKelvinChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    minKelvin: Int = 2700,
    maxKelvin: Int = 6500,
    step: Int = 100,
    enabled: Boolean = true,
    onKelvinChangeFinished: ((Int) -> Unit)? = null,
) {
    val span = (maxKelvin - minKelvin).coerceAtLeast(1)
    val fraction = ((kelvin.coerceIn(minKelvin, maxKelvin) - minKelvin).toFloat() / span.toFloat())
    val thumbBorderColor = if (enabled) TdsTheme.colors.inkPrimary else TdsTheme.colors.inkMuted

    fun fractionToKelvin(f: Float): Int {
        val raw = minKelvin + f * span
        return ((raw / step).roundToInt() * step).coerceIn(minKelvin, maxKelvin)
    }

    TdsCustomSliderTrack(
        fraction = fraction,
        onFractionChange = { f -> onKelvinChange(fractionToKelvin(f)) },
        onFractionChangeFinished = onKelvinChangeFinished?.let { callback ->
            { f -> callback(fractionToKelvin(f)) }
        },
        thumbBorderColor = thumbBorderColor,
        enabled = enabled,
        modifier = modifier,
        drawTrack = { left, top, trackWidth, trackHeight, _ ->
            val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = KelvinGradientColors,
                    startX = left,
                    endX = left + trackWidth,
                ),
                topLeft = Offset(left, top),
                size = Size(trackWidth, trackHeight),
                cornerRadius = corner,
            )
        },
    )
}

/**
 * Countertop-friendly Hue slider (`0..360`).
 */
@Composable
fun TdsHueSlider(
    hue: Float,
    onHueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onHueChangeFinished: ((Float) -> Unit)? = null,
) {
    val clampedHue = hue.coerceIn(0f, 360f)
    val thumbBorderColor = if (enabled) Color.hsv(clampedHue, 0.85f, 0.9f) else TdsTheme.colors.inkMuted

    TdsCustomSliderTrack(
        fraction = clampedHue / 360f,
        onFractionChange = { f -> onHueChange((f * 360f).coerceIn(0f, 360f)) },
        onFractionChangeFinished = onHueChangeFinished?.let { callback ->
            { f -> callback((f * 360f).coerceIn(0f, 360f)) }
        },
        thumbBorderColor = thumbBorderColor,
        enabled = enabled,
        modifier = modifier,
        drawTrack = { left, top, trackWidth, trackHeight, _ ->
            val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = HueGradientColors,
                    startX = left,
                    endX = left + trackWidth,
                ),
                topLeft = Offset(left, top),
                size = Size(trackWidth, trackHeight),
                cornerRadius = corner,
            )
        },
    )
}

/**
 * Countertop-friendly Saturation slider (`0..100`).
 */
@Composable
fun TdsSaturationSlider(
    hue: Float,
    saturation: Float,
    onSaturationChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onSaturationChangeFinished: ((Float) -> Unit)? = null,
) {
    val clampedHue = hue.coerceIn(0f, 360f)
    val clampedSat = saturation.coerceIn(0f, 100f)
    val fullColor = Color.hsv(clampedHue, 1f, 1f)
    val thumbBorderColor = if (enabled) Color.hsv(clampedHue, (clampedSat / 100f).coerceIn(0.15f, 1f), 0.9f) else TdsTheme.colors.inkMuted

    TdsCustomSliderTrack(
        fraction = clampedSat / 100f,
        onFractionChange = { f -> onSaturationChange((f * 100f).coerceIn(0f, 100f)) },
        onFractionChangeFinished = onSaturationChangeFinished?.let { callback ->
            { f -> callback((f * 100f).coerceIn(0f, 100f)) }
        },
        thumbBorderColor = thumbBorderColor,
        enabled = enabled,
        modifier = modifier,
        drawTrack = { left, top, trackWidth, trackHeight, _ ->
            val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.White, fullColor),
                    startX = left,
                    endX = left + trackWidth,
                ),
                topLeft = Offset(left, top),
                size = Size(trackWidth, trackHeight),
                cornerRadius = corner,
            )
        },
    )
}

@Composable
private fun TdsCustomSliderTrack(
    fraction: Float,
    onFractionChange: (Float) -> Unit,
    thumbBorderColor: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onFractionChangeFinished: ((Float) -> Unit)? = null,
    drawTrack: androidx.compose.ui.graphics.drawscope.DrawScope.(
        left: Float,
        top: Float,
        trackWidth: Float,
        trackHeight: Float,
        thumbX: Float,
    ) -> Unit,
) {
    var widthPx by remember { mutableFloatStateOf(0f) }
    var lastDraggedFraction by remember { mutableFloatStateOf(fraction) }
    val latestOnFractionChange by rememberUpdatedState(onFractionChange)
    val latestOnFinished by rememberUpdatedState(onFractionChangeFinished)
    val latestEnabled by rememberUpdatedState(enabled)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .onSizeChanged { widthPx = it.width.toFloat() }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (!latestEnabled) return@detectTapGestures
                    val thumbRadius = 14.dp.toPx()
                    val trackWidth = (widthPx - thumbRadius * 2f).coerceAtLeast(1f)
                    val newFraction = ((offset.x - thumbRadius) / trackWidth).coerceIn(0f, 1f)
                    lastDraggedFraction = newFraction
                    latestOnFractionChange(newFraction)
                    latestOnFinished?.invoke(newFraction)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (latestEnabled) {
                            latestOnFinished?.invoke(lastDraggedFraction)
                        }
                    },
                    onDragCancel = {
                        if (latestEnabled) {
                            latestOnFinished?.invoke(lastDraggedFraction)
                        }
                    },
                    onHorizontalDrag = { change, _ ->
                        if (!latestEnabled) return@detectHorizontalDragGestures
                        change.consume()
                        val thumbRadius = 14.dp.toPx()
                        val trackWidth = (widthPx - thumbRadius * 2f).coerceAtLeast(1f)
                        val newFraction = ((change.position.x - thumbRadius) / trackWidth).coerceIn(0f, 1f)
                        lastDraggedFraction = newFraction
                        latestOnFractionChange(newFraction)
                    },
                )
            },
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val thumbRadius = 14.dp.toPx()
            val trackHeight = 12.dp.toPx()
            val left = thumbRadius
            val trackWidth = (size.width - thumbRadius * 2f).coerceAtLeast(1f)
            val top = (size.height - trackHeight) / 2f
            val thumbX = left + trackWidth * fraction.coerceIn(0f, 1f)
            val thumbCenter = Offset(thumbX, size.height / 2f)

            drawTrack(left, top, trackWidth, trackHeight, thumbX)

            // Soft thumb shadow
            drawCircle(
                color = Color(0x26000000),
                radius = thumbRadius + 1.dp.toPx(),
                center = Offset(thumbCenter.x, thumbCenter.y + 1.5.dp.toPx()),
            )
            // White thumb fill
            drawCircle(
                color = Color.White,
                radius = thumbRadius,
                center = thumbCenter,
            )
            // Thumb border
            drawCircle(
                color = thumbBorderColor,
                radius = thumbRadius - 1.25.dp.toPx(),
                center = thumbCenter,
                style = Stroke(width = 2.5.dp.toPx()),
            )
        }
    }
}

@TdsComponentPreview
@Composable
private fun TdsSlidersPreview() {
    TdsTheme {
        Column(
            modifier = Modifier
                .background(TdsTheme.colors.canvas)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TdsCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "밝기 80% (켜짐)",
                    style = TdsTheme.typography.t7,
                    color = TdsTheme.colors.inkSecondary,
                )
                TdsBrightnessSlider(
                    valuePercent = 80,
                    isOn = true,
                    onValueChange = {},
                    modifier = Modifier.padding(top = 6.dp),
                )
                Text(
                    text = "밝기 (꺼짐)",
                    style = TdsTheme.typography.t7,
                    color = TdsTheme.colors.inkMuted,
                    modifier = Modifier.padding(top = 10.dp),
                )
                TdsBrightnessSlider(
                    valuePercent = 80,
                    isOn = false,
                    onValueChange = {},
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            TdsCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "색온도 3,500K",
                    style = TdsTheme.typography.t7,
                    color = TdsTheme.colors.inkSecondary,
                )
                TdsKelvinSlider(
                    kelvin = 3500,
                    onKelvinChange = {},
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            TdsCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "색상 (Hue 210°) · 채도 (Saturation 75%)",
                    style = TdsTheme.typography.t7,
                    color = TdsTheme.colors.inkSecondary,
                )
                TdsHueSlider(
                    hue = 210f,
                    onHueChange = {},
                    modifier = Modifier.padding(top = 6.dp),
                )
                TdsSaturationSlider(
                    hue = 210f,
                    saturation = 75f,
                    onSaturationChange = {},
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

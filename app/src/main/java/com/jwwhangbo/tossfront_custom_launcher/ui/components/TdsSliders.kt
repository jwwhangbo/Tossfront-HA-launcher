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

/**
 * Countertop-friendly TDS brightness slider (`12dp` pill track, `28dp` bordered white thumb).
 */
@Composable
fun TdsBrightnessSlider(
    valuePercent: Int,
    isOn: Boolean,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeTrackColor = if (isOn) TdsTheme.colors.brand else TdsTheme.colors.inkMuted
    val inactiveTrackColor = TdsTheme.colors.chip
    val thumbBorderColor = TdsTheme.colors.brand
    val fraction = if (isOn) valuePercent.coerceIn(1, 100) / 100f else 0f

    TdsCustomSliderTrack(
        fraction = fraction,
        onFractionChange = { f ->
            val pct = (f * 100f).roundToInt().coerceIn(1, 100)
            onValueChange(pct)
        },
        thumbBorderColor = thumbBorderColor,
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
 * Countertop-friendly TDS Kelvin slider with warm-to-cool gradient track (`2700K`–`6500K`).
 */
@Composable
fun TdsKelvinSlider(
    kelvin: Int,
    onKelvinChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    minKelvin: Int = 2700,
    maxKelvin: Int = 6500,
    step: Int = 100,
) {
    val span = (maxKelvin - minKelvin).coerceAtLeast(1)
    val fraction = ((kelvin.coerceIn(minKelvin, maxKelvin) - minKelvin).toFloat() / span.toFloat())
    val thumbBorderColor = TdsTheme.colors.inkPrimary

    TdsCustomSliderTrack(
        fraction = fraction,
        onFractionChange = { f ->
            val raw = minKelvin + f * span
            val stepped = ((raw / step).roundToInt() * step).coerceIn(minKelvin, maxKelvin)
            onKelvinChange(stepped)
        },
        thumbBorderColor = thumbBorderColor,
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

@Composable
private fun TdsCustomSliderTrack(
    fraction: Float,
    onFractionChange: (Float) -> Unit,
    thumbBorderColor: Color,
    modifier: Modifier = Modifier,
    drawTrack: androidx.compose.ui.graphics.drawscope.DrawScope.(
        left: Float,
        top: Float,
        trackWidth: Float,
        trackHeight: Float,
        thumbX: Float,
    ) -> Unit,
) {
    var widthPx by remember { mutableFloatStateOf(0f) }
    val latestOnFractionChange by rememberUpdatedState(onFractionChange)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .onSizeChanged { widthPx = it.width.toFloat() }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val thumbRadius = 14.dp.toPx()
                    val trackWidth = (widthPx - thumbRadius * 2f).coerceAtLeast(1f)
                    val newFraction = ((offset.x - thumbRadius) / trackWidth).coerceIn(0f, 1f)
                    latestOnFractionChange(newFraction)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val thumbRadius = 14.dp.toPx()
                    val trackWidth = (widthPx - thumbRadius * 2f).coerceAtLeast(1f)
                    val newFraction = ((change.position.x - thumbRadius) / trackWidth).coerceIn(0f, 1f)
                    latestOnFractionChange(newFraction)
                }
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
        }
    }
}

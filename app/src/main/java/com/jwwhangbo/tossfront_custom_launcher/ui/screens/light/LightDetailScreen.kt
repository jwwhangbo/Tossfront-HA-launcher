package com.jwwhangbo.tossfront_custom_launcher.ui.screens.light

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwwhangbo.tossfront_custom_launcher.R
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsBadgeTone
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsBrightnessSlider
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsButton
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsButtonVariant
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsCard
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsHueSlider
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIcon
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIconAsset
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsKelvinSlider
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsPill
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsPowerButton
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsPresetButton
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsSaturationSlider
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsStatusBadge
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsSubPageTopBar
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TossFrontScreenPreview
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiEntity
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiLightPresets
import com.jwwhangbo.tossfront_custom_launcher.ui.model.WireframeSampleData
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsPalette
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tabular
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tdsPressable
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Full-screen Light control detail page (explicit power, brightness, Kelvin, RGB presets & HS sliders),
 * strictly gated by `Light.supports*` capability flags.
 */
@Composable
fun LightDetailScreen(
    light: UiEntity,
    onBackClick: () -> Unit,
    onEditClick: () -> Unit,
    onTurnOn: () -> Unit,
    onTurnOff: () -> Unit,
    onBrightnessChange: (Int) -> Unit,
    onKelvinChange: (Int) -> Unit,
    onRgbColorSelect: (red: Int, green: Int, blue: Int) -> Unit,
    onHsColorChange: (hue: Float, saturation: Float) -> Unit,
    modifier: Modifier = Modifier,
    applySystemBarPadding: Boolean = true,
) {
    val areaLabel = light.area.ifBlank { "Home Assistant" }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TdsTheme.colors.canvas)
            .then(if (applySystemBarPadding) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier),
    ) {
        TdsSubPageTopBar(
            title = light.name,
            subtitle = stringResource(R.string.light_detail_subtitle_format, areaLabel),
            onBackClick = onBackClick,
            trailing = {
                TdsPill(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    onClick = onEditClick,
                ) {
                    TdsIcon(
                        icon = TdsIconAsset.Edit,
                        contentDescription = null,
                        size = 14.dp,
                        tint = TdsTheme.colors.inkSecondary,
                    )
                    Text(
                        text = stringResource(R.string.action_edit),
                        style = TdsTheme.typography.t7.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = TdsTheme.colors.inkSecondary,
                    )
                }
                TdsPowerButton(
                    isOn = light.isOn && light.isAvailable,
                    contentDescription = stringResource(R.string.power_toggle),
                    onClick = { if (light.isOn) onTurnOff() else onTurnOn() },
                    enabled = light.isAvailable,
                    size = 40.dp,
                    iconSize = 20.dp,
                )
            },
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = TdsTheme.spacing.screenHorizontal)
                .padding(bottom = TdsTheme.spacing.s4),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (!light.isAvailable) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(TdsTheme.colors.redSoft)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.light_detail_unavailable_banner),
                        style = TdsTheme.typography.t7.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = TdsTheme.colors.red,
                    )
                }
            }

            BrightnessHeroCard(
                light = light,
                onTurnOn = onTurnOn,
                onTurnOff = onTurnOff,
                onBrightnessChange = onBrightnessChange,
            )

            if (light.supportsColorTemp) {
                ColorTemperatureCard(
                    light = light,
                    onKelvinChange = onKelvinChange,
                )
            }

            if (light.supportsColor) {
                MoodColorCard(
                    light = light,
                    onRgbColorSelect = onRgbColorSelect,
                    onHsColorChange = onHsColorChange,
                )
            }
        }
    }
}

@Composable
private fun BrightnessHeroCard(
    light: UiEntity,
    onTurnOn: () -> Unit,
    onTurnOff: () -> Unit,
    onBrightnessChange: (Int) -> Unit,
) {
    var displayedBrightness by remember(light.brightnessPercent, light.isOn) {
        mutableIntStateOf(if (light.isOn) light.brightnessPercent else 0)
    }

    val bulbShape = RoundedCornerShape(18.dp)
    val bulbBg = if (light.isOn && light.isAvailable) light.moodColor else TdsTheme.colors.chip
    val bulbIconTint = if (light.isOn && light.isAvailable) TdsPalette.Grey900 else TdsTheme.colors.inkMuted

    TdsCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .then(
                            if (light.isOn && light.isAvailable) {
                                Modifier.shadow(
                                    elevation = 10.dp,
                                    shape = bulbShape,
                                    ambientColor = light.moodColor,
                                    spotColor = light.moodColor,
                                )
                            } else {
                                Modifier
                            },
                        )
                        .clip(bulbShape)
                        .background(bulbBg),
                    contentAlignment = Alignment.Center,
                ) {
                    TdsIcon(
                        icon = light.icon,
                        contentDescription = null,
                        size = 28.dp,
                        tint = bulbIconTint,
                    )
                }

                Column {
                    Text(
                        text = stringResource(
                            if (light.supportsBrightness) R.string.light_detail_brightness_label else R.string.light_detail_power_label,
                        ),
                        style = TdsTheme.typography.t7,
                        color = TdsTheme.colors.inkMuted,
                    )
                    Text(
                        text = when {
                            !light.isAvailable -> stringResource(R.string.state_unavailable)
                            !light.isOn -> stringResource(R.string.state_off)
                            light.supportsBrightness -> "${displayedBrightness}%"
                            else -> stringResource(R.string.state_on)
                        },
                        style = TdsTheme.typography.t1.tabular(),
                        color = TdsTheme.colors.inkPrimary,
                    )
                }
            }

            TdsStatusBadge(
                text = when {
                    !light.isAvailable -> stringResource(R.string.state_unavailable)
                    light.isOn -> stringResource(R.string.state_on)
                    else -> stringResource(R.string.state_off)
                },
                tone = when {
                    !light.isAvailable -> TdsBadgeTone.Danger
                    light.isOn -> TdsBadgeTone.Brand
                    else -> TdsBadgeTone.Neutral
                },
            )
        }

        if (light.supportsBrightness) {
            TdsBrightnessSlider(
                valuePercent = displayedBrightness,
                isOn = light.isOn || displayedBrightness > 0,
                enabled = light.isAvailable,
                onValueChange = { displayedBrightness = it },
                onValueChangeFinished = { committed -> onBrightnessChange(committed) },
                modifier = Modifier.padding(top = 14.dp, bottom = 10.dp),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                UiLightPresets.BrightnessPresets.forEach { preset ->
                    TdsPresetButton(
                        text = "$preset%",
                        selected = light.isOn && light.brightnessPercent == preset,
                        onClick = {
                            if (light.isAvailable) {
                                displayedBrightness = preset
                                onBrightnessChange(preset)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        tabular = true,
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TdsButton(
                    text = stringResource(R.string.action_turn_on),
                    onClick = onTurnOn,
                    enabled = light.isAvailable && !light.isOn,
                    variant = TdsButtonVariant.Fill,
                    modifier = Modifier.weight(1f),
                )
                TdsButton(
                    text = stringResource(R.string.action_turn_off),
                    onClick = onTurnOff,
                    enabled = light.isAvailable && light.isOn,
                    variant = TdsButtonVariant.Weak,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ColorTemperatureCard(
    light: UiEntity,
    onKelvinChange: (Int) -> Unit,
) {
    val minK = light.minColorTempKelvin.coerceAtLeast(1500)
    val maxK = light.maxColorTempKelvin.coerceAtLeast(minK + 100)
    var displayedKelvin by remember(light.kelvin, minK, maxK) {
        mutableIntStateOf(light.kelvin.coerceIn(minK, maxK))
    }

    TdsCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.light_detail_kelvin_label),
                style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
                color = TdsTheme.colors.inkPrimary,
            )
            Text(
                text = stringResource(
                    R.string.light_detail_kelvin_value_format,
                    displayedKelvin,
                    UiLightPresets.kelvinLabel(displayedKelvin),
                ),
                style = TdsTheme.typography.t7.copy(fontWeight = FontWeight.Bold).tabular(),
                color = TdsTheme.colors.inkSecondary,
            )
        }

        TdsKelvinSlider(
            kelvin = displayedKelvin,
            minKelvin = minK,
            maxKelvin = maxK,
            enabled = light.isAvailable,
            onKelvinChange = { displayedKelvin = it },
            onKelvinChangeFinished = { committed -> onKelvinChange(committed) },
            modifier = Modifier.padding(top = 12.dp, bottom = 10.dp),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val presets = listOf(
                2700.coerceIn(minK, maxK) to stringResource(R.string.light_kelvin_warm),
                4000.coerceIn(minK, maxK) to stringResource(R.string.light_kelvin_neutral),
                6500.coerceIn(minK, maxK) to stringResource(R.string.light_kelvin_cool),
            )
            presets.forEach { (kelvin, label) ->
                TdsPresetButton(
                    text = label,
                    selected = light.isOn && abs(displayedKelvin - kelvin) <= 300,
                    onClick = {
                        if (light.isAvailable) {
                            displayedKelvin = kelvin
                            onKelvinChange(kelvin)
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun MoodColorCard(
    light: UiEntity,
    onRgbColorSelect: (red: Int, green: Int, blue: Int) -> Unit,
    onHsColorChange: (hue: Float, saturation: Float) -> Unit,
) {
    var displayedHue by remember(light.hue) { mutableFloatStateOf(light.hue) }
    var displayedSaturation by remember(light.saturation) { mutableFloatStateOf(light.saturation) }

    TdsCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.light_detail_mood_color_label),
                style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
                color = TdsTheme.colors.inkPrimary,
            )
            Text(
                text = light.moodColorLabel,
                style = TdsTheme.typography.t7.copy(fontWeight = FontWeight.SemiBold),
                color = TdsTheme.colors.inkMuted,
            )
        }

        // RGB preset swatches
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UiLightPresets.MoodColors.forEach { preset ->
                val isSelected = light.isOn && light.moodColor == preset.color
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .tdsPressable(
                            enabled = light.isAvailable,
                            role = Role.RadioButton,
                            onClick = {
                                val r = (preset.color.red * 255f).roundToInt().coerceIn(0, 255)
                                val g = (preset.color.green * 255f).roundToInt().coerceIn(0, 255)
                                val b = (preset.color.blue * 255f).roundToInt().coerceIn(0, 255)
                                onRgbColorSelect(r, g, b)
                            },
                        )
                        .then(
                            if (isSelected) {
                                Modifier.border(
                                    width = 2.5.dp,
                                    color = TdsTheme.colors.brand,
                                    shape = TdsTheme.shapes.pill,
                                )
                            } else {
                                Modifier
                            },
                        )
                        .padding(3.dp)
                        .clip(TdsTheme.shapes.pill)
                        .background(preset.color)
                        .border(
                            width = 1.dp,
                            color = if (preset.color == Color(0xFFF4F8FF) || preset.color == Color(0xFFFFE4B5)) {
                                TdsTheme.colors.divider
                            } else {
                                Color.Transparent
                            },
                            shape = TdsTheme.shapes.pill,
                        ),
                )
            }
        }

        // Hue & Saturation sliders (setHsColor)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.light_detail_hue_label),
                style = TdsTheme.typography.t7.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                color = TdsTheme.colors.inkMuted,
            )
            Text(
                text = "${displayedHue.roundToInt()}°",
                style = TdsTheme.typography.t7.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold).tabular(),
                color = TdsTheme.colors.inkSecondary,
            )
        }
        TdsHueSlider(
            hue = displayedHue,
            enabled = light.isAvailable,
            onHueChange = { displayedHue = it },
            onHueChangeFinished = { committedHue ->
                onHsColorChange(committedHue, displayedSaturation)
            },
            modifier = Modifier.padding(top = 4.dp),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.light_detail_saturation_label),
                style = TdsTheme.typography.t7.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                color = TdsTheme.colors.inkMuted,
            )
            Text(
                text = "${displayedSaturation.roundToInt()}%",
                style = TdsTheme.typography.t7.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold).tabular(),
                color = TdsTheme.colors.inkSecondary,
            )
        }
        TdsSaturationSlider(
            hue = displayedHue,
            saturation = displayedSaturation,
            enabled = light.isAvailable,
            onSaturationChange = { displayedSaturation = it },
            onSaturationChangeFinished = { committedSat ->
                onHsColorChange(displayedHue, committedSat)
            },
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@TossFrontScreenPreview
@Composable
private fun LightDetailOnPreview() {
    TdsTheme {
        LightDetailScreen(
            light = WireframeSampleData.Entities.first(),
            onBackClick = {},
            onEditClick = {},
            onTurnOn = {},
            onTurnOff = {},
            onBrightnessChange = {},
            onKelvinChange = {},
            onRgbColorSelect = { _, _, _ -> },
            onHsColorChange = { _, _ -> },
            applySystemBarPadding = false,
        )
    }
}

@TossFrontScreenPreview
@Composable
private fun LightDetailOnOffOnlyPreview() {
    TdsTheme {
        LightDetailScreen(
            light = WireframeSampleData.Entities.first().copy(
                name = "현관 센서등",
                area = "현관",
                supportsBrightness = false,
                supportsColorTemp = false,
                supportsColor = false,
            ),
            onBackClick = {},
            onEditClick = {},
            onTurnOn = {},
            onTurnOff = {},
            onBrightnessChange = {},
            onKelvinChange = {},
            onRgbColorSelect = { _, _, _ -> },
            onHsColorChange = { _, _ -> },
            applySystemBarPadding = false,
        )
    }
}

@TossFrontScreenPreview
@Composable
private fun LightDetailUnavailablePreview() {
    TdsTheme {
        LightDetailScreen(
            light = WireframeSampleData.Entities.first().copy(
                isOn = false,
                isAvailable = false,
            ),
            onBackClick = {},
            onEditClick = {},
            onTurnOn = {},
            onTurnOff = {},
            onBrightnessChange = {},
            onKelvinChange = {},
            onRgbColorSelect = { _, _, _ -> },
            onHsColorChange = { _, _ -> },
            applySystemBarPadding = false,
        )
    }
}

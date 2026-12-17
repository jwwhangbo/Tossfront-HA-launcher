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
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsCard
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIcon
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIconAsset
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsKelvinSlider
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsPill
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsPowerButton
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsPresetButton
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsStatusBadge
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsSubPageTopBar
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TossFrontScreenPreview
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiEntity
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiLightPresets
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiMoodColorPreset
import com.jwwhangbo.tossfront_custom_launcher.ui.model.WireframeSampleData
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsPalette
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tabular
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tdsPressable
import kotlin.math.abs

/**
 * Full-screen Light control detail page (brightness, Kelvin, mood color presets).
 */
@Composable
fun LightDetailScreen(
    light: UiEntity,
    onBackClick: () -> Unit,
    onEditClick: () -> Unit,
    onTogglePower: () -> Unit,
    onBrightnessChange: (Int) -> Unit,
    onKelvinChange: (Int) -> Unit,
    onMoodColorSelect: (UiMoodColorPreset) -> Unit,
    modifier: Modifier = Modifier,
    applySystemBarPadding: Boolean = true,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TdsTheme.colors.canvas)
            .then(if (applySystemBarPadding) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier),
    ) {
        TdsSubPageTopBar(
            title = light.name,
            subtitle = stringResource(R.string.light_detail_subtitle_format, light.area),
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
                    isOn = light.isOn,
                    contentDescription = stringResource(R.string.power_toggle),
                    onClick = onTogglePower,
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
            BrightnessHeroCard(
                light = light,
                onBrightnessChange = onBrightnessChange,
            )
            ColorTemperatureCard(
                light = light,
                onKelvinChange = onKelvinChange,
            )
            MoodColorCard(
                light = light,
                onMoodColorSelect = onMoodColorSelect,
            )
        }
    }
}

@Composable
private fun BrightnessHeroCard(
    light: UiEntity,
    onBrightnessChange: (Int) -> Unit,
) {
    val bulbShape = RoundedCornerShape(18.dp)
    val bulbBg = if (light.isOn) light.moodColor else TdsTheme.colors.chip
    val bulbIconTint = if (light.isOn) TdsPalette.Grey900 else TdsTheme.colors.inkMuted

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
                            if (light.isOn) {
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
                        text = stringResource(R.string.light_detail_brightness_label),
                        style = TdsTheme.typography.t7,
                        color = TdsTheme.colors.inkMuted,
                    )
                    Text(
                        text = if (light.isOn) "${light.brightnessPercent}%" else stringResource(R.string.state_off),
                        style = TdsTheme.typography.t1.tabular(),
                        color = TdsTheme.colors.inkPrimary,
                    )
                }
            }

            TdsStatusBadge(
                text = stringResource(if (light.isOn) R.string.state_on else R.string.state_off),
                tone = if (light.isOn) TdsBadgeTone.Brand else TdsBadgeTone.Neutral,
            )
        }

        TdsBrightnessSlider(
            valuePercent = light.brightnessPercent,
            isOn = light.isOn,
            onValueChange = onBrightnessChange,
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
                    onClick = { onBrightnessChange(preset) },
                    modifier = Modifier.weight(1f),
                    tabular = true,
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
                    light.kelvin,
                    UiLightPresets.kelvinLabel(light.kelvin),
                ),
                style = TdsTheme.typography.t7.copy(fontWeight = FontWeight.Bold).tabular(),
                color = TdsTheme.colors.inkSecondary,
            )
        }

        TdsKelvinSlider(
            kelvin = light.kelvin,
            onKelvinChange = onKelvinChange,
            modifier = Modifier.padding(top = 12.dp, bottom = 10.dp),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val presets = listOf(
                2700 to stringResource(R.string.light_kelvin_warm),
                4000 to stringResource(R.string.light_kelvin_neutral),
                6500 to stringResource(R.string.light_kelvin_cool),
            )
            presets.forEach { (kelvin, label) ->
                TdsPresetButton(
                    text = label,
                    selected = light.isOn && abs(light.kelvin - kelvin) <= 300,
                    onClick = { onKelvinChange(kelvin) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun MoodColorCard(
    light: UiEntity,
    onMoodColorSelect: (UiMoodColorPreset) -> Unit,
) {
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
                        .tdsPressable(role = Role.RadioButton, onClick = { onMoodColorSelect(preset) })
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
            onTogglePower = {},
            onBrightnessChange = {},
            onKelvinChange = {},
            onMoodColorSelect = {},
            applySystemBarPadding = false,
        )
    }
}

@TossFrontScreenPreview
@Composable
private fun LightDetailOffPreview() {
    TdsTheme {
        LightDetailScreen(
            light = WireframeSampleData.Entities.first().copy(isOn = false),
            onBackClick = {},
            onEditClick = {},
            onTogglePower = {},
            onBrightnessChange = {},
            onKelvinChange = {},
            onMoodColorSelect = {},
            applySystemBarPadding = false,
        )
    }
}

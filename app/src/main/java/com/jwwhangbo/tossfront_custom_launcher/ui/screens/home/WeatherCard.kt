package com.jwwhangbo.tossfront_custom_launcher.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwwhangbo.tossfront_custom_launcher.R
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsBadgeTone
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsCard
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsComponentPreview
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsEmoji
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIcon
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIconAsset
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsPill
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsStatusBadge
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsSubtleBox
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiEntity
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiWeatherBadgeTone
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiWeatherHourlySlot
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiWeatherInfo
import com.jwwhangbo.tossfront_custom_launcher.ui.model.WireframeSampleData
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tabular

/**
 * Full-width (2-column span) Bento weather card matching the TDS wireframe.
 */
@Composable
fun HomeWeatherCard(
    entity: UiEntity,
    weather: UiWeatherInfo,
    onCardClick: () -> Unit,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TdsCard(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (entity.isAvailable) 1f else 0.72f),
        contentPadding = PaddingValues(16.dp),
        onClick = onCardClick,
    ) {
        // Card Header: Custom Name + Edit Pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = entity.name,
                style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
                color = TdsTheme.colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
            )

            TdsPill(
                containerColor = TdsTheme.colors.surfaceSubtle,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                onClick = onEditClick,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TdsIcon(
                        icon = TdsIconAsset.Edit,
                        contentDescription = null,
                        size = 12.dp,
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
            }
        }

        HorizontalDivider(
            thickness = 1.dp,
            color = TdsTheme.colors.divider,
        )

        // Top Row: Emoji + Temp + Condition + Meta + Status Badge + Sub-metric
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(TdsTheme.colors.surfaceSubtle),
                    contentAlignment = Alignment.Center,
                ) {
                    TdsEmoji(
                        emoji = weather.emoji,
                        size = 34.sp,
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Text(
                            text = weather.temperatureText,
                            style = TdsTheme.typography.t1.copy(lineHeight = 32.sp).tabular(),
                            color = TdsTheme.colors.inkPrimary,
                        )
                        Text(
                            text = weather.conditionLabel,
                            style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
                            color = TdsTheme.colors.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(bottom = 2.dp),
                        )
                    }
                    Text(
                        text = weather.metaText,
                        style = TdsTheme.typography.t7.tabular(),
                        color = TdsTheme.colors.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TdsStatusBadge(
                    text = weather.statusBadgeText,
                    tone = weather.statusBadgeTone.toTdsBadgeTone(),
                    tabular = true,
                )
                if (weather.subMetricText.isNotEmpty()) {
                    Text(
                        text = weather.subMetricText,
                        style = TdsTheme.typography.t7.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        ).tabular(),
                        color = TdsTheme.colors.inkMuted,
                        maxLines = 1,
                    )
                }
            }
        }

        // Bottom Row: 4-Slot Hourly Forecast Strip
        if (weather.hourlyForecast.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                weather.hourlyForecast.take(4).forEach { slot ->
                    WeatherHourlySlotCard(
                        slot = slot,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else {
            TdsSubtleBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text(
                    text = stringResource(
                        if (entity.isAvailable) {
                            R.string.weather_hourly_empty
                        } else {
                            R.string.weather_unavailable_subtitle
                        },
                    ),
                    style = TdsTheme.typography.t7.copy(fontSize = 12.sp),
                    color = TdsTheme.colors.inkMuted,
                )
            }
        }
    }
}

@Composable
private fun WeatherHourlySlotCard(
    slot: UiWeatherHourlySlot,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(TdsTheme.colors.surfaceSubtle)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = slot.timeLabel,
            style = TdsTheme.typography.t7.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
            ).tabular(),
            color = TdsTheme.colors.inkMuted,
            maxLines = 1,
        )
        TdsEmoji(
            emoji = slot.emoji,
            size = 18.sp,
            modifier = Modifier.padding(vertical = 2.dp),
        )
        Text(
            text = slot.tempText,
            style = TdsTheme.typography.t7.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            ).tabular(),
            color = TdsTheme.colors.inkPrimary,
            maxLines = 1,
        )
        if (!slot.precipitationText.isNullOrEmpty()) {
            Text(
                text = slot.precipitationText,
                style = TdsTheme.typography.t7.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 12.sp,
                ).tabular(),
                color = TdsTheme.colors.brand,
                maxLines = 1,
            )
        }
    }
}

private fun UiWeatherBadgeTone.toTdsBadgeTone(): TdsBadgeTone = when (this) {
    UiWeatherBadgeTone.Good -> TdsBadgeTone.Good
    UiWeatherBadgeTone.Brand -> TdsBadgeTone.Brand
    UiWeatherBadgeTone.Warning -> TdsBadgeTone.Warning
    UiWeatherBadgeTone.Danger -> TdsBadgeTone.Danger
    UiWeatherBadgeTone.Neutral -> TdsBadgeTone.Neutral
}

@TdsComponentPreview
@Composable
private fun HomeWeatherCardPreview() {
    val weatherEntity = WireframeSampleData.Entities.first()
    TdsTheme {
        Box(
            modifier = Modifier
                .background(TdsTheme.colors.canvas)
                .padding(16.dp),
        ) {
            HomeWeatherCard(
                entity = weatherEntity,
                weather = requireNotNull(weatherEntity.weatherInfo),
                onCardClick = {},
                onEditClick = {},
            )
        }
    }
}

@TdsComponentPreview
@Composable
private fun HomeWeatherCardRainyPreview() {
    val weatherEntity = WireframeSampleData.Entities.first().copy(
        name = "출근길 날씨",
    )
    val rainyInfo = UiWeatherInfo(
        emoji = "🌧️",
        conditionLabel = "비",
        temperatureText = "5°",
        metaText = "서울 강남구 · 최고 7° / 최저 2°",
        statusBadgeText = "강수 80%",
        statusBadgeTone = UiWeatherBadgeTone.Brand,
        subMetricText = "강수 80% · 습도 86%",
        hourlyForecast = listOf(
            UiWeatherHourlySlot("13시", "🌧️", "5°", "80%"),
            UiWeatherHourlySlot("15시", "🌧️", "6°", "70%"),
            UiWeatherHourlySlot("18시", "🌦️", "4°", "40%"),
            UiWeatherHourlySlot("21시", "☁️", "3°", "20%"),
        ),
    )
    TdsTheme(darkTheme = true) {
        Box(
            modifier = Modifier
                .background(TdsTheme.colors.canvas)
                .padding(16.dp),
        ) {
            HomeWeatherCard(
                entity = weatherEntity,
                weather = rainyInfo,
                onCardClick = {},
                onEditClick = {},
            )
        }
    }
}

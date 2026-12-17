package com.jwwhangbo.tossfront_custom_launcher.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwwhangbo.tossfront_custom_launcher.R
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsComponentPreview
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsPill
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tabular

enum class TopBarHaStatus {
    Connected,
    Disconnected,
    Connecting,
    AuthFailed,
}

@Immutable
data class LauncherTopBarState(
    val timeText: String,
    val dateText: String,
    val haStatus: TopBarHaStatus,
    val indoorTemperatureText: String? = null,
)

/**
 * Persistent top status bar shown on top-level tabs (`Home`, `Automation`, `Settings`).
 * Displays the tabular clock, date, Home Assistant connection status pill, and indoor temperature pill.
 */
@Composable
fun LauncherTopBar(
    state: LauncherTopBarState,
    onHaStatusClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dotColor by animateColorAsState(
        targetValue = when (state.haStatus) {
            TopBarHaStatus.Connected -> TdsTheme.colors.green
            TopBarHaStatus.Disconnected -> TdsTheme.colors.orange
            TopBarHaStatus.Connecting -> TdsTheme.colors.brand
            TopBarHaStatus.AuthFailed -> TdsTheme.colors.red
        },
        animationSpec = tween(durationMillis = 150),
        label = "haStatusDotColor",
    )
    val statusLabel = when (state.haStatus) {
        TopBarHaStatus.Connected -> stringResource(R.string.ha_status_connected)
        TopBarHaStatus.Disconnected -> stringResource(R.string.ha_status_disconnected)
        TopBarHaStatus.Connecting -> stringResource(R.string.ha_status_connecting)
        TopBarHaStatus.AuthFailed -> stringResource(R.string.ha_status_auth_failed)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = state.timeText,
                style = TdsTheme.typography.t1.copy(
                    fontSize = 28.sp,
                    lineHeight = 36.sp,
                ).tabular(),
                color = TdsTheme.colors.inkPrimary,
                modifier = Modifier.alignByBaseline(),
            )
            Text(
                text = state.dateText,
                style = TdsTheme.typography.t7,
                color = TdsTheme.colors.inkMuted,
                modifier = Modifier.alignByBaseline(),
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TdsPill(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                onClick = onHaStatusClick,
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(TdsTheme.shapes.pill)
                        .background(dotColor),
                )
                Text(
                    text = statusLabel,
                    style = TdsTheme.typography.t7.copy(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = TdsTheme.colors.inkSecondary,
                )
            }

            if (state.indoorTemperatureText != null) {
                TdsPill(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = state.indoorTemperatureText,
                        style = TdsTheme.typography.t7.copy(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        ).tabular(),
                        color = TdsTheme.colors.inkSecondary,
                    )
                }
            }
        }
    }
}

@TdsComponentPreview
@Composable
private fun LauncherTopBarStatesPreview() {
    TdsTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(TdsTheme.colors.canvas),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LauncherTopBar(
                state = LauncherTopBarState(
                    timeText = "12:15",
                    dateText = "12월 17일 (목)",
                    haStatus = TopBarHaStatus.Connected,
                    indoorTemperatureText = "22.4°C",
                ),
                onHaStatusClick = {},
            )
            LauncherTopBar(
                state = LauncherTopBarState(
                    timeText = "12:15",
                    dateText = "12월 17일 (목)",
                    haStatus = TopBarHaStatus.Disconnected,
                    indoorTemperatureText = "22.4°C",
                ),
                onHaStatusClick = {},
            )
            LauncherTopBar(
                state = LauncherTopBarState(
                    timeText = "08:05",
                    dateText = "12월 17일 (목)",
                    haStatus = TopBarHaStatus.Connecting,
                    indoorTemperatureText = null,
                ),
                onHaStatusClick = {},
            )
            LauncherTopBar(
                state = LauncherTopBarState(
                    timeText = "08:05",
                    dateText = "12월 17일 (목)",
                    haStatus = TopBarHaStatus.AuthFailed,
                    indoorTemperatureText = "22.4°C",
                ),
                onHaStatusClick = {},
            )
        }
    }
}

package com.jwwhangbo.tossfront_custom_launcher.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwwhangbo.tossfront_custom_launcher.R
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsBadgeTone
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsButton
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsCard
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsEmoji
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIconContainer
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsListRow
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsStatusBadge
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TossFrontScreenPreview
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiServerSummary
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiThemePreference
import com.jwwhangbo.tossfront_custom_launcher.ui.model.WireframeSampleData
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tabular

@Immutable
data class SettingsUiState(
    val server: UiServerSummary,
    val pinnedCount: Int,
    val discoveredCount: Int,
    val discoveryRuleCount: Int,
    val themePreference: UiThemePreference,
)

/**
 * Settings tab screen (Home Assistant connection & config, Transit config, Launcher & Display).
 */
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onOpenHaLogin: () -> Unit,
    onOpenPinEntities: () -> Unit,
    onOpenDiscoverySettings: () -> Unit,
    onCycleTheme: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = TdsTheme.spacing.screenHorizontal)
            .padding(bottom = TdsTheme.spacing.s5),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.tab_settings),
            style = TdsTheme.typography.t3,
            color = TdsTheme.colors.inkPrimary,
            modifier = Modifier.padding(horizontal = 4.dp),
        )

        HomeAssistantSettingsCard(
            state = state,
            onOpenHaLogin = onOpenHaLogin,
            onOpenPinEntities = onOpenPinEntities,
            onOpenDiscoverySettings = onOpenDiscoverySettings,
        )

        TransitSettingsCard()

        LauncherSystemSettingsCard(
            themePreference = state.themePreference,
            onCycleTheme = onCycleTheme,
            onOpenSystemSettings = onOpenSystemSettings,
        )
    }
}

@Composable
private fun HomeAssistantSettingsCard(
    state: SettingsUiState,
    onOpenHaLogin: () -> Unit,
    onOpenPinEntities: () -> Unit,
    onOpenDiscoverySettings: () -> Unit,
) {
    val isConnected = state.server.isConnected

    TdsCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(20.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_group_ha),
            style = TdsTheme.typography.t7.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
            color = TdsTheme.colors.inkMuted,
        )

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TdsIconContainer(
                    size = 44.dp,
                    cornerRadius = 14.dp,
                    active = true,
                ) {
                    TdsEmoji(emoji = "🏠", size = 20.sp)
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(
                            if (isConnected) R.string.settings_ha_connected_title else R.string.settings_ha_disconnected_title,
                        ),
                        style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
                        color = TdsTheme.colors.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (isConnected) {
                            state.server.serverUrl
                        } else {
                            stringResource(R.string.settings_ha_disconnected_subtitle)
                        },
                        style = TdsTheme.typography.t7.copy(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontFamily = if (isConnected) FontFamily.Monospace else TdsTheme.typography.t7.fontFamily,
                        ),
                        color = TdsTheme.colors.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            TdsStatusBadge(
                text = stringResource(
                    if (isConnected) R.string.settings_ha_badge_connected else R.string.settings_ha_badge_disconnected,
                ),
                tone = if (isConnected) TdsBadgeTone.Brand else TdsBadgeTone.Warning,
                modifier = Modifier.padding(start = 8.dp),
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        TdsButton(
            text = stringResource(
                if (isConnected) R.string.settings_ha_cta_reconnect else R.string.settings_ha_cta_connect,
            ),
            onClick = onOpenHaLogin,
            modifier = Modifier.fillMaxWidth(),
        )

        if (isConnected) {
            Spacer(modifier = Modifier.height(8.dp))

            val pinnedTrailing = if (state.pinnedCount > 0) {
                stringResource(R.string.settings_ha_pinned_selected_format, state.pinnedCount)
            } else {
                stringResource(R.string.settings_ha_pinned_discovered_format, state.discoveredCount)
            }
            TdsListRow(
                title = stringResource(R.string.settings_ha_pinned_row_title),
                trailing = {
                    Text(
                        text = pinnedTrailing,
                        style = TdsTheme.typography.t7.copy(fontWeight = FontWeight.Bold).tabular(),
                        color = TdsTheme.colors.inkPrimary,
                    )
                },
                onClick = onOpenPinEntities,
            )

            val rulesTrailing = if (state.discoveryRuleCount > 0) {
                stringResource(R.string.settings_ha_discovery_rules_format, state.discoveryRuleCount)
            } else {
                stringResource(R.string.settings_ha_discovery_no_rules)
            }
            TdsListRow(
                title = stringResource(R.string.settings_ha_discovery_row_title),
                subtitle = stringResource(R.string.settings_ha_discovery_row_subtitle),
                trailing = {
                    Text(
                        text = rulesTrailing,
                        style = TdsTheme.typography.t7.copy(fontWeight = FontWeight.Bold).tabular(),
                        color = TdsTheme.colors.brand,
                    )
                },
                showTopDivider = true,
                onClick = onOpenDiscoverySettings,
            )
        }
    }
}

@Composable
private fun TransitSettingsCard() {
    TdsCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(20.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.settings_group_transit),
                style = TdsTheme.typography.t7.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                color = TdsTheme.colors.inkMuted,
            )
            TdsStatusBadge(
                text = stringResource(R.string.automation_roadmap_status_planned),
                tone = TdsBadgeTone.Neutral,
            )
        }

        Text(
            text = stringResource(R.string.settings_transit_pending_title),
            style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
            color = TdsTheme.colors.inkSecondary,
        )
        Text(
            text = stringResource(R.string.settings_transit_pending_description),
            style = TdsTheme.typography.t7,
            color = TdsTheme.colors.inkMuted,
            modifier = Modifier.padding(top = 4.dp),
        )

        /* Pending public transportation system implementation:
        TdsListRow(
            title = stringResource(R.string.settings_transit_favorites_title),
            subtitle = stringResource(R.string.settings_transit_favorites_subtitle),
            trailing = {
                Text(
                    text = stringResource(R.string.settings_transit_manage_trailing),
                    style = TdsTheme.typography.t7.copy(fontWeight = FontWeight.Bold),
                    color = TdsTheme.colors.brand,
                )
            },
            onClick = {},
        )

        TdsListRow(
            title = stringResource(R.string.settings_transit_refresh_title),
            trailing = {
                Text(
                    text = stringResource(R.string.settings_transit_refresh_value),
                    style = TdsTheme.typography.t7.copy(fontWeight = FontWeight.SemiBold).tabular(),
                    color = TdsTheme.colors.inkMuted,
                )
            },
            showTopDivider = true,
            onClick = {},
        )
        */
    }
}

@Composable
private fun LauncherSystemSettingsCard(
    themePreference: UiThemePreference,
    onCycleTheme: () -> Unit,
    onOpenSystemSettings: () -> Unit,
) {
    val themeLabel = when (themePreference) {
        UiThemePreference.Light -> stringResource(R.string.settings_theme_light)
        UiThemePreference.Dark -> stringResource(R.string.settings_theme_dark)
        UiThemePreference.System -> stringResource(R.string.settings_theme_system)
    }

    TdsCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(20.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_group_launcher),
            style = TdsTheme.typography.t7.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
            color = TdsTheme.colors.inkMuted,
            modifier = Modifier.padding(bottom = 6.dp),
        )

        TdsListRow(
            title = stringResource(R.string.settings_theme_title),
            trailing = {
                Text(
                    text = themeLabel,
                    style = TdsTheme.typography.t7.copy(fontWeight = FontWeight.SemiBold),
                    color = TdsTheme.colors.inkMuted,
                )
            },
            onClick = onCycleTheme,
        )

        TdsListRow(
            title = stringResource(R.string.settings_android_system_title),
            trailing = {
                Text(
                    text = stringResource(R.string.settings_external_arrow),
                    style = TdsTheme.typography.t7.copy(fontWeight = FontWeight.SemiBold),
                    color = TdsTheme.colors.inkMuted,
                )
            },
            showTopDivider = true,
            onClick = onOpenSystemSettings,
        )
    }
}

@TossFrontScreenPreview
@Composable
private fun SettingsScreenConnectedPreview() {
    TdsTheme {
        SettingsScreen(
            state = SettingsUiState(
                server = UiServerSummary(
                    isConnected = true,
                    serverName = WireframeSampleData.DefaultServerName,
                    serverUrl = WireframeSampleData.DefaultServerUrl,
                ),
                pinnedCount = 3,
                discoveredCount = 9,
                discoveryRuleCount = 6,
                themePreference = UiThemePreference.Light,
            ),
            onOpenHaLogin = {},
            onOpenPinEntities = {},
            onOpenDiscoverySettings = {},
            onCycleTheme = {},
            onOpenSystemSettings = {},
            modifier = Modifier
                .background(TdsTheme.colors.canvas)
                .padding(top = 12.dp),
        )
    }
}

@TossFrontScreenPreview
@Composable
private fun SettingsScreenConnectedNoPinnedPreview() {
    TdsTheme {
        SettingsScreen(
            state = SettingsUiState(
                server = UiServerSummary(
                    isConnected = true,
                    serverName = WireframeSampleData.DefaultServerName,
                    serverUrl = WireframeSampleData.DefaultServerUrl,
                ),
                pinnedCount = 0,
                discoveredCount = 9,
                discoveryRuleCount = 0,
                themePreference = UiThemePreference.Dark,
            ),
            onOpenHaLogin = {},
            onOpenPinEntities = {},
            onOpenDiscoverySettings = {},
            onCycleTheme = {},
            onOpenSystemSettings = {},
            modifier = Modifier
                .background(TdsTheme.colors.canvas)
                .padding(top = 12.dp),
        )
    }
}

@TossFrontScreenPreview
@Composable
private fun SettingsScreenDisconnectedPreview() {
    TdsTheme {
        SettingsScreen(
            state = SettingsUiState(
                server = UiServerSummary(
                    isConnected = false,
                    serverName = WireframeSampleData.DefaultServerName,
                    serverUrl = WireframeSampleData.DefaultServerUrl,
                ),
                pinnedCount = 0,
                discoveredCount = 0,
                discoveryRuleCount = 0,
                themePreference = UiThemePreference.System,
            ),
            onOpenHaLogin = {},
            onOpenPinEntities = {},
            onOpenDiscoverySettings = {},
            onCycleTheme = {},
            onOpenSystemSettings = {},
            modifier = Modifier
                .background(TdsTheme.colors.canvas)
                .padding(top = 12.dp),
        )
    }
}

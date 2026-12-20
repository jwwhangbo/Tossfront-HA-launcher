package com.jwwhangbo.tossfront_custom_launcher.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwwhangbo.tossfront_custom_launcher.R
import com.jwwhangbo.tossfront_custom_launcher.ha.model.ConnectionState
import com.jwwhangbo.tossfront_custom_launcher.ha.model.SavedServer
import com.jwwhangbo.tossfront_custom_launcher.plugin.PluginRuntimeStatus
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginText
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.asString
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsBadgeTone
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsButton
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsButtonVariant
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsCard
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsEmoji
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIconContainer
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsListRow
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsStatusBadge
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TossFrontScreenPreview
import com.jwwhangbo.tossfront_custom_launcher.ui.model.ScreenSchedule
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiServerSummary
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiThemePreference
import com.jwwhangbo.tossfront_custom_launcher.ui.model.WireframeSampleData
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tabular

@Immutable
data class UiPluginSummary(
    val id: String,
    val displayName: PluginText,
    val description: PluginText,
    val iconEmoji: String,
    val status: PluginRuntimeStatus,
)

@Immutable
data class SettingsUiState(
    val server: UiServerSummary,
    val connectionState: ConnectionState,
    val activeServer: SavedServer?,
    val savedServerCount: Int,
    val pinnedCount: Int,
    val discoveredCount: Int,
    val discoveryRuleCount: Int,
    val themePreference: UiThemePreference,
    val screenSchedule: ScreenSchedule = ScreenSchedule(),
    val installedPlugins: List<UiPluginSummary> = emptyList(),
)

/**
 * Settings tab screen (Home Assistant connection & config, Plugins, Launcher & Display).
 */
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onStartDiscovery: () -> Unit,
    onStopDiscovery: () -> Unit,
    onOpenHaLogin: () -> Unit,
    onSignOut: () -> Unit,
    onOpenSavedServers: () -> Unit,
    onOpenPinEntities: () -> Unit,
    onOpenDiscoverySettings: () -> Unit,
    onCycleTheme: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onScheduleChange: (ScreenSchedule) -> Unit = {},
    onOpenPluginSettings: (String) -> Unit = {},
) {
    // Entry guard: auto-start mDNS discovery on Settings entry only when no active server / disconnected.
    LaunchedEffect(state.activeServer, state.connectionState) {
        if (state.activeServer == null && state.connectionState is ConnectionState.Disconnected) {
            onStartDiscovery()
        }
    }
    DisposableEffect(Unit) {
        onDispose { onStopDiscovery() }
    }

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
            onSignOut = onSignOut,
            onOpenSavedServers = onOpenSavedServers,
            onOpenPinEntities = onOpenPinEntities,
            onOpenDiscoverySettings = onOpenDiscoverySettings,
        )

        if (state.installedPlugins.isNotEmpty()) {
            PluginsSettingsCard(
                plugins = state.installedPlugins,
                onOpenPluginSettings = onOpenPluginSettings,
            )
        }

        LauncherSystemSettingsCard(
            themePreference = state.themePreference,
            schedule = state.screenSchedule,
            onScheduleChange = onScheduleChange,
            onCycleTheme = onCycleTheme,
            onOpenSystemSettings = onOpenSystemSettings,
        )
    }
}

@Composable
private fun HomeAssistantSettingsCard(
    state: SettingsUiState,
    onOpenHaLogin: () -> Unit,
    onSignOut: () -> Unit,
    onOpenSavedServers: () -> Unit,
    onOpenPinEntities: () -> Unit,
    onOpenDiscoverySettings: () -> Unit,
) {
    val connection = state.connectionState
    val isConnected = connection is ConnectionState.Connected
    val hasActiveServer = state.activeServer != null || isConnected

    val (badgeText, badgeTone) = when (connection) {
        is ConnectionState.Connected -> stringResource(R.string.settings_ha_badge_connected) to TdsBadgeTone.Brand
        is ConnectionState.Connecting,
        is ConnectionState.Authenticating -> stringResource(R.string.ha_status_connecting) to TdsBadgeTone.Brand
        is ConnectionState.Reconnecting -> stringResource(R.string.ha_status_reconnecting) to TdsBadgeTone.Warning
        is ConnectionState.AuthFailed -> stringResource(R.string.ha_status_auth_failed) to TdsBadgeTone.Danger
        ConnectionState.Disconnected -> stringResource(R.string.settings_ha_badge_disconnected) to TdsBadgeTone.Warning
    }

    val headerTitle = when (connection) {
        is ConnectionState.Connected -> connection.server.locationName.ifBlank {
            stringResource(R.string.settings_ha_connected_title)
        }
        is ConnectionState.AuthFailed -> stringResource(R.string.settings_ha_auth_failed_title)
        is ConnectionState.Reconnecting -> state.activeServer?.locationName?.ifBlank { null }
            ?: stringResource(R.string.ha_status_reconnecting)
        is ConnectionState.Connecting,
        is ConnectionState.Authenticating -> state.activeServer?.locationName?.ifBlank { null }
            ?: stringResource(R.string.ha_status_connecting)
        ConnectionState.Disconnected -> stringResource(R.string.settings_ha_disconnected_title)
    }

    val headerSubtitle = when (connection) {
        is ConnectionState.Connected -> connection.server.baseUrl
        is ConnectionState.Connecting -> connection.serverUrl
        is ConnectionState.Authenticating -> connection.serverUrl
        is ConnectionState.Reconnecting -> stringResource(
            R.string.settings_ha_reconnecting_subtitle_format,
            connection.attempt,
            connection.serverUrl,
        )
        is ConnectionState.AuthFailed -> connection.reason.ifBlank { connection.serverUrl }
        ConnectionState.Disconnected -> state.activeServer?.baseUrl
            ?: stringResource(R.string.settings_ha_disconnected_subtitle)
    }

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
                    active = isConnected,
                ) {
                    TdsEmoji(emoji = "🏠", size = 20.sp)
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = headerTitle,
                        style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
                        color = TdsTheme.colors.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = headerSubtitle,
                        style = TdsTheme.typography.t7.copy(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontFamily = if (hasActiveServer) FontFamily.Monospace else TdsTheme.typography.t7.fontFamily,
                        ),
                        color = TdsTheme.colors.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            TdsStatusBadge(
                text = badgeText,
                tone = badgeTone,
                modifier = Modifier.padding(start = 8.dp),
            )
        }

        if (connection is ConnectionState.AuthFailed) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(TdsTheme.colors.redSoft)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_ha_auth_failed_banner),
                    style = TdsTheme.typography.t7.copy(
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = TdsTheme.colors.red,
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        TdsButton(
            text = stringResource(
                when {
                    connection is ConnectionState.AuthFailed -> R.string.settings_ha_cta_relogin
                    isConnected -> R.string.settings_ha_cta_reconnect
                    else -> R.string.settings_ha_cta_connect
                },
            ),
            onClick = onOpenHaLogin,
            modifier = Modifier.fillMaxWidth(),
        )

        if (hasActiveServer) {
            Spacer(modifier = Modifier.height(8.dp))

            TdsButton(
                text = stringResource(R.string.settings_ha_cta_sign_out),
                onClick = onSignOut,
                variant = TdsButtonVariant.Weak,
                modifier = Modifier.fillMaxWidth(),
            )
        }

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

        if (state.savedServerCount > 0 || hasActiveServer) {
            if (!isConnected) {
                Spacer(modifier = Modifier.height(8.dp))
            }
            TdsListRow(
                title = stringResource(R.string.settings_ha_saved_servers_row_title),
                trailing = {
                    Text(
                        text = stringResource(
                            R.string.settings_ha_saved_servers_count_format,
                            state.savedServerCount,
                        ),
                        style = TdsTheme.typography.t7.copy(fontWeight = FontWeight.SemiBold).tabular(),
                        color = TdsTheme.colors.inkMuted,
                    )
                },
                showTopDivider = isConnected,
                onClick = onOpenSavedServers,
            )
        }
    }
}

@Composable
private fun PluginsSettingsCard(
    plugins: List<UiPluginSummary>,
    onOpenPluginSettings: (String) -> Unit,
) {
    TdsCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(20.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_group_plugins),
            style = TdsTheme.typography.t7.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
            color = TdsTheme.colors.inkMuted,
            modifier = Modifier.padding(bottom = 6.dp),
        )

        plugins.forEachIndexed { index, plugin ->
            val (badgeText, badgeTone) = when (plugin.status) {
                PluginRuntimeStatus.Active -> stringResource(R.string.plugin_status_active) to TdsBadgeTone.Brand
                PluginRuntimeStatus.Disabled -> stringResource(R.string.plugin_status_disabled) to TdsBadgeTone.Neutral
                is PluginRuntimeStatus.Faulted -> stringResource(R.string.plugin_status_faulted) to TdsBadgeTone.Danger
            }

            TdsListRow(
                title = plugin.displayName.asString(),
                subtitle = plugin.description.asString(),
                leading = {
                    TdsIconContainer(
                        size = 40.dp,
                        cornerRadius = 12.dp,
                        active = plugin.status is PluginRuntimeStatus.Active,
                    ) {
                        TdsEmoji(emoji = plugin.iconEmoji, size = 18.sp)
                    }
                },
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TdsStatusBadge(text = badgeText, tone = badgeTone)
                        Text(
                            text = "›",
                            style = TdsTheme.typography.t5,
                            color = TdsTheme.colors.inkMuted,
                        )
                    }
                },
                showTopDivider = index > 0,
                onClick = { onOpenPluginSettings(plugin.id) },
            )
        }
    }
}

@Composable
private fun LauncherSystemSettingsCard(
    schedule: ScreenSchedule,
    onScheduleChange: (ScreenSchedule) -> Unit,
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

        ScreenScheduleRows(schedule, onScheduleChange)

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
    val sampleServer = SavedServer(
        serverId = "s1",
        mdnsUuid = "u1",
        baseUrl = WireframeSampleData.DefaultServerUrl,
        locationName = WireframeSampleData.DefaultServerName,
        version = "2026.2.0",
    )
    TdsTheme {
        SettingsScreen(
            state = SettingsUiState(
                server = UiServerSummary(
                    isConnected = true,
                    serverName = sampleServer.locationName,
                    serverUrl = sampleServer.baseUrl,
                ),
                connectionState = ConnectionState.Connected(sampleServer),
                activeServer = sampleServer,
                savedServerCount = 2,
                pinnedCount = 3,
                discoveredCount = 9,
                discoveryRuleCount = 6,
                themePreference = UiThemePreference.Light,
            ),
            onStartDiscovery = {},
            onStopDiscovery = {},
            onOpenHaLogin = {},
            onSignOut = {},
            onOpenSavedServers = {},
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
                connectionState = ConnectionState.Disconnected,
                activeServer = null,
                savedServerCount = 0,
                pinnedCount = 0,
                discoveredCount = 0,
                discoveryRuleCount = 0,
                themePreference = UiThemePreference.System,
            ),
            onStartDiscovery = {},
            onStopDiscovery = {},
            onOpenHaLogin = {},
            onSignOut = {},
            onOpenSavedServers = {},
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
private fun SettingsScreenAuthFailedPreview() {
    val sampleServer = SavedServer(
        serverId = "s1",
        mdnsUuid = "u1",
        baseUrl = WireframeSampleData.DefaultServerUrl,
        locationName = "우리 집",
        version = "2026.2.0",
    )
    TdsTheme {
        SettingsScreen(
            state = SettingsUiState(
                server = UiServerSummary(
                    isConnected = false,
                    serverName = sampleServer.locationName,
                    serverUrl = sampleServer.baseUrl,
                ),
                connectionState = ConnectionState.AuthFailed(
                    serverUrl = sampleServer.baseUrl,
                    reason = "Refresh token revoked",
                ),
                activeServer = sampleServer,
                savedServerCount = 2,
                pinnedCount = 3,
                discoveredCount = 0,
                discoveryRuleCount = 2,
                themePreference = UiThemePreference.Light,
            ),
            onStartDiscovery = {},
            onStopDiscovery = {},
            onOpenHaLogin = {},
            onSignOut = {},
            onOpenSavedServers = {},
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
private fun SettingsScreenReconnectingPreview() {
    val sampleServer = SavedServer(
        serverId = "s1",
        mdnsUuid = "u1",
        baseUrl = WireframeSampleData.DefaultServerUrl,
        locationName = "우리 집",
        version = "2026.2.0",
    )
    TdsTheme {
        SettingsScreen(
            state = SettingsUiState(
                server = UiServerSummary(
                    isConnected = false,
                    serverName = sampleServer.locationName,
                    serverUrl = sampleServer.baseUrl,
                ),
                connectionState = ConnectionState.Reconnecting(
                    serverUrl = sampleServer.baseUrl,
                    attempt = 2,
                    nextRetryMs = 5_000L,
                    reason = "Socket closed",
                ),
                activeServer = sampleServer,
                savedServerCount = 1,
                pinnedCount = 3,
                discoveredCount = 9,
                discoveryRuleCount = 4,
                themePreference = UiThemePreference.Dark,
            ),
            onStartDiscovery = {},
            onStopDiscovery = {},
            onOpenHaLogin = {},
            onSignOut = {},
            onOpenSavedServers = {},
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

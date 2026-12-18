package com.jwwhangbo.tossfront_custom_launcher.ui.screens.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import com.jwwhangbo.tossfront_custom_launcher.ha.model.ConnectionState
import com.jwwhangbo.tossfront_custom_launcher.ha.model.SavedServer
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.LauncherPlugin
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginUiContext
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsBadgeTone
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsButton
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsCard
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsEmoji
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIcon
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIconAsset
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIconContainer
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsPowerButton
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsStatusBadge
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TossFrontScreenPreview
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiEntity
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiEntityDomain
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiLightPresets
import com.jwwhangbo.tossfront_custom_launcher.ui.model.WireframeSampleData
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tabular
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tdsPressable

@Immutable
data class HomeUiState(
    val connectionState: ConnectionState,
    val pinnedEntities: List<UiEntity>,
) {
    val isHaConnected: Boolean get() = connectionState is ConnectionState.Connected
    val activeCount: Int get() = pinnedEntities.count { it.isOn && it.isAvailable && it.isSupported }
}

/**
 * Home tab screen (Home Assistant Bento controls + enabled compile-time plugins).
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    onEntityClick: (String) -> Unit,
    onToggleEntityPower: (String) -> Unit,
    onOpenPinEntities: () -> Unit,
    onConnectFromSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onWeatherEditClick: (String) -> Unit = {},
    activePlugins: List<LauncherPlugin> = emptyList(),
    onOpenPluginFullScreen: (pluginId: String, destination: String) -> Unit = { _, _ -> },
    onOpenPluginSettings: (pluginId: String) -> Unit = {},
    applySystemBarPadding: Boolean = true,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = TdsTheme.spacing.screenHorizontal)
            .padding(bottom = TdsTheme.spacing.s5),
        verticalArrangement = Arrangement.spacedBy(TdsTheme.spacing.s3),
    ) {
        HomeDevicesHeader(
            state = state,
            onEditClick = onOpenPinEntities,
        )

        if (state.connectionState is ConnectionState.AuthFailed) {
            HomeAuthFailedBanner(onReloginClick = onConnectFromSettings)
        } else if (state.connectionState is ConnectionState.Reconnecting) {
            HomeReconnectingBanner(attempt = state.connectionState.attempt)
        }

        when {
            state.connectionState is ConnectionState.Disconnected -> {
                HomeDisconnectedCard(onConnectClick = onConnectFromSettings)
            }
            state.connectionState is ConnectionState.AuthFailed && state.pinnedEntities.isEmpty() -> {
                HomeDisconnectedCard(onConnectClick = onConnectFromSettings)
            }
            state.pinnedEntities.isEmpty() -> {
                if (state.isHaConnected) {
                    HomeEmptyPinnedCard(onPinDevicesClick = onOpenPinEntities)
                } else {
                    HomeConnectingCard()
                }
            }
            else -> {
                HomeEntityBentoGrid(
                    entities = state.pinnedEntities,
                    onEntityClick = onEntityClick,
                    onTogglePower = onToggleEntityPower,
                    onWeatherEditClick = onWeatherEditClick,
                )
            }
        }

        activePlugins.forEach { plugin ->
            key(plugin.descriptor.id) {
                Spacer(modifier = Modifier.height(TdsTheme.spacing.s2))
                plugin.HomeSection(
                    uiContext = PluginUiContext(
                        applySystemBarPadding = applySystemBarPadding,
                        openFullScreen = { destination ->
                            onOpenPluginFullScreen(plugin.descriptor.id, destination)
                        },
                        openPluginSettings = {
                            onOpenPluginSettings(plugin.descriptor.id)
                        },
                    ),
                )
            }
        }
    }
}

@Composable
private fun HomeAuthFailedBanner(
    onReloginClick: () -> Unit,
) {
    TdsCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(TdsTheme.colors.redSoft)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_ha_auth_failed_banner),
                    style = TdsTheme.typography.t7.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = TdsTheme.colors.red,
                )
            }
            TdsButton(
                text = stringResource(R.string.settings_ha_cta_relogin),
                onClick = onReloginClick,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun HomeReconnectingBanner(attempt: Int) {
    TdsCard(
        modifier = Modifier.fillMaxWidth(),
        shape = TdsTheme.shapes.lg,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            text = stringResource(R.string.home_reconnecting_banner_format, attempt),
            style = TdsTheme.typography.t7.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold).tabular(),
            color = TdsTheme.colors.inkSecondary,
        )
    }
}

@Composable
private fun HomeConnectingCard() {
    TdsCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(20.dp),
    ) {
        Text(
            text = stringResource(R.string.ha_status_connecting),
            style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
            color = TdsTheme.colors.inkPrimary,
        )
        Text(
            text = stringResource(R.string.home_connecting_description),
            style = TdsTheme.typography.t7,
            color = TdsTheme.colors.inkMuted,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun HomeDevicesHeader(
    state: HomeUiState,
    onEditClick: () -> Unit,
) {
    val (badgeText, badgeTone) = when (state.connectionState) {
        is ConnectionState.AuthFailed -> stringResource(R.string.ha_status_auth_failed) to TdsBadgeTone.Danger
        is ConnectionState.Reconnecting -> stringResource(R.string.ha_status_reconnecting) to TdsBadgeTone.Warning
        is ConnectionState.Connecting,
        is ConnectionState.Authenticating -> stringResource(R.string.ha_status_connecting) to TdsBadgeTone.Brand
        ConnectionState.Disconnected -> stringResource(R.string.ha_status_disconnected) to TdsBadgeTone.Warning
        is ConnectionState.Connected -> when {
            state.pinnedEntities.isEmpty() -> stringResource(R.string.home_devices_none_pinned_badge) to TdsBadgeTone.Neutral
            state.activeCount > 0 -> stringResource(R.string.home_devices_active_count, state.activeCount) to TdsBadgeTone.Brand
            else -> stringResource(R.string.home_devices_all_off) to TdsBadgeTone.Neutral
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.home_devices_section_title),
                style = TdsTheme.typography.t5,
                color = TdsTheme.colors.inkPrimary,
            )
            TdsStatusBadge(
                text = badgeText,
                tone = badgeTone,
                tabular = true,
            )
        }

        if (state.isHaConnected) {
            Text(
                text = stringResource(R.string.action_edit),
                style = TdsTheme.typography.t7.copy(fontWeight = FontWeight.SemiBold),
                color = TdsTheme.colors.inkMuted,
                modifier = Modifier
                    .clip(TdsTheme.shapes.sm)
                    .tdsPressable(role = Role.Button, onClick = onEditClick)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun HomeEntityBentoGrid(
    entities: List<UiEntity>,
    onEntityClick: (String) -> Unit,
    onTogglePower: (String) -> Unit,
    onWeatherEditClick: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(TdsTheme.spacing.gridGutter)) {
        val pendingRow = mutableListOf<UiEntity>()

        @Composable
        fun flushPendingRow() {
            if (pendingRow.isEmpty()) return
            val rowItems = pendingRow.toList()
            pendingRow.clear()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TdsTheme.spacing.gridGutter),
            ) {
                rowItems.forEach { entity ->
                    HomeEntityTile(
                        entity = entity,
                        onClick = { onEntityClick(entity.entityId) },
                        onTogglePower = { onTogglePower(entity.entityId) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (rowItems.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        entities.forEach { entity ->
            val weather = entity.weatherInfo
            if (entity.domain == UiEntityDomain.Weather && weather != null) {
                flushPendingRow()
                HomeWeatherCard(
                    entity = entity,
                    weather = weather,
                    onCardClick = { onEntityClick(entity.entityId) },
                    onEditClick = { onWeatherEditClick(entity.entityId) },
                )
            } else {
                pendingRow.add(entity)
                if (pendingRow.size == 2) {
                    flushPendingRow()
                }
            }
        }
        flushPendingRow()
    }
}

@Composable
private fun HomeEntityTile(
    entity: UiEntity,
    onClick: () -> Unit,
    onTogglePower: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isInteractive = entity.isSupported
    val isControllable = entity.isSupported && entity.isAvailable
    val iconTint by animateColorAsState(
        targetValue = if (entity.isOn && isControllable) TdsTheme.colors.brand else TdsTheme.colors.inkMuted,
        animationSpec = tween(durationMillis = 150),
        label = "entityTileIconTint",
    )

    val subtitle = when {
        !entity.isSupported -> stringResource(R.string.pin_unsupported_badge)
        !entity.isAvailable -> stringResource(R.string.state_unavailable)
        !entity.isOn -> entity.offSubtitle
        entity.domain == UiEntityDomain.Light && entity.supportsBrightness && entity.supportsColorTemp -> stringResource(
            R.string.light_subtitle_format,
            UiLightPresets.kelvinLabel(entity.kelvin),
            entity.brightnessPercent,
        )
        entity.domain == UiEntityDomain.Light && entity.supportsBrightness -> stringResource(
            R.string.light_subtitle_brightness_only_format,
            entity.brightnessPercent,
        )
        else -> entity.onSubtitle
    }

    TdsCard(
        modifier = modifier
            .defaultMinSize(minHeight = 120.dp)
            .alpha(if (isControllable) 1f else 0.6f),
        contentPadding = PaddingValues(16.dp),
        onClick = if (isInteractive) onClick else null,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            TdsIconContainer(
                size = 44.dp,
                cornerRadius = 14.dp,
                active = entity.isOn && isControllable,
            ) {
                TdsIcon(
                    icon = entity.icon,
                    contentDescription = null,
                    size = 20.dp,
                    tint = iconTint,
                )
            }

            if (entity.isSupported) {
                TdsPowerButton(
                    isOn = entity.isOn && entity.isAvailable,
                    contentDescription = stringResource(if (entity.isOn) R.string.state_on else R.string.state_off),
                    onClick = onTogglePower,
                    enabled = entity.isAvailable,
                )
            } else {
                TdsStatusBadge(
                    text = stringResource(R.string.pin_unsupported_badge),
                    tone = TdsBadgeTone.Neutral,
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = entity.name,
            style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
            color = TdsTheme.colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = TdsTheme.typography.t7.tabular(),
            color = TdsTheme.colors.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun HomeEmptyPinnedCard(
    onPinDevicesClick: () -> Unit,
) {
    TdsCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(20.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TdsIconContainer(
                size = 48.dp,
                cornerRadius = 16.dp,
                active = true,
            ) {
                TdsIcon(
                    icon = TdsIconAsset.Plus,
                    contentDescription = null,
                    size = 24.dp,
                    tint = TdsTheme.colors.brand,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.home_devices_empty_title),
                    style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
                    color = TdsTheme.colors.inkPrimary,
                )
                Text(
                    text = stringResource(R.string.home_devices_empty_description),
                    style = TdsTheme.typography.t7,
                    color = TdsTheme.colors.inkMuted,
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        TdsButton(
            text = stringResource(R.string.home_devices_empty_cta),
            onClick = onPinDevicesClick,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun HomeDisconnectedCard(
    onConnectClick: () -> Unit,
) {
    TdsCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(20.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TdsIconContainer(
                size = 48.dp,
                cornerRadius = 16.dp,
                active = true,
            ) {
                TdsEmoji(emoji = "🏠", size = 24.sp)
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.home_devices_disconnected_title),
                    style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
                    color = TdsTheme.colors.inkPrimary,
                )
                Text(
                    text = stringResource(R.string.home_devices_disconnected_description),
                    style = TdsTheme.typography.t7,
                    color = TdsTheme.colors.inkMuted,
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        TdsButton(
            text = stringResource(R.string.home_devices_disconnected_cta),
            onClick = onConnectClick,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private val PreviewServer = SavedServer(
    serverId = "preview",
    mdnsUuid = null,
    baseUrl = WireframeSampleData.DefaultServerUrl,
    locationName = WireframeSampleData.DefaultServerName,
    version = "2026.2.0",
)

@TossFrontScreenPreview
@Composable
private fun HomeScreenConnectedPreview() {
    TdsTheme {
        HomeScreen(
            state = HomeUiState(
                connectionState = ConnectionState.Connected(PreviewServer),
                pinnedEntities = WireframeSampleData.Entities.filter { it.isPinned },
            ),
            onEntityClick = {},
            onToggleEntityPower = {},
            onOpenPinEntities = {},
            onConnectFromSettings = {},
            modifier = Modifier
                .background(TdsTheme.colors.canvas)
                .padding(top = 12.dp),
        )
    }
}

@TossFrontScreenPreview
@Composable
private fun HomeScreenDisconnectedPreview() {
    TdsTheme {
        HomeScreen(
            state = HomeUiState(
                connectionState = ConnectionState.Disconnected,
                pinnedEntities = emptyList(),
            ),
            onEntityClick = {},
            onToggleEntityPower = {},
            onOpenPinEntities = {},
            onConnectFromSettings = {},
            modifier = Modifier
                .background(TdsTheme.colors.canvas)
                .padding(top = 12.dp),
        )
    }
}

@TossFrontScreenPreview
@Composable
private fun HomeScreenAuthFailedPreview() {
    TdsTheme {
        HomeScreen(
            state = HomeUiState(
                connectionState = ConnectionState.AuthFailed(
                    serverUrl = WireframeSampleData.DefaultServerUrl,
                    reason = "Token expired",
                ),
                pinnedEntities = WireframeSampleData.Entities.filter { it.isPinned },
            ),
            onEntityClick = {},
            onToggleEntityPower = {},
            onOpenPinEntities = {},
            onConnectFromSettings = {},
            modifier = Modifier
                .background(TdsTheme.colors.canvas)
                .padding(top = 12.dp),
        )
    }
}

@TossFrontScreenPreview
@Composable
private fun HomeScreenReconnectingAndUnavailablePreview() {
    val sample = WireframeSampleData.Entities
    val mixedTiles = listOf(
        sample[0],
        sample[1].copy(isAvailable = false),
        sample[5].copy(isPinned = true),
    )
    TdsTheme {
        HomeScreen(
            state = HomeUiState(
                connectionState = ConnectionState.Reconnecting(
                    serverUrl = WireframeSampleData.DefaultServerUrl,
                    attempt = 3,
                    nextRetryMs = 5_000L,
                    reason = "Network unreachable",
                ),
                pinnedEntities = mixedTiles,
            ),
            onEntityClick = {},
            onToggleEntityPower = {},
            onOpenPinEntities = {},
            onConnectFromSettings = {},
            modifier = Modifier
                .background(TdsTheme.colors.canvas)
                .padding(top = 12.dp),
        )
    }
}

@TossFrontScreenPreview
@Composable
private fun HomeScreenEmptyPinnedPreview() {
    TdsTheme {
        HomeScreen(
            state = HomeUiState(
                connectionState = ConnectionState.Connected(PreviewServer),
                pinnedEntities = emptyList(),
            ),
            onEntityClick = {},
            onToggleEntityPower = {},
            onOpenPinEntities = {},
            onConnectFromSettings = {},
            modifier = Modifier
                .background(TdsTheme.colors.canvas)
                .padding(top = 12.dp),
        )
    }
}

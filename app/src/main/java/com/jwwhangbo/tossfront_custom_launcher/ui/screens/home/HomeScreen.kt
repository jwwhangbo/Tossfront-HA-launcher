package com.jwwhangbo.tossfront_custom_launcher.ui.screens.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwwhangbo.tossfront_custom_launcher.R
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
    val isHaConnected: Boolean,
    val pinnedEntities: List<UiEntity>,
) {
    val activeCount: Int get() = pinnedEntities.count { it.isOn }
}

/**
 * Home tab screen (Home Assistant Bento controls; public transit section deferred).
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    onEntityClick: (String) -> Unit,
    onToggleEntityPower: (String) -> Unit,
    onOpenPinEntities: () -> Unit,
    onConnectFromSettings: () -> Unit,
    modifier: Modifier = Modifier,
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

        when {
            !state.isHaConnected -> {
                HomeDisconnectedCard(onConnectClick = onConnectFromSettings)
            }
            state.pinnedEntities.isEmpty() -> {
                HomeEmptyPinnedCard(onPinDevicesClick = onOpenPinEntities)
            }
            else -> {
                HomeEntityBentoGrid(
                    entities = state.pinnedEntities,
                    onEntityClick = onEntityClick,
                    onTogglePower = onToggleEntityPower,
                )
            }
        }
    }
}

@Composable
private fun HomeDevicesHeader(
    state: HomeUiState,
    onEditClick: () -> Unit,
) {
    val (badgeText, badgeTone) = when {
        !state.isHaConnected -> stringResource(R.string.ha_status_disconnected) to TdsBadgeTone.Warning
        state.pinnedEntities.isEmpty() -> stringResource(R.string.home_devices_none_pinned_badge) to TdsBadgeTone.Neutral
        state.activeCount > 0 -> stringResource(R.string.home_devices_active_count, state.activeCount) to TdsBadgeTone.Brand
        else -> stringResource(R.string.home_devices_all_off) to TdsBadgeTone.Neutral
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
) {
    val rows = entities.chunked(2)
    Column(verticalArrangement = Arrangement.spacedBy(TdsTheme.spacing.gridGutter)) {
        rows.forEach { rowEntities ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TdsTheme.spacing.gridGutter),
            ) {
                rowEntities.forEach { entity ->
                    HomeEntityTile(
                        entity = entity,
                        onClick = { onEntityClick(entity.entityId) },
                        onTogglePower = { onTogglePower(entity.entityId) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (rowEntities.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun HomeEntityTile(
    entity: UiEntity,
    onClick: () -> Unit,
    onTogglePower: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val iconTint by animateColorAsState(
        targetValue = if (entity.isOn) TdsTheme.colors.brand else TdsTheme.colors.inkMuted,
        animationSpec = tween(durationMillis = 150),
        label = "entityTileIconTint",
    )

    val subtitle = when {
        !entity.isOn -> entity.offSubtitle
        entity.domain == UiEntityDomain.Light -> stringResource(
            R.string.light_subtitle_format,
            UiLightPresets.kelvinLabel(entity.kelvin),
            entity.brightnessPercent,
        )
        else -> entity.onSubtitle
    }

    TdsCard(
        modifier = modifier.defaultMinSize(minHeight = 120.dp),
        contentPadding = PaddingValues(16.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            TdsIconContainer(
                size = 44.dp,
                cornerRadius = 14.dp,
                active = entity.isOn,
            ) {
                TdsIcon(
                    icon = entity.icon,
                    contentDescription = null,
                    size = 20.dp,
                    tint = iconTint,
                )
            }

            TdsPowerButton(
                isOn = entity.isOn,
                contentDescription = stringResource(if (entity.isOn) R.string.state_on else R.string.state_off),
                onClick = onTogglePower,
            )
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

@TossFrontScreenPreview
@Composable
private fun HomeScreenConnectedPreview() {
    TdsTheme {
        HomeScreen(
            state = HomeUiState(
                isHaConnected = true,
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
private fun HomeScreenAllOffPreview() {
    TdsTheme {
        HomeScreen(
            state = HomeUiState(
                isHaConnected = true,
                pinnedEntities = WireframeSampleData.Entities
                    .filter { it.isPinned }
                    .map { it.copy(isOn = false) },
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
                isHaConnected = true,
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
private fun HomeScreenDisconnectedPreview() {
    TdsTheme {
        HomeScreen(
            state = HomeUiState(
                isHaConnected = false,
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

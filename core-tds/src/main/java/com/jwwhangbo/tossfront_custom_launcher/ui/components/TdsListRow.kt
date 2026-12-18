package com.jwwhangbo.tossfront_custom_launcher.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tdsPressable

/**
 * Standard 3-slot TDS horizontal list row used in Settings and Pin Entities lists.
 */
@Composable
fun TdsListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    showTopDivider: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (showTopDivider) {
            HorizontalDivider(
                thickness = 1.dp,
                color = TdsTheme.colors.divider,
            )
        }

        val interactive = if (onClick != null) {
            Modifier.tdsPressable(enabled = enabled, role = Role.Button, onClick = onClick)
        } else {
            Modifier
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else 0.55f)
                .then(interactive)
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (leading != null) {
                leading()
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
                    color = if (enabled) TdsTheme.colors.inkPrimary else TdsTheme.colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = TdsTheme.typography.t7,
                        color = TdsTheme.colors.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (trailing != null) {
                trailing()
            }
        }
    }
}

/**
 * Circular selection checkmark indicator used in Pin Entities rows.
 */
@Composable
fun TdsCheckCircle(
    checked: Boolean,
    modifier: Modifier = Modifier,
) {
    val bg by animateColorAsState(
        targetValue = if (checked) TdsTheme.colors.brand else Color.Transparent,
        animationSpec = tween(140),
        label = "checkCircleBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) TdsTheme.colors.brand else TdsTheme.colors.divider,
        animationSpec = tween(140),
        label = "checkCircleBorder",
    )

    Box(
        modifier = modifier
            .size(28.dp)
            .clip(TdsTheme.shapes.pill)
            .background(bg)
            .border(width = 2.dp, color = borderColor, shape = TdsTheme.shapes.pill),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            TdsIcon(
                icon = TdsIconAsset.Check,
                contentDescription = null,
                size = 16.dp,
                tint = TdsTheme.colors.onBrand,
            )
        }
    }
}

@TdsComponentPreview
@Composable
private fun TdsListRowPreview() {
    TdsTheme {
        Column(
            modifier = Modifier
                .background(TdsTheme.colors.canvas)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TdsCard(modifier = Modifier.fillMaxWidth()) {
                TdsListRow(
                    title = "거실 조명",
                    subtitle = "조명 · light.living_room_main",
                    leading = {
                        TdsIconContainer(size = 40.dp, cornerRadius = 12.dp, active = true) {
                            TdsIcon(
                                icon = TdsIconAsset.Bulb,
                                contentDescription = null,
                                tint = TdsTheme.colors.brand,
                            )
                        }
                    },
                    trailing = { TdsCheckCircle(checked = true) },
                    onClick = {},
                )
                TdsListRow(
                    title = "안방 조명",
                    subtitle = "조명 · light.bedroom_ceiling",
                    leading = {
                        TdsIconContainer(size = 40.dp, cornerRadius = 12.dp, active = false) {
                            TdsIcon(
                                icon = TdsIconAsset.Moon,
                                contentDescription = null,
                                tint = TdsTheme.colors.inkMuted,
                            )
                        }
                    },
                    trailing = { TdsCheckCircle(checked = false) },
                    showTopDivider = true,
                    onClick = {},
                )
                TdsListRow(
                    title = "에어컨",
                    subtitle = "냉난방 · 곧 지원될 예정이에요",
                    leading = {
                        TdsIconContainer(size = 40.dp, cornerRadius = 12.dp, active = false) {
                            TdsIcon(
                                icon = TdsIconAsset.Generic,
                                contentDescription = null,
                                tint = TdsTheme.colors.inkMuted,
                            )
                        }
                    },
                    trailing = {
                        TdsStatusBadge(text = "지원 예정", tone = TdsBadgeTone.Neutral)
                    },
                    showTopDivider = true,
                    enabled = false,
                    onClick = {},
                )
            }
        }
    }
}

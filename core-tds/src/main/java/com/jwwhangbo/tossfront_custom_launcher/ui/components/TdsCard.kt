package com.jwwhangbo.tossfront_custom_launcher.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tdsPressable

/**
 * Borderless TDS content card (`22dp` radius, zero elevation on cool grey canvas).
 */
@Composable
fun TdsCard(
    modifier: Modifier = Modifier,
    shape: Shape = TdsTheme.shapes.card,
    containerColor: Color = TdsTheme.colors.surface,
    contentPadding: PaddingValues = PaddingValues(TdsTheme.spacing.cardPadding),
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val interactiveModifier = if (onClick != null) {
        Modifier.tdsPressable(enabled = enabled, onClick = onClick)
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .then(interactiveModifier)
            .clip(shape)
            .background(containerColor)
            .padding(contentPadding),
        content = content,
    )
}

/**
 * Subtle recessed container used inside cards (e.g., roadmap rows, entity ID readout).
 */
@Composable
fun TdsSubtleBox(
    modifier: Modifier = Modifier,
    shape: Shape = TdsTheme.shapes.lg,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(TdsTheme.colors.surfaceSubtle)
            .padding(contentPadding),
    ) {
        content()
    }
}

/**
 * Squircle icon tile used inside Bento cards, list rows, and onboarding headers.
 */
@Composable
fun TdsIconContainer(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    cornerRadius: Dp = 14.dp,
    active: Boolean = false,
    activeContainerColor: Color = TdsTheme.colors.brandSoft,
    inactiveContainerColor: Color = TdsTheme.colors.chip,
    content: @Composable () -> Unit,
) {
    val bgColor by animateColorAsState(
        targetValue = if (active) activeContainerColor else inactiveContainerColor,
        animationSpec = tween(durationMillis = 150),
        label = "tdsIconContainerBg",
    )

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(bgColor),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/**
 * Renders an expressive Tossface emoji accent.
 */
@Composable
fun TdsEmoji(
    emoji: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 24.sp,
) {
    Text(
        text = emoji,
        style = TdsTheme.typography.emoji.copy(
            fontSize = size,
            lineHeight = size * 1.15f,
        ),
        modifier = modifier,
    )
}

@TdsComponentPreview
@Composable
private fun TdsCardAndContainersPreview() {
    TdsTheme {
        Column(
            modifier = Modifier
                .background(TdsTheme.colors.canvas)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TdsCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "기본 카드 (22dp)",
                    style = TdsTheme.typography.t5,
                    color = TdsTheme.colors.inkPrimary,
                )
                Text(
                    text = "무테두리 서피스 계층",
                    style = TdsTheme.typography.t7,
                    color = TdsTheme.colors.inkMuted,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            TdsCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = {},
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TdsIconContainer(active = true) {
                        TdsIcon(
                            icon = TdsIconAsset.Bulb,
                            contentDescription = null,
                            tint = TdsTheme.colors.brand,
                        )
                    }
                    TdsIconContainer(active = false) {
                        TdsIcon(
                            icon = TdsIconAsset.Moon,
                            contentDescription = null,
                            tint = TdsTheme.colors.inkMuted,
                        )
                    }
                    TdsIconContainer(active = true, size = 48.dp, cornerRadius = 16.dp) {
                        TdsEmoji(emoji = "🏠", size = 24.sp)
                    }
                    TdsIconContainer(active = true, size = 48.dp, cornerRadius = 16.dp) {
                        TdsEmoji(emoji = "⚡", size = 24.sp)
                    }
                }
            }

            TdsSubtleBox(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "서브틀 박스 (TdsSubtleBox)",
                    style = TdsTheme.typography.t7,
                    color = TdsTheme.colors.inkSecondary,
                )
            }
        }
    }
}

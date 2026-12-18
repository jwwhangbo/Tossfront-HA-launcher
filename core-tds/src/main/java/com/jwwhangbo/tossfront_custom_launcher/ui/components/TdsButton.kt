package com.jwwhangbo.tossfront_custom_launcher.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tabular
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tdsPressable

enum class TdsButtonVariant {
    /** Primary Toss Blue CTA (`brand` -> `brandPressed`). */
    Fill,

    /** Secondary neutral CTA (`chip` + `inkSecondary`). */
    Weak,

    /** Soft brand CTA (`brandSoft` + `brandSoftInk`). */
    BrandSoft,
}

/**
 * TDS countertop-friendly CTA button (`52dp` min height, `16dp` radius, `0.98f` press scale).
 */
@Composable
fun TdsButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: TdsButtonVariant = TdsButtonVariant.Fill,
    enabled: Boolean = true,
    tabular: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.98f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "tdsButtonScale",
    )

    val colors = TdsTheme.colors
    val targetBg = when (variant) {
        TdsButtonVariant.Fill -> if (isPressed && enabled) colors.brandPressed else colors.brand
        TdsButtonVariant.Weak -> colors.chip
        TdsButtonVariant.BrandSoft -> colors.brandSoft
    }
    val contentColor = when (variant) {
        TdsButtonVariant.Fill -> colors.onBrand
        TdsButtonVariant.Weak -> colors.inkSecondary
        TdsButtonVariant.BrandSoft -> colors.brandSoftInk
    }
    val bgColor by animateColorAsState(
        targetValue = targetBg,
        animationSpec = tween(durationMillis = 120),
        label = "tdsButtonBg",
    )

    val textStyle = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold).let {
        if (tabular) it.tabular() else it
    }

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 52.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .alpha(if (enabled) 1f else 0.48f)
            .clip(TdsTheme.shapes.lg)
            .background(bgColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = textStyle,
            color = contentColor,
        )
    }
}

/**
 * Circular power toggle button used on Bento light cards (`32dp`) and Light Detail top bar (`40dp`).
 */
@Composable
fun TdsPowerButton(
    isOn: Boolean,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    iconSize: Dp = 16.dp,
    enabled: Boolean = true,
) {
    val bgColor by animateColorAsState(
        targetValue = if (isOn) TdsTheme.colors.brand else TdsTheme.colors.chip,
        animationSpec = tween(durationMillis = 150),
        label = "tdsPowerBg",
    )
    val iconTint by animateColorAsState(
        targetValue = if (isOn) TdsTheme.colors.onBrand else TdsTheme.colors.inkMuted,
        animationSpec = tween(durationMillis = 150),
        label = "tdsPowerTint",
    )

    Box(
        modifier = modifier
            .size(size)
            .tdsPressable(enabled = enabled, role = Role.Button, onClick = onClick)
            .clip(TdsTheme.shapes.pill)
            .background(bgColor),
        contentAlignment = Alignment.Center,
    ) {
        TdsIcon(
            icon = TdsIconAsset.Power,
            contentDescription = contentDescription,
            size = iconSize,
            tint = iconTint,
        )
    }
}

/**
 * Circular pill icon button (e.g., top-bar Back chevron or modal Close button).
 */
@Composable
fun TdsCircleIconButton(
    icon: TdsIconAsset,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    containerColor: Color = TdsTheme.colors.surface,
    contentColor: Color = TdsTheme.colors.inkPrimary,
) {
    TdsCircleIconButtonContainer(
        onClick = onClick,
        modifier = modifier,
        size = size,
        containerColor = containerColor,
    ) {
        TdsIcon(
            icon = icon,
            contentDescription = contentDescription,
            size = iconSize,
            tint = contentColor,
        )
    }
}

@Composable
fun TdsCircleIconButton(
    painter: Painter,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    containerColor: Color = TdsTheme.colors.surface,
    contentColor: Color = TdsTheme.colors.inkPrimary,
) {
    TdsCircleIconButtonContainer(
        onClick = onClick,
        modifier = modifier,
        size = size,
        containerColor = containerColor,
    ) {
        TdsIcon(
            painter = painter,
            contentDescription = contentDescription,
            size = iconSize,
            tint = contentColor,
        )
    }
}

@Composable
fun TdsCircleIconButton(
    imageVector: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    containerColor: Color = TdsTheme.colors.surface,
    contentColor: Color = TdsTheme.colors.inkPrimary,
) {
    TdsCircleIconButtonContainer(
        onClick = onClick,
        modifier = modifier,
        size = size,
        containerColor = containerColor,
    ) {
        TdsIcon(
            imageVector = imageVector,
            contentDescription = contentDescription,
            size = iconSize,
            tint = contentColor,
        )
    }
}

@Composable
private fun TdsCircleIconButtonContainer(
    onClick: () -> Unit,
    modifier: Modifier,
    size: Dp,
    containerColor: Color,
    iconContent: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .size(size)
            .tdsPressable(role = Role.Button, onClick = onClick)
            .clip(TdsTheme.shapes.pill)
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        iconContent()
    }
}

@TdsComponentPreview
@Composable
private fun TdsButtonsPreview() {
    TdsTheme {
        Column(
            modifier = Modifier
                .background(TdsTheme.colors.canvas)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TdsButton(
                text = "홈 어시스턴트 연결하기",
                onClick = {},
                modifier = Modifier.fillMaxWidth(),
                variant = TdsButtonVariant.Fill,
            )
            TdsButton(
                text = "비활성 CTA 버튼",
                onClick = {},
                modifier = Modifier.fillMaxWidth(),
                variant = TdsButtonVariant.Fill,
                enabled = false,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TdsButton(
                    text = "이전",
                    onClick = {},
                    modifier = Modifier.weight(1f),
                    variant = TdsButtonVariant.Weak,
                )
                TdsButton(
                    text = "승인하고 연결",
                    onClick = {},
                    modifier = Modifier.weight(1f),
                    variant = TdsButtonVariant.Fill,
                )
            }
            TdsButton(
                text = "보조 브랜드 버튼",
                onClick = {},
                modifier = Modifier.fillMaxWidth(),
                variant = TdsButtonVariant.BrandSoft,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TdsPowerButton(isOn = true, contentDescription = "켜짐", onClick = {})
                TdsPowerButton(isOn = false, contentDescription = "꺼짐", onClick = {})
                TdsPowerButton(
                    isOn = true,
                    contentDescription = "켜짐",
                    onClick = {},
                    size = 40.dp,
                    iconSize = 20.dp,
                )
                TdsCircleIconButton(
                    icon = TdsIconAsset.ChevronLeft,
                    contentDescription = "뒤로 가기",
                    onClick = {},
                )
                TdsCircleIconButton(
                    icon = TdsIconAsset.Close,
                    contentDescription = "닫기",
                    onClick = {},
                    size = 32.dp,
                    iconSize = 16.dp,
                    containerColor = TdsTheme.colors.chip,
                    contentColor = TdsTheme.colors.inkSecondary,
                )
            }
        }
    }
}

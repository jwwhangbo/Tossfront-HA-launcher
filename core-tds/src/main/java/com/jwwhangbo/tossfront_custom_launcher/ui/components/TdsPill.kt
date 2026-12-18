package com.jwwhangbo.tossfront_custom_launcher.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tabular
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tdsPressable

enum class TdsBadgeTone {
    Brand,
    Good,
    Neutral,
    Warning,
    Danger,
}

/**
 * Floating surface pill used in the top status bar and action chips.
 */
@Composable
fun TdsPill(
    modifier: Modifier = Modifier,
    containerColor: Color = TdsTheme.colors.surface,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val interactive = if (onClick != null) {
        Modifier.tdsPressable(role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }

    Row(
        modifier = modifier
            .then(interactive)
            .clip(TdsTheme.shapes.pill)
            .background(containerColor)
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

/**
 * Compact status pill badge (`2개 켜짐`, `연결됨`, `미연결`, `지원 예정`, `포함`, `제외`, etc.).
 */
@Composable
fun TdsStatusBadge(
    text: String,
    modifier: Modifier = Modifier,
    tone: TdsBadgeTone = TdsBadgeTone.Brand,
    tabular: Boolean = false,
) {
    val colors = TdsTheme.colors
    val (bg, fg) = when (tone) {
        TdsBadgeTone.Brand -> colors.brandSoft to colors.brandSoftInk
        TdsBadgeTone.Good -> colors.green.copy(alpha = 0.14f) to colors.green
        TdsBadgeTone.Neutral -> colors.chip to colors.inkMuted
        TdsBadgeTone.Warning -> colors.orangeSoft to colors.orange
        TdsBadgeTone.Danger -> colors.redSoft to colors.red
    }
    val style = TdsTheme.typography.t7.copy(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Bold,
    ).let { if (tabular) it.tabular() else it }

    Box(
        modifier = modifier
            .clip(TdsTheme.shapes.pill)
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = style,
            color = fg,
        )
    }
}

/**
 * Selectable pill filter chip used in Pin Entities domain filters and Light Edit area presets.
 */
@Composable
fun TdsFilterChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    muted: Boolean = false,
    useSoftSelection: Boolean = false,
) {
    val colors = TdsTheme.colors
    val targetBg = when {
        selected && muted -> colors.chip
        selected && useSoftSelection -> colors.brandSoft
        selected -> colors.brand
        useSoftSelection -> colors.surfaceSubtle
        else -> colors.surface
    }
    val targetFg = when {
        selected && muted -> colors.inkSecondary
        selected && useSoftSelection -> colors.brandSoftInk
        selected -> colors.onBrand
        muted -> colors.inkMuted
        else -> colors.inkSecondary
    }
    val bg by animateColorAsState(targetBg, tween(140), label = "chipBg")
    val fg by animateColorAsState(targetFg, tween(140), label = "chipFg")

    Box(
        modifier = modifier
            .alpha(if (muted && !selected) 0.65f else 1f)
            .tdsPressable(role = Role.Button, onClick = onClick)
            .clip(TdsTheme.shapes.pill)
            .background(bg)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = TdsTheme.typography.t7.copy(
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = fg,
        )
    }
}

/**
 * Rounded rectangular preset button used for Light Detail brightness (`25%`–`100%`)
 * and Kelvin (`전구색` / `주백색` / `주광색`) presets.
 */
@Composable
fun TdsPresetButton(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tabular: Boolean = false,
) {
    val bg by animateColorAsState(
        targetValue = if (selected) TdsTheme.colors.brandSoft else TdsTheme.colors.surfaceSubtle,
        animationSpec = tween(140),
        label = "presetBg",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) TdsTheme.colors.brandSoftInk else TdsTheme.colors.inkSecondary,
        animationSpec = tween(140),
        label = "presetFg",
    )
    val style = TdsTheme.typography.t7.copy(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Bold,
    ).let { if (tabular) it.tabular() else it }

    Box(
        modifier = modifier
            .tdsPressable(role = Role.Button, onClick = onClick)
            .clip(TdsTheme.shapes.md)
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = style,
            color = fg,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@TdsComponentPreview
@Composable
private fun TdsPillsAndBadgesPreview() {
    TdsTheme {
        Column(
            modifier = Modifier
                .background(TdsTheme.colors.canvas)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TdsStatusBadge(text = "2개 켜짐", tone = TdsBadgeTone.Brand, tabular = true)
                TdsStatusBadge(text = "모두 꺼짐", tone = TdsBadgeTone.Neutral)
                TdsStatusBadge(text = "미연결", tone = TdsBadgeTone.Warning)
                TdsStatusBadge(text = "제외", tone = TdsBadgeTone.Danger)
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TdsFilterChip(text = "전체", selected = true, onClick = {})
                TdsFilterChip(text = "조명", selected = false, onClick = {})
                TdsFilterChip(text = "냉난방 · 공기", selected = false, muted = true, onClick = {})
                TdsFilterChip(text = "스위치", selected = true, muted = true, onClick = {})
                TdsFilterChip(text = "거실", selected = true, useSoftSelection = true, onClick = {})
                TdsFilterChip(text = "서재", selected = false, useSoftSelection = true, onClick = {})
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TdsPresetButton(
                    text = "25%",
                    selected = false,
                    onClick = {},
                    modifier = Modifier.weight(1f),
                    tabular = true,
                )
                TdsPresetButton(
                    text = "75%",
                    selected = true,
                    onClick = {},
                    modifier = Modifier.weight(1f),
                    tabular = true,
                )
                TdsPresetButton(
                    text = "전구색",
                    selected = true,
                    onClick = {},
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

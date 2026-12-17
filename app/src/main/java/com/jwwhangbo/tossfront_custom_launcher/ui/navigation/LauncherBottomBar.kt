package com.jwwhangbo.tossfront_custom_launcher.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsComponentPreview
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIcon
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tdsPressable

/**
 * Persistent 3-tab TDS bottom navigation bar (`22dp` top radius, countertop-friendly touch targets).
 */
@Composable
fun LauncherBottomBar(
    selectedTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
    applySystemNavBarPadding: Boolean = true,
) {
    val navShape = TdsTheme.shapes.navBar

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(navShape)
            .background(TdsTheme.colors.surface.copy(alpha = 0.96f))
            .then(if (applySystemNavBarPadding) Modifier.navigationBarsPadding() else Modifier),
    ) {
        HorizontalDivider(
            thickness = 1.dp,
            color = TdsTheme.colors.divider,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MainTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                val contentColor by animateColorAsState(
                    targetValue = if (isSelected) TdsTheme.colors.brand else TdsTheme.colors.inkMuted,
                    animationSpec = tween(durationMillis = 150),
                    label = "bottomNavTabColor",
                )
                val label = stringResource(tab.labelRes)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .tdsPressable(role = Role.Tab, onClick = { onSelectTab(tab) })
                        .clip(TdsTheme.shapes.md)
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TdsIcon(
                        icon = tab.icon,
                        contentDescription = label,
                        size = 20.dp,
                        tint = contentColor,
                    )
                    Text(
                        text = label,
                        style = TdsTheme.typography.t7.copy(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                        ),
                        color = contentColor,
                    )
                }
            }
        }
    }
}

@TdsComponentPreview
@Composable
private fun LauncherBottomBarStatesPreview() {
    TdsTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(TdsTheme.colors.canvas)
                .padding(top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            LauncherBottomBar(
                selectedTab = MainTab.Home,
                onSelectTab = {},
                applySystemNavBarPadding = false,
            )
            LauncherBottomBar(
                selectedTab = MainTab.Automation,
                onSelectTab = {},
                applySystemNavBarPadding = false,
            )
            LauncherBottomBar(
                selectedTab = MainTab.Settings,
                onSelectTab = {},
                applySystemNavBarPadding = false,
            )
        }
    }
}

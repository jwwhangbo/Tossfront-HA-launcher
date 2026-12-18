package com.jwwhangbo.tossfront_custom_launcher.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme

/**
 * Standard full-screen subpage scaffold for plugin routes.
 * Applies the TDS canvas, optional system bar insets, [TdsSubPageTopBar], and a unified [BackHandler].
 */
@Composable
fun TdsPluginScaffold(
    title: String,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    tabularSubtitle: Boolean = false,
    applySystemBarPadding: Boolean = true,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(onBack = onBackClick)

    val insetModifier = if (applySystemBarPadding) {
        Modifier
            .statusBarsPadding()
            .navigationBarsPadding()
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TdsTheme.colors.canvas)
            .then(insetModifier),
    ) {
        TdsSubPageTopBar(
            title = title,
            subtitle = subtitle,
            tabularSubtitle = tabularSubtitle,
            onBackClick = onBackClick,
            trailing = trailing,
        )
        content()
    }
}

@TossFrontScreenPreview
@Composable
private fun TdsPluginScaffoldPreview() {
    TdsTheme {
        TdsPluginScaffold(
            title = "정류장 · 역 관리",
            subtitle = "즐겨찾는 정류장 2개",
            tabularSubtitle = true,
            onBackClick = {},
            applySystemBarPadding = false,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = TdsTheme.spacing.screenHorizontal),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TdsCard {
                    Text(
                        text = "플러그인 전체 화면 콘텐츠 영역",
                        style = TdsTheme.typography.t6,
                        color = TdsTheme.colors.inkPrimary,
                    )
                }
            }
        }
    }
}

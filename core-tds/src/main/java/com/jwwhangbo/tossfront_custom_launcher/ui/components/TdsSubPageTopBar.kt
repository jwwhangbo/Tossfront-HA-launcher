package com.jwwhangbo.tossfront_custom_launcher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwwhangbo.tossfront_custom_launcher.core.tds.R
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tabular

/**
 * Standard top app bar for pushed sub-pages (Light Detail, Light Edit, Pin Entities, Discovery Settings).
 */
@Composable
fun TdsSubPageTopBar(
    title: String,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    tabularSubtitle: Boolean = false,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = TdsTheme.spacing.screenHorizontal, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TdsCircleIconButton(
            icon = TdsIconAsset.ChevronLeft,
            contentDescription = stringResource(R.string.action_back),
            onClick = onBackClick,
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = TdsTheme.typography.t5,
                color = TdsTheme.colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                val subStyle = TdsTheme.typography.t7.copy(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                ).let { if (tabularSubtitle) it.tabular() else it }
                Text(
                    text = subtitle,
                    style = subStyle,
                    color = TdsTheme.colors.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (trailing != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                content = trailing,
            )
        }
    }
}

@TdsComponentPreview
@Composable
private fun TdsSubPageTopBarPreview() {
    TdsTheme {
        Column(
            modifier = Modifier
                .background(TdsTheme.colors.canvas)
                .padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TdsSubPageTopBar(
                title = "디바이스 편집",
                subtitle = "이름 및 공간 설정",
                onBackClick = {},
            )

            TdsSubPageTopBar(
                title = "디바이스 고정",
                subtitle = "Home Assistant에서 발견된 기기 9개",
                tabularSubtitle = true,
                onBackClick = {},
                trailing = {
                    TdsStatusBadge(text = "3개 선택", tone = TdsBadgeTone.Brand, tabular = true)
                },
            )

            TdsSubPageTopBar(
                title = "거실 조명",
                subtitle = "거실 · Home Assistant",
                onBackClick = {},
                trailing = {
                    TdsPill(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        onClick = {},
                    ) {
                        TdsIcon(
                            icon = TdsIconAsset.Edit,
                            contentDescription = null,
                            size = 14.dp,
                            tint = TdsTheme.colors.inkSecondary,
                        )
                        Text(
                            text = "편집",
                            style = TdsTheme.typography.t7.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = TdsTheme.colors.inkSecondary,
                        )
                    }
                    TdsPowerButton(
                        isOn = true,
                        contentDescription = "전원 토글",
                        onClick = {},
                        size = 40.dp,
                        iconSize = 20.dp,
                    )
                },
            )
        }
    }
}

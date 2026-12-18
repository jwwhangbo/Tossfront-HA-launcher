package com.jwwhangbo.tossfront_custom_launcher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme

/**
 * Reusable section header for Home sections with an optional status badge and trailing action slot.
 */
@Composable
fun TdsSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    badgeTone: TdsBadgeTone = TdsBadgeTone.Brand,
    tabularBadge: Boolean = false,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = TdsTheme.typography.t4,
            color = TdsTheme.colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (badgeText != null) {
            TdsStatusBadge(
                text = badgeText,
                tone = badgeTone,
                tabular = tabularBadge,
            )
        }
        if (trailing != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                content = trailing,
            )
        }
    }
}

@TdsComponentPreview
@Composable
private fun TdsSectionHeaderPreview() {
    TdsTheme {
        Column(
            modifier = Modifier
                .background(TdsTheme.colors.canvas)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TdsSectionHeader(
                title = "디바이스 제어",
                badgeText = "2개 켜짐",
                badgeTone = TdsBadgeTone.Brand,
                tabularBadge = true,
            )
            TdsSectionHeader(
                title = "대중교통 도착 정보",
                badgeText = "실시간",
                badgeTone = TdsBadgeTone.Good,
            )
        }
    }
}

package com.jwwhangbo.tossfront_custom_launcher.ui.screens.automation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwwhangbo.tossfront_custom_launcher.R
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsBadgeTone
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsCard
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsEmoji
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIconContainer
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsStatusBadge
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsSubtleBox
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TossFrontScreenPreview
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tabular

/**
 * Deferred Automation tab placeholder showing upcoming routine previews.
 */
@Composable
fun AutomationScreen(
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = TdsTheme.spacing.screenHorizontal)
            .padding(top = 12.dp, bottom = TdsTheme.spacing.s5),
    ) {
        TdsCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(24.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TdsIconContainer(
                    size = 64.dp,
                    cornerRadius = 20.dp,
                    active = true,
                ) {
                    TdsEmoji(emoji = "⚡", size = 30.sp)
                }

                Spacer(modifier = Modifier.height(20.dp))

                TdsStatusBadge(
                    text = stringResource(R.string.automation_badge_planned),
                    tone = TdsBadgeTone.Neutral,
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = stringResource(R.string.automation_title),
                    style = TdsTheme.typography.t4,
                    color = TdsTheme.colors.inkPrimary,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = stringResource(R.string.automation_description),
                    style = TdsTheme.typography.t7,
                    color = TdsTheme.colors.inkMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 270.dp),
                )

                Spacer(modifier = Modifier.height(24.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AutomationRoadmapRow(
                        emoji = "🚪",
                        title = stringResource(R.string.automation_roadmap_away_title),
                        description = stringResource(R.string.automation_roadmap_away_desc),
                    )
                    AutomationRoadmapRow(
                        emoji = "🌙",
                        title = stringResource(R.string.automation_roadmap_night_title),
                        description = stringResource(R.string.automation_roadmap_night_desc),
                        tabularDescription = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun AutomationRoadmapRow(
    emoji: String,
    title: String,
    description: String,
    tabularDescription: Boolean = false,
) {
    TdsSubtleBox(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TdsEmoji(emoji = emoji, size = 20.sp)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        style = TdsTheme.typography.t7.copy(fontWeight = FontWeight.Bold),
                        color = TdsTheme.colors.inkPrimary,
                    )
                    val descStyle = TdsTheme.typography.t7.copy(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    ).let { if (tabularDescription) it.tabular() else it }
                    Text(
                        text = description,
                        style = descStyle,
                        color = TdsTheme.colors.inkMuted,
                    )
                }
            }

            TdsStatusBadge(
                text = stringResource(R.string.automation_roadmap_status_planned),
                tone = TdsBadgeTone.Neutral,
            )
        }
    }
}

@TossFrontScreenPreview
@Composable
private fun AutomationScreenPreview() {
    TdsTheme {
        AutomationScreen(
            modifier = Modifier.background(TdsTheme.colors.canvas),
        )
    }
}

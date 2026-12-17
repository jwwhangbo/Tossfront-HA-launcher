package com.jwwhangbo.tossfront_custom_launcher.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwwhangbo.tossfront_custom_launcher.R
import com.jwwhangbo.tossfront_custom_launcher.ha.model.SavedServerProfileSummary
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsBadgeTone
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsCard
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsListRow
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsStatusBadge
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsSubPageTopBar
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TossFrontScreenPreview
import com.jwwhangbo.tossfront_custom_launcher.ui.model.WireframeSampleData
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tdsPressable

/**
 * Full-screen Settings subpage for managing saved Home Assistant server profiles
 * and resetting all Home Assistant data.
 */
@Composable
fun SavedServersScreen(
    profiles: List<SavedServerProfileSummary>,
    hasActiveServer: Boolean,
    onBackClick: () -> Unit,
    onPurgeServerProfile: (String) -> Unit,
    onClearAllData: () -> Unit,
    modifier: Modifier = Modifier,
    applySystemBarPadding: Boolean = true,
) {
    var profilePendingDelete by remember { mutableStateOf<SavedServerProfileSummary?>(null) }
    var showClearAllDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TdsTheme.colors.canvas)
            .then(if (applySystemBarPadding) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier),
    ) {
        TdsSubPageTopBar(
            title = stringResource(R.string.route_title_saved_servers),
            subtitle = stringResource(R.string.saved_servers_subtitle_format, profiles.size),
            tabularSubtitle = true,
            onBackClick = onBackClick,
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = TdsTheme.spacing.screenHorizontal)
                .padding(bottom = TdsTheme.spacing.s5),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (profiles.isEmpty()) {
                TdsCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(24.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.saved_servers_empty_title),
                            style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
                            color = TdsTheme.colors.inkPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = stringResource(R.string.saved_servers_empty_subtitle),
                            style = TdsTheme.typography.t7,
                            color = TdsTheme.colors.inkMuted,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                TdsCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(20.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_group_saved_servers),
                        style = TdsTheme.typography.t7.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                        color = TdsTheme.colors.inkMuted,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )

                    profiles.forEachIndexed { index, profile ->
                        val subtitle = stringResource(
                            R.string.settings_profile_summary_format,
                            profile.lastKnownUrl,
                            profile.pinnedCount,
                            profile.savedEntityMetadataCount,
                        )
                        TdsListRow(
                            title = profile.lastKnownName.ifBlank { profile.lastKnownUrl },
                            subtitle = subtitle,
                            trailing = {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (profile.isActiveServer) {
                                        TdsStatusBadge(
                                            text = stringResource(R.string.settings_profile_active_badge),
                                            tone = TdsBadgeTone.Brand,
                                        )
                                    }
                                    Text(
                                        text = stringResource(R.string.action_delete),
                                        style = TdsTheme.typography.t7.copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = TdsTheme.colors.red,
                                        modifier = Modifier
                                            .clip(TdsTheme.shapes.sm)
                                            .tdsPressable(
                                                role = Role.Button,
                                                onClick = { profilePendingDelete = profile },
                                            )
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            },
                            showTopDivider = index > 0,
                        )
                    }
                }
            }

            if (profiles.isNotEmpty() || hasActiveServer) {
                TdsCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(20.dp),
                ) {
                    Text(
                        text = stringResource(R.string.saved_servers_danger_group),
                        style = TdsTheme.typography.t7.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                        color = TdsTheme.colors.inkMuted,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                    TdsListRow(
                        title = stringResource(R.string.settings_clear_all_row_title),
                        subtitle = stringResource(R.string.settings_clear_all_row_subtitle),
                        trailing = {
                            Text(
                                text = stringResource(R.string.settings_clear_all_action),
                                style = TdsTheme.typography.t7.copy(fontWeight = FontWeight.Bold),
                                color = TdsTheme.colors.red,
                            )
                        },
                        onClick = { showClearAllDialog = true },
                    )
                }
            }
        }
    }

    val targetProfile = profilePendingDelete
    if (targetProfile != null) {
        AlertDialog(
            onDismissRequest = { profilePendingDelete = null },
            title = {
                Text(
                    text = stringResource(R.string.settings_profile_delete_title),
                    style = TdsTheme.typography.t5,
                )
            },
            text = {
                Text(
                    text = stringResource(
                        R.string.settings_profile_delete_message,
                        targetProfile.lastKnownName,
                    ),
                    style = TdsTheme.typography.t7,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        profilePendingDelete = null
                        onPurgeServerProfile(targetProfile.serverId)
                    },
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = TdsTheme.colors.red,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { profilePendingDelete = null }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.settings_clear_all_title),
                    style = TdsTheme.typography.t5,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.settings_clear_all_message),
                    style = TdsTheme.typography.t7,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearAllDialog = false
                        onClearAllData()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.settings_clear_all_confirm),
                        color = TdsTheme.colors.red,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@TossFrontScreenPreview
@Composable
private fun SavedServersPopulatedPreview() {
    TdsTheme {
        SavedServersScreen(
            profiles = listOf(
                SavedServerProfileSummary(
                    serverId = "s1",
                    lastKnownName = "우리 집",
                    lastKnownUrl = WireframeSampleData.DefaultServerUrl,
                    pinnedCount = 3,
                    savedEntityMetadataCount = 6,
                    isActiveServer = true,
                ),
                SavedServerProfileSummary(
                    serverId = "s2",
                    lastKnownName = "작업실",
                    lastKnownUrl = "http://192.168.0.50:8123",
                    pinnedCount = 2,
                    savedEntityMetadataCount = 2,
                    isActiveServer = false,
                ),
            ),
            hasActiveServer = true,
            onBackClick = {},
            onPurgeServerProfile = {},
            onClearAllData = {},
            applySystemBarPadding = false,
        )
    }
}

@TossFrontScreenPreview
@Composable
private fun SavedServersEmptyPreview() {
    TdsTheme {
        SavedServersScreen(
            profiles = emptyList(),
            hasActiveServer = false,
            onBackClick = {},
            onPurgeServerProfile = {},
            onClearAllData = {},
            applySystemBarPadding = false,
        )
    }
}

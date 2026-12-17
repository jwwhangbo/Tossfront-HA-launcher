package com.jwwhangbo.tossfront_custom_launcher.ui.screens.discovery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwwhangbo.tossfront_custom_launcher.R
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaInvalidFilterPatternException
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsBadgeTone
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsButton
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsCard
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsStatusBadge
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsSubPageTopBar
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsTextField
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TossFrontScreenPreview
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiDiscoveryRules
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiEntity
import com.jwwhangbo.tossfront_custom_launcher.ui.model.WireframeSampleData
import com.jwwhangbo.tossfront_custom_launcher.ui.model.evaluateDiscoveryRules
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import kotlinx.coroutines.launch

/**
 * Full-screen Discovery Settings page (priority whitelist / blacklist wildcard & regex pattern editor).
 */
@Composable
fun DiscoverySettingsScreen(
    initialRules: UiDiscoveryRules,
    allEntities: List<UiEntity>,
    onLoadFilterLists: suspend () -> UiDiscoveryRules,
    onRefreshEntities: () -> Unit,
    onBackClick: () -> Unit,
    onSaveRules: suspend (whitelistText: String, blacklistText: String) -> Result<Unit>,
    onSaveSuccess: () -> Unit,
    modifier: Modifier = Modifier,
    applySystemBarPadding: Boolean = true,
) {
    val coroutineScope = rememberCoroutineScope()
    var whitelistText by rememberSaveable { mutableStateOf(initialRules.whitelistText) }
    var blacklistText by rememberSaveable { mutableStateOf(initialRules.blacklistText) }
    var saveError by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val loaded = onLoadFilterLists()
        whitelistText = loaded.whitelistText
        blacklistText = loaded.blacklistText
        if (allEntities.isEmpty()) {
            onRefreshEntities()
        }
    }

    val evaluation = remember(allEntities, whitelistText, blacklistText) {
        evaluateDiscoveryRules(
            entities = allEntities,
            whitelistText = whitelistText,
            blacklistText = blacklistText,
        )
    }
    val displayedError = saveError ?: evaluation.syntaxError

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TdsTheme.colors.canvas)
            .then(if (applySystemBarPadding) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier),
    ) {
        TdsSubPageTopBar(
            title = stringResource(R.string.route_title_discovery_settings),
            subtitle = stringResource(R.string.discovery_subtitle),
            onBackClick = onBackClick,
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = TdsTheme.spacing.screenHorizontal)
                .padding(bottom = TdsTheme.spacing.s4),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Whitelist Card
            TdsCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(20.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.discovery_whitelist_label),
                        style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
                        color = TdsTheme.colors.inkPrimary,
                    )
                    TdsStatusBadge(
                        text = stringResource(R.string.discovery_whitelist_badge),
                        tone = TdsBadgeTone.Brand,
                    )
                }

                TdsTextField(
                    value = whitelistText,
                    onValueChange = {
                        whitelistText = it
                        saveError = null
                    },
                    placeholder = stringResource(R.string.discovery_whitelist_placeholder),
                    singleLine = false,
                    minLines = 4,
                    monospace = true,
                )

                Text(
                    text = stringResource(R.string.discovery_whitelist_help),
                    style = TdsTheme.typography.t7.copy(fontSize = 12.sp, lineHeight = 18.sp),
                    color = TdsTheme.colors.inkMuted,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }

            // Blacklist Card
            TdsCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(20.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.discovery_blacklist_label),
                        style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
                        color = TdsTheme.colors.inkPrimary,
                    )
                    TdsStatusBadge(
                        text = stringResource(R.string.discovery_blacklist_badge),
                        tone = TdsBadgeTone.Danger,
                    )
                }

                TdsTextField(
                    value = blacklistText,
                    onValueChange = {
                        blacklistText = it
                        saveError = null
                    },
                    placeholder = stringResource(R.string.discovery_blacklist_placeholder),
                    singleLine = false,
                    minLines = 3,
                    monospace = true,
                )

                Text(
                    text = stringResource(R.string.discovery_blacklist_help),
                    style = TdsTheme.typography.t7.copy(fontSize = 12.sp, lineHeight = 18.sp),
                    color = TdsTheme.colors.inkMuted,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }

            // Live Match Preview & Pattern Guide Card
            TdsCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.discovery_preview_title),
                        style = TdsTheme.typography.t7.copy(fontWeight = FontWeight.Bold),
                        color = TdsTheme.colors.inkPrimary,
                    )
                    if (displayedError == null) {
                        TdsStatusBadge(
                            text = stringResource(
                                R.string.discovery_preview_match_format,
                                evaluation.totalCount,
                                evaluation.matchedEntities.size,
                            ),
                            tone = TdsBadgeTone.Brand,
                            tabular = true,
                        )
                    } else {
                        TdsStatusBadge(
                            text = stringResource(R.string.discovery_preview_error_badge),
                            tone = TdsBadgeTone.Danger,
                        )
                    }
                }

                if (displayedError != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(TdsTheme.colors.redSoft)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.discovery_preview_error_format, displayedError),
                            style = TdsTheme.typography.t7.copy(
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = TdsTheme.colors.red,
                        )
                    }
                }

                Column(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.discovery_guide_wildcard),
                        style = TdsTheme.typography.t7.copy(fontSize = 12.sp, lineHeight = 18.sp),
                        color = TdsTheme.colors.inkMuted,
                    )
                    Text(
                        text = stringResource(R.string.discovery_guide_regex),
                        style = TdsTheme.typography.t7.copy(fontSize = 12.sp, lineHeight = 18.sp),
                        color = TdsTheme.colors.inkMuted,
                    )
                }
            }
        }

        TdsButton(
            text = stringResource(R.string.action_save),
            onClick = {
                if (isSaving) return@TdsButton
                isSaving = true
                saveError = null
                coroutineScope.launch {
                    onSaveRules(whitelistText, blacklistText)
                        .onSuccess {
                            isSaving = false
                            onSaveSuccess()
                        }
                        .onFailure { error ->
                            isSaving = false
                            saveError = when (error) {
                                is HaInvalidFilterPatternException -> error.message ?: "잘못된 패턴이에요: ${error.pattern}"
                                else -> error.message ?: "필터를 저장하지 못했어요."
                            }
                        }
                }
            },
            enabled = !isSaving && evaluation.syntaxError == null,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TdsTheme.spacing.screenHorizontal)
                .padding(top = 8.dp, bottom = 16.dp),
        )
    }
}

@TossFrontScreenPreview
@Composable
private fun DiscoverySettingsValidPreview() {
    TdsTheme {
        DiscoverySettingsScreen(
            initialRules = WireframeSampleData.DefaultDiscoveryRules,
            allEntities = WireframeSampleData.Entities,
            onLoadFilterLists = { WireframeSampleData.DefaultDiscoveryRules },
            onRefreshEntities = {},
            onBackClick = {},
            onSaveRules = { _, _ -> Result.success(Unit) },
            onSaveSuccess = {},
            applySystemBarPadding = false,
        )
    }
}

@TossFrontScreenPreview
@Composable
private fun DiscoverySettingsRegexErrorPreview() {
    TdsTheme {
        DiscoverySettingsScreen(
            initialRules = UiDiscoveryRules(
                whitelistText = "/^light\\.(living|desk/",
                blacklistText = "light.*_indicator",
            ),
            allEntities = WireframeSampleData.Entities,
            onLoadFilterLists = {
                UiDiscoveryRules(
                    whitelistText = "/^light\\.(living|desk/",
                    blacklistText = "light.*_indicator",
                )
            },
            onRefreshEntities = {},
            onBackClick = {},
            onSaveRules = { _, _ -> Result.success(Unit) },
            onSaveSuccess = {},
            applySystemBarPadding = false,
        )
    }
}

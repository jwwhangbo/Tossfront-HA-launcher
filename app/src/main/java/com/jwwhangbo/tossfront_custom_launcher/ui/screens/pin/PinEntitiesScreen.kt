package com.jwwhangbo.tossfront_custom_launcher.ui.screens.pin

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwwhangbo.tossfront_custom_launcher.R
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsBadgeTone
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsButton
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsCard
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsCheckCircle
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsFilterChip
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIcon
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIconAsset
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIconContainer
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsListRow
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsStatusBadge
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsSubPageTopBar
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsTextField
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TossFrontScreenPreview
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiEntity
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiEntityDomain
import com.jwwhangbo.tossfront_custom_launcher.ui.model.WireframeSampleData
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tabular

enum class PinEntityFilter {
    All,
    Light,
    Climate,
    Switch,
}

/**
 * Full-screen Pin Entities page (search, domain filters, Area-grouped selectable entity list).
 */
@Composable
fun PinEntitiesScreen(
    discoveredEntities: List<UiEntity>,
    onBackClick: () -> Unit,
    onApplyPinned: (Set<String>) -> Unit,
    modifier: Modifier = Modifier,
    initialFilter: PinEntityFilter = PinEntityFilter.All,
    initialSearch: String = "",
    applySystemBarPadding: Boolean = true,
) {
    var searchQuery by rememberSaveable { mutableStateOf(initialSearch) }
    var activeFilter by rememberSaveable { mutableStateOf(initialFilter) }
    var draftPinnedIds by remember(discoveredEntities) {
        mutableStateOf(
            discoveredEntities
                .filter { it.isPinned && it.isSupported }
                .map { it.entityId }
                .toSet(),
        )
    }

    val filtered = remember(discoveredEntities, activeFilter, searchQuery) {
        val query = searchQuery.trim().lowercase()
        discoveredEntities.filter { entity ->
            val domainMatches = when (activeFilter) {
                PinEntityFilter.All -> true
                PinEntityFilter.Light -> entity.domain == UiEntityDomain.Light
                PinEntityFilter.Climate -> entity.domain == UiEntityDomain.Climate
                PinEntityFilter.Switch -> entity.domain == UiEntityDomain.Switch
            }
            if (!domainMatches) return@filter false
            if (query.isEmpty()) return@filter true
            val haystack = "${entity.name} ${entity.area} ${entity.entityId} ${entity.categoryLabel}".lowercase()
            haystack.contains(query)
        }
    }

    val groupedByArea = remember(filtered) {
        filtered.groupBy { it.area }
    }
    val selectedCount = draftPinnedIds.size
    val showUnsupportedBanner = activeFilter == PinEntityFilter.Climate || activeFilter == PinEntityFilter.Switch

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TdsTheme.colors.canvas)
            .then(if (applySystemBarPadding) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier),
    ) {
        TdsSubPageTopBar(
            title = stringResource(R.string.route_title_pin_entities),
            subtitle = stringResource(R.string.pin_discovered_subtitle_format, discoveredEntities.size),
            tabularSubtitle = true,
            onBackClick = onBackClick,
            trailing = {
                TdsStatusBadge(
                    text = stringResource(R.string.pin_selected_badge_format, selectedCount),
                    tone = TdsBadgeTone.Brand,
                    tabular = true,
                )
            },
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TdsTheme.spacing.screenHorizontal)
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TdsTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = stringResource(R.string.pin_search_placeholder),
                leadingIcon = TdsIconAsset.Search,
                containerColor = TdsTheme.colors.surface,
                showBorder = false,
                cornerRadius = 14.dp,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TdsFilterChip(
                    text = stringResource(R.string.pin_filter_all),
                    selected = activeFilter == PinEntityFilter.All,
                    onClick = { activeFilter = PinEntityFilter.All },
                )
                TdsFilterChip(
                    text = stringResource(R.string.pin_filter_light),
                    selected = activeFilter == PinEntityFilter.Light,
                    onClick = { activeFilter = PinEntityFilter.Light },
                )
                TdsFilterChip(
                    text = stringResource(R.string.pin_filter_climate),
                    selected = activeFilter == PinEntityFilter.Climate,
                    muted = true,
                    onClick = { activeFilter = PinEntityFilter.Climate },
                )
                TdsFilterChip(
                    text = stringResource(R.string.pin_filter_switch),
                    selected = activeFilter == PinEntityFilter.Switch,
                    muted = true,
                    onClick = { activeFilter = PinEntityFilter.Switch },
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = TdsTheme.spacing.screenHorizontal)
                .padding(bottom = TdsTheme.spacing.s4),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (showUnsupportedBanner) {
                TdsCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = TdsTheme.shapes.lg,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.pin_unsupported_banner),
                        style = TdsTheme.typography.t7.copy(fontSize = 12.sp, lineHeight = 18.sp),
                        color = TdsTheme.colors.inkMuted,
                    )
                }
            }

            if (groupedByArea.isEmpty()) {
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
                            text = stringResource(R.string.pin_empty_title),
                            style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
                            color = TdsTheme.colors.inkPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = stringResource(R.string.pin_empty_subtitle),
                            style = TdsTheme.typography.t7,
                            color = TdsTheme.colors.inkMuted,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                groupedByArea.forEach { (areaName, areaEntities) ->
                    TdsCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(16.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = areaName,
                                style = TdsTheme.typography.t7.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                color = TdsTheme.colors.inkMuted,
                            )
                            Text(
                                text = stringResource(R.string.pin_area_count_format, areaEntities.size),
                                style = TdsTheme.typography.t7.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold).tabular(),
                                color = TdsTheme.colors.inkMuted,
                            )
                        }

                        areaEntities.forEachIndexed { index, entity ->
                            val isChecked = entity.isSupported && entity.entityId in draftPinnedIds
                            TdsListRow(
                                title = entity.name,
                                subtitle = if (entity.isSupported) {
                                    "${entity.categoryLabel} · ${entity.entityId}"
                                } else {
                                    stringResource(R.string.pin_unsupported_subtitle_format, entity.categoryLabel)
                                },
                                leading = {
                                    TdsIconContainer(
                                        size = 40.dp,
                                        cornerRadius = 12.dp,
                                        active = isChecked,
                                    ) {
                                        TdsIcon(
                                            icon = entity.icon,
                                            contentDescription = null,
                                            size = 20.dp,
                                            tint = if (isChecked) TdsTheme.colors.brand else TdsTheme.colors.inkMuted,
                                        )
                                    }
                                },
                                trailing = {
                                    if (entity.isSupported) {
                                        TdsCheckCircle(checked = isChecked)
                                    } else {
                                        TdsStatusBadge(
                                            text = stringResource(R.string.pin_unsupported_badge),
                                            tone = TdsBadgeTone.Neutral,
                                        )
                                    }
                                },
                                showTopDivider = index > 0,
                                enabled = entity.isSupported,
                                onClick = if (entity.isSupported) {
                                    {
                                        draftPinnedIds = if (isChecked) {
                                            draftPinnedIds - entity.entityId
                                        } else {
                                            draftPinnedIds + entity.entityId
                                        }
                                    }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
            }
        }

        val ctaText = if (selectedCount > 0) {
            stringResource(R.string.pin_apply_cta_format, selectedCount)
        } else {
            stringResource(R.string.pin_apply_cta_empty)
        }
        TdsButton(
            text = ctaText,
            onClick = { onApplyPinned(draftPinnedIds) },
            tabular = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TdsTheme.spacing.screenHorizontal)
                .padding(top = 8.dp, bottom = 16.dp),
        )
    }
}

@TossFrontScreenPreview
@Composable
private fun PinEntitiesAllPreview() {
    TdsTheme {
        PinEntitiesScreen(
            discoveredEntities = WireframeSampleData.Entities,
            onBackClick = {},
            onApplyPinned = {},
            applySystemBarPadding = false,
        )
    }
}

@TossFrontScreenPreview
@Composable
private fun PinEntitiesUnsupportedCategoryPreview() {
    TdsTheme {
        PinEntitiesScreen(
            discoveredEntities = WireframeSampleData.Entities,
            initialFilter = PinEntityFilter.Climate,
            onBackClick = {},
            onApplyPinned = {},
            applySystemBarPadding = false,
        )
    }
}

@TossFrontScreenPreview
@Composable
private fun PinEntitiesEmptySearchPreview() {
    TdsTheme {
        PinEntitiesScreen(
            discoveredEntities = WireframeSampleData.Entities,
            initialSearch = "없는기기",
            onBackClick = {},
            onApplyPinned = {},
            applySystemBarPadding = false,
        )
    }
}

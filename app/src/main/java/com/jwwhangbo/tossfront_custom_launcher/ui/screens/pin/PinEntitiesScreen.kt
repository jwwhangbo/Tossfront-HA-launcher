package com.jwwhangbo.tossfront_custom_launcher.ui.screens.pin

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsBadgeTone
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsButton
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsButtonVariant
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsCard
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsCheckCircle
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsFilterChip
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIcon
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIconAsset
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIconContainer
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsListRow
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsPill
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsStatusBadge
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsSubPageTopBar
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsTextField
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TossFrontScreenPreview
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiEntity
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiEntityDomain
import com.jwwhangbo.tossfront_custom_launcher.ui.model.WireframeSampleData
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tabular
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tdsPressable

enum class PinEntityFilter {
    All,
    Light,
    Weather,
    Climate,
    Switch,
}

/**
 * Full-screen Pin Entities page (search, domain & area filters, Area-grouped selectable entity list,
 * and pinned tile ordering).
 */
@Composable
fun PinEntitiesScreen(
    discoveredEntities: List<UiEntity>,
    pinnedEntityIds: List<String>,
    knownAreas: List<String>,
    isLoading: Boolean,
    errorMessage: String?,
    onRefresh: () -> Unit,
    onBackClick: () -> Unit,
    onApplyPinned: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    initialFilter: PinEntityFilter = PinEntityFilter.All,
    initialSearch: String = "",
    applySystemBarPadding: Boolean = true,
) {
    var searchQuery by rememberSaveable { mutableStateOf(initialSearch) }
    var activeFilter by rememberSaveable { mutableStateOf(initialFilter) }
    var selectedArea by rememberSaveable { mutableStateOf<String?>(null) }
    var draftOrderedPinnedIds by remember(pinnedEntityIds) {
        mutableStateOf(pinnedEntityIds)
    }

    LaunchedEffect(Unit) {
        onRefresh()
    }

    val draftPinnedSet = remember(draftOrderedPinnedIds) { draftOrderedPinnedIds.toSet() }
    val entitiesById = remember(discoveredEntities) { discoveredEntities.associateBy { it.entityId } }

    val availableAreas = remember(knownAreas, discoveredEntities) {
        (knownAreas + discoveredEntities.map { it.area })
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    val filtered = remember(discoveredEntities, activeFilter, selectedArea, searchQuery) {
        val query = searchQuery.trim().lowercase()
        discoveredEntities.filter { entity ->
            val domainMatches = when (activeFilter) {
                PinEntityFilter.All -> true
                PinEntityFilter.Light -> entity.domain == UiEntityDomain.Light
                PinEntityFilter.Weather -> entity.domain == UiEntityDomain.Weather
                PinEntityFilter.Climate -> entity.domain == UiEntityDomain.Climate
                PinEntityFilter.Switch -> entity.domain == UiEntityDomain.Switch
            }
            if (!domainMatches) return@filter false
            if (selectedArea != null && entity.area != selectedArea) return@filter false
            if (query.isEmpty()) return@filter true
            val haystack = "${entity.name} ${entity.area} ${entity.entityId} ${entity.categoryLabel}".lowercase()
            haystack.contains(query)
        }
    }

    val groupedByArea = remember(filtered) {
        filtered.groupBy { it.area.ifBlank { "미지정 공간" } }
    }
    val selectedCount = draftOrderedPinnedIds.size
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
                TdsPill(
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    onClick = if (isLoading) null else onRefresh,
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = TdsTheme.colors.brand,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.action_refresh),
                            style = TdsTheme.typography.t7.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = TdsTheme.colors.inkSecondary,
                        )
                    }
                }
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
                    text = stringResource(R.string.pin_filter_weather),
                    selected = activeFilter == PinEntityFilter.Weather,
                    onClick = { activeFilter = PinEntityFilter.Weather },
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

            if (availableAreas.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TdsFilterChip(
                        text = stringResource(R.string.pin_area_all),
                        selected = selectedArea == null,
                        useSoftSelection = true,
                        onClick = { selectedArea = null },
                    )
                    availableAreas.forEach { area ->
                        TdsFilterChip(
                            text = area,
                            selected = selectedArea == area,
                            useSoftSelection = true,
                            onClick = {
                                selectedArea = if (selectedArea == area) null else area
                            },
                        )
                    }
                }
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
            if (errorMessage != null) {
                TdsCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(TdsTheme.colors.redSoft)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = errorMessage,
                                style = TdsTheme.typography.t7.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = TdsTheme.colors.red,
                            )
                        }
                        TdsButton(
                            text = stringResource(R.string.action_retry),
                            onClick = onRefresh,
                            variant = TdsButtonVariant.Weak,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            if (draftOrderedPinnedIds.size >= 2) {
                TdsCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Text(
                        text = stringResource(R.string.pin_order_section_title),
                        style = TdsTheme.typography.t7.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                        color = TdsTheme.colors.inkMuted,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                    draftOrderedPinnedIds.forEachIndexed { index, entityId ->
                        val entity = entitiesById[entityId]
                        TdsListRow(
                            title = entity?.name ?: entityId,
                            subtitle = entity?.area?.takeIf { it.isNotBlank() },
                            trailing = {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "▲",
                                        style = TdsTheme.typography.t7.copy(fontWeight = FontWeight.Bold),
                                        color = if (index > 0) TdsTheme.colors.inkPrimary else TdsTheme.colors.inkMuted.copy(alpha = 0.35f),
                                        modifier = Modifier
                                            .clip(TdsTheme.shapes.sm)
                                            .tdsPressable(enabled = index > 0, role = Role.Button) {
                                                val mutable = draftOrderedPinnedIds.toMutableList()
                                                val item = mutable.removeAt(index)
                                                mutable.add(index - 1, item)
                                                draftOrderedPinnedIds = mutable
                                            }
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                    Text(
                                        text = "▼",
                                        style = TdsTheme.typography.t7.copy(fontWeight = FontWeight.Bold),
                                        color = if (index < draftOrderedPinnedIds.lastIndex) TdsTheme.colors.inkPrimary else TdsTheme.colors.inkMuted.copy(alpha = 0.35f),
                                        modifier = Modifier
                                            .clip(TdsTheme.shapes.sm)
                                            .tdsPressable(enabled = index < draftOrderedPinnedIds.lastIndex, role = Role.Button) {
                                                val mutable = draftOrderedPinnedIds.toMutableList()
                                                val item = mutable.removeAt(index)
                                                mutable.add(index + 1, item)
                                                draftOrderedPinnedIds = mutable
                                            }
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            },
                            showTopDivider = index > 0,
                        )
                    }
                }
            }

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

            if (isLoading && discoveredEntities.isEmpty()) {
                TdsCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(28.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 3.dp,
                            color = TdsTheme.colors.brand,
                        )
                        Text(
                            text = stringResource(R.string.pin_loading_caption),
                            style = TdsTheme.typography.t7,
                            color = TdsTheme.colors.inkMuted,
                        )
                    }
                }
            } else if (groupedByArea.isEmpty()) {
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
                            val isChecked = entity.isSupported && entity.entityId in draftPinnedSet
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
                                        draftOrderedPinnedIds = if (isChecked) {
                                            draftOrderedPinnedIds.filterNot { it == entity.entityId }
                                        } else {
                                            draftOrderedPinnedIds + entity.entityId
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
            onClick = { onApplyPinned(draftOrderedPinnedIds) },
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
            pinnedEntityIds = WireframeSampleData.Entities.filter { it.isPinned }.map { it.entityId },
            knownAreas = listOf("거실", "서재", "안방", "주방"),
            isLoading = false,
            errorMessage = null,
            onRefresh = {},
            onBackClick = {},
            onApplyPinned = {},
            applySystemBarPadding = false,
        )
    }
}

@TossFrontScreenPreview
@Composable
private fun PinEntitiesLoadingPreview() {
    TdsTheme {
        PinEntitiesScreen(
            discoveredEntities = emptyList(),
            pinnedEntityIds = emptyList(),
            knownAreas = emptyList(),
            isLoading = true,
            errorMessage = null,
            onRefresh = {},
            onBackClick = {},
            onApplyPinned = {},
            applySystemBarPadding = false,
        )
    }
}

@TossFrontScreenPreview
@Composable
private fun PinEntitiesErrorPreview() {
    TdsTheme {
        PinEntitiesScreen(
            discoveredEntities = emptyList(),
            pinnedEntityIds = emptyList(),
            knownAreas = emptyList(),
            isLoading = false,
            errorMessage = "Home Assistant와 연결되어 있지 않아요. 연결 상태를 확인해 주세요.",
            onRefresh = {},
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
            pinnedEntityIds = WireframeSampleData.Entities.filter { it.isPinned }.map { it.entityId },
            knownAreas = listOf("거실", "서재", "안방", "주방"),
            isLoading = false,
            errorMessage = null,
            initialFilter = PinEntityFilter.Climate,
            onRefresh = {},
            onBackClick = {},
            onApplyPinned = {},
            applySystemBarPadding = false,
        )
    }
}

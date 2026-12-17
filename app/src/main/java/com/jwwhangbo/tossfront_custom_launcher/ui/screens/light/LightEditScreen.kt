package com.jwwhangbo.tossfront_custom_launcher.ui.screens.light

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwwhangbo.tossfront_custom_launcher.R
import com.jwwhangbo.tossfront_custom_launcher.ha.model.EntityDisplayMetadata
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsBadgeTone
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsButton
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsButtonVariant
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsCard
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsFilterChip
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsStatusBadge
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsSubPageTopBar
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsSubtleBox
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsTextField
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TossFrontScreenPreview
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiEntity
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiLightPresets
import com.jwwhangbo.tossfront_custom_launcher.ui.model.WireframeSampleData
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import kotlinx.coroutines.launch

/**
 * Full-screen Light metadata edit page (display name, Area/room suggestions, server default reset,
 * pin/unpin toggle, Entity ID readout).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LightEditScreen(
    light: UiEntity,
    knownAreas: List<String>,
    onBackClick: () -> Unit,
    onSaveClick: (name: String, area: String) -> Unit,
    onResetFromServer: suspend () -> Result<EntityDisplayMetadata>,
    onTogglePin: (shouldPin: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    applySystemBarPadding: Boolean = true,
) {
    val coroutineScope = rememberCoroutineScope()
    var nameInput by rememberSaveable(light.entityId) { mutableStateOf(light.name) }
    var areaInput by rememberSaveable(light.entityId) { mutableStateOf(light.area) }
    var isResetting by remember { mutableStateOf(false) }

    val areaSuggestions = remember(knownAreas) {
        (knownAreas + UiLightPresets.AreaPresets)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TdsTheme.colors.canvas)
            .then(if (applySystemBarPadding) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier),
    ) {
        TdsSubPageTopBar(
            title = stringResource(R.string.route_title_light_edit),
            subtitle = stringResource(R.string.light_edit_subtitle),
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
            TdsCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(20.dp),
            ) {
                Text(
                    text = stringResource(R.string.light_edit_name_label),
                    style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
                    color = TdsTheme.colors.inkPrimary,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
                TdsTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    placeholder = stringResource(R.string.light_edit_name_placeholder),
                )
            }

            TdsCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(20.dp),
            ) {
                Text(
                    text = stringResource(R.string.light_edit_area_label),
                    style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
                    color = TdsTheme.colors.inkPrimary,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
                TdsTextField(
                    value = areaInput,
                    onValueChange = { areaInput = it },
                    placeholder = stringResource(R.string.light_edit_area_placeholder),
                )
                FlowRow(
                    modifier = Modifier.padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    areaSuggestions.forEach { preset ->
                        TdsFilterChip(
                            text = preset,
                            selected = areaInput.trim() == preset,
                            useSoftSelection = true,
                            onClick = { areaInput = preset },
                        )
                    }
                }
            }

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
                        text = stringResource(R.string.light_edit_entity_info_title),
                        style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
                        color = TdsTheme.colors.inkPrimary,
                    )
                    TdsStatusBadge(
                        text = stringResource(
                            if (light.isPinned) R.string.light_edit_pinned_badge else R.string.light_edit_unpinned_badge,
                        ),
                        tone = if (light.isPinned) TdsBadgeTone.Brand else TdsBadgeTone.Neutral,
                    )
                }

                TdsSubtleBox(
                    modifier = Modifier.fillMaxWidth(),
                    shape = TdsTheme.shapes.md,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.light_edit_entity_id_label),
                            style = TdsTheme.typography.t7.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                            color = TdsTheme.colors.inkMuted,
                        )
                        Text(
                            text = light.entityId,
                            style = TdsTheme.typography.t7.copy(
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = TdsTheme.colors.inkSecondary,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TdsButton(
                        text = stringResource(
                            if (isResetting) R.string.light_edit_resetting_server else R.string.light_edit_reset_server,
                        ),
                        onClick = {
                            if (isResetting) return@TdsButton
                            isResetting = true
                            coroutineScope.launch {
                                onResetFromServer().onSuccess { meta ->
                                    nameInput = meta.name
                                    areaInput = meta.area.orEmpty()
                                }
                                isResetting = false
                            }
                        },
                        enabled = !isResetting,
                        variant = TdsButtonVariant.Weak,
                        modifier = Modifier.weight(1f),
                    )
                    TdsButton(
                        text = stringResource(
                            if (light.isPinned) R.string.light_edit_unpin_cta else R.string.light_edit_pin_cta,
                        ),
                        onClick = { onTogglePin(!light.isPinned) },
                        variant = TdsButtonVariant.Weak,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        TdsButton(
            text = stringResource(R.string.action_save),
            onClick = { onSaveClick(nameInput, areaInput) },
            enabled = nameInput.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TdsTheme.spacing.screenHorizontal)
                .padding(top = 8.dp, bottom = 16.dp),
        )
    }
}

@TossFrontScreenPreview
@Composable
private fun LightEditPinnedPreview() {
    TdsTheme {
        LightEditScreen(
            light = WireframeSampleData.Entities.first(),
            knownAreas = listOf("거실", "서재"),
            onBackClick = {},
            onSaveClick = { _, _ -> },
            onResetFromServer = { Result.success(EntityDisplayMetadata("거실 조명", "거실")) },
            onTogglePin = {},
            applySystemBarPadding = false,
        )
    }
}

@TossFrontScreenPreview
@Composable
private fun LightEditUnpinnedPreview() {
    TdsTheme {
        LightEditScreen(
            light = WireframeSampleData.Entities.last().copy(isPinned = false),
            knownAreas = listOf("거실", "작업실", "베란다"),
            onBackClick = {},
            onSaveClick = { _, _ -> },
            onResetFromServer = { Result.success(EntityDisplayMetadata("식탁 펜던트", "주방")) },
            onTogglePin = {},
            applySystemBarPadding = false,
        )
    }
}

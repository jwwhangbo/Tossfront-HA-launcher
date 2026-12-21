package com.jwwhangbo.tossfront_custom_launcher.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwwhangbo.tossfront_custom_launcher.R
import com.jwwhangbo.tossfront_custom_launcher.core.log.LogLevel
import com.jwwhangbo.tossfront_custom_launcher.plugin.PluginDiagnosticEntry
import com.jwwhangbo.tossfront_custom_launcher.plugin.PluginRuntimeStatus
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.InMemoryPluginSecretStore
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginDescriptor
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginSecretStore
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginSettingItem
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.SelectOption
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.SingleSelectVariant
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.asString
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsBadgeTone
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsButton
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsButtonVariant
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsCard
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsFilterChip
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsListRow
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsStatusBadge
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsSubPageTopBar
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsSwitch
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsTextField
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TossFrontScreenPreview
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tabular
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tdsPressable
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DIAGNOSTIC_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
private val DISPLAY_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy.MM.dd", Locale.KOREAN)
private val DISPLAY_TIME_24_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.KOREAN)
private val DISPLAY_TIME_12_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("a h:mm", Locale.KOREAN)
private val ISO_TIME_MINUTE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
private val ISO_DATETIME_MINUTE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm", Locale.US)

/**
 * Host-owned Settings subpage for an individual plugin:
 * master Enable/Disable toggle, fault/diagnostic banner, declarative settings fields,
 * and "Reset Plugin Data" action.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PluginSettingsScreen(
    descriptor: PluginDescriptor,
    enabled: Boolean,
    status: PluginRuntimeStatus,
    schema: List<PluginSettingItem>,
    settingValues: Map<String, String>,
    secretStore: PluginSecretStore?,
    diagnostics: List<PluginDiagnosticEntry>,
    onBackClick: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onUpdateSetting: (key: String, value: String) -> Unit,
    onUpdateSecret: (key: String, value: String?) -> Unit,
    onNavigateDestination: (destination: String) -> Unit,
    onResetPluginData: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier,
    applySystemBarPadding: Boolean = true,
) {
    val displayName = descriptor.displayName.asString()
    val savedSnackbarText = stringResource(R.string.plugin_settings_saved_snackbar)
    val resetDoneText = stringResource(R.string.plugin_settings_reset_done)
    var showResetDialog by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TdsTheme.colors.canvas)
            .then(
                if (applySystemBarPadding) {
                    Modifier
                        .statusBarsPadding()
                        .navigationBarsPadding()
                } else {
                    Modifier
                },
            ),
    ) {
        TdsSubPageTopBar(
            title = displayName,
            subtitle = stringResource(R.string.plugin_settings_version_format, descriptor.version),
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
            // Master enable/disable card
            TdsCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(20.dp),
            ) {
                TdsListRow(
                    title = stringResource(R.string.plugin_settings_enable_title),
                    subtitle = stringResource(R.string.plugin_settings_enable_subtitle),
                    trailing = {
                        TdsSwitch(
                            checked = enabled && status !is PluginRuntimeStatus.Faulted,
                            onCheckedChange = onToggleEnabled,
                        )
                    },
                )
            }

            // Fault banner when tripped by circuit breaker
            if (status is PluginRuntimeStatus.Faulted) {
                PluginFaultCard(
                    fault = status,
                    onRetryClick = { onToggleEnabled(true) },
                )
            }

            // Collapsible recent diagnostics card (debug + release)
            if (diagnostics.isNotEmpty()) {
                PluginDiagnosticsCard(diagnostics = diagnostics)
            }

            // Declarative settings items
            if (schema.isNotEmpty()) {
                TdsCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(20.dp),
                ) {
                    schema.forEachIndexed { index, item ->
                        val previousIsHeader = index > 0 && schema[index - 1] is PluginSettingItem.SectionHeader
                        val showDivider = index > 0 && item !is PluginSettingItem.SectionHeader && !previousIsHeader

                        key(item.itemKey) {
                            when (item) {
                                is PluginSettingItem.SectionHeader -> {
                                    if (index > 0) {
                                        Spacer(modifier = Modifier.height(14.dp))
                                    }
                                    Text(
                                        text = item.title.asString(),
                                        style = TdsTheme.typography.t7.copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = TdsTheme.colors.inkMuted,
                                        modifier = Modifier.padding(bottom = 6.dp),
                                    )
                                }

                                is PluginSettingItem.Toggle -> {
                                    val checked = settingValues[item.key]?.toBooleanStrictOrNull() ?: item.defaultValue
                                    TdsListRow(
                                        title = item.title.asString(),
                                        subtitle = item.subtitle?.asString(),
                                        trailing = {
                                            TdsSwitch(
                                                checked = checked,
                                                onCheckedChange = { newVal ->
                                                    onUpdateSetting(item.key, newVal.toString())
                                                },
                                            )
                                        },
                                        showTopDivider = showDivider,
                                    )
                                }

                                is PluginSettingItem.TextInput -> {
                                    val persistedValue = settingValues[item.key] ?: item.defaultValue
                                    PluginTextInputRow(
                                        item = item,
                                        persistedValue = persistedValue,
                                        showTopDivider = showDivider,
                                        onCommit = { committed ->
                                            onUpdateSetting(item.key, committed)
                                            onShowSnackbar(savedSnackbarText)
                                        },
                                    )
                                }

                                is PluginSettingItem.SecretText -> {
                                    PluginSecretTextRow(
                                        item = item,
                                        secretStore = secretStore,
                                        showTopDivider = showDivider,
                                        onCommit = { newSecret ->
                                            onUpdateSecret(item.key, newSecret)
                                            onShowSnackbar(savedSnackbarText)
                                        },
                                    )
                                }

                                is PluginSettingItem.SingleSelect -> {
                                    val selectedValue = settingValues[item.key] ?: item.defaultValue
                                    PluginSingleSelectRow(
                                        item = item,
                                        selectedValue = selectedValue,
                                        showTopDivider = showDivider,
                                        onSelect = { value -> onUpdateSetting(item.key, value) },
                                    )
                                }

                                is PluginSettingItem.NavigationRow -> {
                                    TdsListRow(
                                        title = item.title.asString(),
                                        subtitle = item.subtitle?.asString(),
                                        trailing = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                val badge = item.badgeText?.asString()
                                                if (!badge.isNullOrBlank()) {
                                                    TdsStatusBadge(text = badge, tone = TdsBadgeTone.Brand)
                                                }
                                                Text(
                                                    text = "›",
                                                    style = TdsTheme.typography.t5,
                                                    color = TdsTheme.colors.inkMuted,
                                                )
                                            }
                                        },
                                        showTopDivider = showDivider,
                                        onClick = { onNavigateDestination(item.destination) },
                                    )
                                }

                                is PluginSettingItem.ActionRow -> {
                                    PluginActionRow(
                                        item = item,
                                        showTopDivider = showDivider,
                                        onShowSnackbar = onShowSnackbar,
                                    )
                                }

                                is PluginSettingItem.Date -> {
                                    val persistedValue = settingValues[item.key] ?: item.defaultValue
                                    PluginDateRow(
                                        item = item,
                                        persistedValue = persistedValue,
                                        showTopDivider = showDivider,
                                        onSelect = { isoDate -> onUpdateSetting(item.key, isoDate) },
                                    )
                                }

                                is PluginSettingItem.Time -> {
                                    val persistedValue = settingValues[item.key] ?: item.defaultValue
                                    PluginTimeRow(
                                        item = item,
                                        persistedValue = persistedValue,
                                        showTopDivider = showDivider,
                                        onSelect = { isoTime -> onUpdateSetting(item.key, isoTime) },
                                    )
                                }

                                is PluginSettingItem.DateTime -> {
                                    val persistedValue = settingValues[item.key] ?: item.defaultValue
                                    PluginDateTimeRow(
                                        item = item,
                                        persistedValue = persistedValue,
                                        showTopDivider = showDivider,
                                        onSelect = { isoDateTime -> onUpdateSetting(item.key, isoDateTime) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Reset plugin data card
            TdsCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(20.dp),
            ) {
                Text(
                    text = stringResource(R.string.plugin_settings_reset_group),
                    style = TdsTheme.typography.t7.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    color = TdsTheme.colors.inkMuted,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
                TdsListRow(
                    title = stringResource(R.string.plugin_settings_reset_title),
                    subtitle = stringResource(R.string.plugin_settings_reset_subtitle),
                    trailing = {
                        Text(
                            text = stringResource(R.string.plugin_settings_reset_action),
                            style = TdsTheme.typography.t7.copy(fontWeight = FontWeight.Bold),
                            color = TdsTheme.colors.red,
                        )
                    },
                    onClick = { showResetDialog = true },
                )
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.plugin_settings_reset_dialog_title),
                    style = TdsTheme.typography.t5,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.plugin_settings_reset_dialog_message, displayName),
                    style = TdsTheme.typography.t6,
                    color = TdsTheme.colors.inkSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        onResetPluginData()
                        onShowSnackbar(resetDoneText)
                    },
                ) {
                    Text(
                        text = stringResource(R.string.plugin_settings_reset_confirm),
                        style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
                        color = TdsTheme.colors.red,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        style = TdsTheme.typography.t6,
                        color = TdsTheme.colors.inkSecondary,
                    )
                }
            },
        )
    }
}

@Composable
private fun PluginFaultCard(
    fault: PluginRuntimeStatus.Faulted,
    onRetryClick: () -> Unit,
) {
    TdsCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(20.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(TdsTheme.colors.redSoft)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.plugin_settings_fault_title),
                        style = TdsTheme.typography.t7.copy(fontWeight = FontWeight.Bold),
                        color = TdsTheme.colors.red,
                    )
                    Text(
                        text = fault.lastError,
                        style = TdsTheme.typography.t7.copy(
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = TdsTheme.colors.red,
                    )
                }
            }
            TdsButton(
                text = stringResource(R.string.plugin_settings_fault_retry),
                onClick = onRetryClick,
                variant = TdsButtonVariant.BrandSoft,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PluginDiagnosticsCard(
    diagnostics: List<PluginDiagnosticEntry>,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }

    TdsCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(20.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(TdsTheme.shapes.sm)
                .tdsPressable(role = Role.Button, onClick = { expanded = !expanded }),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.plugin_settings_diagnostics_title_format, diagnostics.size),
                style = TdsTheme.typography.t7.copy(fontWeight = FontWeight.Bold).tabular(),
                color = TdsTheme.colors.inkSecondary,
            )
            Text(
                text = stringResource(
                    if (expanded) R.string.plugin_settings_diagnostics_collapse else R.string.plugin_settings_diagnostics_expand,
                ),
                style = TdsTheme.typography.t7.copy(fontWeight = FontWeight.SemiBold),
                color = TdsTheme.colors.brand,
            )
        }

        if (expanded) {
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(TdsTheme.colors.surfaceSubtle)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                diagnostics.asReversed().forEach { entry ->
                    val time = remember(entry.timestampEpochMs) {
                        Instant.ofEpochMilli(entry.timestampEpochMs)
                            .atZone(ZoneId.systemDefault())
                            .format(DIAGNOSTIC_TIME_FORMATTER)
                    }
                    val color = if (entry.level == LogLevel.ERROR) TdsTheme.colors.red else TdsTheme.colors.orange
                    Text(
                        text = "[$time ${entry.level.name}] ${entry.tag}: ${entry.message}",
                        style = TdsTheme.typography.t7.copy(
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            fontFamily = FontFamily.Monospace,
                        ).tabular(),
                        color = color,
                    )
                }
            }
        }
    }
}

@Composable
private fun PluginTextInputRow(
    item: PluginSettingItem.TextInput,
    persistedValue: String,
    showTopDivider: Boolean,
    onCommit: (String) -> Unit,
) {
    var draft by remember(item.key, persistedValue) { mutableStateOf(persistedValue) }
    var errorMessage by remember(item.key) { mutableStateOf<String?>(null) }

    fun submit() {
        val validationError = item.validate(draft)
        errorMessage = validationError
        if (validationError == null) {
            onCommit(draft)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (showTopDivider) 14.dp else 6.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (showTopDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(TdsTheme.colors.divider),
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
        Text(
            text = item.title.asString(),
            style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.SemiBold),
            color = TdsTheme.colors.inkPrimary,
        )
        val subtitle = item.subtitle?.asString()
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = TdsTheme.typography.t7,
                color = TdsTheme.colors.inkMuted,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TdsTextField(
                value = draft,
                onValueChange = {
                    draft = it
                    if (errorMessage != null) errorMessage = null
                },
                placeholder = item.placeholder.asString(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.weight(1f),
            )
            TdsButton(
                text = stringResource(R.string.plugin_settings_save),
                onClick = { submit() },
                variant = TdsButtonVariant.BrandSoft,
                enabled = draft != persistedValue,
            )
        }
        if (errorMessage != null) {
            Text(
                text = errorMessage.orEmpty(),
                style = TdsTheme.typography.t7.copy(fontSize = 12.sp),
                color = TdsTheme.colors.red,
            )
        }
    }
}

@Composable
private fun PluginSecretTextRow(
    item: PluginSettingItem.SecretText,
    secretStore: PluginSecretStore?,
    showTopDivider: Boolean,
    onCommit: (String?) -> Unit,
) {
    val hasSecret by remember(secretStore, item.key) {
        secretStore?.hasSecretFlow(item.key)
    }?.collectAsState(initial = false) ?: remember { mutableStateOf(false) }

    var draft by remember(item.key) { mutableStateOf("") }
    var revealed by remember(item.key) { mutableStateOf(false) }
    var errorMessage by remember(item.key) { mutableStateOf<String?>(null) }

    LaunchedEffect(secretStore, item.key, hasSecret) {
        if (secretStore != null && hasSecret && draft.isEmpty()) {
            draft = secretStore.getSecret(item.key).orEmpty()
        } else if (!hasSecret) {
            draft = ""
        }
    }

    fun submit() {
        val validationError = item.validate(draft)
        errorMessage = validationError
        if (validationError == null) {
            onCommit(draft.takeIf { it.isNotBlank() })
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (showTopDivider) 14.dp else 6.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (showTopDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(TdsTheme.colors.divider),
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = item.title.asString(),
                style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.SemiBold),
                color = TdsTheme.colors.inkPrimary,
                modifier = Modifier.weight(1f),
            )
            TdsStatusBadge(
                text = stringResource(
                    if (hasSecret) R.string.plugin_settings_secret_saved else R.string.plugin_settings_secret_unset,
                ),
                tone = if (hasSecret) TdsBadgeTone.Good else TdsBadgeTone.Neutral,
            )
        }
        val subtitle = item.subtitle?.asString()
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = TdsTheme.typography.t7,
                color = TdsTheme.colors.inkMuted,
            )
        }
        TdsTextField(
            value = draft,
            onValueChange = {
                draft = it
                if (errorMessage != null) errorMessage = null
            },
            placeholder = item.placeholder.asString(),
            monospace = true,
            visualTransformation = if (revealed) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TdsButton(
                text = stringResource(
                    if (revealed) R.string.plugin_settings_secret_hide else R.string.plugin_settings_secret_show,
                ),
                onClick = { revealed = !revealed },
                variant = TdsButtonVariant.Weak,
                modifier = Modifier.weight(1f),
            )
            if (hasSecret || draft.isNotEmpty()) {
                TdsButton(
                    text = stringResource(R.string.plugin_settings_secret_clear),
                    onClick = {
                        draft = ""
                        errorMessage = null
                        onCommit(null)
                    },
                    variant = TdsButtonVariant.Weak,
                    modifier = Modifier.weight(1f),
                )
            }
            TdsButton(
                text = stringResource(R.string.plugin_settings_save),
                onClick = { submit() },
                variant = TdsButtonVariant.BrandSoft,
                modifier = Modifier.weight(1f),
            )
        }
        if (errorMessage != null) {
            Text(
                text = errorMessage.orEmpty(),
                style = TdsTheme.typography.t7.copy(fontSize = 12.sp),
                color = TdsTheme.colors.red,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PluginSingleSelectRow(
    item: PluginSettingItem.SingleSelect,
    selectedValue: String,
    showTopDivider: Boolean,
    onSelect: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        if (showTopDivider) {
            HorizontalDivider(thickness = 1.dp, color = TdsTheme.colors.divider)
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (item.variant) {
                SingleSelectVariant.Dropdown -> PluginSelectDropdown(item, selectedValue, onSelect)
                SingleSelectVariant.Pill -> {
                    SelectHeading(item)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item.options.forEach { option ->
                            TdsFilterChip(
                                text = option.label.asString(),
                                selected = option.value == selectedValue,
                                useSoftSelection = true,
                                onClick = { onSelect(option.value) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectHeading(item: PluginSettingItem.SingleSelect, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = item.title.asString(),
            style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.SemiBold),
            color = TdsTheme.colors.inkPrimary,
        )
        val subtitle = item.subtitle?.asString()
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = TdsTheme.typography.t7,
                color = TdsTheme.colors.inkMuted,
            )
        }
    }
}

@Composable
private fun PluginSelectDropdown(
    item: PluginSettingItem.SingleSelect,
    selectedValue: String,
    onSelect: (String) -> Unit,
) {
    val current = item.options.firstOrNull { it.value == selectedValue }
        ?: item.options.firstOrNull { it.value == item.defaultValue }
    val placeholder = stringResource(R.string.plugin_settings_select_placeholder)
    val labels = item.options.map { it.label.asString() }
    val title = item.title.asString()
    val style = TdsTheme.typography.t6
    val measurer = rememberTextMeasurer()
    // Size for every choice so changing the selection never moves the control.
    val (titlePx, widestOptionPx) = remember(measurer, title, labels, style, current == null, placeholder) {
        val titleWidth = measurer.measure(title, style.copy(fontWeight = FontWeight.SemiBold)).size.width
        val choices = if (current == null) labels + placeholder else labels
        titleWidth to choices.maxOf { measurer.measure(it, style).size.width }
    }
    val density = LocalDensity.current
    val titleWidth = with(density) { titlePx.toDp() }
    // Two 16dp insets, an 8dp gap and the 24dp chevron.
    val fieldWidth = maxOf(112.dp, with(density) { widestOptionPx.toDp() } + 64.dp)
    val gap = 16.dp

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (titleWidth + gap + fieldWidth <= maxWidth && labels.none { '\n' in it }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(gap),
            ) {
                SelectHeading(item, Modifier.weight(1f))
                SelectMenu(item, current, onSelect, Modifier.width(fieldWidth))
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectHeading(item)
                SelectMenu(item, current, onSelect, Modifier.fillMaxWidth())
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectMenu(
    item: PluginSettingItem.SingleSelect,
    current: SelectOption?,
    onSelect: (String) -> Unit,
    modifier: Modifier,
) {
    val enabled = item.options.isNotEmpty()
    var expanded by remember(item.key, enabled) { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        modifier = modifier,
        expanded = expanded,
        onExpandedChange = { expanded = it },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = enabled)
                .semantics(mergeDescendants = true) { if (!enabled) disabled() }
                .background(TdsTheme.colors.surfaceSubtle, TdsTheme.shapes.md)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = current?.label?.asString() ?: stringResource(R.string.plugin_settings_select_placeholder),
                modifier = Modifier.weight(1f),
                style = TdsTheme.typography.t6,
                color = if (current == null) TdsTheme.colors.inkMuted else TdsTheme.colors.inkPrimary,
            )
            ExposedDropdownMenuDefaults.TrailingIcon(expanded)
        }
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = TdsTheme.shapes.md,
            containerColor = TdsTheme.colors.surfaceElevated,
        ) {
            item.options.forEach { option ->
                val isCurrent = option == current
                DropdownMenuItem(
                    modifier = Modifier.semantics { selected = isCurrent },
                    text = {
                        Text(
                            text = option.label.asString(),
                            style = TdsTheme.typography.t6,
                            color = if (isCurrent) TdsTheme.colors.brand else TdsTheme.colors.inkPrimary,
                        )
                    },
                    trailingIcon = if (isCurrent) {
                        { Text("✓", color = TdsTheme.colors.brand) }
                    } else null,
                    onClick = {
                        expanded = false
                        onSelect(option.value)
                    },
                )
            }
        }
    }
}

@Composable
private fun PluginActionRow(
    item: PluginSettingItem.ActionRow,
    showTopDivider: Boolean,
    onShowSnackbar: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var running by remember(item.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (showTopDivider) 14.dp else 6.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (showTopDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(TdsTheme.colors.divider),
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
        Text(
            text = item.title.asString(),
            style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.SemiBold),
            color = TdsTheme.colors.inkPrimary,
        )
        val subtitle = item.subtitle?.asString()
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = TdsTheme.typography.t7,
                color = TdsTheme.colors.inkMuted,
            )
        }
        TdsButton(
            text = if (running) {
                stringResource(R.string.plugin_settings_action_running)
            } else {
                item.actionLabel.asString()
            },
            onClick = {
                if (running) return@TdsButton
                running = true
                scope.launch {
                    val result = runCatching { item.onTrigger() }.getOrElse { Result.failure(it) }
                    running = false
                    val message = result.fold(
                        onSuccess = { it },
                        onFailure = { it.message ?: it::class.java.simpleName },
                    )
                    if (message.isNotBlank()) {
                        onShowSnackbar(message)
                    }
                }
            },
            variant = TdsButtonVariant.BrandSoft,
            enabled = !running,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PluginDateRow(
    item: PluginSettingItem.Date,
    persistedValue: String,
    showTopDivider: Boolean,
    onSelect: (String) -> Unit,
) {
    val parsedDate = remember(persistedValue) {
        persistedValue.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    }
    var showPicker by rememberSaveable(item.key) { mutableStateOf(false) }

    val fallbackLabel = item.placeholder.asString().ifBlank { stringResource(R.string.plugin_settings_picker_unset) }
    val displayValue = parsedDate?.format(DISPLAY_DATE_FORMATTER) ?: fallbackLabel

    TdsListRow(
        title = item.title.asString(),
        subtitle = item.subtitle?.asString(),
        trailing = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = displayValue,
                    style = TdsTheme.typography.t7.copy(fontWeight = FontWeight.SemiBold).tabular(),
                    color = if (parsedDate != null) TdsTheme.colors.brand else TdsTheme.colors.inkMuted,
                )
                Text(
                    text = "›",
                    style = TdsTheme.typography.t5,
                    color = TdsTheme.colors.inkMuted,
                )
            }
        },
        showTopDivider = showTopDivider,
        onClick = { showPicker = true },
    )

    if (showPicker) {
        val initialMillis = remember(parsedDate) {
            (parsedDate ?: LocalDate.now())
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedMillis = datePickerState.selectedDateMillis
                        if (selectedMillis != null) {
                            val selectedDate = Instant.ofEpochMilli(selectedMillis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            onSelect(selectedDate.toString())
                        }
                        showPicker = false
                    },
                ) {
                    Text(
                        text = stringResource(R.string.plugin_settings_picker_confirm),
                        style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
                        color = TdsTheme.colors.brand,
                    )
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (parsedDate != null) {
                        TextButton(
                            onClick = {
                                onSelect("")
                                showPicker = false
                            },
                        ) {
                            Text(
                                text = stringResource(R.string.plugin_settings_secret_clear),
                                style = TdsTheme.typography.t6,
                                color = TdsTheme.colors.red,
                            )
                        }
                    }
                    TextButton(onClick = { showPicker = false }) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            style = TdsTheme.typography.t6,
                            color = TdsTheme.colors.inkSecondary,
                        )
                    }
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PluginTimeRow(
    item: PluginSettingItem.Time,
    persistedValue: String,
    showTopDivider: Boolean,
    onSelect: (String) -> Unit,
) {
    val parsedTime = remember(persistedValue) {
        persistedValue.takeIf { it.isNotBlank() }?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
    }
    var showPicker by rememberSaveable(item.key) { mutableStateOf(false) }

    val fallbackLabel = item.placeholder.asString().ifBlank { stringResource(R.string.plugin_settings_picker_unset) }
    val displayValue = parsedTime?.format(
        if (item.is24Hour) DISPLAY_TIME_24_FORMATTER else DISPLAY_TIME_12_FORMATTER,
    ) ?: fallbackLabel

    TdsListRow(
        title = item.title.asString(),
        subtitle = item.subtitle?.asString(),
        trailing = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = displayValue,
                    style = TdsTheme.typography.t7.copy(fontWeight = FontWeight.SemiBold).tabular(),
                    color = if (parsedTime != null) TdsTheme.colors.brand else TdsTheme.colors.inkMuted,
                )
                Text(
                    text = "›",
                    style = TdsTheme.typography.t5,
                    color = TdsTheme.colors.inkMuted,
                )
            }
        },
        showTopDivider = showTopDivider,
        onClick = { showPicker = true },
    )

    if (showPicker) {
        val initialTime = parsedTime ?: LocalTime.now()
        val timePickerState = rememberTimePickerState(
            initialHour = initialTime.hour,
            initialMinute = initialTime.minute,
            is24Hour = item.is24Hour,
        )

        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = {
                Text(
                    text = item.title.asString(),
                    style = TdsTheme.typography.t5,
                )
            },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selected = LocalTime.of(timePickerState.hour, timePickerState.minute)
                        onSelect(selected.format(ISO_TIME_MINUTE_FORMATTER))
                        showPicker = false
                    },
                ) {
                    Text(
                        text = stringResource(R.string.plugin_settings_picker_confirm),
                        style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
                        color = TdsTheme.colors.brand,
                    )
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (parsedTime != null) {
                        TextButton(
                            onClick = {
                                onSelect("")
                                showPicker = false
                            },
                        ) {
                            Text(
                                text = stringResource(R.string.plugin_settings_secret_clear),
                                style = TdsTheme.typography.t6,
                                color = TdsTheme.colors.red,
                            )
                        }
                    }
                    TextButton(onClick = { showPicker = false }) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            style = TdsTheme.typography.t6,
                            color = TdsTheme.colors.inkSecondary,
                        )
                    }
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PluginDateTimeRow(
    item: PluginSettingItem.DateTime,
    persistedValue: String,
    showTopDivider: Boolean,
    onSelect: (String) -> Unit,
) {
    val parsedDateTime = remember(persistedValue) {
        persistedValue.takeIf { it.isNotBlank() }?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
    }
    // 0 = closed, 1 = date step, 2 = time step
    var pickerStep by rememberSaveable(item.key) { mutableStateOf(0) }
    var pendingDateIso by rememberSaveable(item.key) { mutableStateOf("") }

    val fallbackLabel = item.placeholder.asString().ifBlank { stringResource(R.string.plugin_settings_picker_unset) }
    val displayValue = parsedDateTime?.let { dt ->
        val datePart = dt.toLocalDate().format(DISPLAY_DATE_FORMATTER)
        val timePart = dt.toLocalTime().format(
            if (item.is24Hour) DISPLAY_TIME_24_FORMATTER else DISPLAY_TIME_12_FORMATTER,
        )
        "$datePart $timePart"
    } ?: fallbackLabel

    TdsListRow(
        title = item.title.asString(),
        subtitle = item.subtitle?.asString(),
        trailing = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = displayValue,
                    style = TdsTheme.typography.t7.copy(fontWeight = FontWeight.SemiBold).tabular(),
                    color = if (parsedDateTime != null) TdsTheme.colors.brand else TdsTheme.colors.inkMuted,
                )
                Text(
                    text = "›",
                    style = TdsTheme.typography.t5,
                    color = TdsTheme.colors.inkMuted,
                )
            }
        },
        showTopDivider = showTopDivider,
        onClick = {
            pendingDateIso = (parsedDateTime?.toLocalDate() ?: LocalDate.now()).toString()
            pickerStep = 1
        },
    )

    if (pickerStep == 1) {
        val seedDate = remember(pendingDateIso, parsedDateTime) {
            runCatching { LocalDate.parse(pendingDateIso) }.getOrNull()
                ?: parsedDateTime?.toLocalDate()
                ?: LocalDate.now()
        }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = seedDate
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli(),
        )

        DatePickerDialog(
            onDismissRequest = { pickerStep = 0 },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedMillis = datePickerState.selectedDateMillis
                        val selectedDate = if (selectedMillis != null) {
                            Instant.ofEpochMilli(selectedMillis).atZone(ZoneOffset.UTC).toLocalDate()
                        } else {
                            seedDate
                        }
                        pendingDateIso = selectedDate.toString()
                        pickerStep = 2
                    },
                ) {
                    Text(
                        text = stringResource(R.string.plugin_settings_picker_next),
                        style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
                        color = TdsTheme.colors.brand,
                    )
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (parsedDateTime != null) {
                        TextButton(
                            onClick = {
                                onSelect("")
                                pickerStep = 0
                            },
                        ) {
                            Text(
                                text = stringResource(R.string.plugin_settings_secret_clear),
                                style = TdsTheme.typography.t6,
                                color = TdsTheme.colors.red,
                            )
                        }
                    }
                    TextButton(onClick = { pickerStep = 0 }) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            style = TdsTheme.typography.t6,
                            color = TdsTheme.colors.inkSecondary,
                        )
                    }
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (pickerStep == 2) {
        val initialTime = parsedDateTime?.toLocalTime() ?: LocalTime.now()
        val timePickerState = rememberTimePickerState(
            initialHour = initialTime.hour,
            initialMinute = initialTime.minute,
            is24Hour = item.is24Hour,
        )
        val chosenDate = remember(pendingDateIso) {
            runCatching { LocalDate.parse(pendingDateIso) }.getOrElse { LocalDate.now() }
        }

        AlertDialog(
            onDismissRequest = { pickerStep = 0 },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.plugin_settings_picker_time_title),
                        style = TdsTheme.typography.t5,
                    )
                    Text(
                        text = chosenDate.format(DISPLAY_DATE_FORMATTER),
                        style = TdsTheme.typography.t7.tabular(),
                        color = TdsTheme.colors.inkMuted,
                    )
                }
            },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedDateTime = LocalDateTime.of(
                            chosenDate,
                            LocalTime.of(timePickerState.hour, timePickerState.minute),
                        )
                        onSelect(selectedDateTime.format(ISO_DATETIME_MINUTE_FORMATTER))
                        pickerStep = 0
                    },
                ) {
                    Text(
                        text = stringResource(R.string.plugin_settings_picker_confirm),
                        style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
                        color = TdsTheme.colors.brand,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pickerStep = 1 }) {
                    Text(
                        text = stringResource(R.string.action_previous),
                        style = TdsTheme.typography.t6,
                        color = TdsTheme.colors.inkSecondary,
                    )
                }
            },
        )
    }
}

@TossFrontScreenPreview
@Composable
private fun StackedDropdownPreview() {
    TdsTheme {
        TdsCard(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            contentPadding = PaddingValues(20.dp),
        ) {
            val item = PluginSettingItem.SingleSelect(
                key = "arrival_display",
                title = "도착 정보 표시 방식",
                options = listOf(
                    SelectOption("remaining", "남은 시간만 표시"),
                    SelectOption("both", "남은 시간과 도착 예정 시각 함께 표시"),
                ),
                defaultValue = "both",
                variant = SingleSelectVariant.Dropdown,
            )
            PluginSingleSelectRow(
                item = item,
                selectedValue = item.defaultValue,
                showTopDivider = false,
                onSelect = {},
            )
        }
    }
}

@TossFrontScreenPreview
@Composable
private fun PluginSettingsScreenPreview() {
    TdsTheme {
        PluginSettingsScreen(
            descriptor = PluginDescriptor(
                id = "public_transit_times",
                displayName = "대중교통 도착 정보",
                description = "즐겨찾는 지하철역 · 버스 정류장의 실시간 도착 정보를 표시해요",
                version = "0.1.0",
                iconEmoji = "🚌",
            ),
            enabled = true,
            status = PluginRuntimeStatus.Active,
            schema = listOf(
                PluginSettingItem.SectionHeader(id = "api", title = "API 및 갱신"),
                PluginSettingItem.SecretText(
                    key = "transit_api_key",
                    title = "공공데이터 API 키",
                    subtitle = "암호화되어 기기에만 저장돼요",
                    placeholder = "API 키를 입력해 주세요",
                ),
                PluginSettingItem.SingleSelect(
                    key = "refresh_interval_sec",
                    title = "새로고침 주기",
                    options = listOf(
                        SelectOption("30", "30초마다"),
                        SelectOption("60", "60초마다"),
                    ),
                    defaultValue = "30",
                ),
                PluginSettingItem.SingleSelect(
                    key = "arrival_count",
                    title = "표시할 도착 정보 수",
                    options = listOf(
                        SelectOption("1", "1개"),
                        SelectOption("2", "2개"),
                        SelectOption("3", "3개"),
                    ),
                    defaultValue = "2",
                    variant = SingleSelectVariant.Dropdown,
                ),
                PluginSettingItem.Toggle(
                    key = "show_subway",
                    title = "지하철 표시",
                    defaultValue = true,
                ),
                PluginSettingItem.Date(
                    key = "start_date",
                    title = "기준 날짜",
                    defaultValue = "2026-12-18",
                ),
                PluginSettingItem.Time(
                    key = "morning_brief_time",
                    title = "출근 브리핑 시간",
                    defaultValue = "08:30",
                ),
                PluginSettingItem.DateTime(
                    key = "next_reminder",
                    title = "예약 일시",
                    defaultValue = "2026-12-18T09:00",
                ),
                PluginSettingItem.NavigationRow(
                    id = "manage_stops",
                    title = "즐겨찾는 역 · 정류장 관리",
                    subtitle = "2개 등록됨",
                    destination = "stops",
                ),
            ),
            settingValues = mapOf(
                "refresh_interval_sec" to "30",
                "show_subway" to "true",
                "start_date" to "2026-12-18",
                "morning_brief_time" to "08:30",
                "next_reminder" to "2026-12-18T09:00",
            ),
            secretStore = remember { InMemoryPluginSecretStore(mapOf("transit_api_key" to "sample-key")) },
            diagnostics = emptyList(),
            onBackClick = {},
            onToggleEnabled = {},
            onUpdateSetting = { _, _ -> },
            onUpdateSecret = { _, _ -> },
            onNavigateDestination = {},
            onResetPluginData = {},
            onShowSnackbar = {},
            applySystemBarPadding = false,
        )
    }
}

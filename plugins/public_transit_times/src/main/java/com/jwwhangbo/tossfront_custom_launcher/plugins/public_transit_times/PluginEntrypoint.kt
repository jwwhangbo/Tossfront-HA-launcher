package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwwhangbo.tossfront_custom_launcher.core.log.d
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.FakePluginHostContext
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.LauncherPlugin
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginDescriptor
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginHostContext
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginSettingItem
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginUiContext
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.SelectOption
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsBadgeTone
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsButton
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsButtonVariant
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsCard
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsEmoji
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIconAsset
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIconContainer
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsPluginScaffold
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsSectionHeader
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsTextField
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TossFrontScreenPreview
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Minimal drop-in skeleton plugin validating the end-to-end plugin system:
 * compile-time discovery, @StringRes descriptors/settings, SecretText, isHomeInteractive polling,
 * HomeSection rendering, and a 2-step plugin-owned FullScreenContent stack with TdsPluginScaffold.
 */
class PluginEntrypoint : LauncherPlugin {

    override val descriptor: PluginDescriptor = PluginDescriptor(
        id = PLUGIN_ID,
        displayNameRes = R.string.public_transit_times_name,
        descriptionRes = R.string.public_transit_times_description,
        version = "0.1.0",
        iconEmoji = "🚌",
        defaultEnabled = true,
        order = 10,
    )

    private var hostContext: PluginHostContext? = null

    private val _isPollingActive = MutableStateFlow(false)
    val isPollingActive: StateFlow<Boolean> = _isPollingActive.asStateFlow()

    override fun initialize(hostContext: PluginHostContext) {
        this.hostContext = hostContext
    }

    override fun onStart(pluginScope: CoroutineScope) {
        val context = hostContext ?: return
        pluginScope.launch {
            context.isHomeInteractive.collect { interactive ->
                _isPollingActive.value = interactive
                context.logger.d(TAG, "Home interactive state changed: $interactive")
            }
        }
    }

    override fun onStop() {
        _isPollingActive.value = false
    }

    override fun onResetData() {
        _isPollingActive.value = false
    }

    override fun settingsSchema(): List<PluginSettingItem> = listOf(
        PluginSettingItem.SectionHeader(
            id = "api",
            titleRes = R.string.public_transit_times_section_api,
        ),
        PluginSettingItem.SecretText(
            key = KEY_API_KEY,
            titleRes = R.string.public_transit_times_setting_api_key,
            subtitleRes = R.string.public_transit_times_setting_api_key_subtitle,
            placeholderRes = R.string.public_transit_times_setting_api_key_placeholder,
        ),
        PluginSettingItem.SingleSelect(
            key = KEY_REFRESH_INTERVAL_SEC,
            titleRes = R.string.public_transit_times_setting_interval,
            options = listOf(
                SelectOption("30", R.string.public_transit_times_interval_30s),
                SelectOption("60", R.string.public_transit_times_interval_60s),
            ),
            defaultValue = DEFAULT_REFRESH_INTERVAL_SEC,
        ),
        PluginSettingItem.SectionHeader(
            id = "display",
            titleRes = R.string.public_transit_times_section_display,
        ),
        PluginSettingItem.Toggle(
            key = KEY_SHOW_SUBWAY,
            titleRes = R.string.public_transit_times_setting_show_subway,
            defaultValue = true,
        ),
        PluginSettingItem.Toggle(
            key = KEY_SHOW_BUS,
            titleRes = R.string.public_transit_times_setting_show_bus,
            defaultValue = true,
        ),
        PluginSettingItem.NavigationRow(
            id = "manage_stops",
            titleRes = R.string.public_transit_times_setting_manage_stops,
            subtitleRes = R.string.public_transit_times_setting_manage_stops_subtitle,
            destination = DEST_STOPS,
        ),
    )

    @Composable
    override fun HomeSection(uiContext: PluginUiContext) {
        val context = hostContext
        val hasApiKey by remember(context) {
            context?.secretStore?.hasSecretFlow(KEY_API_KEY)
        }?.collectAsState(initial = false) ?: remember { mutableStateOf(false) }

        val refreshInterval by remember(context) {
            context?.settingsValues?.stringFlow(KEY_REFRESH_INTERVAL_SEC, DEFAULT_REFRESH_INTERVAL_SEC)
        }?.collectAsState(initial = DEFAULT_REFRESH_INTERVAL_SEC)
            ?: remember { mutableStateOf(DEFAULT_REFRESH_INTERVAL_SEC) }

        Column(verticalArrangement = Arrangement.spacedBy(TdsTheme.spacing.s3)) {
            TdsSectionHeader(
                title = stringResource(R.string.public_transit_times_name),
                badgeText = stringResource(
                    if (hasApiKey) {
                        R.string.public_transit_times_home_badge_ready
                    } else {
                        R.string.public_transit_times_home_badge_setup
                    },
                ),
                badgeTone = if (hasApiKey) TdsBadgeTone.Good else TdsBadgeTone.Warning,
            )

            TdsCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(20.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TdsIconContainer(
                        size = 48.dp,
                        cornerRadius = 16.dp,
                        active = hasApiKey,
                    ) {
                        TdsEmoji(emoji = "🚌", size = 24.sp)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(
                                if (hasApiKey) {
                                    R.string.public_transit_times_home_ready_title
                                } else {
                                    R.string.public_transit_times_home_empty_title
                                },
                            ),
                            style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
                            color = TdsTheme.colors.inkPrimary,
                        )
                        Text(
                            text = if (hasApiKey) {
                                stringResource(
                                    R.string.public_transit_times_home_ready_subtitle,
                                    refreshInterval,
                                )
                            } else {
                                stringResource(R.string.public_transit_times_home_empty_subtitle)
                            },
                            style = TdsTheme.typography.t7,
                            color = TdsTheme.colors.inkMuted,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TdsButton(
                        text = stringResource(R.string.public_transit_times_home_cta_manage_stops),
                        onClick = { uiContext.openFullScreen(DEST_STOPS) },
                        variant = TdsButtonVariant.BrandSoft,
                        modifier = Modifier.weight(1f),
                    )
                    TdsButton(
                        text = stringResource(R.string.public_transit_times_home_cta_settings),
                        onClick = uiContext.openPluginSettings,
                        variant = TdsButtonVariant.Weak,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    @Composable
    override fun FullScreenContent(
        initialDestination: String,
        uiContext: PluginUiContext,
        onExit: () -> Unit,
    ) {
        val startRoute = initialDestination.ifBlank { DEST_STOPS }
        val backStack = remember(startRoute) { mutableStateListOf(startRoute) }

        fun popOrExit() {
            if (backStack.size > 1) {
                backStack.removeAt(backStack.lastIndex)
            } else {
                onExit()
            }
        }

        when (backStack.lastOrNull()) {
            DEST_ADD_STOP -> {
                var query by remember { mutableStateOf("") }
                TdsPluginScaffold(
                    title = stringResource(R.string.public_transit_times_add_stop_title),
                    subtitle = stringResource(R.string.public_transit_times_add_stop_subtitle),
                    onBackClick = ::popOrExit,
                    applySystemBarPadding = uiContext.applySystemBarPadding,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = TdsTheme.spacing.screenHorizontal),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        TdsTextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = stringResource(R.string.public_transit_times_add_stop_placeholder),
                            leadingIcon = TdsIconAsset.Search,
                            containerColor = TdsTheme.colors.surface,
                            showBorder = false,
                        )
                        TdsCard(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(20.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.public_transit_times_add_stop_description),
                                style = TdsTheme.typography.t7,
                                color = TdsTheme.colors.inkMuted,
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            TdsButton(
                                text = stringResource(R.string.public_transit_times_add_stop_back_cta),
                                onClick = ::popOrExit,
                                variant = TdsButtonVariant.Weak,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            else -> {
                TdsPluginScaffold(
                    title = stringResource(R.string.public_transit_times_stops_title),
                    subtitle = stringResource(R.string.public_transit_times_stops_subtitle),
                    onBackClick = ::popOrExit,
                    applySystemBarPadding = uiContext.applySystemBarPadding,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = TdsTheme.spacing.screenHorizontal),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        TdsCard(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(20.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.public_transit_times_stops_empty_title),
                                style = TdsTheme.typography.t6.copy(fontWeight = FontWeight.Bold),
                                color = TdsTheme.colors.inkPrimary,
                            )
                            Text(
                                text = stringResource(R.string.public_transit_times_stops_empty_subtitle),
                                style = TdsTheme.typography.t7,
                                color = TdsTheme.colors.inkMuted,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            TdsButton(
                                text = stringResource(R.string.public_transit_times_stops_add_cta),
                                onClick = { backStack.add(DEST_ADD_STOP) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val PLUGIN_ID = "public_transit_times"
        const val KEY_API_KEY = "transit_api_key"
        const val KEY_REFRESH_INTERVAL_SEC = "refresh_interval_sec"
        const val KEY_SHOW_SUBWAY = "show_subway"
        const val KEY_SHOW_BUS = "show_bus"
        const val DEFAULT_REFRESH_INTERVAL_SEC = "30"
        const val DEST_STOPS = "stops"
        const val DEST_ADD_STOP = "add_stop"
        private const val TAG = "PublicTransitTimes"
    }
}

@TossFrontScreenPreview
@Composable
private fun PublicTransitHomeSectionPreview() {
    val plugin = remember {
        PluginEntrypoint().apply {
            initialize(FakePluginHostContext(pluginId = PluginEntrypoint.PLUGIN_ID))
        }
    }
    TdsTheme {
        Column(
            modifier = Modifier
                .background(TdsTheme.colors.canvas)
                .padding(16.dp),
        ) {
            plugin.HomeSection(uiContext = PluginUiContext(applySystemBarPadding = false))
        }
    }
}

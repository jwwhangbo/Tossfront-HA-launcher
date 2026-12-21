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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Clock
import java.time.ZoneId
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.FakePluginHostContext
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.LauncherPlugin
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginDescriptor
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginHostContext
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginSettingItem
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginUiContext
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.SelectOption
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.SingleSelectVariant
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsBadgeTone
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsButton
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsButtonVariant
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsCard
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsEmoji
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIconContainer
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsPluginScaffold
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsSectionHeader
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TossFrontScreenPreview
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import com.jwwhangbo.tossfront_custom_launcher.core.log.w
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class PluginEntrypoint internal constructor(private val initialKey: String) : LauncherPlugin {
    constructor() : this(BuildConfig.TRANSIT_API_KEY)

    override val descriptor: PluginDescriptor = PluginDescriptor(
        id = PLUGIN_ID,
        displayNameRes = R.string.public_transit_times_name,
        descriptionRes = R.string.public_transit_times_description,
        version = "0.1.2",
        iconEmoji = "🚌",
        defaultEnabled = true,
        order = 10,
    )

    private var hostContext: PluginHostContext? = null

    private var service: DefaultBusArrivalService? = null
    internal val busService: BusArrivalService? get() = service

    override fun initialize(hostContext: PluginHostContext) {
        this.hostContext = hostContext
        service = DefaultBusArrivalService(hostContext, TransitStores(hostContext), Clock.system(ZoneId.of("Asia/Seoul")))
    }

    private var resetRequested = false

    override fun onStart(pluginScope: CoroutineScope) {
        val host = hostContext ?: return
        service?.start(pluginScope)
        if (initialKey.isBlank()) return
        pluginScope.launch {
            try {
                val initialized = host.dataStore("api_key_initialized.json", KeyInitializedSerializer)
                initialized.updateData { done ->
                    if (!done && !resetRequested && host.secretStore.getSecret(KEY_API_KEY) == null) {
                        host.secretStore.putSecret(KEY_API_KEY, initialKey)
                    }
                    true
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                host.logger.w(TAG, "Could not initialize the transit API key")
            }
        }
    }
    override fun onStop() { service?.stop() }
    override fun onResetData() {
        resetRequested = true
        service?.reset()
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
                SelectOption("15", R.string.public_transit_times_interval_15s),
                SelectOption("30", R.string.public_transit_times_interval_30s),
                SelectOption("60", R.string.public_transit_times_interval_60s),
                SelectOption("180", R.string.public_transit_times_interval_180s),
                SelectOption("300", R.string.public_transit_times_interval_300s),
            ),
            defaultValue = DEFAULT_REFRESH_INTERVAL_SEC,
            variant = SingleSelectVariant.Dropdown,
        ),
        PluginSettingItem.SectionHeader(id = "history", titleRes = R.string.public_transit_times_section_history),
        PluginSettingItem.Toggle(
            key = KEY_BACKGROUND_ENABLED,
            titleRes = R.string.public_transit_times_setting_background,
            subtitleRes = R.string.public_transit_times_background_hint,
            defaultValue = true,
        ),
        PluginSettingItem.Time(
            key = KEY_ACTIVE_START,
            titleRes = R.string.public_transit_times_setting_start,
            subtitleRes = R.string.public_transit_times_start_hint,
            defaultValue = "06:00",
            is24Hour = true,
        ),
        PluginSettingItem.Time(
            key = KEY_ACTIVE_END,
            titleRes = R.string.public_transit_times_setting_end,
            subtitleRes = R.string.public_transit_times_end_hint,
            defaultValue = "23:00",
            is24Hour = true,
        ),
        PluginSettingItem.SectionHeader(id = "stops", titleRes = R.string.public_transit_times_section_stops),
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

        val engine = busService
        if (hasApiKey && engine != null && context != null) {
            val pins by engine.pinnedRoutes.collectAsState()
            if (pins.isNotEmpty()) {
                BusArrivalsSection(
                    service = engine,
                    pins = pins,
                    interactive = context.isHomeInteractive,
                    onManage = { uiContext.openFullScreen(DEST_STOPS) },
                )
                return
            }
        }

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
                                stringResource(R.string.public_transit_times_home_ready_subtitle)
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
        val host = hostContext
        val engine = service
        if (host == null || engine == null) {
            TdsPluginScaffold(
                title = stringResource(R.string.public_transit_times_stops_title),
                onBackClick = onExit,
                applySystemBarPadding = uiContext.applySystemBarPadding,
            ) {}
            return
        }
        BusStopSettings(
            service = engine,
            host = host,
            uiContext = uiContext,
            startAdding = initialDestination == DEST_ADD_STOP,
            onExit = onExit,
        )
    }

    companion object {
        private const val TAG = "PublicTransitTimes"
        const val PLUGIN_ID = "public_transit_times"
        const val KEY_API_KEY = "transit_api_key"
        const val KEY_REFRESH_INTERVAL_SEC = "refresh_interval_sec"
        const val KEY_BACKGROUND_ENABLED = "background_polling_enabled"
        const val KEY_ACTIVE_START = "active_hours_start"
        const val KEY_ACTIVE_END = "active_hours_end"
        const val DEFAULT_REFRESH_INTERVAL_SEC = "180"
        const val DEST_STOPS = "stops"
        const val DEST_ADD_STOP = "add_stop"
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

package com.jwwhangbo.tossfront_custom_launcher.plugin.api

import androidx.compose.runtime.Composable
import kotlinx.coroutines.CoroutineScope

/**
 * Entry-point contract implemented by every compile-time drop-in plugin at:
 * `com.jwwhangbo.tossfront_custom_launcher.plugins.<id>.PluginEntrypoint`
 */
interface LauncherPlugin {
    val descriptor: PluginDescriptor

    /** Called once at app startup regardless of enabled state (bind stores/config). */
    fun initialize(hostContext: PluginHostContext) {}

    /** Called with a fresh SupervisorJob scope each time the plugin becomes active/enabled. */
    fun onStart(pluginScope: CoroutineScope) {}

    /** Called right before the active pluginScope is cancelled when disabled or quarantined. */
    fun onStop() {}

    /** Called after the user triggers "Reset Plugin Data" in Settings so in-memory caches clear. */
    fun onResetData() {}

    /** Declarative settings schema rendered inside the host-owned Plugin Settings subpage. */
    fun settingsSchema(): List<PluginSettingItem> = emptyList()

    /** Home section rendered on HomeScreen when enabled. Must not use unbounded vertical LazyColumn / fillMaxHeight(). */
    @Composable
    fun HomeSection(uiContext: PluginUiContext)

    /** Chrome-free full-screen destination; wrap each internal sub-route in TdsPluginScaffold. */
    @Composable
    fun FullScreenContent(
        initialDestination: String,
        uiContext: PluginUiContext,
        onExit: () -> Unit,
    ) {}
}

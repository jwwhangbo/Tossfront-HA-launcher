package com.jwwhangbo.tossfront_custom_launcher.plugin.api

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import com.jwwhangbo.tossfront_custom_launcher.core.log.AppLogger
import kotlinx.coroutines.flow.StateFlow
import okhttp3.OkHttpClient

/**
 * Host-provided services scoped to a single plugin instance.
 */
interface PluginHostContext {
    val pluginId: String
    val logger: AppLogger

    /** True only when MainActivity is STARTED, display is interactive (screen on), and Home tab is selected. */
    val isHomeInteractive: StateFlow<Boolean>

    val settingsValues: PluginSettingsReader
    val secretStore: PluginSecretStore

    /** Resolves an Android @StringRes from the merged APK resources for non-Composable code. */
    fun getString(@StringRes resId: Int, vararg formatArgs: Any): String

    /** Shares AppContainer's connection pool with pingInterval=0, call timeout, bounded Dispatcher, and pluginId tag. */
    fun newHttpClientBuilder(): OkHttpClient.Builder

    /** Process-wide cached DataStore backed by long-lived appScope under files/datastore/plugins/<pluginId>/. */
    fun <T> dataStore(
        fileName: String,
        serializer: Serializer<T>,
    ): DataStore<T>

    fun showSnackbar(message: String)

    fun showSnackbar(@StringRes resId: Int, vararg formatArgs: Any) =
        showSnackbar(getString(resId, *formatArgs))
}

@Immutable
data class PluginUiContext(
    val applySystemBarPadding: Boolean = true,
    val openFullScreen: (destination: String) -> Unit = {},
    val openPluginSettings: () -> Unit = {},
)

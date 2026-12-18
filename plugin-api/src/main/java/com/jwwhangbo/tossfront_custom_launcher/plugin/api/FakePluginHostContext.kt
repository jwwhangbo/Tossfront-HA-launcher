package com.jwwhangbo.tossfront_custom_launcher.plugin.api

import androidx.annotation.StringRes
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import com.jwwhangbo.tossfront_custom_launcher.core.log.AppLogger
import com.jwwhangbo.tossfront_custom_launcher.core.log.NoOpAppLogger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import java.util.concurrent.ConcurrentHashMap

/**
 * Pure-Kotlin in-memory [PluginHostContext] for Compose Previews and JVM unit tests.
 */
class FakePluginHostContext(
    override val pluginId: String = "test_plugin",
    override val logger: AppLogger = NoOpAppLogger,
    initialInteractive: Boolean = true,
    initialSettings: Map<String, String> = emptyMap(),
    initialSecrets: Map<String, String> = emptyMap(),
    private val stringResources: Map<Int, String> = emptyMap(),
    private val baseHttpClient: OkHttpClient = OkHttpClient(),
) : PluginHostContext {

    val interactiveFlow = MutableStateFlow(initialInteractive)
    override val isHomeInteractive: StateFlow<Boolean> = interactiveFlow.asStateFlow()

    val fakeSettings = InMemoryPluginSettingsReader(initialSettings)
    override val settingsValues: PluginSettingsReader = fakeSettings

    val fakeSecrets = InMemoryPluginSecretStore(initialSecrets)
    override val secretStore: PluginSecretStore = fakeSecrets

    val snackbarMessages: MutableList<String> = mutableListOf()

    private val stores = ConcurrentHashMap<String, InMemoryDataStore<*>>()

    override fun getString(@StringRes resId: Int, vararg formatArgs: Any): String {
        val template = stringResources[resId] ?: return "res:$resId"
        return if (formatArgs.isEmpty()) template else String.format(template, *formatArgs)
    }

    override fun newHttpClientBuilder(): OkHttpClient.Builder = baseHttpClient.newBuilder()

    @Suppress("UNCHECKED_CAST")
    override fun <T> dataStore(fileName: String, serializer: Serializer<T>): DataStore<T> {
        return stores.computeIfAbsent(fileName) {
            InMemoryDataStore(serializer.defaultValue)
        } as DataStore<T>
    }

    override fun showSnackbar(message: String) {
        snackbarMessages.add(message)
    }
}

class InMemoryPluginSettingsReader(
    initialValues: Map<String, String> = emptyMap(),
) : PluginSettingsReader {
    private val _values = MutableStateFlow(initialValues)
    override val values: StateFlow<Map<String, String>> = _values.asStateFlow()

    fun set(key: String, value: String) {
        _values.update { it + (key to value) }
    }

    fun setBoolean(key: String, value: Boolean) {
        set(key, value.toString())
    }

    fun clear() {
        _values.value = emptyMap()
    }
}

class InMemoryPluginSecretStore(
    initialSecrets: Map<String, String> = emptyMap(),
) : PluginSecretStore {
    private val _secrets = MutableStateFlow(initialSecrets)

    override suspend fun getSecret(key: String): String? = _secrets.value[key]

    override suspend fun putSecret(key: String, value: String) {
        _secrets.update { it + (key to value) }
    }

    override suspend fun removeSecret(key: String) {
        _secrets.update { it - key }
    }

    override fun hasSecretFlow(key: String): Flow<Boolean> =
        _secrets.map { !it[key].isNullOrBlank() }.distinctUntilChanged()

    override suspend fun wipeAll() {
        _secrets.value = emptyMap()
    }
}

private class InMemoryDataStore<T>(initialValue: T) : DataStore<T> {
    private val mutex = Mutex()
    private val state = MutableStateFlow(initialValue)

    override val data: Flow<T> = state.asStateFlow()

    override suspend fun updateData(transform: suspend (t: T) -> T): T = mutex.withLock {
        val updated = transform(state.value)
        state.value = updated
        updated
    }
}

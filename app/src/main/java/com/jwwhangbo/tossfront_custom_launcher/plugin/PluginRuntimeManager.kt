package com.jwwhangbo.tossfront_custom_launcher.plugin

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import com.jwwhangbo.tossfront_custom_launcher.core.log.AppLogger
import com.jwwhangbo.tossfront_custom_launcher.core.log.LogLevel
import com.jwwhangbo.tossfront_custom_launcher.core.log.LogRedactor
import com.jwwhangbo.tossfront_custom_launcher.core.log.e
import com.jwwhangbo.tossfront_custom_launcher.core.log.w
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.LauncherPlugin
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginHostContext
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginSecretStore
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginSettingItem
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginSettingsReader
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@Immutable
sealed interface PluginRuntimeStatus {
    data object Disabled : PluginRuntimeStatus
    data object Active : PluginRuntimeStatus
    data class Faulted(
        val lastError: String,
        val failedAtEpochMs: Long,
        val crashCount: Int,
    ) : PluginRuntimeStatus
}

@Immutable
data class PluginDiagnosticEntry(
    val timestampEpochMs: Long,
    val level: LogLevel,
    val tag: String,
    val message: String,
)

@Immutable
data class ManagedPluginState(
    val plugin: LauncherPlugin,
    val enabled: Boolean,
    val status: PluginRuntimeStatus,
    val settingValues: Map<String, String>,
    val diagnostics: List<PluginDiagnosticEntry>,
) {
    val id: String get() = plugin.descriptor.id
}

data class PluginRequestTag(val pluginId: String)

@Serializable
internal data class PersistedPluginFault(
    val lastError: String,
    val failedAtEpochMs: Long,
    val crashCount: Int,
)

@Serializable
internal data class HostPluginRegistryDocument(
    val enabledByPluginId: Map<String, Boolean> = emptyMap(),
    val settingsByPluginId: Map<String, Map<String, String>> = emptyMap(),
    val startupBreadcrumbs: Map<String, Int> = emptyMap(),
    val faultedByPluginId: Map<String, PersistedPluginFault> = emptyMap(),
)

private object HostPluginRegistrySerializer : Serializer<HostPluginRegistryDocument> {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override val defaultValue: HostPluginRegistryDocument = HostPluginRegistryDocument()

    override suspend fun readFrom(input: InputStream): HostPluginRegistryDocument {
        val text = input.readBytes().toString(Charsets.UTF_8)
        if (text.isBlank()) return defaultValue
        return try {
            json.decodeFromString(HostPluginRegistryDocument.serializer(), text)
        } catch (e: SerializationException) {
            throw CorruptionException("Corrupted host plugin registry", e)
        }
    }

    override suspend fun writeTo(t: HostPluginRegistryDocument, output: OutputStream) {
        output.write(json.encodeToString(HostPluginRegistryDocument.serializer(), t).toByteArray(Charsets.UTF_8))
    }
}

private class CachedPluginDataStore<T>(
    val store: DataStore<T>,
    val defaultValue: T,
) {
    suspend fun resetToDefault() {
        store.updateData { defaultValue }
    }
}

/**
 * Host runtime managing compile-time registered [LauncherPlugin] instances:
 * persistence, enable/disable lifecycles, fresh per-enable CoroutineScopes,
 * DataStore singleton caching, fault circuit-breaking, and release-safe diagnostics.
 */
class PluginRuntimeManager(
    plugins: List<LauncherPlugin>,
    private val pluginsRootDir: File,
    private val appScope: CoroutineScope,
    private val baseOkHttpClient: OkHttpClient,
    private val appLogger: AppLogger,
    private val stringResolver: (Int, Array<out Any>) -> String,
    private val secretStoreFactory: (pluginId: String, pluginDir: File) -> PluginSecretStore = { pluginId, pluginDir ->
        AndroidPluginSecretStore(
            pluginId = pluginId,
            pluginDir = pluginDir,
            scope = appScope,
            logger = appLogger,
        )
    },
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val sortedPlugins: List<LauncherPlugin> = plugins.sortedWith(
        compareBy<LauncherPlugin>({ it.descriptor.order }, { it.descriptor.id }),
    )
    private val pluginsById: Map<String, LauncherPlugin> = sortedPlugins.associateBy { it.descriptor.id }

    private val lifecycleMutex = Mutex()
    private val activeScopes = ConcurrentHashMap<String, CoroutineScope>()
    private val dataStoreCache = ConcurrentHashMap<Pair<String, String>, CachedPluginDataStore<*>>()
    private val secretStores = ConcurrentHashMap<String, PluginSecretStore>()
    private val settingFlowsByPluginId = ConcurrentHashMap<String, MutableStateFlow<Map<String, String>>>()
    private val diagnosticsByPluginId = ConcurrentHashMap<String, ArrayDeque<PluginDiagnosticEntry>>()
    private val diagnosticsLock = Any()

    private val _isHomeInteractive = MutableStateFlow(false)
    val isHomeInteractive: StateFlow<Boolean> = _isHomeInteractive.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val _managedPlugins = MutableStateFlow(
        sortedPlugins.map { plugin ->
            ManagedPluginState(
                plugin = plugin,
                enabled = false,
                status = PluginRuntimeStatus.Disabled,
                settingValues = defaultSettingsFor(plugin),
                diagnostics = emptyList(),
            )
        },
    )
    val managedPlugins: StateFlow<List<ManagedPluginState>> = _managedPlugins.asStateFlow()

    private val _activePlugins = MutableStateFlow<List<LauncherPlugin>>(emptyList())
    val activePlugins: StateFlow<List<LauncherPlugin>> = _activePlugins.asStateFlow()

    private val pluginHttpDispatcher = Dispatcher().apply {
        maxRequests = 16
        maxRequestsPerHost = 4
    }

    private val registryStore: DataStore<HostPluginRegistryDocument> = DataStoreFactory.create(
        serializer = HostPluginRegistrySerializer,
        corruptionHandler = ReplaceFileCorruptionHandler {
            appLogger.w(TAG, "Corrupted host plugin registry; resetting to defaults")
            HostPluginRegistryDocument()
        },
        scope = appScope,
        produceFile = {
            pluginsRootDir.mkdirs()
            pluginsRootDir.resolve(HOST_REGISTRY_FILE_NAME)
        },
    )

    private var started = false

    fun start() {
        appScope.launch {
            initializeAll()
        }
    }

    internal suspend fun initializeAll() {
        lifecycleMutex.withLock {
            if (started) return
            started = true

            val doc = runCatching { registryStore.data.first() }.getOrDefault(HostPluginRegistryDocument())

            for (plugin in sortedPlugins) {
                val id = plugin.descriptor.id
                val mergedSettings = defaultSettingsFor(plugin) + (doc.settingsByPluginId[id] ?: emptyMap())
                val settingsFlow = MutableStateFlow(mergedSettings)
                settingFlowsByPluginId[id] = settingsFlow

                val pluginDir = pluginsRootDir.resolve(id)
                val secretStore = secretStoreFactory(id, pluginDir)
                secretStores[id] = secretStore
                if (secretStore is AndroidPluginSecretStore) {
                    secretStore.warmRedactor()
                }

                val hostContext = createHostContext(
                    pluginId = id,
                    settingsFlow = settingsFlow,
                    secretStore = secretStore,
                )

                val initError = runCatching { plugin.initialize(hostContext) }.exceptionOrNull()
                if (initError != null) {
                    tripFaultLocked(
                        pluginId = id,
                        error = initError,
                        existingCrashCount = doc.faultedByPluginId[id]?.crashCount ?: 0,
                    )
                    continue
                }

                val persistedFault = doc.faultedByPluginId[id]
                val breadcrumbs = doc.startupBreadcrumbs[id] ?: 0
                val shouldEnable = doc.enabledByPluginId[id] ?: plugin.descriptor.defaultEnabled

                when {
                    persistedFault != null -> {
                        updatePluginUiState(
                            pluginId = id,
                            enabled = false,
                            status = PluginRuntimeStatus.Faulted(
                                lastError = persistedFault.lastError,
                                failedAtEpochMs = persistedFault.failedAtEpochMs,
                                crashCount = persistedFault.crashCount,
                            ),
                            settingValues = mergedSettings,
                        )
                    }
                    breadcrumbs >= MAX_UNCOMPLETED_STARTUPS -> {
                        val message = "Plugin failed to complete startup $breadcrumbs times consecutively"
                        recordDiagnostic(id, LogLevel.ERROR, "CircuitBreaker", message)
                        val fault = PersistedPluginFault(
                            lastError = message,
                            failedAtEpochMs = clock(),
                            crashCount = breadcrumbs,
                        )
                        registryStore.updateData { current ->
                            current.copy(
                                enabledByPluginId = current.enabledByPluginId + (id to false),
                                faultedByPluginId = current.faultedByPluginId + (id to fault),
                            )
                        }
                        updatePluginUiState(
                            pluginId = id,
                            enabled = false,
                            status = PluginRuntimeStatus.Faulted(
                                lastError = fault.lastError,
                                failedAtEpochMs = fault.failedAtEpochMs,
                                crashCount = fault.crashCount,
                            ),
                            settingValues = mergedSettings,
                        )
                    }
                    shouldEnable -> {
                        updatePluginUiState(
                            pluginId = id,
                            enabled = true,
                            status = PluginRuntimeStatus.Disabled,
                            settingValues = mergedSettings,
                        )
                        startPluginLocked(id)
                    }
                    else -> {
                        updatePluginUiState(
                            pluginId = id,
                            enabled = false,
                            status = PluginRuntimeStatus.Disabled,
                            settingValues = mergedSettings,
                        )
                    }
                }
            }
        }
    }

    fun setHomeInteractive(interactive: Boolean) {
        _isHomeInteractive.value = interactive
    }

    fun getPlugin(pluginId: String): LauncherPlugin? = pluginsById[pluginId]

    fun getPluginState(pluginId: String): ManagedPluginState? =
        _managedPlugins.value.firstOrNull { it.id == pluginId }

    fun getSecretStore(pluginId: String): PluginSecretStore? = secretStores[pluginId]

    fun emitSnackbar(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    fun setPluginEnabled(pluginId: String, enabled: Boolean) {
        appScope.launch {
            setPluginEnabledSuspend(pluginId, enabled)
        }
    }

    internal suspend fun setPluginEnabledSuspend(pluginId: String, enabled: Boolean) {
        lifecycleMutex.withLock {
            if (pluginId !in pluginsById) return
            if (enabled) {
                registryStore.updateData { current ->
                    current.copy(
                        enabledByPluginId = current.enabledByPluginId + (pluginId to true),
                        faultedByPluginId = current.faultedByPluginId - pluginId,
                        startupBreadcrumbs = current.startupBreadcrumbs - pluginId,
                    )
                }
                startPluginLocked(pluginId)
            } else {
                stopPluginLocked(pluginId)
                registryStore.updateData { current ->
                    current.copy(
                        enabledByPluginId = current.enabledByPluginId + (pluginId to false),
                        faultedByPluginId = current.faultedByPluginId - pluginId,
                        startupBreadcrumbs = current.startupBreadcrumbs - pluginId,
                    )
                }
                updatePluginUiState(
                    pluginId = pluginId,
                    enabled = false,
                    status = PluginRuntimeStatus.Disabled,
                )
            }
        }
    }

    fun updateSettingValue(pluginId: String, key: String, value: String) {
        appScope.launch {
            updateSettingValueSuspend(pluginId, key, value)
        }
    }

    internal suspend fun updateSettingValueSuspend(pluginId: String, key: String, value: String) {
        lifecycleMutex.withLock {
            val plugin = pluginsById[pluginId] ?: return
            registryStore.updateData { current ->
                val updatedMap = (current.settingsByPluginId[pluginId] ?: emptyMap()) + (key to value)
                current.copy(
                    settingsByPluginId = current.settingsByPluginId + (pluginId to updatedMap),
                )
            }
            val flow = settingFlowsByPluginId[pluginId]
            val merged = (flow?.value ?: defaultSettingsFor(plugin)) + (key to value)
            flow?.value = merged
            updatePluginUiState(pluginId = pluginId, settingValues = merged)
        }
    }

    fun updateSecretValue(pluginId: String, key: String, value: String?) {
        appScope.launch {
            updateSecretValueSuspend(pluginId, key, value)
        }
    }

    internal suspend fun updateSecretValueSuspend(pluginId: String, key: String, value: String?) {
        val secretStore = secretStores[pluginId] ?: return
        if (value.isNullOrBlank()) {
            secretStore.removeSecret(key)
        } else {
            secretStore.putSecret(key, value)
        }
    }

    fun resetPluginData(pluginId: String) {
        appScope.launch {
            resetPluginDataSuspend(pluginId)
        }
    }

    internal suspend fun resetPluginDataSuspend(pluginId: String) {
        lifecycleMutex.withLock {
            val plugin = pluginsById[pluginId] ?: return
            val wasEnabled = getPluginState(pluginId)?.enabled == true

            stopPluginLocked(pluginId)

            secretStores[pluginId]?.wipeAll()

            // Reset any process-wide cached DataStores for this plugin back to defaultValue
            // so live DataStore singletons stay valid without file-collision crashes.
            dataStoreCache.entries
                .filter { it.key.first == pluginId }
                .forEach { entry ->
                    runCatching { entry.value.resetToDefault() }
                        .onFailure { appLogger.w(TAG, "Failed to reset cached DataStore '${entry.key.second}' for '$pluginId'", it) }
                }

            val cachedFileNames = dataStoreCache.keys
                .filter { it.first == pluginId }
                .map { it.second }
                .toSet() + AndroidPluginSecretStore.SECRETS_FILE_NAME

            val pluginDir = pluginsRootDir.resolve(pluginId)
            if (pluginDir.isDirectory) {
                pluginDir.listFiles()?.forEach { file ->
                    if (file.name !in cachedFileNames) {
                        file.deleteRecursively()
                    }
                }
            }

            registryStore.updateData { current ->
                current.copy(
                    settingsByPluginId = current.settingsByPluginId - pluginId,
                    faultedByPluginId = current.faultedByPluginId - pluginId,
                    startupBreadcrumbs = current.startupBreadcrumbs - pluginId,
                )
            }

            val defaults = defaultSettingsFor(plugin)
            settingFlowsByPluginId[pluginId]?.value = defaults
            synchronized(diagnosticsLock) {
                diagnosticsByPluginId.remove(pluginId)
            }

            runCatching { plugin.onResetData() }
                .onFailure { appLogger.w(TAG, "Plugin '$pluginId' threw in onResetData()", it) }

            updatePluginUiState(
                pluginId = pluginId,
                enabled = wasEnabled,
                status = PluginRuntimeStatus.Disabled,
                settingValues = defaults,
                diagnostics = emptyList(),
            )

            if (wasEnabled) {
                startPluginLocked(pluginId)
            }
        }
    }

    private suspend fun startPluginLocked(pluginId: String) {
        val plugin = pluginsById[pluginId] ?: return
        stopPluginLocked(pluginId)

        registryStore.updateData { current ->
            val nextCount = (current.startupBreadcrumbs[pluginId] ?: 0) + 1
            current.copy(
                startupBreadcrumbs = current.startupBreadcrumbs + (pluginId to nextCount),
            )
        }

        val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
            appScope.launch {
                lifecycleMutex.withLock {
                    val currentFaultCount = (getPluginState(pluginId)?.status as? PluginRuntimeStatus.Faulted)?.crashCount ?: 0
                    tripFaultLocked(
                        pluginId = pluginId,
                        error = throwable,
                        existingCrashCount = currentFaultCount,
                    )
                }
            }
        }

        val freshScope = CoroutineScope(
            SupervisorJob() +
                Dispatchers.Default +
                CoroutineName("plugin:$pluginId") +
                exceptionHandler,
        )
        activeScopes[pluginId] = freshScope

        val startError = runCatching { plugin.onStart(freshScope) }.exceptionOrNull()
        if (startError != null) {
            val currentFaultCount = (getPluginState(pluginId)?.status as? PluginRuntimeStatus.Faulted)?.crashCount ?: 0
            tripFaultLocked(
                pluginId = pluginId,
                error = startError,
                existingCrashCount = currentFaultCount,
            )
            return
        }

        registryStore.updateData { current ->
            current.copy(startupBreadcrumbs = current.startupBreadcrumbs - pluginId)
        }

        updatePluginUiState(
            pluginId = pluginId,
            enabled = true,
            status = PluginRuntimeStatus.Active,
        )
    }

    private fun stopPluginLocked(pluginId: String) {
        val plugin = pluginsById[pluginId] ?: return
        val existingScope = activeScopes.remove(pluginId) ?: return
        runCatching { plugin.onStop() }
            .onFailure { appLogger.w(TAG, "Plugin '$pluginId' threw in onStop()", it) }
        existingScope.cancel("Plugin '$pluginId' stopped")
    }

    private suspend fun tripFaultLocked(
        pluginId: String,
        error: Throwable,
        existingCrashCount: Int,
    ) {
        stopPluginLocked(pluginId)
        val safeMessage = LogRedactor.redact(error.message?.takeIf { it.isNotBlank() } ?: error::class.java.simpleName)
        recordDiagnostic(pluginId, LogLevel.ERROR, "Runtime", safeMessage)
        appLogger.e("Plugin.$pluginId", "Plugin faulted: $safeMessage", error)

        val now = clock()
        val fault = PersistedPluginFault(
            lastError = safeMessage,
            failedAtEpochMs = now,
            crashCount = existingCrashCount + 1,
        )
        registryStore.updateData { current ->
            current.copy(
                enabledByPluginId = current.enabledByPluginId + (pluginId to false),
                faultedByPluginId = current.faultedByPluginId + (pluginId to fault),
            )
        }
        updatePluginUiState(
            pluginId = pluginId,
            enabled = false,
            status = PluginRuntimeStatus.Faulted(
                lastError = fault.lastError,
                failedAtEpochMs = fault.failedAtEpochMs,
                crashCount = fault.crashCount,
            ),
        )
    }

    private fun createHostContext(
        pluginId: String,
        settingsFlow: MutableStateFlow<Map<String, String>>,
        secretStore: PluginSecretStore,
    ): PluginHostContext {
        val settingsReader = object : PluginSettingsReader {
            override val values: StateFlow<Map<String, String>> = settingsFlow.asStateFlow()
        }
        val pluginLogger = AppLogger { level, tag, message, throwable ->
            val safeMessage = LogRedactor.redact(message)
            appLogger.log(level, "Plugin.$pluginId.$tag", safeMessage, throwable)
            if (level == LogLevel.WARN || level == LogLevel.ERROR) {
                val suffix = throwable?.message?.takeIf { it.isNotBlank() }?.let { " (${LogRedactor.redact(it)})" } ?: ""
                recordDiagnostic(pluginId, level, tag, "$safeMessage$suffix")
            }
        }
        val attributionInterceptor = Interceptor { chain ->
            val taggedRequest = chain.request().newBuilder()
                .tag(PluginRequestTag::class.java, PluginRequestTag(pluginId))
                .build()
            chain.proceed(taggedRequest)
        }

        return object : PluginHostContext {
            override val pluginId: String = pluginId
            override val logger: AppLogger = pluginLogger
            override val isHomeInteractive: StateFlow<Boolean> = this@PluginRuntimeManager.isHomeInteractive
            override val settingsValues: PluginSettingsReader = settingsReader
            override val secretStore: PluginSecretStore = secretStore

            override fun getString(@StringRes resId: Int, vararg formatArgs: Any): String =
                stringResolver(resId, formatArgs)

            override fun newHttpClientBuilder(): OkHttpClient.Builder =
                baseOkHttpClient.newBuilder()
                    .pingInterval(0, TimeUnit.MILLISECONDS)
                    .callTimeout(15, TimeUnit.SECONDS)
                    .dispatcher(pluginHttpDispatcher)
                    .addInterceptor(attributionInterceptor)

            @Suppress("UNCHECKED_CAST")
            override fun <T> dataStore(fileName: String, serializer: Serializer<T>): DataStore<T> {
                val sanitized = sanitizeFileName(fileName)
                val cacheKey = pluginId to sanitized
                val cached = dataStoreCache.computeIfAbsent(cacheKey) {
                    val store = DataStoreFactory.create(
                        serializer = serializer,
                        corruptionHandler = ReplaceFileCorruptionHandler {
                            pluginLogger.w("DataStore", "Corrupted DataStore '$sanitized'; resetting to default")
                            serializer.defaultValue
                        },
                        scope = appScope,
                        produceFile = {
                            val dir = pluginsRootDir.resolve(pluginId)
                            dir.mkdirs()
                            dir.resolve(sanitized)
                        },
                    )
                    CachedPluginDataStore(store = store, defaultValue = serializer.defaultValue)
                } as CachedPluginDataStore<T>
                return cached.store
            }

            override fun showSnackbar(message: String) {
                emitSnackbar(message)
            }
        }
    }

    private fun recordDiagnostic(
        pluginId: String,
        level: LogLevel,
        tag: String,
        message: String,
    ) {
        val snapshot = synchronized(diagnosticsLock) {
            val deque = diagnosticsByPluginId.getOrPut(pluginId) { ArrayDeque(MAX_DIAGNOSTICS_PER_PLUGIN) }
            if (deque.size >= MAX_DIAGNOSTICS_PER_PLUGIN) {
                deque.removeFirst()
            }
            deque.addLast(
                PluginDiagnosticEntry(
                    timestampEpochMs = clock(),
                    level = level,
                    tag = tag,
                    message = message,
                ),
            )
            deque.toList()
        }
        updatePluginUiState(pluginId = pluginId, diagnostics = snapshot)
    }

    private fun updatePluginUiState(
        pluginId: String,
        enabled: Boolean? = null,
        status: PluginRuntimeStatus? = null,
        settingValues: Map<String, String>? = null,
        diagnostics: List<PluginDiagnosticEntry>? = null,
    ) {
        _managedPlugins.update { list ->
            list.map { item ->
                if (item.id != pluginId) {
                    item
                } else {
                    item.copy(
                        enabled = enabled ?: item.enabled,
                        status = status ?: item.status,
                        settingValues = settingValues ?: item.settingValues,
                        diagnostics = diagnostics ?: item.diagnostics,
                    )
                }
            }
        }
        _activePlugins.value = _managedPlugins.value
            .filter { it.status is PluginRuntimeStatus.Active }
            .map { it.plugin }
    }

    private fun defaultSettingsFor(plugin: LauncherPlugin): Map<String, String> {
        val defaults = linkedMapOf<String, String>()
        runCatching { plugin.settingsSchema() }.getOrDefault(emptyList()).forEach { item ->
            when (item) {
                is PluginSettingItem.Toggle -> defaults[item.key] = item.defaultValue.toString()
                is PluginSettingItem.TextInput -> defaults[item.key] = item.defaultValue
                is PluginSettingItem.SingleSelect -> defaults[item.key] = item.defaultValue
                is PluginSettingItem.Date -> defaults[item.key] = item.defaultValue
                is PluginSettingItem.Time -> defaults[item.key] = item.defaultValue
                is PluginSettingItem.DateTime -> defaults[item.key] = item.defaultValue
                is PluginSettingItem.SectionHeader,
                is PluginSettingItem.SecretText,
                is PluginSettingItem.NavigationRow,
                is PluginSettingItem.ActionRow -> Unit
            }
        }
        return defaults
    }

    private fun sanitizeFileName(raw: String): String {
        val trimmed = raw.trim()
        require(trimmed.isNotEmpty()) { "Plugin DataStore fileName must not be blank" }
        require(!trimmed.contains("/") && !trimmed.contains("\\") && !trimmed.contains("..")) {
            "Plugin DataStore fileName must not contain path separators or '..': '$raw'"
        }
        require(trimmed != HOST_REGISTRY_FILE_NAME && trimmed != AndroidPluginSecretStore.SECRETS_FILE_NAME) {
            "Plugin DataStore fileName '$raw' is reserved by the host"
        }
        return trimmed
    }

    companion object {
        private const val TAG = "PluginRuntimeManager"
        private const val HOST_REGISTRY_FILE_NAME = "_host_registry.json"
        private const val MAX_DIAGNOSTICS_PER_PLUGIN = 20
        private const val MAX_UNCOMPLETED_STARTUPS = 2
    }
}

package com.jwwhangbo.tossfront_custom_launcher.plugin

import androidx.compose.runtime.Composable
import androidx.datastore.core.Serializer
import com.jwwhangbo.tossfront_custom_launcher.core.log.NoOpAppLogger
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.InMemoryPluginSecretStore
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.LauncherPlugin
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginDescriptor
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginHostContext
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginSettingItem
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginUiContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.InputStream
import java.io.OutputStream

class PluginRuntimeManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var appScope: CoroutineScope

    @Before
    fun setUp() {
        appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    @After
    fun tearDown() {
        appScope.cancel()
    }

    @Test
    fun `enable disable re-enable creates fresh active scope and preserves DataStore singleton`() = runBlocking {
        val plugin = RecordingPlugin(id = "alpha", defaultEnabled = true)
        val manager = createManager(listOf(plugin))

        manager.initializeAll()

        val firstScope = requireNotNull(plugin.startedScopes.lastOrNull())
        assertTrue(firstScope.isActive)
        assertEquals(listOf("alpha"), manager.activePlugins.value.map { it.descriptor.id })

        val store1 = requireNotNull(plugin.hostContext).dataStore("state.txt", PlainStringSerializer)
        store1.updateData { "persisted_value" }
        assertEquals("persisted_value", store1.data.first())

        // Disable plugin -> scope cancelled, removed from activePlugins, data preserved
        manager.setPluginEnabledSuspend("alpha", false)
        assertFalse(firstScope.isActive)
        assertEquals(1, plugin.stopCount)
        assertTrue(manager.activePlugins.value.isEmpty())

        // Re-enable -> fresh active scope, same cached DataStore instance with preserved data
        manager.setPluginEnabledSuspend("alpha", true)
        val secondScope = requireNotNull(plugin.startedScopes.lastOrNull())
        assertNotSame(firstScope, secondScope)
        assertTrue(secondScope.isActive)
        assertEquals(listOf("alpha"), manager.activePlugins.value.map { it.descriptor.id })

        val store2 = requireNotNull(plugin.hostContext).dataStore("state.txt", PlainStringSerializer)
        assertSame(store1, store2)
        assertEquals("persisted_value", store2.data.first())
    }

    @Test
    fun `uncaught coroutine exception trips Faulted circuit breaker without affecting other plugins`() = runBlocking {
        val crashingPlugin = RecordingPlugin(
            id = "crasher",
            defaultEnabled = true,
            onStartAction = { scope ->
                scope.launch {
                    throw IllegalStateException("Simulated API boom with api_key=SECRET_123")
                }
            },
        )
        val healthyPlugin = RecordingPlugin(id = "healthy", defaultEnabled = true)
        val manager = createManager(listOf(crashingPlugin, healthyPlugin))

        manager.initializeAll()

        // Wait briefly for the async CoroutineExceptionHandler to trip the circuit breaker
        var faulted: PluginRuntimeStatus.Faulted? = null
        repeat(40) {
            faulted = manager.getPluginState("crasher")?.status as? PluginRuntimeStatus.Faulted
            if (faulted != null) return@repeat
            delay(25)
        }

        val status = requireNotNull(faulted) { "Expected crasher plugin to transition to Faulted" }
        assertFalse(status.lastError.contains("SECRET_123"))
        assertTrue(status.lastError.contains("[REDACTED]"))
        assertEquals(1, status.crashCount)
        assertEquals(listOf("healthy"), manager.activePlugins.value.map { it.descriptor.id })
        assertTrue(manager.getPluginState("crasher")?.diagnostics?.isNotEmpty() == true)
    }

    @Test
    fun `resetPluginData wipes only target plugin settings, secrets, and DataStore`() = runBlocking {
        val alpha = RecordingPlugin(id = "alpha", defaultEnabled = true)
        val beta = RecordingPlugin(id = "beta", defaultEnabled = true)
        val manager = createManager(listOf(alpha, beta))

        manager.initializeAll()

        manager.updateSettingValueSuspend("alpha", "label", "custom_alpha")
        manager.updateSettingValueSuspend("beta", "label", "custom_beta")
        manager.updateSecretValueSuspend("alpha", "api_key", "alpha_secret_999")
        manager.updateSecretValueSuspend("beta", "api_key", "beta_secret_888")

        val alphaStore = requireNotNull(alpha.hostContext).dataStore("cache.txt", PlainStringSerializer)
        val betaStore = requireNotNull(beta.hostContext).dataStore("cache.txt", PlainStringSerializer)
        alphaStore.updateData { "alpha_cached" }
        betaStore.updateData { "beta_cached" }

        manager.resetPluginDataSuspend("alpha")

        assertEquals(1, alpha.resetCount)
        assertEquals(0, beta.resetCount)
        assertEquals("default", manager.getPluginState("alpha")?.settingValues?.get("label"))
        assertEquals("custom_beta", manager.getPluginState("beta")?.settingValues?.get("label"))
        assertNull(manager.getSecretStore("alpha")?.getSecret("api_key"))
        assertEquals("beta_secret_888", manager.getSecretStore("beta")?.getSecret("api_key"))
        assertEquals("", alphaStore.data.first())
        assertEquals("beta_cached", betaStore.data.first())
        assertTrue(manager.getPluginState("alpha")?.status is PluginRuntimeStatus.Active)
    }

    private fun createManager(plugins: List<LauncherPlugin>): PluginRuntimeManager =
        PluginRuntimeManager(
            plugins = plugins,
            pluginsRootDir = tempFolder.newFolder("plugins_root"),
            appScope = appScope,
            baseOkHttpClient = OkHttpClient(),
            appLogger = NoOpAppLogger,
            stringResolver = { resId, _ -> "res:$resId" },
            secretStoreFactory = { _, _ -> InMemoryPluginSecretStore() },
            clock = { 1_700_000_000_000L },
        )

    private class RecordingPlugin(
        id: String,
        defaultEnabled: Boolean,
        private val onStartAction: (CoroutineScope) -> Unit = {},
    ) : LauncherPlugin {
        override val descriptor = PluginDescriptor(
            id = id,
            displayName = "Plugin $id",
            description = "Test plugin $id",
            defaultEnabled = defaultEnabled,
        )

        var hostContext: PluginHostContext? = null
        val startedScopes = mutableListOf<CoroutineScope>()
        var stopCount = 0
        var resetCount = 0

        override fun initialize(hostContext: PluginHostContext) {
            this.hostContext = hostContext
        }

        override fun onStart(pluginScope: CoroutineScope) {
            startedScopes.add(pluginScope)
            onStartAction(pluginScope)
        }

        override fun onStop() {
            stopCount++
        }

        override fun onResetData() {
            resetCount++
        }

        override fun settingsSchema(): List<PluginSettingItem> = listOf(
            PluginSettingItem.TextInput(
                key = "label",
                title = "Label",
                defaultValue = "default",
            ),
        )

        @Composable
        override fun HomeSection(uiContext: PluginUiContext) = Unit
    }

    private object PlainStringSerializer : Serializer<String> {
        override val defaultValue: String = ""
        override suspend fun readFrom(input: InputStream): String = input.readBytes().toString(Charsets.UTF_8)
        override suspend fun writeTo(t: String, output: OutputStream) {
            output.write(t.toByteArray(Charsets.UTF_8))
        }
    }
}

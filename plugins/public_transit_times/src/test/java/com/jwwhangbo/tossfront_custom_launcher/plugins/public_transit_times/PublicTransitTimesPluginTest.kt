package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import com.jwwhangbo.tossfront_custom_launcher.plugin.api.FakePluginHostContext
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginSettingItem
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginText
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PublicTransitTimesPluginTest {

    @Test
    fun `descriptor and settingsSchema declare expected resource-backed fields`() {
        val plugin = PluginEntrypoint()

        assertEquals(PluginEntrypoint.PLUGIN_ID, plugin.descriptor.id)
        assertTrue(plugin.descriptor.displayName is PluginText.Resource)
        assertTrue(plugin.descriptor.description is PluginText.Resource)

        val schema = plugin.settingsSchema()
        assertTrue(schema.any { it is PluginSettingItem.SecretText && it.key == PluginEntrypoint.KEY_API_KEY })
        assertTrue(
            schema.any {
                it is PluginSettingItem.SingleSelect &&
                    it.key == PluginEntrypoint.KEY_REFRESH_INTERVAL_SEC &&
                    it.options.map { opt -> opt.value } == listOf("30", "60")
            },
        )
        assertTrue(schema.any { it is PluginSettingItem.Toggle && it.key == PluginEntrypoint.KEY_SHOW_SUBWAY })
        assertTrue(schema.any { it is PluginSettingItem.Toggle && it.key == PluginEntrypoint.KEY_SHOW_BUS })
        assertTrue(
            schema.any {
                it is PluginSettingItem.NavigationRow && it.destination == PluginEntrypoint.DEST_STOPS
            },
        )
    }

    @Test
    fun `onStart tracks isHomeInteractive and onStop halts polling`() = runTest(UnconfinedTestDispatcher()) {
        val fakeHost = FakePluginHostContext(
            pluginId = PluginEntrypoint.PLUGIN_ID,
            initialInteractive = false,
        )
        val plugin = PluginEntrypoint()
        plugin.initialize(fakeHost)

        plugin.onStart(backgroundScope)
        assertFalse(plugin.isPollingActive.value)

        fakeHost.interactiveFlow.value = true
        assertTrue(plugin.isPollingActive.value)

        fakeHost.interactiveFlow.value = false
        assertFalse(plugin.isPollingActive.value)

        plugin.onStop()
        assertFalse(plugin.isPollingActive.value)
    }
}

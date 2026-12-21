package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginSettingItem
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginText
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.SingleSelectVariant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PublicTransitTimesPluginTest {
    @Test fun schemaAndDefaultsMatchBusSettings() {
        val plugin = PluginEntrypoint(initialKey = "")
        assertEquals(PluginEntrypoint.PLUGIN_ID, plugin.descriptor.id)
        assertTrue(plugin.descriptor.displayName is PluginText.Resource)
        val items = plugin.settingsSchema()
        assertEquals(listOf(
            "header:api", "secret:transit_api_key", "select:refresh_interval_sec", "header:history",
            "toggle:background_polling_enabled", "time:active_hours_start", "time:active_hours_end",
            "header:stops", "nav:manage_stops",
        ), items.map { it.itemKey })
        val interval = items.filterIsInstance<PluginSettingItem.SingleSelect>().single()
        assertEquals(SingleSelectVariant.Dropdown, interval.variant)
        assertEquals("180", interval.defaultValue)
        assertEquals(listOf("15", "30", "60", "180", "300"), interval.options.map { it.value })
        val times = items.filterIsInstance<PluginSettingItem.Time>()
        assertEquals(listOf("06:00", "23:00"), times.map { it.defaultValue })
        assertTrue(times.all { it.is24Hour })
        assertEquals("stops", items.filterIsInstance<PluginSettingItem.NavigationRow>().single().destination)
        assertEquals(180, parseRefreshInterval("10"))
        assertEquals(180, parseRefreshInterval("unsupported"))
    }
    @Test fun initializeStartStopResetKeepStoresAndFlowsConsistent() = runTest {
        BusTestFixture(this).use { f ->
            val plugin = PluginEntrypoint(initialKey = "")
            plugin.initialize(f.host)
            assertEquals(0, f.server.requestCount)
            val service = requireNotNull(plugin.busService)
            val stores = TransitStores(f.host)
            fun freshScope() = CoroutineScope(backgroundScope.coroutineContext +
                SupervisorJob(backgroundScope.coroutineContext[Job]))
            suspend fun stop(scope: CoroutineScope) {
                plugin.onStop()
                scope.coroutineContext[Job]!!.cancelAndJoin()
            }

            val first = freshScope()
            plugin.onStart(first)
            val pin = service.pinRoute(
                BusStop(TransitRegion.Seoul, "01234", "01234", "강남역"),
                BusRoute("R1", "100", BusRouteType.TRUNK),
            )
            runCurrent()
            assertEquals(listOf(pin), service.pinnedRoutes.value)
            assertEquals(BusApiError.MissingApiKey, service.liveArrivals.value[pin.key]?.lastError)
            stop(first)

            val second = freshScope()
            plugin.onStart(second)
            runCurrent()
            assertEquals(listOf(pin), service.pinnedRoutes.value)
            assertEquals(listOf(pin), stores.pins.data.first())
            stop(second)

            // Simulate the host resetting each cached store before onResetData.
            stores.pins.updateData { emptyList() }
            stores.history.updateData { emptyMap() }
            stores.cities.updateData { TagoCitiesDocument() }
            f.host.fakeSecrets.wipeAll()
            f.host.fakeSettings.clear()
            plugin.onResetData()
            val third = freshScope()
            plugin.onStart(third)
            runCurrent()
            assertTrue(service.pinnedRoutes.value.isEmpty())
            assertTrue(service.liveArrivals.value.isEmpty())
            assertEquals(0, f.server.requestCount)
            stop(third)
        }
    }

    @Test fun debugKeySeedsOnlyOnceAndRespectsManualEdits() = runTest {
        BusTestFixture(this).use { fixture ->
            val secrets = fixture.host.fakeSecrets
            val name = PluginEntrypoint.KEY_API_KEY
            suspend fun startWith(defaultKey: String) {
                val plugin = PluginEntrypoint(defaultKey)
                val scope = CoroutineScope(backgroundScope.coroutineContext +
                    SupervisorJob(backgroundScope.coroutineContext[Job]))
                plugin.initialize(fixture.host)
                plugin.onStart(scope)
                runCurrent()
                plugin.onStop()
                scope.coroutineContext[Job]!!.cancelAndJoin()
            }
            startWith("")
            assertNull(secrets.getSecret(name))
            startWith("synthetic-default")
            assertEquals("synthetic-default", secrets.getSecret(name))
            secrets.putSecret(name, "manual")
            startWith("new-build")
            assertEquals("manual", secrets.getSecret(name))
            secrets.removeSecret(name)
            startWith("new-build")
            assertNull(secrets.getSecret(name))
        }
    }

    @Test fun firstDebugStartPreservesExistingKeyAndResetKeepsItCleared() = runTest {
        BusTestFixture(this).use { fixture ->
            val secrets = fixture.host.fakeSecrets
            val name = PluginEntrypoint.KEY_API_KEY
            secrets.putSecret(name, "already-saved")
            val plugin = PluginEntrypoint("synthetic-default")
            plugin.initialize(fixture.host)
            val first = CoroutineScope(backgroundScope.coroutineContext +
                SupervisorJob(backgroundScope.coroutineContext[Job]))
            plugin.onStart(first)
            runCurrent()
            assertEquals("already-saved", secrets.getSecret(name))
            plugin.onStop()
            first.coroutineContext[Job]!!.cancelAndJoin()
            secrets.wipeAll()
            fixture.host.dataStore("api_key_initialized.json", KeyInitializedSerializer).updateData { false }
            plugin.onResetData()
            plugin.onStart(backgroundScope)
            runCurrent()
            assertNull(secrets.getSecret(name))
            plugin.onStop()
        }
    }
}

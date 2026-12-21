package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import java.time.LocalTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PollingCoordinatorTest {
    private val stop = BusStop(TransitRegion.Seoul, "01234", "01234", "강남역")
    private val pin = PinnedBusRoute(PinnedKey("SEOUL", "01234", "R1"), stop, BusRoute("R1", "100", BusRouteType.TRUNK), 0)
    private class FakeProvider : BusProvider {
        var calls = 0
        var rows = emptyList<BusArrivalRow>()
        override suspend fun searchStops(region: TransitRegion, query: String) = emptyList<BusStop>()
        override suspend fun routesAtStop(stop: BusStop) = emptyList<BusRoute>()
        override suspend fun arrivalsAtStop(stop: BusStop): List<BusArrivalRow> { calls++; return rows }
    }
    @Test fun shortForegroundIntervalsPollAtTheSelectedDeadline() = runTest {
        for (seconds in listOf(15, 30)) {
            BusTestFixture(this).use { f ->
                f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
                f.host.fakeSettings.set(PluginEntrypoint.KEY_REFRESH_INTERVAL_SEC, seconds.toString())
                val provider = FakeProvider()
                val coordinator = PollingCoordinator(f.host, f.clock, mapOf("TOPIS" to provider),
                    ProviderQuota(f.clock, f.host.logger), backgroundScope, {}, {}, { _, _ -> })
                coordinator.start()
                coordinator.pinsChanged(listOf(pin))
                runCurrent()
                advanceTimeBy(seconds * 1000L - 1)
                runCurrent()
                assertEquals(1, provider.calls)
                advanceTimeBy(1)
                runCurrent()
                assertEquals(2, provider.calls)
                coordinator.stop()
            }
        }
    }

    @Test fun foregroundDefaultTimerAndManualReset() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val provider = FakeProvider()
            val quota = ProviderQuota(f.clock, f.host.logger)
            val outcomes = mutableListOf<PollOutcome>()
            val coordinator = PollingCoordinator(f.host, f.clock, mapOf("TOPIS" to provider), quota,
                backgroundScope, { outcomes += it }, {}, { _, _ -> })
            coordinator.start(); coordinator.pinsChanged(listOf(pin)); runCurrent()
            assertEquals(1, provider.calls)
            assertEquals("outcomes", 1, outcomes.size)
            advanceTimeBy(179_999); runCurrent()
            assertEquals(1, provider.calls)
            assertEquals("outcomes", 1, outcomes.size)
            advanceTimeBy(1); runCurrent()
            assertEquals(2, provider.calls)
            coordinator.refresh(); runCurrent()
            assertEquals(3, provider.calls)
            advanceTimeBy(179_999); runCurrent()
            assertEquals(3, provider.calls)
            coordinator.stop()
        }
    }
    @Test fun overnightWindowAndEqualEndpoints() = runTest {
        BusTestFixture(this).use { f ->
            f.host.interactiveFlow.value = false
            f.host.fakeSettings.set("active_hours_start", "22:00")
            f.host.fakeSettings.set("active_hours_end", "02:00")
            val p = FakeProvider()
            val c = PollingCoordinator(f.host, f.clock, mapOf("TOPIS" to p), ProviderQuota(f.clock, f.host.logger), backgroundScope, {}, {}, { _, _ -> })
            f.clock.simulateSleep(12L * 60 * 60 * 1000 + 59L * 60 * 1000) // 21:59 KST
            assertFalse(c.backgroundActive())
            f.clock.simulateSleep(60_000)
            assertTrue(c.backgroundActive())
            f.clock.simulateSleep(3L * 60 * 60 * 1000 + 59L * 60 * 1000)
            assertTrue(c.backgroundActive())
            f.clock.simulateSleep(60_000)
            assertFalse(c.backgroundActive())
            f.host.fakeSettings.set("active_hours_end", "22:00")
            assertFalse(c.backgroundActive())
            c.stop()
        }
    }
    @Test fun clearedActiveHourFieldsUseDefaults() = runTest {
        BusTestFixture(this).use { f ->
            f.host.interactiveFlow.value = false
            f.host.fakeSettings.set("active_hours_start", "")
            f.host.fakeSettings.set("active_hours_end", "")
            val provider = FakeProvider()
            val coordinator = PollingCoordinator(f.host, f.clock, mapOf("TOPIS" to provider),
                ProviderQuota(f.clock, f.host.logger), backgroundScope, {}, {}, { _, _ -> })
            assertTrue(coordinator.backgroundActive()) // 09:00 KST, inside default 06:00–23:00
            f.clock.simulateSleep(14L * 60 * 60 * 1000) // 23:00 KST
            assertFalse(coordinator.backgroundActive())
            coordinator.stop()
        }
    }


    @Test fun newRouteAtFreshStopGetsAnImmediateSnapshotButReorderingDoesNotPoll() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val provider = FakeProvider()
            val coordinator = PollingCoordinator(
                f.host, f.clock, mapOf("TOPIS" to provider), ProviderQuota(f.clock, f.host.logger),
                backgroundScope, {}, {}, { _, _ -> },
            )
            coordinator.start()
            coordinator.pinsChanged(listOf(pin))
            runCurrent()
            assertEquals(1, provider.calls)
            val second = pin.copy(key = pin.key.copy(routeId = "R2"), route = pin.route.copy(routeId = "R2"))
            coordinator.pinsChanged(listOf(pin, second))
            runCurrent()
            assertEquals(2, provider.calls)
            coordinator.pinsChanged(listOf(second, pin))
            runCurrent()
            assertEquals(2, provider.calls)
            coordinator.stop()
        }
    }
}

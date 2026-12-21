package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BusArrivalServiceTest {
    private val stop = BusStop(TransitRegion.Seoul, "01234", "01234", "강남역")
    private val route = BusRoute("R1", "100", BusRouteType.TRUNK)
    private class FakeProvider : BusProvider {
        var rows = listOf(BusArrivalRow("R1", null, RouteServiceStatus.RUNNING, null, null, null))
        var gate: CompletableDeferred<Unit>? = null
        var calls = 0
        var error: BusApiError? = null
        override suspend fun searchStops(region: TransitRegion, query: String) = emptyList<BusStop>()
        override suspend fun routesAtStop(stop: BusStop) = emptyList<BusRoute>()
        override suspend fun arrivalsAtStop(stop: BusStop): List<BusArrivalRow> {
            calls++
            gate?.await()
            error?.let { throw BusApiException(it) }
            return rows
        }
    }
    @Test fun oneStopSnapshotUpdatesPinnedRouteAndUnpinRetainsHistory() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val provider = FakeProvider()
            val service = DefaultBusArrivalService(f.host, TransitStores(f.host), f.clock, topis = provider)
            service.start(backgroundScope)
            service.pinRoute(stop, route)
            runCurrent()
            assertEquals(1, provider.calls)
            runCurrent()
            assertEquals(RouteServiceStatus.RUNNING, service.liveArrivals.value.values.single().latestArrival!!.serviceStatus)
            service.unpinRoute(PinnedKey.of(stop, route))
            runCurrent()
            assertTrue(service.liveArrivals.value.isEmpty())
            service.stop()
        }
    }
    @Test fun arrivalTypesUpgradeExistingPinsWithoutRepollingOrReordering() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val provider = FakeProvider()
            provider.rows = listOf(provider.rows.single().copy(routeType = BusRouteType.EXPRESS))
            val service = DefaultBusArrivalService(f.host, TransitStores(f.host), f.clock, gbis = provider)
            val place = stop.copy(region = TransitRegion.Gyeonggi)
            val first = service.pinRoute(place, route.copy(routeId = "R2"))
            val second = service.pinRoute(place, route.copy(routeType = BusRouteType.OTHER))
            service.start(backgroundScope)
            runCurrent()
            val updated = second.copy(route = second.route.copy(routeType = BusRouteType.EXPRESS))
            assertEquals(listOf(first, updated), service.pinnedRoutes.value)
            assertEquals(1, provider.calls)
            service.stop()
        }
    }

    @Test fun stoppedRunCannotPublishHeldResponse() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val provider = FakeProvider()
            val gate = CompletableDeferred<Unit>()
            provider.gate = gate
            val service = DefaultBusArrivalService(f.host, TransitStores(f.host), f.clock, topis = provider)
            service.start(backgroundScope)
            service.pinRoute(stop, route)
            runCurrent()
            assertTrue(service.liveArrivals.value.values.single().isRefreshing)
            service.stop()
            gate.complete(Unit)
            runCurrent()
            assertFalse(service.liveArrivals.value.values.single().isRefreshing)
            assertNull(service.liveArrivals.value.values.single().latestArrival)
        }
    }
    @Test fun failedSnapshotKeepsValuesAndValidOmissionClearsOneRoute() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val provider = FakeProvider()
            val second = BusRoute("R2", "200", BusRouteType.BRANCH)
            val service = DefaultBusArrivalService(f.host, TransitStores(f.host), f.clock, topis = provider)
            service.start(backgroundScope)
            service.pinRoute(stop, route)
            service.pinRoute(stop, second)
            runCurrent()
            assertEquals(1, provider.calls)
            val before = service.liveArrivals.value
            assertEquals(2, before.size)
            provider.error = BusApiError.NetworkError("offline")
            service.refreshNow(); runCurrent()
            assertEquals(2, provider.calls)
            assertEquals(before.values.map { it.latestArrival }, service.liveArrivals.value.values.map { it.latestArrival })
            assertTrue(service.liveArrivals.value.values.all { it.lastError is BusApiError.NetworkError })
            provider.error = null
            service.refreshNow(); runCurrent()
            assertEquals(3, provider.calls)
            val state = service.liveArrivals.value
            assertEquals(RouteServiceStatus.RUNNING, state.getValue(PinnedKey.of(stop, route)).latestArrival!!.serviceStatus)
            assertEquals(RouteServiceStatus.NO_ARRIVAL_INFO, state.getValue(PinnedKey.of(stop, second)).latestArrival!!.serviceStatus)
            assertTrue(state.values.all { it.lastError == null && !it.isRefreshing })
            service.stop()
        }
    }
    @Test fun repeatedManualRefreshCancelsHeldRequest() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val provider = FakeProvider()
            val service = DefaultBusArrivalService(f.host, TransitStores(f.host), f.clock, topis = provider)
            service.start(backgroundScope)
            val gate = CompletableDeferred<Unit>()
            provider.gate = gate
            service.pinRoute(stop, route)
            runCurrent()
            assertEquals(1, provider.calls)
            provider.gate = null
            service.refreshNow(); runCurrent()
            assertEquals(2, provider.calls)
            assertFalse(service.liveArrivals.value.values.single().isRefreshing)
            assertNotNull(service.liveArrivals.value.values.single().latestArrival)
            gate.complete(Unit)
            runCurrent()
            assertEquals(2, provider.calls)
            service.stop()
        }
    }

}

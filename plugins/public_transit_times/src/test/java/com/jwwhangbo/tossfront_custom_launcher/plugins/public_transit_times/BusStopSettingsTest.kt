package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BusStopSettingsTest {
    private val stop = BusStop(TransitRegion.Seoul, "01234", "01234", "서울역")
    private val route = BusRoute("R", "100", BusRouteType.TRUNK, "종로", 4)

    @Test fun searchKeepsLoopVisitsAndBackPreservesResults() = runTest {
        BusTestFixture(this).use { fixture ->
            val engine = DefaultBusArrivalService(fixture.host, TransitStores(fixture.host), fixture.clock)
            val fake = object : BusArrivalService by engine {
                override suspend fun searchStops(region: TransitRegion, query: String): Result<List<BusStop>> {
                    assertEquals("서울역", query)
                    return Result.success(listOf(stop, stop))
                }

                override suspend fun getRoutesAtStop(stop: BusStop) =
                    Result.success(listOf(route, route, route.copy(stopSequence = 12)))
            }
            val screen = BusStopSettingsState(fake, this, false)
            screen.add()
            screen.edit(" 서울역 ")
            screen.search()
            runCurrent()
            assertEquals(Lookup.Ready(listOf(stop)), screen.stops.state)
            screen.open(stop)
            runCurrent()
            assertEquals(Lookup.Ready(listOf(route, route.copy(stopSequence = 12))), screen.routes.state)
            screen.back { fail("Expected search page") }
            assertEquals(BusStopSettingsState.Page.Search, screen.page)
            assertEquals(Lookup.Ready(listOf(stop)), screen.stops.state)
            screen.select(TransitRegion.Gyeonggi)
            assertEquals("", screen.query)
            assertEquals(Lookup.Idle, screen.stops.state)
        }
    }

    @Test fun newerSearchSupersedesPendingResultAndRetryClearsFailure() = runTest {
        val lookup = SettingsLookup<BusStop>(this)
        val gate = CompletableDeferred<Unit>()
        lookup.load { gate.await(); Result.success(listOf(stop)) }
        runCurrent()
        assertEquals(Lookup.Loading, lookup.state)
        val error = BusApiError.NetworkError("offline")
        lookup.load { Result.failure(BusApiException(error)) }
        runCurrent()
        gate.complete(Unit)
        runCurrent()
        assertEquals(Lookup.Failed(error), lookup.state)
        lookup.load { Result.success(emptyList()) }
        runCurrent()
        assertEquals(Lookup.Ready(emptyList<BusStop>()), lookup.state)
    }

    @Test fun pinsAreEditableWithoutStartingThePlugin() = runTest {
        BusTestFixture(this).use { fixture ->
            val stores = TransitStores(fixture.host)
            val engine = DefaultBusArrivalService(fixture.host, stores, fixture.clock)
            val screen = BusStopSettingsState(engine, this, false)
            val failSave = { fail("Unexpected write error") }
            screen.save(failSave) { pinRoute(stop, route) }
            runCurrent()
            screen.save(failSave) { pinRoute(stop, route.copy(stopSequence = 12)) }
            runCurrent()
            val pins = engine.savedPins.first()
            assertEquals(2, pins.size)
            screen.save(failSave) { reorderPinnedRoutes(pins.movePin(pins.last().key, -1)) }
            runCurrent()
            assertEquals(pins.reversed(), stores.pins.data.first())
            screen.save(failSave) { unpinRoute(pins.first().key) }
            runCurrent()
            assertEquals(listOf(pins.last()), engine.savedPins.first())
            assertEquals(0, fixture.server.requestCount)
        }
    }

    @Test fun failedSaveCanBeRetriedAndDoubleTapDoesNotWriteTwice() = runTest {
        BusTestFixture(this).use { fixture ->
            val engine = DefaultBusArrivalService(fixture.host, TransitStores(fixture.host), fixture.clock)
            val screen = BusStopSettingsState(engine, this, true)
            var failures = 0
            screen.save({ failures++ }) { throw IOException() }
            screen.save({ fail() }) { fail("Second write while busy") }
            runCurrent()
            assertEquals(1, failures)
            assertFalse(screen.saving)
            screen.save({ fail() }) { pinRoute(stop, route) }
            runCurrent()
            assertEquals(route, engine.savedPins.first().single().route)
        }
    }
}

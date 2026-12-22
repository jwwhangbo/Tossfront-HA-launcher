package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.MockResponse
import org.junit.Assert.*
import org.junit.Test

class BusArrivalsSectionTest {
    private val stop = BusStop(TransitRegion.Gyeonggi, "001", "02134", "수원역")
    private val route = BusRoute("0007", "9404", BusRouteType.EXPRESS)
    private val key = PinnedKey.of(stop, route)
    private fun bus(eta: Int) = ApproachingBus(eta, 2, 12, null, null, null, false, false, null, false)

    @Test fun refreshAgeChangesOnlyAtTenSecondsThirtySecondsAndWholeMinutes() {
        val elapsed = listOf(-1L, 0L, 9_999L, 10_000L, 29_999L, 30_000L, 59_999L, 60_000L, 119_999L, 120_000L, 299_999L)
        assertEquals(listOf(0L, 0L, 0L, 10L, 10L, 30L, 30L, 60L, 60L, 120L, 240L), elapsed.map(::refreshAgeSeconds))
    }

    @Test fun badgesMatchProviderBackgroundAndTextPairs() {
        val seoul = TransitRegion.Seoul
        val gg = TransitRegion.Gyeonggi
        assertEquals(RouteBadgeColors(Color.Red, Color.White), BusRouteType.EXPRESS.badgeColors(gg))
        assertEquals(RouteBadgeColors(Color(0xFFBD1D1E), Color.White), BusRouteType.EXPRESS.badgeColors(seoul))
        assertEquals(RouteBadgeColors(Color(0xFFEFE600), Color.Black), BusRouteType.TOWN.badgeColors(gg))
        assertEquals(RouteBadgeColors(Color(0xFF9DEC6F), Color.Black), BusRouteType.TOWN.badgeColors(seoul))
        assertEquals(RouteBadgeColors(Color(0xFF808080), Color.White), BusRouteType.AIRPORT.badgeColors(gg))
        assertEquals(RouteBadgeColors(Color(0xFFC3EFF8), Color.Black), BusRouteType.AIRPORT.badgeColors(seoul))
        assertEquals(RouteBadgeColors(Color(0xFF01549A), Color(0xFFFFD919)), BusRouteType.NIGHT.badgeColors(seoul))
        assertEquals(RouteBadgeColors(Color(0xFFDBBB3B), Color.Black), BusRouteType.CIRCULAR.badgeColors(seoul))
        assertEquals(RouteBadgeColors(Color.Blue, Color.White), BusRouteType.SEATED.badgeColors(gg))
        val tago = TransitRegion.TagoCity("26", "부산")
        assertEquals(RouteBadgeColors(Color(0xFF4569CF), Color.White), category("간선").badgeColors(tago))
    }

    @Test fun groupsPreserveVisitOrderAndSeparateRegionsWithTheSameStopId() {
        fun pin(place: BusStop, sequence: Int): PinnedBusRoute {
            val visit = route.copy(stopSequence = sequence)
            return PinnedBusRoute(PinnedKey.of(place, visit), place, visit, 0)
        }
        val a = pin(stop, 4)
        val b = pin(stop.copy(region = TransitRegion.Seoul), 4)
        val c = pin(stop, 17)
        val groups = listOf(a, b, c).byStop()
        assertEquals(listOf(listOf(a, c), listOf(b)), groups.values.toList())
    }

    @Test fun countdownExpiresWithoutFreezingOrInventingASecondBus() {
        val data = LiveBusArrival(key, RouteServiceStatus.RUNNING, bus(180), bus(660), null, 0)
        assertEquals(listOf(3L, 11L), data.predictions(0).map { it.minutes })
        assertEquals(1L, data.predictions(120_000).first().minutes)
        assertEquals(1L, data.predictions(210_000).first().minutes)
        assertEquals(8L, data.predictions(211_000).single().minutes)
        assertTrue(data.predictions(331_000).isEmpty())
        assertTrue(data.copy(serviceStatus = RouteServiceStatus.SERVICE_ENDED).predictions(0).isEmpty())
        assertTrue(data.copy(firstBus = bus(120).copy(isAtStop = true), secondBus = null)
            .predictions(31_000).isEmpty())
    }

    @Test fun ageingSnapshotDoesNotFlashArrivingWhileTheNextPollIsInFlight() {
        // Fresh 78s ETA, poll fires at 15s, response lands at 19s with a 75s ETA.
        val a = LiveBusArrival(key, RouteServiceStatus.RUNNING, bus(78), null, null, 0)
        val idle = PinnedArrivalState(latestArrival = a)
        val polling = idle.copy(isRefreshing = true, refreshStartedAtEpochMs = 15_000)
        val landed = PinnedArrivalState(latestArrival = a.copy(firstBus = bus(75), fetchedAtEpochMs = 19_000))
        val shown = listOf(idle.predictions(0), polling.predictions(15_000), polling.predictions(18_999),
            landed.predictions(19_000)).map { it.first().minutes }
        assertEquals(listOf(2L, 2L, 2L, 2L), shown)
        // Without the in-flight hold the same snapshot would have ticked down to 1분.
        assertEquals(1L, idle.predictions(18_999).first().minutes)
    }

    @Test fun arrivingComesOnlyFromTheProviderSnapshot() {
        val fresh = LiveBusArrival(key, RouteServiceStatus.RUNNING, bus(60), bus(61), null, 0)
        assertEquals(listOf(0L, 2L), fresh.predictions(0).map { it.minutes })
        assertEquals(listOf(0L, 1L), fresh.predictions(30_000).map { it.minutes })
        val atStop = fresh.copy(firstBus = bus(240).copy(isAtStop = true), secondBus = null)
        assertEquals(0L, atStop.predictions(30_000).single().minutes)
    }

    @Test fun realAdapterFeedsTheCardAndManualRefreshClearsAnOmittedBus() = runBlocking {
        BusTestFixture(TestScope()).use { fixture ->
            fixture.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val service = DefaultBusArrivalService(fixture.host, TransitStores(fixture.host), fixture.clock)
            service.pinRoute(stop, route)
            val run = Job(coroutineContext[Job])
            try {
                fixture.server.enqueue(MockResponse().setBody("""
                    {"response":{"msgHeader":{"resultCode":0},"msgBody":{"busArrivalList":{
                      "routeId":"0007","predictTimeSec1":180,"locationNo1":2,
                      "remainSeatCnt1":0,"predictTimeSec2":660,"remainSeatCnt2":12
                    }}}}
                """.trimIndent()))
                service.start(CoroutineScope(coroutineContext + run))
                withTimeout(5_000) {
                    val first = service.liveArrivals.first { it[key]?.latestArrival != null }
                    val predictions = first.getValue(key).latestArrival!!.predictions(fixture.clock.millis())
                    assertEquals(listOf(3L, 11L), predictions.map { it.minutes })
                    assertEquals(listOf(0, 12), predictions.map { it.bus.remainingSeats })
                    assertEquals(2, predictions.first().bus.stopsRemaining)
                    fixture.server.enqueue(MockResponse().setBody("""{"response":{"msgHeader":{"resultCode":4}}}"""))
                    service.refreshNow()
                    val empty = service.liveArrivals.first {
                        it[key]?.latestArrival?.serviceStatus == RouteServiceStatus.NO_ARRIVAL_INFO
                    }
                    assertTrue(empty.getValue(key).latestArrival!!.predictions(fixture.clock.millis()).isEmpty())
                    assertEquals(2, fixture.server.requestCount)
                }
            } finally {
                service.stop()
                run.cancelAndJoin()
            }
        }
    }
}

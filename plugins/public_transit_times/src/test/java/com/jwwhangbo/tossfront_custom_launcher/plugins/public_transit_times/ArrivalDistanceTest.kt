package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import org.junit.Assert.assertEquals
import org.junit.Test

class ArrivalDistanceTest {
    private fun checkCountdown(stop: BusStop, row: BusArrivalRow) {
        val key = PinnedKey.of(stop, BusRoute(row.routeId, "100", BusRouteType.REGULAR))
        val arrival = LiveBusArrival(key, row.serviceStatus, row.firstBus, row.secondBus, null, 0)
        assertEquals(11, row.firstBus?.stopsRemaining)
        assertEquals(listOf(6L, 6L), listOf(0L, 31_000L).map { arrival.predictions(it).singleOrNull()?.minutes })
    }

    @Test fun topisDistantArrival() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val stop = BusStop(TransitRegion.Seoul, "01234", "01234", "강남역")
            val provider = TopisProvider(BusTransport(f.host))
            for (flag in listOf(0, 1)) {
                f.server.enqueue(MockResponse().setBody("""
                    {"msgHeader":{"headerCd":"0"},"msgBody":{"itemList":{
                      "busRouteId":"A","traTime1":360,"arrmsg1":"6분후[11번째 전]","isArrive1":$flag,
                      "traTime2":540,"isArrive2":1
                    }}}
                """.trimIndent()))
                val row = provider.arrivalsAtStop(stop).single()
                assertEquals(false, row.secondBus?.isAtStop)
                checkCountdown(stop, row.copy(secondBus = null))
            }
        }
    }

    @Test fun topisKeepsExplicitArrivalSignals() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val stop = BusStop(TransitRegion.Seoul, "01234", "01234", "강남역")
            f.server.enqueue(MockResponse().setBody("""
                {"msgHeader":{"headerCd":"0"},"msgBody":{"itemList":{
                  "busRouteId":"A","traTime1":0,"isArrive1":"1",
                  "traTime2":30,"arrmsg2":"곧 도착","isArrive2":"0"
                }}}
            """.trimIndent()))
            val row = TopisProvider(BusTransport(f.host)).arrivalsAtStop(stop).single()
            assertEquals(true, row.firstBus?.isAtStop)
            assertEquals(true, row.secondBus?.isAtStop)
        }
    }

    @Test fun tagoDistantArrival() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val stop = BusStop(TransitRegion.TagoCity("26", "부산광역시"), "N001", null, "부산역")
            f.server.enqueue(MockResponse().setBody("""
                {"response":{"header":{"resultCode":"00"},"body":{"totalCount":1,"items":{"item":{
                  "routeid":"A","arrtime":360,"arrprevstationcnt":11
                }}}}}
            """.trimIndent()))
            checkCountdown(stop, TagoProvider(BusTransport(f.host)).arrivalsAtStop(stop).single())
        }
    }
}

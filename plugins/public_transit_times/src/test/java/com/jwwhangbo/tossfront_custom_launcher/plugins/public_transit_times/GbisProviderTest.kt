package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import org.junit.Assert.*
import org.junit.Test

class GbisProviderTest {
    @Test fun arrivalSlotsPreserveSecondsSeatsAndVehicleTypes() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val body = """{"response":{"msgHeader":{"resultCode":0},"msgBody":{"busArrivalList":{"routeId":"0007","predictTimeSec1":61,"predictTime1":5,"remainSeatCnt1":0,"lowPlate1":2,"stateCd1":1,"locationNo1":0,"predictTimeSec2":0,"predictTime2":4,"remainSeatCnt2":-1}}}}"""
            f.server.enqueue(MockResponse().setBody(body))
            val rows = GbisProvider(BusTransport(f.host)).arrivalsAtStop(BusStop(TransitRegion.Gyeonggi,"001","02134","수원역"))
            assertEquals(61, rows.single().firstBus!!.etaSeconds)
            assertEquals(0, rows.single().firstBus!!.remainingSeats)
            assertTrue(rows.single().firstBus!!.isDoubleDecker)
            assertTrue(rows.single().firstBus!!.isAtStop)
            assertEquals(240, rows.single().secondBus!!.etaSeconds)
            assertNull(rows.single().secondBus!!.remainingSeats)
            assertTrue(f.server.takeRequest().path!!.contains("getBusArrivalListv2"))
        }
    }
    @Test fun intermediateStopArrivalKeepsCountdownUntilNextPoll() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val provider = GbisProvider(BusTransport(f.host))
            val stop = BusStop(TransitRegion.Gyeonggi, "001", "02134", "수원역")
            val key = PinnedKey.of(stop, BusRoute("0007", "9404", BusRouteType.EXPRESS))
            for (state in listOf(2, 1)) {
                f.server.enqueue(MockResponse().setBody("""
                    {"response":{"msgHeader":{"resultCode":0},"msgBody":{"busArrivalList":{
                      "routeId":"0007","predictTimeSec1":360,"locationNo1":11,"stateCd1":$state,
                      "predictTimeSec2":0,"predictTime2":9,"locationNo2":15,"stateCd2":$state
                    }}}}
                """.trimIndent()))
                val row = provider.arrivalsAtStop(stop).single()
                val data = LiveBusArrival(key, row.serviceStatus, row.firstBus, null, null, 0)
                assertEquals(6L, data.predictions(0).singleOrNull()?.minutes)
                assertEquals(6L, data.predictions(31_000).singleOrNull()?.minutes)
                assertFalse(row.secondBus!!.isAtStop)
                assertEquals(540, row.secondBus!!.etaSeconds)
            }
        }
    }

    @Test fun routeLookupUsesGbisCodesBeforeNames() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val codes = listOf(11, 12, 13, 14, 15, 16, 17, 21, 22, 23, 30, 41, 42, 43, 51, 52, 53, 99)
            val routes = codes.joinToString { code ->
                """{"routeId":"$code","routeName":"A","routeTypeCd":"$code","routeTypeName":"간선버스"}"""
            }
            f.server.enqueue(MockResponse().setBody("""
                {"response":{"msgHeader":{"resultCode":0},"msgBody":{"busRouteList":[$routes]}}}
            """.trimIndent()))
            val stop = BusStop(TransitRegion.Gyeonggi, "001", null, "수원역")
            val types = GbisProvider(BusTransport(f.host)).routesAtStop(stop).map { it.routeType }
            assertEquals(listOf(
                BusRouteType.EXPRESS, BusRouteType.SEATED, BusRouteType.REGULAR,
                BusRouteType.EXPRESS, BusRouteType.REGULAR, BusRouteType.EXPRESS, BusRouteType.EXPRESS,
                BusRouteType.EXPRESS, BusRouteType.SEATED, BusRouteType.REGULAR, BusRouteType.TOWN,
                BusRouteType.INTERCITY, BusRouteType.INTERCITY, BusRouteType.INTERCITY,
                BusRouteType.AIRPORT, BusRouteType.AIRPORT, BusRouteType.AIRPORT, BusRouteType.TRUNK,
            ), types)
        }
    }

    @Test fun listShapesAndMalformedStop() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val p = GbisProvider(BusTransport(f.host))
            fun body(rows: String) = """{"response":{"msgHeader":{"resultCode":0},"msgBody":{"busStationList":$rows}}}"""
            f.server.enqueue(MockResponse().setBody(body("null")))
            assertTrue(p.searchStops(TransitRegion.Gyeonggi, "x").isEmpty())
            f.server.enqueue(MockResponse().setBody(body("""{"stationId":"001","mobileNo":" 02134 ","stationName":"수원역"}""")))
            assertEquals("02134", p.searchStops(TransitRegion.Gyeonggi, "x").single().stopNumber)
            f.server.enqueue(MockResponse().setBody(body("""[{"stationId":"001","stationName":"수원역"},{"stationId":"002","stationName":"강남역"}]""")))
            assertEquals(2, p.searchStops(TransitRegion.Gyeonggi, "x").size)
            f.server.enqueue(MockResponse().setBody(body("""[{"stationId":"001"},42]""")))
            try { p.searchStops(TransitRegion.Gyeonggi, "x"); fail("Expected failure") }
            catch (e: BusApiException) { assertTrue(e.error is BusApiError.ProviderError) }
        }
    }
    @Test fun populatedSlotWithMissingEtaRejectsStop() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            f.server.enqueue(MockResponse().setBody("""{"response":{"msgHeader":{"resultCode":0},"msgBody":{"busArrivalList":[{"routeId":"A","predictTime1":2},{"routeId":"B","vehId1":"V1"}]}}}"""))
            try { GbisProvider(BusTransport(f.host)).arrivalsAtStop(BusStop(TransitRegion.Gyeonggi, "001", null, "수원역")); fail("Expected rejection") }
            catch (e: BusApiException) { assertTrue(e.error is BusApiError.ProviderError) }
        }
    }

    @Test fun noDataAndMalformedBody() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val p = GbisProvider(BusTransport(f.host))
            f.server.enqueue(MockResponse().setBody("""{"response":{"msgHeader":{"resultCode":4}}}"""))
            assertTrue(p.searchStops(TransitRegion.Gyeonggi, "x").isEmpty())
            f.server.enqueue(MockResponse().setBody("""{"response":{"msgHeader":{"resultCode":0},"msgBody":null}}"""))
            try { p.searchStops(TransitRegion.Gyeonggi, "x"); fail("Expected malformed body") }
            catch (e: BusApiException) { assertTrue(e.error is BusApiError.ProviderError) }
        }
    }

    @Test fun routeAndArrivalListShapesAndRequestParameters() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val p = GbisProvider(BusTransport(f.host))
            val stop = BusStop(TransitRegion.Gyeonggi, "001", null, "수원역")
            fun body(name: String, rows: String) = """{"response":{"msgHeader":{"resultCode":0},"msgBody":{"$name":$rows}}}"""
            f.server.enqueue(MockResponse().setBody(body("busRouteList", "null")))
            assertTrue(p.routesAtStop(stop).isEmpty())
            f.server.enqueue(MockResponse().setBody(body("busRouteList", """{"routeId":"A","routeName":"100","staOrder":4,"routeTypeName":"간선버스"}""")))
            assertEquals(BusRouteType.TRUNK, p.routesAtStop(stop).single().routeType)
            f.server.enqueue(MockResponse().setBody(body("busRouteList", """[{"routeId":"A","routeName":"100"},{"routeId":"B","routeName":"200"}]""")))
            assertEquals(2, p.routesAtStop(stop).size)
            repeat(3) {
                val url = f.server.takeRequest().requestUrl!!
                assertEquals("/6410000/busstationservice/v2/getBusStationViaRouteListv2", url.encodedPath)
                assertEquals("001", url.queryParameter("stationId"))
                assertEquals("json", url.queryParameter("format"))
            }
            f.server.enqueue(MockResponse().setBody(body("busArrivalList", "null")))
            assertTrue(p.arrivalsAtStop(stop).isEmpty())
            val arrivals = """[{"routeId":"A","routeTypeCd":11,"predictTimeSec1":61,"remainSeatCnt1":15,"crowded1":4},{"routeId":"B","predictTime1":2}]"""
            f.server.enqueue(MockResponse().setBody(body("busArrivalList", arrivals)))
            val rows = p.arrivalsAtStop(stop)
            assertEquals(2, rows.size)
            assertEquals(BusRouteType.EXPRESS, rows[0].routeType)
            assertNull(rows[1].routeType)
            assertEquals(15, rows[0].firstBus!!.remainingSeats)
            assertEquals(BusCrowding.VERY_CROWDED, rows[0].firstBus!!.crowding)
            repeat(2) {
                val url = f.server.takeRequest().requestUrl!!
                assertEquals("/6410000/busarrivalservice/v2/getBusArrivalListv2", url.encodedPath)
                assertEquals("001", url.queryParameter("stationId"))
                assertEquals("json", url.queryParameter("format"))
            }
            f.server.enqueue(MockResponse().setBody("""{"response":{"msgHeader":{"resultCode":4}}}"""))
            assertTrue(p.arrivalsAtStop(stop).isEmpty())
        }
    }

    @Test fun crowdingOnlyRoutesIgnoreZeroPlaceholderSeats() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val body = """{"response":{"msgHeader":{"resultCode":0},"msgBody":{"busArrivalList":[
                {"routeId":"regular","routeTypeCd":13,"predictTimeSec1":120,"remainSeatCnt1":0,"crowded1":1,"predictTimeSec2":480,"remainSeatCnt2":0,"crowded2":3},
                {"routeId":"town","routeTypeCd":30,"predictTimeSec1":180,"remainSeatCnt1":0,"crowded1":0},
                {"routeId":"express-full","routeTypeCd":11,"predictTimeSec1":90,"remainSeatCnt1":0,"crowded1":4},
                {"routeId":"semi-public-full","routeTypeCd":17,"predictTimeSec1":150,"remainSeatCnt1":0,"crowded1":3},
                {"routeId":"untyped-crowded","predictTimeSec1":200,"remainSeatCnt1":0,"crowded1":2},
                {"routeId":"regular-seats","routeTypeCd":13,"predictTimeSec1":240,"remainSeatCnt1":8,"crowded1":0}
            ]}}}"""
            f.server.enqueue(MockResponse().setBody(body))
            val stop = BusStop(TransitRegion.Gyeonggi, "001", "02134", "수원역")
            val rows = GbisProvider(BusTransport(f.host)).arrivalsAtStop(stop).associateBy { it.routeId }

            assertNull(rows.getValue("regular").firstBus!!.remainingSeats)
            assertEquals(BusCrowding.LOW, rows.getValue("regular").firstBus!!.crowding)
            assertNull(rows.getValue("regular").secondBus!!.remainingSeats)
            assertEquals(BusCrowding.CROWDED, rows.getValue("regular").secondBus!!.crowding)

            assertNull(rows.getValue("town").firstBus!!.remainingSeats)
            assertNull(rows.getValue("town").firstBus!!.crowding)

            assertEquals(0, rows.getValue("express-full").firstBus!!.remainingSeats)
            assertEquals(BusCrowding.VERY_CROWDED, rows.getValue("express-full").firstBus!!.crowding)

            assertEquals(0, rows.getValue("semi-public-full").firstBus!!.remainingSeats)
            assertEquals(BusRouteType.EXPRESS, rows.getValue("semi-public-full").routeType)

            assertNull(rows.getValue("untyped-crowded").firstBus!!.remainingSeats)
            assertEquals(BusCrowding.NORMAL, rows.getValue("untyped-crowded").firstBus!!.crowding)

            assertEquals(8, rows.getValue("regular-seats").firstBus!!.remainingSeats)
        }
    }

}

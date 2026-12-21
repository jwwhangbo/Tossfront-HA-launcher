package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import org.junit.Assert.*
import org.junit.Test

class TopisProviderTest {
    @Test fun numericLookupMergesStopsAndLoopVisitsRemainDistinct() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val p = TopisProvider(BusTransport(f.host))
            val row = """{"arsId":"01234","stNm":"강남역","busRouteId":"0007","rtNm":"472","routeType":3,"staOrd":"4"}"""
            val loop = """{"arsId":"01234","stNm":"강남역","busRouteId":"0007","rtNm":"472","staOrd":"17"}"""
            fun envelope(body: String) = """{"msgHeader":{"headerCd":"0"},"msgBody":{"itemList":$body}}"""
            f.server.enqueue(MockResponse().setBody(envelope("[$row]")))
            f.server.enqueue(MockResponse().setBody(envelope("[$row,{\"arsId\":\"00000\",\"stNm\":\"virtual\"}]")))
            val stops = p.searchStops(TransitRegion.Seoul, "01234")
            assertEquals(1, stops.size)
            assertEquals("01234", stops.single().stopId)
            assertTrue(f.server.takeRequest().path!!.contains("getStationByUid"))
            assertTrue(f.server.takeRequest().path!!.contains("getStationByName"))
            f.server.enqueue(MockResponse().setBody(envelope("[$row,$loop]")))
            val routes = p.routesAtStop(stops.single())
            assertEquals(listOf(4, 17), routes.map { it.stopSequence })
            assertEquals(listOf(BusRouteType.TRUNK, BusRouteType.OTHER), routes.map { it.routeType })
        }
    }
    @Test fun malformedStopFailsWholeSearch() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            f.server.enqueue(MockResponse().setBody("""{"msgHeader":{"headerCd":"0"},"msgBody":{"itemList":[{"arsId":"01234"}]}}"""))
            try { TopisProvider(BusTransport(f.host)).searchStops(TransitRegion.Seoul, "강남") ; fail("Expected failure") }
            catch (e: BusApiException) { assertTrue(e.error is BusApiError.ProviderError) }
        }
    }
    @Test fun crowdingAndTerminalSecondSlot() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            f.server.enqueue(MockResponse().setBody("""{"msgHeader":{"headerCd":"0"},"msgBody":{"itemList":{"busRouteId":"A","routeType":"5","staOrd":"4","traTime1":"61","rerdie_Div1":"4","reride_Num1":"5","arrmsg2":"운행종료","traTime2":"0"}}}"""))
            val row = TopisProvider(BusTransport(f.host)).arrivalsAtStop(BusStop(TransitRegion.Seoul,"01234","01234","강남역")).single()
            assertEquals(BusRouteType.CIRCULAR, row.routeType)
            assertEquals(BusCrowding.CROWDED, row.firstBus!!.crowding)
            assertNull(row.secondBus)
        }
    }

    @Test fun emptyHeaderAndMalformedBody() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val p = TopisProvider(BusTransport(f.host))
            f.server.enqueue(MockResponse().setBody("""{"msgHeader":{"headerCd":"4"}}"""))
            assertTrue(p.searchStops(TransitRegion.Seoul, "강남").isEmpty())
            f.server.enqueue(MockResponse().setBody("""{"msgHeader":{"headerCd":"0"},"msgBody":null}"""))
            try { p.searchStops(TransitRegion.Seoul, "강남"); fail("Expected malformed body") }
            catch (e: BusApiException) { assertTrue(e.error is BusApiError.ProviderError) }
        }
    }

    @Test fun nullItemListAndExactUidRequest() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val p = TopisProvider(BusTransport(f.host))
            f.server.enqueue(MockResponse().setBody("""{"msgHeader":{"headerCd":"0"},"msgBody":{"itemList":null}}"""))
            assertTrue(p.routesAtStop(BusStop(TransitRegion.Seoul,"01234","01234","강남역")).isEmpty())
            val url = f.server.takeRequest().requestUrl!!
            assertEquals("/api/rest/stationinfo/getStationByUid", url.encodedPath)
            assertEquals("01234", url.queryParameter("arsId"))
            assertEquals("json", url.queryParameter("resultType"))
        }
    }

}

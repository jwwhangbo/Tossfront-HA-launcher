package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import org.junit.Assert.*
import org.junit.Test

class TagoProviderTest {
    private val city = TransitRegion.TagoCity("26", "부산광역시")
    private val stop = BusStop(city, "N001", "00123", "부산역")
    private fun response(items: String, count: Int) = """{"response":{"header":{"resultCode":"00"},"body":{"totalCount":$count,"items":$items}}}"""
    @Test fun groupsInterleavedRoutesAndUsesCorrectParameterCase() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val p = TagoProvider(BusTransport(f.host))
            val rows = listOf("A" to 330, "B" to 20, "A" to 60, "A" to 120).joinToString(",") { (id, eta) -> """{"routeid":"$id","arrtime":$eta,"routetp":"${if (eta == 60) "좌석버스" else "미분류"}"}""" }
            f.server.enqueue(MockResponse().setBody(response("""{"item":[$rows]}""", 4)))
            val result = p.arrivalsAtStop(stop).associateBy { it.routeId }
            assertEquals(listOf(60,120), listOf(result.getValue("A").firstBus!!.etaSeconds, result.getValue("A").secondBus!!.etaSeconds))
            assertEquals(BusRouteType.SEATED, result.getValue("A").routeType)
            assertNull(result.getValue("B").routeType)
            assertEquals(20, result.getValue("B").firstBus!!.etaSeconds)
            assertNull(result.getValue("B").secondBus)
            val request = f.server.takeRequest().requestUrl!!
            assertEquals("N001", request.queryParameter("nodeId"))
            assertNull(request.queryParameter("nodeid"))
            assertEquals("100", request.queryParameter("numOfRows"))
        }
    }
    @Test fun numericSearchAndMalformedStopAreStrict() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val p = TagoProvider(BusTransport(f.host))
            f.server.enqueue(MockResponse().setBody(response("\"\"", 0)))
            assertTrue(p.searchStops(city, "00123").isEmpty())
            assertEquals("00123", f.server.takeRequest().requestUrl!!.queryParameter("nodeNo"))
            f.server.enqueue(MockResponse().setBody(response("""{"item":{"nodeid":"N001"}}""", 1)))
            try { p.searchStops(city, "busan"); fail("Expected failure") }
            catch (e: BusApiException) { assertTrue(e.error is BusApiError.ProviderError) }
            assertEquals("busan", f.server.takeRequest().requestUrl!!.queryParameter("nodeNm"))
        }
    }
    @Test fun routeCategoryAndMalformedEnvelope() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val p = TagoProvider(BusTransport(f.host))
            f.server.enqueue(MockResponse().setBody(response("""{"item":{"routeid":"R1","routeno":100,"routetp":"급행버스"}}""", 1)))
            val route = p.routesAtStop(stop).single()
            assertEquals("100", route.routeNumber)
            assertEquals(BusRouteType.EXPRESS, route.routeType)
            assertEquals("N001", f.server.takeRequest().requestUrl!!.queryParameter("nodeid"))
            f.server.enqueue(MockResponse().setBody(response("""{"item":[{"routeid":"A","arrtime":5},12]}""", 2)))
            try { p.arrivalsAtStop(stop); fail("Expected malformed envelope") }
            catch (e: BusApiException) { assertTrue(e.error is BusApiError.ProviderError) }
        }
    }

    @Test fun nameSearchAndEmptyItemsUseExactParameters() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val p = TagoProvider(BusTransport(f.host))
            f.server.enqueue(MockResponse().setBody(response("\"\"", 0)))
            assertTrue(p.searchStops(city, "부산역").isEmpty())
            val search = f.server.takeRequest().requestUrl!!
            assertEquals("/1613000/BusSttnInfoInqireService/getSttnNoList", search.encodedPath)
            assertEquals("부산역", search.queryParameter("nodeNm"))
            assertNull(search.queryParameter("nodeNo"))
            assertEquals("50", search.queryParameter("numOfRows"))
            assertEquals("json", search.queryParameter("_type"))
            f.server.enqueue(MockResponse().setBody(response("\"\"", 0)))
            assertTrue(p.routesAtStop(stop).isEmpty())
            val route = f.server.takeRequest().requestUrl!!
            assertEquals("/1613000/BusSttnInfoInqireService/getSttnThrghRouteList", route.encodedPath)
            assertEquals("N001", route.queryParameter("nodeid"))
            assertEquals("100", route.queryParameter("numOfRows"))
        }
    }

}

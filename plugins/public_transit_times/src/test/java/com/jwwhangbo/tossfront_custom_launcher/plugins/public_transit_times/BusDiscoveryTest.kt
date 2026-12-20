package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import org.junit.Assert.*
import org.junit.Test

class BusDiscoveryTest {
    @Test fun coldCacheOfflineFallbackThenSuccessfulFetch() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val transport = BusTransport(f.host)
            val stores = TransitStores(f.host)
            val discovery = BusDiscovery(TopisProvider(transport), GbisProvider(transport), TagoProvider(transport), stores.cities, f.clock, f.host.logger)
            f.failNextRequest = true
            assertEquals(listOf(TransitRegion.Seoul, TransitRegion.Gyeonggi), discovery.regions())
            assertNull(stores.cities.data.first().fetchedAtEpochMs)
            assertEquals(1, f.warnings.size)
            val cityRows = """[{"citycode":"11","cityname":"서울"},{"citycode":"31010","cityname":"수원"},{"citycode":"26","cityname":"부산"}]"""
            f.server.enqueue(MockResponse().setBody("""{"response":{"header":{"resultCode":"00"},"body":{"totalCount":3,"items":{"item":$cityRows}}}}"""))
            assertEquals(listOf(TransitRegion.Seoul, TransitRegion.Gyeonggi, TransitRegion.TagoCity("26", "부산")), discovery.regions())
            assertEquals(1, stores.cities.data.first().cities.size)
            assertEquals(1, f.server.requestCount)
            assertTrue(discovery.searchStops(TransitRegion.Seoul, "   ").isEmpty())
            assertEquals(1, f.server.requestCount)
        }
    }
    @Test fun cacheTtlForceRefreshAndDeniedSubscription() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val stores = TransitStores(f.host)
            val transport = BusTransport(f.host, f.clock)
            val discovery = BusDiscovery(TopisProvider(transport), GbisProvider(transport), TagoProvider(transport), stores.cities, f.clock, f.host.logger)
            val good = """{"response":{"header":{"resultCode":"00"},"body":{"totalCount":1,"items":{"item":{"citycode":"26","cityname":"부산"}}}}}"""
            f.server.enqueue(MockResponse().setBody(good))
            assertEquals(3, discovery.regions().size)
            assertEquals(1, f.server.requestCount)
            f.clock.simulateSleep(30L * 24 * 60 * 60 * 1000 - 1)
            assertEquals(3, discovery.regions().size)
            assertEquals(1, f.server.requestCount)
            f.server.enqueue(MockResponse().setBody(good))
            assertEquals(3, discovery.regions(forceRefresh = true).size)
            assertEquals(2, f.server.requestCount)
            f.clock.simulateSleep(30L * 24 * 60 * 60 * 1000)
            f.failNextRequest = true
            assertEquals(3, discovery.regions().size)
            assertEquals(2, f.server.requestCount)
            f.server.enqueue(MockResponse().setBody("<OpenAPI_ServiceResponse><returnReasonCode>20</returnReasonCode></OpenAPI_ServiceResponse>"))
            try { discovery.regions(forceRefresh = true); fail("Expected denied subscription") }
            catch (e: BusApiException) { assertTrue(e.error is BusApiError.ServiceAccessDenied) }
            assertEquals(1, stores.cities.data.first().cities.size)
            assertEquals(3, f.server.requestCount)
        }
    }

}

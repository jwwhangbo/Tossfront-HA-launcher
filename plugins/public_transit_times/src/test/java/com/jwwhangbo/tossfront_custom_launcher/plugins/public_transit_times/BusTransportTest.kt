package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import java.time.LocalDate
import java.time.ZoneId
import okhttp3.mockwebserver.MockResponse
import org.junit.Assert.*
import org.junit.Test

class BusTransportTest {
    @Test fun keysEncodeOnceAndDiagnosticsStayRedacted() = runTest {
        BusTestFixture(this).use { f ->
            val transport = BusTransport(f.host)
            for (key in listOf("a+b/c=", "a%2Bb%2Fc%3D")) {
                f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, key)
                f.server.enqueue(MockResponse().setBody("{}"))
                transport.get("TAGO", "https://apis.data.go.kr/1613000/BusSttnInfoInqireService", "getCtyCodeList", emptyList())
                val request = f.server.takeRequest()
                assertEquals(listOf("a+b/c="), request.requestUrl!!.queryParameterValues("serviceKey"))
                assertEquals(1, request.requestUrl!!.queryParameterNames.count { it == "serviceKey" })
                assertTrue(request.path!!.contains("serviceKey=a%2Bb%2Fc%3D"))
            }
            assertTrue(f.warnings.none { it.contains("a+b/c=") || it.contains("a%2Bb%2Fc%3D") })
        }
    }
    @Test fun gatewayCodesAndMalformedResponsesAreTyped() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            val transport = BusTransport(f.host)
            suspend fun error(body: String, status: Int = 200): BusApiError {
                f.server.enqueue(MockResponse().setResponseCode(status).setBody(body))
                return try { transport.get("TAGO", "https://apis.data.go.kr/x", "op", emptyList()); fail("Expected failure"); BusApiError.MissingApiKey }
                catch (e: BusApiException) { e.error }
            }
            for (code in listOf("30", "31", "32")) assertTrue(error("<OpenAPI_ServiceResponse><returnReasonCode>$code</returnReasonCode></OpenAPI_ServiceResponse>") is BusApiError.InvalidApiKey)
            for (code in listOf("12", "20")) assertTrue(error("<OpenAPI_ServiceResponse><returnReasonCode>$code</returnReasonCode></OpenAPI_ServiceResponse>") is BusApiError.ServiceAccessDenied)
            assertTrue(error("<OpenAPI_ServiceResponse><returnReasonCode>22</returnReasonCode></OpenAPI_ServiceResponse>") is BusApiError.QuotaExceeded)
            val jsonQuota = """{"OpenAPI_ServiceResponse":{"cmmMsgHeader":{"returnReasonCode":"22"}}}"""
            assertTrue(error(jsonQuota, 429) is BusApiError.QuotaExceeded)
            assertTrue(error("{}", 429) is BusApiError.ProviderError)
            assertTrue(error("<unknown/>") is BusApiError.ProviderError)
            assertTrue(error("bad json") is BusApiError.ProviderError)
        }
    }
    @Test fun missingKeyMakesNoRequest() = runTest {
        BusTestFixture(this).use { f ->
            try { BusTransport(f.host).get("TAGO", "https://apis.data.go.kr/x", "op", emptyList()); fail("Expected failure") }
            catch (e: BusApiException) { assertEquals(BusApiError.MissingApiKey, e.error) }
            assertEquals(0, f.server.requestCount)
        }
    }
    @Test fun quotaDeadlineIsNextKstMidnightAndXmlCannotEchoKey() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic-secret")
            f.server.enqueue(MockResponse().setBody("<OpenAPI_ServiceResponse><returnReasonCode>22</returnReasonCode><returnAuthMsg>synthetic-secret</returnAuthMsg></OpenAPI_ServiceResponse>"))
            try { BusTransport(f.host, f.clock).get("TAGO", "https://apis.data.go.kr/x", "op", emptyList()); fail("Expected failure") }
            catch (e: BusApiException) {
                val quota = e.error as BusApiError.QuotaExceeded
                assertEquals(LocalDate.of(2026, 12, 21).atStartOfDay(ZoneId.of("Asia/Seoul")).toInstant().toEpochMilli(), quota.pausedUntilEpochMs)
                assertFalse(e.message!!.contains("synthetic-secret"))
            }
        }
    }
    @Test fun invalidPercentEncodingFailsBeforeNetwork() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "a%2B%GG")
            try { BusTransport(f.host).get("TAGO", "https://apis.data.go.kr/x", "op", emptyList()); fail("Expected failure") }
            catch (e: BusApiException) { assertTrue(e.error is BusApiError.InvalidApiKey) }
            assertEquals(0, f.server.requestCount)
        }
    }
    @Test fun cancellationClosesPendingRequest() = runTest {
        BusTestFixture(this).use { f ->
            f.host.fakeSecrets.putSecret(PluginEntrypoint.KEY_API_KEY, "synthetic")
            f.server.enqueue(MockResponse().setSocketPolicy(okhttp3.mockwebserver.SocketPolicy.NO_RESPONSE))
            val job = async(kotlinx.coroutines.Dispatchers.IO) {
                BusTransport(f.host).get("TAGO", "https://apis.data.go.kr/x", "op", emptyList())
            }
            assertNotNull(f.server.takeRequest(2, java.util.concurrent.TimeUnit.SECONDS))
            job.cancelAndJoin()
            assertTrue(job.isCancelled)
        }
    }

}

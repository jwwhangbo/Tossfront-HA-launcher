package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginHostContext
import java.io.IOException
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okhttp3.Response
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal class BusTransport(private val host: PluginHostContext, private val clock: Clock = Clock.system(ZoneId.of("Asia/Seoul"))) {
    private val client = host.newHttpClientBuilder().build()
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun get(provider: String, baseUrl: String, operation: String, params: List<Pair<String, String>>): JsonObject {
        val supplied = host.secretStore.getSecret(PluginEntrypoint.KEY_API_KEY)?.trim().orEmpty()
        if (supplied.isEmpty()) throw BusApiException(BusApiError.MissingApiKey)
        val key = try {
            if (Regex("%[0-9A-Fa-f]{2}").containsMatchIn(supplied)) URLDecoder.decode(supplied, StandardCharsets.UTF_8.name()) else supplied
        } catch (_: IllegalArgumentException) {
            throw BusApiException(BusApiError.InvalidApiKey("Invalid key encoding"))
        }
        val url = ("$baseUrl/$operation").toHttpUrl().newBuilder()
        url.addQueryParameter("serviceKey", key)
        params.forEach { (name, value) -> url.addQueryParameter(name, value) }
        val request = Request.Builder().url(url.build()).get().build()
        val (status, body) = try { execute(request) } catch (cancel: CancellationException) { throw cancel }
        catch (_: IOException) { throw BusApiException(BusApiError.NetworkError("Network failure")) }
        if (body.trimStart().startsWith('<')) {
            val code = Regex("<returnReasonCode>(.*?)</returnReasonCode>", RegexOption.DOT_MATCHES_ALL)
                .find(body)?.groupValues?.get(1)?.trim().orEmpty()
            throw gatewayError(provider, code)
        }
        val root = try { json.parseToJsonElement(body) as? JsonObject }
        catch (_: Exception) { null }
        if (root == null) throw BusApiException(BusApiError.ProviderError("INVALID_JSON", "Malformed provider response"))
        // data.go.kr can send a JSON gateway envelope even on HTTP 429.
        root.values.firstNotNullOfOrNull { it.field("cmmMsgHeader").text("returnReasonCode") }
            ?.let { throw gatewayError(provider, it.trim()) }
        if (status !in 200..299) throw BusApiException(BusApiError.ProviderError(status.toString(), "Provider HTTP error"))
        return root
    }

    private suspend fun execute(request: Request): Pair<Int, String> = withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }
                override fun onResponse(call: Call, response: Response) {
                    try {
                        response.use {
                            val result = it.code to it.body?.string().orEmpty()
                            if (continuation.isActive) continuation.resume(result)
                        }
                    } catch (e: IOException) {
                        if (continuation.isActive) continuation.resumeWithException(e)
                    }
                }
            })
        }
    }

    private fun gatewayError(provider: String, code: String): BusApiException {
        val message = "Gateway error"
        val error = when (code) {
            "30", "31", "32" -> BusApiError.InvalidApiKey(message)
            "12", "20" -> BusApiError.ServiceAccessDenied(provider, message)
            "22" -> {
                val zone = ZoneId.of("Asia/Seoul")
                val midnight = LocalDate.now(clock.withZone(zone)).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                BusApiError.QuotaExceeded(provider, midnight)
            }
            else -> BusApiError.ProviderError(code.ifEmpty { "UNKNOWN_XML" }, message.ifEmpty { "Unrecognized gateway response" })
        }
        return BusApiException(error)
    }
}

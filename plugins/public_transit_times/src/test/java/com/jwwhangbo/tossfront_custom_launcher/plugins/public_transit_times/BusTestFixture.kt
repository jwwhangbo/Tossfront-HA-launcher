package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import com.jwwhangbo.tossfront_custom_launcher.core.log.LogLevel
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.FakePluginHostContext
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.test.TestScope
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockWebServer

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
internal class TestKstClock(private val scope: TestScope) : Clock() {
    private var offsetMs = 0L
    override fun getZone(): ZoneId = ZoneId.of("Asia/Seoul")
    override fun withZone(zone: ZoneId): Clock = Clock.fixed(instant(), zone)
    override fun instant(): Instant = Instant.parse("2026-12-20T00:00:00Z").plusMillis(scope.testScheduler.currentTime + offsetMs)
    fun simulateSleep(ms: Long) { offsetMs += ms }
}

internal class BusTestFixture(val scope: TestScope) : AutoCloseable {
    val server = MockWebServer().apply { start() }
    val warnings = mutableListOf<String>()
    val clock = TestKstClock(scope)
    var failNextRequest = false
    private val client = OkHttpClient.Builder().retryOnConnectionFailure(false).addInterceptor(Interceptor { chain ->
        if (failNextRequest) { failNextRequest = false; throw java.io.IOException("Synthetic offline") }
        val original = chain.request()
        require(original.url.host in setOf("ws.bus.go.kr", "apis.data.go.kr")) { "Unexpected provider host" }
        val redirected = original.url.newBuilder().scheme("http").host(server.hostName).port(server.port).build()
        chain.proceed(original.newBuilder().url(redirected).build())
    }).build()
    val host = FakePluginHostContext(
        pluginId = PluginEntrypoint.PLUGIN_ID,
        logger = { level, _, message, _ -> if (level == LogLevel.WARN) warnings.add(message) },
        baseHttpClient = client,
    )
    override fun close() { server.shutdown(); client.dispatcher.cancelAll(); client.connectionPool.evictAll() }
}

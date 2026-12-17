package com.jwwhangbo.tossfront_custom_launcher.ha

import com.jwwhangbo.tossfront_custom_launcher.core.log.NoOpAppLogger
import com.jwwhangbo.tossfront_custom_launcher.ha.discovery.NsdDiscoveryEngine
import com.jwwhangbo.tossfront_custom_launcher.ha.discovery.NsdPlatformAdapter
import com.jwwhangbo.tossfront_custom_launcher.ha.discovery.NsdServiceRef
import com.jwwhangbo.tossfront_custom_launcher.ha.discovery.ResolvedNsdService
import com.jwwhangbo.tossfront_custom_launcher.ha.model.DiscoveryState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class NsdDiscoveryEngineTest {

    private class FakeNsdPlatformAdapter(
        private val resolveDelayMs: Long = 0L,
        private val resolvedByName: Map<String, ResolvedNsdService?> = emptyMap(),
    ) : NsdPlatformAdapter {
        val discoveredFlow = MutableSharedFlow<NsdServiceRef>(extraBufferCapacity = 32)
        val activeResolutions = AtomicInteger(0)
        val maxConcurrentResolutions = AtomicInteger(0)

        override fun discoverServices(serviceType: String): Flow<NsdServiceRef> = discoveredFlow

        override suspend fun resolveService(ref: NsdServiceRef): ResolvedNsdService? {
            val concurrent = activeResolutions.incrementAndGet()
            maxConcurrentResolutions.accumulateAndGet(concurrent, ::maxOf)
            return try {
                if (resolveDelayMs > 0L) delay(resolveDelayMs)
                resolvedByName[ref.serviceName]
            } finally {
                activeResolutions.decrementAndGet()
            }
        }
    }

    @Test
    fun `auto-stops at 10 seconds and transitions from Scanning to Completed`() = runTest {
        val adapter = FakeNsdPlatformAdapter(
            resolvedByName = mapOf(
                "Home" to ResolvedNsdService(
                    serviceName = "Home",
                    hostAddresses = listOf(InetAddress.getByName("192.168.1.50")),
                    port = 8123,
                    txtRecords = mapOf(
                        "uuid" to "a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4",
                        "location_name" to "Living Room HA",
                        "version" to "2025.2.0",
                    ),
                ),
            ),
        )
        val engine = NsdDiscoveryEngine(adapter, backgroundScope, NoOpAppLogger)

        engine.startDiscovery(timeoutSeconds = 10)
        runCurrent()
        assertTrue(engine.discoveryState.value is DiscoveryState.Scanning)

        adapter.discoveredFlow.emit(NsdServiceRef("Home", "_home-assistant._tcp."))
        runCurrent()

        val scanning = engine.discoveryState.value as DiscoveryState.Scanning
        assertEquals(1, scanning.servers.size)
        assertEquals("http://192.168.1.50:8123", scanning.servers.first().baseUrl)

        advanceTimeBy(10_000L)
        runCurrent()

        val completed = engine.discoveryState.value as DiscoveryState.Completed
        assertEquals(1, completed.servers.size)
        assertEquals("a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4", completed.servers.first().serverId)
    }

    @Test
    fun `stopDiscovery ends scan early and preserves discovered servers`() = runTest {
        val adapter = FakeNsdPlatformAdapter(
            resolvedByName = mapOf(
                "Home" to ResolvedNsdService(
                    serviceName = "Home",
                    hostAddresses = listOf(InetAddress.getByName("192.168.1.50")),
                    port = 8123,
                    txtRecords = mapOf("uuid" to "uuid-1", "location_name" to "My Home"),
                ),
            ),
        )
        val engine = NsdDiscoveryEngine(adapter, backgroundScope, NoOpAppLogger)

        engine.startDiscovery(timeoutSeconds = 10)
        runCurrent()
        adapter.discoveredFlow.emit(NsdServiceRef("Home", "_home-assistant._tcp."))
        runCurrent()

        engine.stopDiscovery()
        runCurrent()

        val completed = engine.discoveryState.value as DiscoveryState.Completed
        assertEquals(1, completed.servers.size)
        assertEquals("My Home", completed.servers.first().locationName)
    }

    @Test
    fun `serializes simultaneous resolveService calls single-flight`() = runTest {
        val adapter = FakeNsdPlatformAdapter(
            resolveDelayMs = 200L,
            resolvedByName = mapOf(
                "HA-1" to ResolvedNsdService(
                    serviceName = "HA-1",
                    hostAddresses = listOf(InetAddress.getByName("192.168.1.10")),
                    port = 8123,
                    txtRecords = mapOf("uuid" to "uuid-1", "location_name" to "HA 1"),
                ),
                "HA-2" to ResolvedNsdService(
                    serviceName = "HA-2",
                    hostAddresses = listOf(InetAddress.getByName("192.168.1.20")),
                    port = 8123,
                    txtRecords = mapOf("uuid" to "uuid-2", "location_name" to "HA 2"),
                ),
                "HA-3" to ResolvedNsdService(
                    serviceName = "HA-3",
                    hostAddresses = listOf(InetAddress.getByName("192.168.1.30")),
                    port = 8123,
                    txtRecords = mapOf("uuid" to "uuid-3", "location_name" to "HA 3"),
                ),
            ),
        )
        val engine = NsdDiscoveryEngine(adapter, backgroundScope, NoOpAppLogger)

        engine.startDiscovery(timeoutSeconds = 10)
        runCurrent()
        adapter.discoveredFlow.emit(NsdServiceRef("HA-1", "_home-assistant._tcp."))
        adapter.discoveredFlow.emit(NsdServiceRef("HA-2", "_home-assistant._tcp."))
        adapter.discoveredFlow.emit(NsdServiceRef("HA-3", "_home-assistant._tcp."))

        advanceTimeBy(1_000L)
        runCurrent()

        assertEquals(1, adapter.maxConcurrentResolutions.get())
        val scanning = engine.discoveryState.value as DiscoveryState.Scanning
        assertEquals(3, scanning.servers.size)
    }

    @Test
    fun `deduplicates by uuid and ignores external_url and deprecated base_url in favor of resolved IPv4`() = runTest {
        val adapter = FakeNsdPlatformAdapter(
            resolvedByName = mapOf(
                "Home-A" to ResolvedNsdService(
                    serviceName = "Home-A",
                    hostAddresses = listOf(InetAddress.getByName("192.168.1.50")),
                    port = 8123,
                    txtRecords = mapOf(
                        "uuid" to "same-uuid",
                        "location_name" to "Home",
                        "external_url" to "https://myhome.ui.nabu.casa",
                        "base_url" to "https://myhome.ui.nabu.casa",
                    ),
                ),
                "Home-B" to ResolvedNsdService(
                    serviceName = "Home-B",
                    hostAddresses = listOf(InetAddress.getByName("192.168.1.50")),
                    port = 8123,
                    txtRecords = mapOf(
                        "uuid" to "same-uuid",
                        "location_name" to "Home",
                    ),
                ),
                "IPv6-Only" to ResolvedNsdService(
                    serviceName = "IPv6-Only",
                    hostAddresses = listOf(InetAddress.getByName("fe80::1")),
                    port = 8123,
                    txtRecords = mapOf(
                        "uuid" to "ipv6-only-uuid",
                        "external_url" to "https://remote.example.com",
                    ),
                ),
            ),
        )
        val engine = NsdDiscoveryEngine(adapter, backgroundScope, NoOpAppLogger)

        engine.startDiscovery(timeoutSeconds = 5)
        runCurrent()
        adapter.discoveredFlow.emit(NsdServiceRef("Home-A", "_home-assistant._tcp."))
        adapter.discoveredFlow.emit(NsdServiceRef("Home-B", "_home-assistant._tcp."))
        adapter.discoveredFlow.emit(NsdServiceRef("IPv6-Only", "_home-assistant._tcp."))
        advanceTimeBy(5_000L)
        runCurrent()

        val completed = engine.discoveryState.value as DiscoveryState.Completed
        assertEquals(1, completed.servers.size)
        assertEquals("http://192.168.1.50:8123", completed.servers.first().baseUrl)
    }

    @Test
    fun `findServerUrlByUuid returns new DHCP IPv4 URL for matching uuid and null on timeout`() = runTest {
        val adapter = FakeNsdPlatformAdapter(
            resolvedByName = mapOf(
                "Home" to ResolvedNsdService(
                    serviceName = "Home",
                    hostAddresses = listOf(InetAddress.getByName("192.168.1.62")),
                    port = 8123,
                    txtRecords = mapOf("uuid" to "target-uuid"),
                ),
            ),
        )
        val engine = NsdDiscoveryEngine(adapter, backgroundScope, NoOpAppLogger)

        val foundDeferred = backgroundScope.async {
            engine.findServerUrlByUuid(targetUuid = "target-uuid", timeoutMs = 5_000L)
        }
        runCurrent()
        adapter.discoveredFlow.emit(NsdServiceRef("Home", "_home-assistant._tcp."))
        runCurrent()

        assertEquals("http://192.168.1.62:8123", foundDeferred.await())

        val missing = engine.findServerUrlByUuid(targetUuid = "non-existent", timeoutMs = 1_000L)
        assertNull(missing)
    }
}

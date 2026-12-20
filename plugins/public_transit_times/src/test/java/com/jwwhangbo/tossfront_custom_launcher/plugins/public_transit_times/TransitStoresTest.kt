package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStoreFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.Duration
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonArray
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TransitStoresTest {
    private val clock = Clock.fixed(Instant.parse("2026-12-20T00:00:00Z"), ZoneId.of("Asia/Seoul"))
    private val stop = BusStop(TransitRegion.Seoul, "01234", "01234", "강남역")
    private fun route(sequence: Int?) = BusRoute("0007", "472", BusRouteType.TRUNK, "서울역", sequence)

    @Test fun serializerRoundTripsAndIgnoresUnknownFields() = runTest {
        val pin = PinnedBusRoute(PinnedKey.of(stop, route(null)), stop, route(null), 123L)
        assertEquals("SEOUL|01234|0007", pin.key.toStorageKey())
        val cases = listOf(
            PinnedRoutesSerializer to listOf(pin),
            ArrivalHistorySerializer to mapOf(pin.key.toStorageKey() to mapOf("2026-12-20" to listOf(1L, 2L))),
            TagoCitiesSerializer to TagoCitiesDocument(123L, listOf(TransitRegion.TagoCity("26", "부산광역시"))),
        )
        for ((serializer, value) in cases) {
            @Suppress("UNCHECKED_CAST") val typed = serializer as JsonStoreSerializer<Any>
            val output = ByteArrayOutputStream()
            typed.writeTo(value, output)
            val raw = output.toString("UTF-8")
            if (value is Map<*, *>) {
                val root = Json.parseToJsonElement(raw).jsonObject
                assertEquals(setOf("SEOUL|01234|0007"), root.keys)
                assertEquals(2, root.getValue("SEOUL|01234|0007").jsonObject.getValue("2026-12-20").jsonArray.size)
            }
            assertEquals(if (value is List<*>) '[' else '{', raw.first())
            val json = if (value is List<*>) raw.replaceFirst("\"key\":", "\"futureField\":true,\"key\":") else if (value is Map<*, *>) raw else raw.dropLast(1) + ",\"futureField\":true}"
            assertEquals(value, typed.readFrom(ByteArrayInputStream(json.toByteArray())))
            try { typed.readFrom(ByteArrayInputStream("{".toByteArray())); fail("Expected corruption") }
            catch (_: CorruptionException) { }
        }
    }

    @Test fun loopVisitsAndEditsPersistAcrossHandleReopen() = runTest {
        BusTestFixture(this).use { fixture ->
            val stores = TransitStores(fixture.host)
            val movingClock = MutableClock()
            val pins = PinnedRoutes(stores.pins, movingClock)
            val a = pins.pin(stop, route(4))
            val b = pins.pin(stop, route(17))
            assertNotEquals(a.key.toStorageKey(), b.key.toStorageKey())
            assertEquals(listOf(a, b), pins.routes.first())
            pins.reorder(listOf(b.key, a.key))
            movingClock.advance(Duration.ofMinutes(5))
            val revised = pins.pin(stop.copy(name = "강남역 새 이름"), route(4))
            assertNotEquals(movingClock.millis(), a.pinnedAtEpochMs)
            assertEquals(a.pinnedAtEpochMs, revised.pinnedAtEpochMs)
            assertEquals(listOf(b.key, a.key), pins.routes.first().map { it.key })
            stores.history.updateData { mapOf(b.key.toStorageKey() to mapOf("2026-12-20" to listOf(123L))) }
            try { pins.reorder(listOf(a.key, a.key)); fail("Invalid reorder") } catch (_: IllegalArgumentException) { }
            assertEquals(listOf(b.key, a.key), pins.routes.first().map { it.key })
            pins.unpin(b.key)
            val reopened = PinnedRoutes(TransitStores(fixture.host).pins, clock)
            assertEquals(listOf(revised), reopened.routes.first())
            assertEquals(listOf(123L), TransitStores(fixture.host).history.data.first()[b.key.toStorageKey()]?.get("2026-12-20"))
        }
    }

    @Test fun concurrentPinsOnRealStoreAreAtomic() = runTest {
        val file = File.createTempFile("transit-pins", ".json").apply { delete() }
        val storeScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO + Job())
        try {
            val store = DataStoreFactory.create(serializer = PinnedRoutesSerializer, scope = storeScope, produceFile = { file })
            val pins = PinnedRoutes(store, clock)
            val jobs = (1..20).map { n -> launch { pins.pin(stop, route(n)) } }
            jobs.forEach { it.join() }
            assertEquals(20, pins.routes.first().size)
            storeScope.cancel()
            storeScope.coroutineContext[Job]!!.join()
            val reopenedScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO + Job())
            try {
                val reopened = DataStoreFactory.create(serializer = PinnedRoutesSerializer, scope = reopenedScope, produceFile = { file })
                assertEquals(20, reopened.data.first().size)
            } finally { reopenedScope.cancel() }
        } finally { storeScope.cancel(); file.delete() }
    }
    @Test fun failedPinWriteLeavesCommittedListUntouched() = runTest {
        BusTestFixture(this).use { fixture ->
            val underlying = TransitStores(fixture.host).pins
            val failing = object : androidx.datastore.core.DataStore<PinnedRoutesDocument> {
                override val data = underlying.data
                override suspend fun updateData(transform: suspend (PinnedRoutesDocument) -> PinnedRoutesDocument): PinnedRoutesDocument {
                    throw java.io.IOException("Synthetic storage failure")
                }
            }
            val pins = PinnedRoutes(failing, clock)
            try { pins.pin(stop, route(4)); fail("Expected failure") }
            catch (_: java.io.IOException) { }
            assertTrue(underlying.data.first().isEmpty())
            assertTrue(pins.routes.first().isEmpty())
        }
    }

}

private class MutableClock : Clock() {
    private var now = Instant.parse("2026-12-20T00:00:00Z")
    override fun getZone(): ZoneId = ZoneId.of("Asia/Seoul")
    override fun withZone(zone: ZoneId): Clock = Clock.fixed(now, zone)
    override fun instant(): Instant = now
    fun advance(duration: Duration) { now = now.plus(duration) }
}

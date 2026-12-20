package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class ArrivalHistoryTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private val clock = Clock.fixed(Instant.parse("2026-12-19T15:10:00Z"), zone)
    private val key = PinnedKey("TAGO:26", "N1", "R1")
    private fun ms(local: String) = java.time.LocalDateTime.parse(local).atZone(zone).toInstant().toEpochMilli()
    @Test fun crossMidnightWindowsAndPruning() = runTest {
        BusTestFixture(this).use { f ->
            val store = TransitStores(f.host).history
            val history = ArrivalHistory(store, clock)
            history.appendBatch(mapOf(key to listOf(
                ArrivalRecord(ms("2026-12-12T23:10")), ArrivalRecord(ms("2026-12-13T01:10")),
                ArrivalRecord(ms("2026-12-05T23:10")), ArrivalRecord(ms("2026-12-06T01:10")),
                ArrivalRecord(ms("2026-12-04T10:00")),
            )))
            val nearby = history.nearby(key, LocalTime.of(0, 10), 60)
            assertEquals(2, nearby.oneWeekAgo.size)
            assertEquals(2, nearby.twoWeeksAgo.size)
            history.prune()
            assertFalse(store.data.first()[key.toStorageKey()]!!.containsKey("2026-12-04"))
            assertEquals(listOf(ArrivalRecord(ms("2026-12-13T01:10"))), history.get(key, 1))
        }
    }

    @Test fun batchKeepsDistinctPinsSortedAndRejectsStaleRun() = runTest {
        BusTestFixture(this).use { fixture ->
            val store = TransitStores(fixture.host).history
            val history = ArrivalHistory(store, clock)
            val second = key.copy(routeId = "R2")
            val a = ArrivalRecord(ms("2026-12-13T00:30"))
            val b = ArrivalRecord(ms("2026-12-13T00:40"))
            val batch = mapOf(key to listOf(b, a), second to listOf(b))
            history.appendBatch(batch) { false }
            assertTrue(store.data.first().isEmpty())
            history.appendBatch(batch)
            assertEquals(listOf(a, b), history.get(key, 1))
            assertEquals(listOf(b), history.get(second, 1))
        }
    }
}

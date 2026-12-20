package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import org.junit.Assert.*
import org.junit.Test

class ArrivalTrackerTest {
    private val tagoKey = PinnedKey("TAGO:26", "N1", "R1")
    private fun bus(eta: Int, id: String? = null, atStop: Boolean = false) = ApproachingBus(eta, 1, null, null, id, null, false, false, null, atStop)
    private fun arrival(key: PinnedKey, time: Long, first: ApproachingBus?) = LiveBusArrival(key, RouteServiceStatus.RUNNING, first, null, null, time)
    @Test fun tagoJumpBoundaryAndCooldown() {
        for ((jump, expected) in listOf(209 to false, 210 to true)) {
            val tracker = ArrivalTracker()
            tracker.accept(arrival(tagoKey, 0, bus(120)))
            val records = tracker.accept(arrival(tagoKey, 180_000, bus(jump)))
            assertEquals(expected, records.isNotEmpty())
            if (expected) assertEquals(120_000L, records.single().epochMs)
        }
        val tracker = ArrivalTracker()
        tracker.accept(arrival(tagoKey, 0, bus(120)))
        tracker.accept(arrival(tagoKey, 180_000, bus(210)))
        assertTrue(tracker.accept(arrival(tagoKey, 299_000, bus(0, atStop = true))).isEmpty())
        assertEquals(1, tracker.accept(arrival(tagoKey, 300_000, bus(0, atStop = true))).size)
    }
    @Test fun vehicleDisappearanceAndGap() {
        val key = PinnedKey("SEOUL", "01234", "R1")
        val tracker = ArrivalTracker()
        tracker.accept(arrival(key, 0, bus(120, "V1")))
        assertEquals(120_000L, tracker.accept(arrival(key, 180_000, null)).single().epochMs)
        assertTrue(tracker.accept(arrival(key, 360_000, bus(0, "V1", true))).isEmpty())
        tracker.accept(arrival(key, 540_000, bus(120, "V2")))
        assertTrue(tracker.accept(arrival(key, 1_200_001, null)).isEmpty())
    }

    @Test fun promotionDelayAndExactGapBoundary() {
        val key = PinnedKey("GYEONGGI", "A", "B")
        val tracker = ArrivalTracker()
        val initial = arrival(key, 0, bus(31, "V1")).copy(secondBus = bus(300, "V2"))
        assertTrue(tracker.accept(initial).isEmpty())
        assertEquals(listOf(ArrivalRecord(31_000)), tracker.accept(arrival(key, 600_000, bus(301, "V2"))))
        assertTrue(tracker.accept(arrival(key, 610_000, null)).isEmpty())
        tracker.accept(arrival(key, 620_000, bus(60, "V3")))
        assertTrue(tracker.accept(arrival(key, 1_221_000, null)).isEmpty())
    }

    @Test fun vehicleRingEvictsOnlyTheOldestOfSeventeen() {
        val key = PinnedKey("SEOUL", "A", "B")
        val tracker = ArrivalTracker()
        repeat(17) { n ->
            assertEquals(1, tracker.accept(arrival(key, n.toLong(), bus(30, "V$n"))).size)
        }
        assertTrue(tracker.accept(arrival(key, 18, bus(0, "V1"))).isEmpty())
        assertEquals(1, tracker.accept(arrival(key, 19, bus(30, "V0"))).size)
    }

    @Test fun tagoDoesNotReuseCandidateAfterItMovesOutOfRange() {
        val tracker = ArrivalTracker()
        tracker.accept(arrival(tagoKey, 0, bus(300)))
        tracker.accept(arrival(tagoKey, 60_000, bus(310).copy(stopsRemaining = 3)))
        assertTrue(tracker.accept(arrival(tagoKey, 120_000, null)).isEmpty())
    }
}

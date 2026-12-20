package com.jwwhangbo.tossfront_custom_launcher.ui.model

import java.time.LocalTime
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenScheduleTest {
    private val day = ScreenSchedule(enabled = true, start = LocalTime.of(8, 0), end = LocalTime.of(22, 0))

    @Test fun disabledByDefault() {
        assertFalse(ScreenSchedule().activeAt(LocalTime.NOON))
    }

    @Test fun startsInclusivelyAndReleasesAtEnd() {
        assertFalse(day.activeAt(day.start.minusSeconds(1)))
        assertTrue(day.activeAt(day.start))
        assertTrue(day.activeAt(day.end.minusSeconds(1)))
        assertFalse(day.activeAt(day.end))
    }

    @Test fun overnightSpansMidnight() {
        val night = day.copy(start = day.end, end = day.start)
        assertTrue(night.activeAt(night.start))
        assertTrue(night.activeAt(LocalTime.MIDNIGHT))
        assertFalse(night.activeAt(night.end))
        assertFalse(night.activeAt(LocalTime.NOON))
    }

    @Test fun matchingTimesKeepScreenOnAllDay() {
        val always = day.copy(end = day.start)
        assertTrue(always.activeAt(day.start))
        assertTrue(always.activeAt(LocalTime.MIDNIGHT))
    }

    @Test fun nextWakeUsesLocalCalendarAndNeverRepeatsCurrentStart() {
        val start = ZonedDateTime.parse("2026-03-07T08:00-05:00[America/New_York]")
        assertEquals(start, day.nextStart(start.minusMinutes(1)))
        assertEquals(start.plusDays(1), day.nextStart(start))
    }
}

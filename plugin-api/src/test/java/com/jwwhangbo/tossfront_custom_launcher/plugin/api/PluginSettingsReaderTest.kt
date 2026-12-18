package com.jwwhangbo.tossfront_custom_launcher.plugin.api

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class PluginSettingsReaderTest {

    @Test
    fun `parses valid ISO-8601 date, time, and datetime values`() = runBlocking {
        val reader = InMemoryPluginSettingsReader(
            mapOf(
                "d" to "2026-12-18",
                "t" to "08:30",
                "dt" to "2026-12-18T08:30",
            ),
        )

        assertEquals(LocalDate.of(2026, 12, 18), reader.getLocalDate("d"))
        assertEquals(LocalTime.of(8, 30), reader.getLocalTime("t"))
        assertEquals(LocalDateTime.of(2026, 12, 18, 8, 30), reader.getLocalDateTime("dt"))

        assertEquals(LocalDate.of(2026, 12, 18), reader.localDateFlow("d").first())
        assertEquals(LocalTime.of(8, 30), reader.localTimeFlow("t").first())
        assertEquals(LocalDateTime.of(2026, 12, 18, 8, 30), reader.localDateTimeFlow("dt").first())
    }

    @Test
    fun `falls back cleanly on blank or malformed date and time strings`() = runBlocking {
        val fallbackDate = LocalDate.of(2026, 1, 1)
        val fallbackTime = LocalTime.of(9, 0)
        val fallbackDateTime = LocalDateTime.of(2026, 1, 1, 9, 0)

        val reader = InMemoryPluginSettingsReader(
            mapOf(
                "d" to "not-a-date",
                "t" to "",
                "dt" to "2026-99-99T99:99",
            ),
        )

        assertNull(reader.getLocalDate("d"))
        assertNull(reader.getLocalTime("t"))
        assertNull(reader.getLocalDateTime("dt"))

        assertEquals(fallbackDate, reader.getLocalDate("d", fallbackDate))
        assertEquals(fallbackTime, reader.getLocalTime("t", fallbackTime))
        assertEquals(fallbackDateTime, reader.getLocalDateTime("dt", fallbackDateTime))
        assertEquals(fallbackDate, reader.localDateFlow("d", fallbackDate).first())
        assertEquals(fallbackTime, reader.localTimeFlow("t", fallbackTime).first())
        assertEquals(fallbackDateTime, reader.localDateTimeFlow("dt", fallbackDateTime).first())
    }
}

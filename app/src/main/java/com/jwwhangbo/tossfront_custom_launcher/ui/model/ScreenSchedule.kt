package com.jwwhangbo.tossfront_custom_launcher.ui.model

import java.time.LocalTime
import java.time.ZonedDateTime

data class ScreenSchedule(
    val enabled: Boolean = false,
    val start: LocalTime = LocalTime.of(8, 0),
    val end: LocalTime = LocalTime.of(22, 0),
) {
    fun activeAt(time: LocalTime): Boolean = enabled && when {
        start < end -> time >= start && time < end
        else -> time >= start || time < end // Overnight, or all day for equal times.
    }

    fun nextStart(now: ZonedDateTime): ZonedDateTime {
        val today = now.toLocalDate()
        val candidate = today.atTime(start).atZone(now.zone)
        return if (candidate > now) candidate else today.plusDays(1).atTime(start).atZone(now.zone)
    }
}

package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import androidx.datastore.core.DataStore
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first

internal class ArrivalHistory(private val store: DataStore<ArrivalHistoryDocument>, private val clock: Clock) {
    private val zone = ZoneId.of("Asia/Seoul")
    private fun today() = clock.instant().atZone(zone).toLocalDate()
    private fun ArrivalHistoryDocument.retained(): ArrivalHistoryDocument {
        val cutoff = today().minusDays(15).toString()
        return mapValues { (_, days) -> days.filterKeys { it >= cutoff } }
            .filterValues { it.isNotEmpty() }
    }

    suspend fun prune() {
        store.updateData { it.retained() }
    }

    suspend fun appendBatch(
        records: Map<PinnedKey, List<ArrivalRecord>>,
        valid: () -> Boolean = { true },
    ) {
        if (records.values.all { it.isEmpty() }) return
        store.updateData { old ->
            if (!valid()) return@updateData old
            val next = old.toMutableMap()
            for ((key, batch) in records) {
                if (batch.isEmpty()) continue
                val id = key.toStorageKey()
                val days = old[id].orEmpty().toMutableMap()
                batch.groupBy { Instant.ofEpochMilli(it.epochMs).atZone(zone).toLocalDate().toString() }
                    .forEach { (day, values) ->
                        days[day] = (days[day].orEmpty() + values.map { it.epochMs }).sorted()
                    }
                next[id] = days
            }
            next.retained()
        }
    }

    suspend fun get(key: PinnedKey, weeksAgo: Int): List<ArrivalRecord> {
        require(weeksAgo in 1..2)
        val date = today().minusWeeks(weeksAgo.toLong()).toString()
        return store.data.first()[key.toStorageKey()]?.get(date).orEmpty().sorted().map(::ArrivalRecord)
    }
    suspend fun nearby(key: PinnedKey, time: LocalTime, minutes: Int): HistoricalArrivalComparison {
        require(minutes >= 0)
        val snapshot = store.data.first()[key.toStorageKey()].orEmpty()
        val anchor = today()
        fun window(weeks: Long): List<ArrivalRecord> {
            val date = anchor.minusWeeks(weeks)
            val target = date.atTime(time).atZone(zone).toInstant().toEpochMilli()
            val radius = minutes * 60_000L
            return (-1L..1L).flatMap { offset -> snapshot[date.plusDays(offset).toString()].orEmpty() }
                .filter { it in (target - radius)..(target + radius) }.sorted().map(::ArrivalRecord)
        }
        return HistoricalArrivalComparison(window(1), window(2))
    }
}

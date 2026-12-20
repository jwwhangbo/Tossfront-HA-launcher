package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

internal class ArrivalTracker {
    private data class PendingVehicle(val seenAt: Long, val eta: Int)
    private data class Track(
        var lastSuccess: Long? = null,
        val pending: MutableMap<String, PendingVehicle> = mutableMapOf(),
        val recorded: ArrayDeque<String> = ArrayDeque(),
        var slot: PendingVehicle? = null,
        var lastRecordedAt: Long? = null,
    )
    private val tracks = mutableMapOf<PinnedKey, Track>()
    fun remove(key: PinnedKey) { tracks.remove(key) }
    fun clear() { tracks.clear() }

    fun accept(arrival: LiveBusArrival): List<ArrivalRecord> {
        val key = arrival.pinnedKey
        val now = arrival.fetchedAtEpochMs
        val track = tracks.getOrPut(key) { Track() }
        val previous = track.lastSuccess
        if (previous != null && (now < previous || now - previous > 600_000L)) {
            track.pending.clear(); track.slot = null
        }
        track.lastSuccess = now
        val buses = listOfNotNull(arrival.firstBus, arrival.secondBus)
        return if (key.regionKey.startsWith("TAGO:")) acceptTago(track, arrival.firstBus, now) else acceptVehicles(track, buses, now)
    }

    private fun acceptVehicles(track: Track, buses: List<ApproachingBus>, now: Long): List<ArrivalRecord> {
        val records = mutableListOf<ArrivalRecord>()
        val currentIds = buses.mapNotNull { vehicleId(it.vehicleId) }.toSet()
        for (bus in buses) {
            val id = vehicleId(bus.vehicleId) ?: continue
            if (id in track.recorded) continue
            if (bus.isAtStop || bus.etaSeconds <= 30) {
                records += ArrivalRecord(now); recordId(track, id); track.pending.remove(id)
            } else if (bus.etaSeconds <= 300 || id in track.pending) {
                track.pending[id] = PendingVehicle(now, bus.etaSeconds)
            }
        }
        for ((id, pending) in track.pending.toMap()) {
            if (id !in currentIds) {
                if (pending.eta <= 300) {
                    records += ArrivalRecord((pending.seenAt + pending.eta * 1000L).coerceIn(pending.seenAt, now))
                    recordId(track, id)
                }
                track.pending.remove(id)
            }
        }
        return records
    }
    private fun recordId(track: Track, id: String) {
        track.recorded.addLast(id)
        if (track.recorded.size > 16) track.recorded.removeFirst()
    }
    private fun acceptTago(track: Track, first: ApproachingBus?, now: Long): List<ArrivalRecord> {
        val records = mutableListOf<ArrivalRecord>()
        fun eligible(at: Long) = track.lastRecordedAt?.let { at - it >= 180_000L } ?: true
        if (first != null && (first.isAtStop || first.etaSeconds <= 30)) {
            if (eligible(now)) { records += ArrivalRecord(now); track.lastRecordedAt = now }
            track.slot = null
            return records
        }
        val pending = track.slot
        track.slot = null
        if (pending != null && (first == null || first.etaSeconds >= pending.eta + 90)) {
            val estimate = (pending.seenAt + pending.eta * 1000L).coerceIn(pending.seenAt, now)
            if (eligible(estimate)) { records += ArrivalRecord(estimate); track.lastRecordedAt = estimate }
        }
        if (first != null && (first.etaSeconds <= 300 || (first.stopsRemaining ?: Int.MAX_VALUE) <= 2)) {
            track.slot = PendingVehicle(now, first.etaSeconds)
        }
        return records
    }
}

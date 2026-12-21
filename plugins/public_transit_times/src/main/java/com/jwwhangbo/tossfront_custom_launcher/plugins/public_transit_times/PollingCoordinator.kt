package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginHostContext
import java.time.Clock
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal data class StopKey(val regionKey: String, val stopId: String)
internal data class PollOutcome(val stop: StopKey, val revision: Long, val keyVersion: String, val result: Result<List<BusArrivalRow>>, val fetchedAt: Long)

internal class PollingCoordinator(
    private val host: PluginHostContext,
    private val clock: Clock,
    private val providers: Map<String, BusProvider>,
    private val quota: ProviderQuota,
    private val scope: CoroutineScope,
    private val onResult: suspend (PollOutcome) -> Unit,
    private val onMissingKey: (StopKey) -> Unit,
    private val onDispatch: (StopKey, Long) -> Unit,
) {
    private sealed interface Event {
        data class Pins(val routes: List<PinnedBusRoute>) : Event
        data class Interactive(val value: Boolean) : Event
        data object Settings : Event
        data object Manual : Event
        data class Done(val outcome: PollOutcome) : Event
    }
    private val events = Channel<Event>(Channel.UNLIMITED)
    private val jobs = mutableMapOf<StopKey, Job>()
    private val revisions = mutableMapOf<StopKey, Long>()
    private val deadlines = mutableMapOf<StopKey, Long>()
    private val lastAttempt = mutableMapOf<StopKey, Long>()
    private val fetched = mutableMapOf<StopKey, Long>()
    private val near = mutableMapOf<StopKey, Boolean>()
    private var pins = emptyList<PinnedBusRoute>()
    private var interactive = host.isHomeInteractive.value
    private var stopped = false
    fun start() { scope.launch { loop() } }
    fun pinsChanged(value: List<PinnedBusRoute>) { events.trySend(Event.Pins(value)) }
    fun interactionChanged(value: Boolean) { events.trySend(Event.Interactive(value)) }
    fun settingsChanged() { events.trySend(Event.Settings) }
    fun refresh() { events.trySend(Event.Manual) }
    fun stop() { stopped = true; jobs.values.forEach { it.cancel() }; jobs.clear(); events.close() }

    private fun provider(stop: StopKey) = if (stop.regionKey == "SEOUL") "TOPIS" else if (stop.regionKey == "GYEONGGI") "GBIS" else "TAGO"
    private fun kstTime(): LocalTime = Instant.ofEpochMilli(clock.millis()).atZone(ZoneId.of("Asia/Seoul")).toLocalTime()
    private fun nextStart(): Long {
        val zone = ZoneId.of("Asia/Seoul")
        val now = Instant.ofEpochMilli(clock.millis()).atZone(zone)
        val start = host.settingsValues.getLocalTime("active_hours_start", LocalTime.of(6, 0))!!
        var target = now.toLocalDate().atTime(start).atZone(zone)
        if (!target.isAfter(now)) target = target.plusDays(1)
        return target.toInstant().toEpochMilli()
    }
    internal fun backgroundActive(): Boolean {
        if (!host.settingsValues.getBoolean("background_polling_enabled", true)) return false
        val start = host.settingsValues.getLocalTime("active_hours_start", LocalTime.of(6, 0))!!
        val end = host.settingsValues.getLocalTime("active_hours_end", LocalTime.of(23, 0))!!
        val now = kstTime()
        return when {
            start == end -> false
            start < end -> now >= start && now < end
            else -> now >= start || now < end
        }
    }
    private fun interval(stop: StopKey): Long = if (interactive) {
        parseRefreshInterval(host.settingsValues.getString(PluginEntrypoint.KEY_REFRESH_INTERVAL_SEC, "180")) * 1000L
    } else if (fetched[stop] == null || near[stop] == true) 180_000L else 300_000L
    private fun eligible() = interactive || backgroundActive()
    private fun currentStops() = pins.map { StopKey(it.key.regionKey, it.key.stopId) }.distinct()

    private suspend fun loop() {
        while (!stopped) {
            val now = clock.millis()
            val wait = if (eligible()) deadlines.values.minOrNull()?.let { (it - now).coerceAtLeast(0) } ?: 60_000L else (nextStart() - now).coerceAtLeast(1)
            val event = withTimeoutOrNull(wait.coerceAtLeast(1)) { events.receiveCatching().getOrNull() }
            if (event != null) when (event) {
                is Event.Pins -> {
                    val old = currentStops().toSet()
                    val previousKeys = pins.mapTo(mutableSetOf()) { it.key }
                    pins = event.routes
                    val current = currentStops().toSet()
                    (old - current).forEach { stop -> jobs.remove(stop)?.cancel(); revisions[stop] = (revisions[stop] ?: 0) + 1; deadlines.remove(stop); lastAttempt.remove(stop); fetched.remove(stop); near.remove(stop) }
                    // A stop can be fresh while a newly pinned route has no prediction yet.
                    // Don't let the old request (which captured different pins) fulfill it.
                    pins.filterNot { it.key in previousKeys }
                        .map { StopKey(it.key.regionKey, it.key.stopId) }
                        .distinct()
                        .forEach { stop ->
                            jobs.remove(stop)?.cancel()
                            revisions[stop] = (revisions[stop] ?: 0) + 1
                            lastAttempt.remove(stop)
                            fetched.remove(stop)
                            deadlines[stop] = clock.millis()
                        }
                }
                is Event.Interactive -> {
                    val was = interactive; interactive = event.value
                    if (!was && interactive) currentStops().forEach { stop ->
                        if (fetched[stop] == null || clock.millis() - fetched.getValue(stop) >= 30_000L) deadlines[stop] = clock.millis()
                        else deadlines[stop] = (lastAttempt[stop] ?: clock.millis()) + interval(stop)
                    }
                }
                Event.Settings -> currentStops().forEach { stop ->
                    deadlines[stop] = lastAttempt[stop]?.plus(interval(stop)) ?: clock.millis()
                }
                Event.Manual -> currentStops().forEach { dispatch(it, manual = true) }
                is Event.Done -> {
                    val outcome = event.outcome
                    if (revisions[outcome.stop] == outcome.revision && !stopped) {
                        jobs.remove(outcome.stop)
                        if (outcome.result.isSuccess) {
                            fetched[outcome.stop] = outcome.fetchedAt
                            near[outcome.stop] = outcome.result.getOrThrow().any { row -> listOfNotNull(row.firstBus, row.secondBus).any { it.etaSeconds <= 360 } }
                        }
                        onResult(outcome)
                    }
                }
            }
            if (!stopped && eligible()) currentStops().forEach { stop ->
                if ((deadlines[stop] ?: Long.MAX_VALUE) <= clock.millis() && jobs[stop] == null) dispatch(stop, manual = false)
            }
        }
    }
    private suspend fun dispatch(stop: StopKey, manual: Boolean) {
        val now = clock.millis()
        val key = host.secretStore.getSecret(PluginEntrypoint.KEY_API_KEY)?.trim().orEmpty()
        if (key.isEmpty()) { onMissingKey(stop); deadlines[stop] = now + 30_000L; return }
        val name = provider(stop)
        val keyVersion = keyVersion(key)
        if (!quota.allowed(name, keyVersion)) { deadlines[stop] = minOf(quota.deadline(name) ?: now + 60_000L, now + 60_000L); return }
        if (manual) jobs.remove(stop)?.cancel() else if (jobs[stop] != null) return
        val revision = (revisions[stop] ?: 0) + 1
        revisions[stop] = revision
        lastAttempt[stop] = now
        onDispatch(stop, revision)
        deadlines[stop] = now + interval(stop)
        val selected = pins.firstOrNull { it.key.regionKey == stop.regionKey && it.key.stopId == stop.stopId }?.stop ?: return
        jobs[stop] = scope.launch {
            val result = try { Result.success(providers.getValue(name).arrivalsAtStop(selected)) }
            catch (cancel: CancellationException) { throw cancel }
            catch (error: BusApiException) { Result.failure(error) }
            catch (_: Exception) { Result.failure(BusApiException(BusApiError.NetworkError("Request failed"))) }
            events.trySend(Event.Done(PollOutcome(stop, revision, keyVersion, result, clock.millis())))
        }
    }
}

internal fun parseRefreshInterval(raw: String): Int = raw.toIntOrNull()?.takeIf { it in setOf(15, 30, 60, 180, 300) } ?: 180

internal fun keyVersion(value: String): String = MessageDigest.getInstance("SHA-256")
    .digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import com.jwwhangbo.tossfront_custom_launcher.core.log.w
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginHostContext
import java.time.Clock
import java.time.LocalTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

internal class DefaultBusArrivalService(
    private val host: PluginHostContext,
    private val stores: TransitStores,
    private val clock: Clock,
    private val topis: BusProvider = TopisProvider(BusTransport(host, clock)),
    private val gbis: BusProvider = GbisProvider(BusTransport(host, clock)),
    private val tago: TagoProvider = TagoProvider(BusTransport(host, clock)),
) : BusArrivalService {
    private val pins = PinnedRoutes(stores.pins, clock)
    // Settings stay accessible even when the host stops the polling scope.
    internal val savedPins = pins.routes
    private val history = ArrivalHistory(stores.history, clock)
    private val tracker = ArrivalTracker()
    private val quota = ProviderQuota(clock, host.logger)
    private val discovery = BusDiscovery(topis, gbis, tago, stores.cities, clock, host.logger)
    private val _pinnedRoutes = MutableStateFlow<List<PinnedBusRoute>>(emptyList())
    override val pinnedRoutes: StateFlow<List<PinnedBusRoute>> = _pinnedRoutes.asStateFlow()
    private val _liveArrivals = MutableStateFlow<Map<PinnedKey, PinnedArrivalState>>(emptyMap())
    override val liveArrivals: StateFlow<Map<PinnedKey, PinnedArrivalState>> = _liveArrivals.asStateFlow()
    private var coordinator: PollingCoordinator? = null
    private var runVersion = 0L
    private var scope: CoroutineScope? = null
    private val pinGenerations = mutableMapOf<PinnedKey, Long>()
    private val requestPins = mutableMapOf<Pair<StopKey, Long>, Map<PinnedKey, Long>>()

    internal fun start(pluginScope: CoroutineScope) {
        runVersion++
        scope = pluginScope
        val run = runVersion
        val engine = PollingCoordinator(host, clock, mapOf("TOPIS" to topis, "GBIS" to gbis, "TAGO" to tago), quota,
            pluginScope, { outcome -> applyOutcome(run, outcome) }, { stop -> missingKey(stop) }, { stop, revision -> dispatched(stop, revision) })
        coordinator = engine
        engine.start()
        pluginScope.launch { history.prune() }
        pluginScope.launch { pins.routes.collect { committed ->
            if (run != runVersion) return@collect
            _pinnedRoutes.value = committed
            val keys = committed.map { it.key }.toSet()
            _liveArrivals.value = _liveArrivals.value.filterKeys { it in keys }
            engine.pinsChanged(committed)
        } }
        pluginScope.launch { host.isHomeInteractive.collect { engine.interactionChanged(it) } }
        pluginScope.launch { host.settingsValues.values.collect { engine.settingsChanged() } }
        pluginScope.launch { host.secretStore.hasSecretFlow(PluginEntrypoint.KEY_API_KEY).collect { engine.settingsChanged() } }
    }
    internal fun stop() {
        runVersion++
        coordinator?.stop(); coordinator = null
        scope = null
        requestPins.clear()
        _liveArrivals.value = _liveArrivals.value.mapValues { (_, state) -> state.copy(isRefreshing = false) }
    }
    internal fun reset() {
        stop(); tracker.clear(); quota.clear(); _pinnedRoutes.value = emptyList(); _liveArrivals.value = emptyMap()
    }
    override suspend fun getRegions(forceRefresh: Boolean): Result<List<TransitRegion>> = result { discovery.regions(forceRefresh) }
    override suspend fun searchStops(region: TransitRegion, query: String): Result<List<BusStop>> = result { discovery.searchStops(region, query) }
    override suspend fun getRoutesAtStop(stop: BusStop): Result<List<BusRoute>> = result { discovery.routesAtStop(stop) }
    private suspend fun <T> result(block: suspend () -> T): Result<T> = try { Result.success(block()) }
    catch (cancel: CancellationException) { throw cancel }
    catch (error: BusApiException) { Result.failure(error) }

    override suspend fun pinRoute(stop: BusStop, route: BusRoute): PinnedBusRoute = pins.pin(stop, route)
    override suspend fun unpinRoute(key: PinnedKey) { pins.unpin(key); pinGenerations[key] = (pinGenerations[key] ?: 0) + 1; tracker.remove(key); _liveArrivals.value = _liveArrivals.value - key }
    override suspend fun reorderPinnedRoutes(orderedKeys: List<PinnedKey>) { pins.reorder(orderedKeys) }
    override suspend fun refreshNow() { coordinator?.refresh() }
    override suspend fun getHistoricalArrivals(key: PinnedKey, weeksAgo: Int): List<ArrivalRecord> = history.get(key, weeksAgo)
    override suspend fun getNearbyHistoricalArrivals(key: PinnedKey, aroundTimeOfDay: LocalTime, windowMinutes: Int): HistoricalArrivalComparison = history.nearby(key, aroundTimeOfDay, windowMinutes)

    private fun dispatched(stop: StopKey, revision: Long) {
        val current = _pinnedRoutes.value.filter { it.key.regionKey == stop.regionKey && it.key.stopId == stop.stopId }
        requestPins.keys.removeAll { it.first == stop }
        requestPins[stop to revision] = current.associate { it.key to (pinGenerations[it.key] ?: 0L) }
        val startedAt = clock.millis()
        _liveArrivals.value = _liveArrivals.value.toMutableMap().also { map -> current.forEach { pin ->
            map[pin.key] = (map[pin.key] ?: PinnedArrivalState()).copy(isRefreshing = true, refreshStartedAtEpochMs = startedAt)
        } }
    }
    private fun missingKey(stop: StopKey) {
        _liveArrivals.value = _liveArrivals.value.toMutableMap().also { map ->
            _pinnedRoutes.value.filter { it.key.regionKey == stop.regionKey && it.key.stopId == stop.stopId }.forEach { pin ->
                map[pin.key] = (map[pin.key] ?: PinnedArrivalState()).copy(lastError = BusApiError.MissingApiKey, isRefreshing = false)
            }
        }
    }
    private suspend fun applyOutcome(run: Long, outcome: PollOutcome) {
        if (run != runVersion) return
        val currentKey = host.secretStore.getSecret(PluginEntrypoint.KEY_API_KEY)?.trim().orEmpty()
        if (keyVersion(currentKey) != outcome.keyVersion) return
        val acceptedPins = requestPins.remove(outcome.stop to outcome.revision).orEmpty()
        val current = _pinnedRoutes.value.filter { it.key.regionKey == outcome.stop.regionKey && it.key.stopId == outcome.stop.stopId && acceptedPins[it.key] == (pinGenerations[it.key] ?: 0L) }
        if (current.isEmpty()) return
        val failed = outcome.result.exceptionOrNull() as? BusApiException
        if (failed != null) {
            val error = if (failed.error is BusApiError.QuotaExceeded) {
                val deadline = quota.register(if (outcome.stop.regionKey == "SEOUL") "TOPIS" else if (outcome.stop.regionKey == "GYEONGGI") "GBIS" else "TAGO", outcome.keyVersion)
                (failed.error as BusApiError.QuotaExceeded).copy(pausedUntilEpochMs = deadline)
            } else failed.error
            _liveArrivals.value = _liveArrivals.value.toMutableMap().also { map -> current.forEach { pin ->
                map[pin.key] = (map[pin.key] ?: PinnedArrivalState()).copy(lastError = error, isRefreshing = false)
            } }
            return
        }
        val rows = outcome.result.getOrThrow()
        val changedTypes = mutableMapOf<PinnedKey, BusRouteType>()
        val records = mutableMapOf<PinnedKey, List<ArrivalRecord>>()
        val next = _liveArrivals.value.toMutableMap()
        current.forEach { pin ->
            val sameRoute = rows.filter { it.routeId == pin.route.routeId }
            val row = sameRoute.firstOrNull { it.stopSequence != null && it.stopSequence == pin.route.stopSequence }
                ?: sameRoute.firstOrNull { it.stopSequence == null || pin.route.stopSequence == null }
            val type = row?.routeType
            if (type != null && type != pin.route.routeType) changedTypes[pin.key] = type
            val arrival = LiveBusArrival(pin.key, row?.serviceStatus ?: RouteServiceStatus.NO_ARRIVAL_INFO, row?.firstBus, row?.secondBus, row?.statusMessage, outcome.fetchedAt)
            next[pin.key] = PinnedArrivalState(latestArrival = arrival)
            records[pin.key] = tracker.accept(arrival)
        }
        if (run != runVersion) return
        _liveArrivals.value = next
        val activeScope = scope ?: return
        if (changedTypes.isNotEmpty()) activeScope.launch {
            try { pins.updateTypes(changedTypes) }
            catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { host.logger.w("BusPins", "Route type update failed") }
        }
        if (records.values.any { it.isNotEmpty() }) activeScope.launch {
            try { history.appendBatch(records) { run == runVersion } }
            catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { host.logger.w("BusHistory", "History write failed") }
        }

    }
}

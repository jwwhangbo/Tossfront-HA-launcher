package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import java.time.LocalTime
import kotlinx.coroutines.flow.StateFlow

interface BusArrivalService {
    val pinnedRoutes: StateFlow<List<PinnedBusRoute>>
    val liveArrivals: StateFlow<Map<PinnedKey, PinnedArrivalState>>
    suspend fun getRegions(forceRefresh: Boolean = false): Result<List<TransitRegion>>
    suspend fun searchStops(region: TransitRegion, query: String): Result<List<BusStop>>
    suspend fun getRoutesAtStop(stop: BusStop): Result<List<BusRoute>>
    suspend fun pinRoute(stop: BusStop, route: BusRoute): PinnedBusRoute
    suspend fun unpinRoute(key: PinnedKey)
    suspend fun reorderPinnedRoutes(orderedKeys: List<PinnedKey>)
    suspend fun refreshNow()
    suspend fun getHistoricalArrivals(key: PinnedKey, weeksAgo: Int): List<ArrivalRecord>
    suspend fun getNearbyHistoricalArrivals(key: PinnedKey, aroundTimeOfDay: LocalTime, windowMinutes: Int = 60): HistoricalArrivalComparison
}

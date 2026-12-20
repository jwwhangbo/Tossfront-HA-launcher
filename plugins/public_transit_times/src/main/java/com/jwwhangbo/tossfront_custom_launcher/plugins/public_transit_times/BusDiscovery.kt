package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import androidx.datastore.core.DataStore
import com.jwwhangbo.tossfront_custom_launcher.core.log.AppLogger
import com.jwwhangbo.tossfront_custom_launcher.core.log.w
import java.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

internal class BusDiscovery(
    private val topis: BusProvider,
    private val gbis: BusProvider,
    private val tago: TagoProvider,
    private val citiesStore: DataStore<TagoCitiesDocument>,
    private val clock: Clock,
    private val logger: AppLogger,
) {
    private val ttlMs = 30L * 24 * 60 * 60 * 1000
    suspend fun regions(forceRefresh: Boolean = false): List<TransitRegion> {
        val cached = citiesStore.data.first()
        val base = listOf(TransitRegion.Seoul, TransitRegion.Gyeonggi)
        if (!forceRefresh && cached.fetchedAtEpochMs != null && clock.millis() - cached.fetchedAtEpochMs < ttlMs)
            return base + cached.cities
        return try {
            val cities = tago.cities().filterNot { it.cityCode == "11" || it.cityCode.startsWith("31") }
                .distinctBy { it.cityCode }.sortedBy { it.cityName }
            citiesStore.updateData { TagoCitiesDocument(clock.millis(), cities) }
            base + cities
        } catch (cancel: CancellationException) { throw cancel }
        catch (error: BusApiException) {
            if (error.error !is BusApiError.NetworkError) throw error
            logger.w("BusDiscovery", "TAGO city lookup unavailable")
            base + cached.cities
        }
    }
    suspend fun searchStops(region: TransitRegion, query: String): List<BusStop> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        return provider(region).searchStops(region, trimmed)
    }
    suspend fun routesAtStop(stop: BusStop): List<BusRoute> = provider(stop.region).routesAtStop(stop)
    private fun provider(region: TransitRegion): BusProvider = when (region) {
        TransitRegion.Seoul -> topis
        TransitRegion.Gyeonggi -> gbis
        is TransitRegion.TagoCity -> tago
    }
}

package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import kotlinx.serialization.Serializable

@Serializable
sealed interface TransitRegion {
    val regionKey: String
    val displayName: String
    @Serializable data object Seoul : TransitRegion {
        override val regionKey = "SEOUL"
        override val displayName = "서울특별시"
    }
    @Serializable data object Gyeonggi : TransitRegion {
        override val regionKey = "GYEONGGI"
        override val displayName = "경기도"
    }
    @Serializable data class TagoCity(val cityCode: String, val cityName: String) : TransitRegion {
        override val regionKey get() = "TAGO:$cityCode"
        override val displayName get() = cityName
    }
}

@Serializable
data class BusStop(
    val region: TransitRegion,
    val stopId: String,
    val stopNumber: String?,
    val name: String,
    val districtName: String? = null,
    val internalStationId: String? = null,
)

enum class BusRouteType {
    TRUNK, BRANCH, EXPRESS, TOWN, AIRPORT, NIGHT, REGULAR, SEATED, INTERCITY,
    CIRCULAR, INCHEON, GYEONGGI, TOUR, AUTONOMOUS, COMPANION, HANGANG, OTHER,
}

@Serializable
data class BusRoute(
    val routeId: String,
    val routeNumber: String,
    val routeType: BusRouteType,
    val direction: String? = null,
    val stopSequence: Int? = null,
)

@Serializable
data class PinnedKey(
    val regionKey: String,
    val stopId: String,
    val routeId: String,
    val stopSequence: Int? = null,
) {
    fun toStorageKey(): String = buildString {
        append(regionKey).append('|').append(stopId).append('|').append(routeId)
        if (stopSequence != null) append('|').append(stopSequence)
    }
    companion object {
        fun of(stop: BusStop, route: BusRoute) = PinnedKey(stop.region.regionKey, stop.stopId, route.routeId, route.stopSequence)
    }
}

@Serializable
data class PinnedBusRoute(
    val key: PinnedKey,
    val stop: BusStop,
    val route: BusRoute,
    val pinnedAtEpochMs: Long,
)

enum class BusCrowding { LOW, NORMAL, CROWDED, VERY_CROWDED }
enum class RouteServiceStatus { RUNNING, WAITING_AT_TERMINUS, SERVICE_ENDED, NO_ARRIVAL_INFO }

data class ApproachingBus(
    val etaSeconds: Int,
    val stopsRemaining: Int?,
    val remainingSeats: Int?,
    val crowding: BusCrowding?,
    val vehicleId: String?,
    val plateNumber: String?,
    val isLowFloor: Boolean,
    val isDoubleDecker: Boolean,
    val isLastBus: Boolean?,
    val isAtStop: Boolean,
)
data class LiveBusArrival(
    val pinnedKey: PinnedKey,
    val serviceStatus: RouteServiceStatus,
    val firstBus: ApproachingBus?,
    val secondBus: ApproachingBus?,
    val statusMessage: String?,
    val fetchedAtEpochMs: Long,
)
sealed interface BusApiError {
    data object MissingApiKey : BusApiError
    data class InvalidApiKey(val message: String) : BusApiError
    data class ServiceAccessDenied(val providerName: String, val message: String) : BusApiError
    data class QuotaExceeded(val providerName: String, val pausedUntilEpochMs: Long) : BusApiError
    data class NetworkError(val message: String) : BusApiError
    data class ProviderError(val code: String, val message: String) : BusApiError
}
class BusApiException(val error: BusApiError) : Exception(error.toString())
data class PinnedArrivalState(
    val latestArrival: LiveBusArrival? = null,
    val lastError: BusApiError? = null,
    val isRefreshing: Boolean = false,
    val refreshStartedAtEpochMs: Long? = null,
)
@Serializable data class ArrivalRecord(val epochMs: Long)
data class HistoricalArrivalComparison(val oneWeekAgo: List<ArrivalRecord>, val twoWeeksAgo: List<ArrivalRecord>)

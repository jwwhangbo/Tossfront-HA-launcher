package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal data class BusArrivalRow(
    val routeId: String,
    val stopSequence: Int?,
    val serviceStatus: RouteServiceStatus,
    val statusMessage: String?,
    val firstBus: ApproachingBus?,
    val secondBus: ApproachingBus?,
    val routeType: BusRouteType? = null,
)

internal interface BusProvider {
    suspend fun searchStops(region: TransitRegion, query: String): List<BusStop>
    suspend fun routesAtStop(stop: BusStop): List<BusRoute>
    suspend fun arrivalsAtStop(stop: BusStop): List<BusArrivalRow>
}

internal fun JsonElement?.field(name: String): JsonElement? = (this as? JsonObject)?.get(name)
internal fun JsonElement?.text(name: String): String? = (field(name) as? JsonPrimitive)?.content?.takeUnless { it.isBlank() || it == "null" }
internal fun JsonElement?.number(name: String): Int? = text(name)?.toIntOrNull()
internal fun JsonElement?.rows(): List<JsonObject> = when (this) {
    null, JsonNull -> emptyList()
    is JsonArray -> map { it as? JsonObject ?: throw malformed() }
    is JsonObject -> listOf(this)
    is JsonPrimitive -> if (content.isEmpty()) emptyList() else throw malformed()
}
internal fun malformed(): BusApiException = BusApiException(BusApiError.ProviderError("INVALID_ENVELOPE", "Malformed provider response"))
internal fun JsonElement?.requiredText(name: String): String = text(name) ?: throw malformed()
internal fun vehicleId(value: String?): String? = value?.takeUnless { it == "0" || it.isBlank() }

internal fun category(label: String?): BusRouteType = when (label?.trim()?.removeSuffix("버스")) {
    "간선" -> BusRouteType.TRUNK
    "지선" -> BusRouteType.BRANCH
    "급행", "광역", "광역급행", "직행좌석", "직행좌석형시내", "직행좌석형농어촌" -> BusRouteType.EXPRESS
    "마을" -> BusRouteType.TOWN
    "공항", "리무진공항", "좌석형공항", "일반형공항" -> BusRouteType.AIRPORT
    "심야" -> BusRouteType.NIGHT
    "일반", "시내", "농어촌", "일반형시내", "일반형농어촌", "따복형시내" -> BusRouteType.REGULAR
    "좌석", "좌석형시내", "좌석형농어촌" -> BusRouteType.SEATED
    "시외", "고속형시외", "좌석형시외", "일반형시외" -> BusRouteType.INTERCITY
    "순환" -> BusRouteType.CIRCULAR
    else -> BusRouteType.OTHER
}
internal fun crowding(level: Int?, base: Int): BusCrowding? = when (level) {
    base -> BusCrowding.LOW
    base + 1 -> BusCrowding.NORMAL
    base + 2 -> BusCrowding.CROWDED
    base + 3 -> BusCrowding.VERY_CROWDED
    else -> null
}

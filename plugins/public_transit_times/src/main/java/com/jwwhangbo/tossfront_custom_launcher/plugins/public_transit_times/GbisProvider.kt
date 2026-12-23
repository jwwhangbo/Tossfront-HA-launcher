package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import kotlinx.serialization.json.JsonObject

internal class GbisProvider(private val transport: BusTransport) : BusProvider {
    private val stationBase = "https://apis.data.go.kr/6410000/busstationservice/v2"
    private val arrivalBase = "https://apis.data.go.kr/6410000/busarrivalservice/v2"
    private suspend fun request(base: String, operation: String, name: String, value: String, listName: String): List<JsonObject> {
        val root = transport.get("GBIS", base, operation, listOf(name to value, "format" to "json"))
        val response = root.field("response") ?: throw malformed()
        val header = response.field("msgHeader") ?: throw malformed()
        return when (val code = header.text("resultCode")) {
            "4" -> emptyList()
            "0" -> (response.field("msgBody") as? JsonObject ?: throw malformed()).field(listName).rows()
            else -> throw BusApiException(BusApiError.ProviderError(code ?: "INVALID_ENVELOPE", "GBIS error"))
        }
    }
    override suspend fun searchStops(region: TransitRegion, query: String): List<BusStop> =
        request(stationBase, "getBusStationListv2", "keyword", query, "busStationList").map { row ->
            BusStop(TransitRegion.Gyeonggi, row.requiredText("stationId"), row.text("mobileNo")?.trim()?.ifBlank { null },
                row.requiredText("stationName"), row.text("regionName"))
        }
    private val seatRouteTypes = setOf(11, 12, 14, 16, 17, 21, 22)

    private fun routeType(row: JsonObject): BusRouteType? = when (row.number("routeTypeCd")) {
        11, 14, 16, 17, 21 -> BusRouteType.EXPRESS
        12, 22 -> BusRouteType.SEATED
        13, 15, 23 -> BusRouteType.REGULAR
        30 -> BusRouteType.TOWN
        41, 42, 43 -> BusRouteType.INTERCITY
        51, 52, 53 -> BusRouteType.AIRPORT
        else -> null
    }

    override suspend fun routesAtStop(stop: BusStop): List<BusRoute> =
        request(stationBase, "getBusStationViaRouteListv2", "stationId", stop.stopId, "busRouteList").map { row ->
            BusRoute(row.requiredText("routeId"), row.requiredText("routeName"), routeType(row) ?: category(row.text("routeTypeName")),
                row.text("routeDestName"), row.number("staOrder"))
        }
    override suspend fun arrivalsAtStop(stop: BusStop): List<BusArrivalRow> =
        request(arrivalBase, "getBusArrivalListv2", "stationId", stop.stopId, "busArrivalList").map { row ->
            val first = bus(row, 1)
            val second = bus(row, 2)
            BusArrivalRow(row.requiredText("routeId"), row.number("staOrder"),
                if (first == null && second == null) RouteServiceStatus.NO_ARRIVAL_INFO else RouteServiceStatus.RUNNING,
                null, first, second, routeType(row))
        }
    private fun bus(row: JsonObject, slot: Int): ApproachingBus? {
        val rawSeconds = row.text("predictTimeSec$slot")
        val rawMinutes = row.text("predictTime$slot")
        val populated = rawSeconds != null || rawMinutes != null || row.text("vehId$slot") != null || row.text("locationNo$slot") != null
        if (!populated) return null
        val seconds = rawSeconds?.toIntOrNull()?.takeIf { it > 0 }
            ?: rawMinutes?.toIntOrNull()?.takeIf { it >= 0 }?.times(60)
            ?: throw malformed()
        val crowd = crowding(row.number("crowded$slot"), 1)
        val rawSeats = row.number("remainSeatCnt$slot")
        val typeCode = row.number("routeTypeCd")
        // Crowding-only GBIS routes (e.g. regular city buses, type 13) report remainSeatCnt=0 alongside crowded=1..4.
        val seats = when {
            rawSeats == null || rawSeats < 0 -> null
            rawSeats > 0 -> rawSeats
            typeCode != null -> if (typeCode in seatRouteTypes) 0 else null
            else -> if (crowd == null) 0 else null
        }
        val lowPlate = row.number("lowPlate$slot")
        val stopsRemaining = row.number("locationNo$slot")
        // stateCd also describes arrivals at intermediate stops.
        val atPinnedStop = row.number("stateCd$slot") == 1 && stopsRemaining == 0
        return ApproachingBus(seconds, stopsRemaining, seats, crowd,
            vehicleId(row.text("vehId$slot")), row.text("plateNo$slot"), lowPlate == 1,
            lowPlate == 2, null, atPinnedStop)
    }
}

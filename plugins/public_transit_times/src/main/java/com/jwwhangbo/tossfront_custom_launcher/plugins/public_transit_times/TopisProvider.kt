package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import kotlinx.serialization.json.JsonObject

internal class TopisProvider(private val transport: BusTransport) : BusProvider {
    private val base = "http://ws.bus.go.kr/api/rest/stationinfo"
    private suspend fun request(operation: String, name: String, value: String): List<JsonObject> {
        val root = transport.get("TOPIS", base, operation, listOf(name to value, "resultType" to "json"))
        val header = root.field("msgHeader")
        return when (val code = header.text("headerCd")) {
            "4" -> emptyList()
            "0" -> (root.field("msgBody") as? JsonObject ?: throw malformed()).field("itemList").rows()
            else -> throw BusApiException(BusApiError.ProviderError(code ?: "INVALID_ENVELOPE", "TOPIS error"))
        }
    }
    private fun validId(id: String?) = id != null && id != "0" && id != "00000"
    private fun stop(row: JsonObject): BusStop? {
        val id = row.text("arsId")
        if (!validId(id)) return null
        return BusStop(TransitRegion.Seoul, id!!, id, row.requiredText("stNm"), internalStationId = row.text("stId"))
    }
    override suspend fun searchStops(region: TransitRegion, query: String): List<BusStop> {
        val result = mutableListOf<BusStop>()
        if (Regex("[0-9]{5}").matches(query) && query != "00000") result += request("getStationByUid", "arsId", query).mapNotNull(::stop)
        result += request("getStationByName", "stSrch", query).mapNotNull(::stop)
        return result.distinctBy { it.stopId }
    }
    private fun routeType(row: JsonObject): BusRouteType? = when (row.number("routeType")) {
        1 -> BusRouteType.AIRPORT
        2 -> BusRouteType.TOWN
        3 -> BusRouteType.TRUNK
        4 -> BusRouteType.BRANCH
        5 -> BusRouteType.CIRCULAR
        6 -> BusRouteType.EXPRESS
        7 -> BusRouteType.INCHEON
        8 -> BusRouteType.GYEONGGI
        10 -> BusRouteType.TOUR
        11 -> BusRouteType.AUTONOMOUS
        13 -> BusRouteType.COMPANION
        14 -> BusRouteType.HANGANG
        15 -> BusRouteType.NIGHT
        else -> null
    }

    private fun route(row: JsonObject) = BusRoute(
        routeId = row.requiredText("busRouteId"),
        routeNumber = row.requiredText("rtNm"),
        routeType = routeType(row) ?: BusRouteType.OTHER,
        direction = row.text("adirection"), stopSequence = row.number("staOrd"),
    )
    override suspend fun routesAtStop(stop: BusStop): List<BusRoute> = request("getStationByUid", "arsId", stop.stopId).map(::route)
    override suspend fun arrivalsAtStop(stop: BusStop): List<BusArrivalRow> = request("getStationByUid", "arsId", stop.stopId).map { row ->
        val message = row.text("arrmsg1")
        val status = when {
            message?.contains("운행종료") == true -> RouteServiceStatus.SERVICE_ENDED
            message?.contains("출발대기") == true -> RouteServiceStatus.WAITING_AT_TERMINUS
            else -> RouteServiceStatus.RUNNING
        }
        val first = if (status == RouteServiceStatus.RUNNING) bus(row, 1) else null
        val second = if (status == RouteServiceStatus.RUNNING) bus(row, 2) else null
        BusArrivalRow(row.requiredText("busRouteId"), row.number("staOrd"),
            if (status == RouteServiceStatus.RUNNING && first == null && second == null) RouteServiceStatus.NO_ARRIVAL_INFO else status,
            message, first, second, routeType(row))
    }
    private fun bus(row: JsonObject, slot: Int): ApproachingBus? {
        val message = row.text("arrmsg$slot")
        if (message?.contains("운행종료") == true || message?.contains("출발대기") == true) return null
        val rawEta = row.text("traTime$slot")
        val populated = rawEta != null || row.text("vehId$slot") != null || message != null
        if (!populated) return null
        val eta = rawEta?.toIntOrNull()?.takeIf { it >= 0 } ?: throw malformed()
        val stops = Regex("\\[(\\d+)번째 전\\]").find(message.orEmpty())?.groupValues?.get(1)?.toIntOrNull()
        // isArrive describes the last reported stop, which can be an intermediate stop.
        val atPinnedStop = (stops == null || stops == 0) &&
            (message?.contains("곧 도착") == true ||
                (row.text("isArrive$slot") == "1" && (stops == 0 || eta == 0)))
        return ApproachingBus(eta, stops, null,
            if (row.text("rerdie_Div$slot") == "4") crowding(row.number("reride_Num$slot"), 3) else null, vehicleId(row.text("vehId$slot")), null,
            row.text("busType$slot") == "1", false, row.text("isLast$slot")?.let { it == "1" },
            atPinnedStop)
    }
}

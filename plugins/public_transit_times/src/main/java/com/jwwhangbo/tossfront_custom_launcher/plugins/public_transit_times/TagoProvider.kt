package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import kotlinx.serialization.json.JsonObject

internal class TagoProvider(private val transport: BusTransport) : BusProvider {
    private val stationBase = "https://apis.data.go.kr/1613000/BusSttnInfoInqireService"
    private val arrivalBase = "https://apis.data.go.kr/1613000/ArvlInfoInqireService"
    private suspend fun request(base: String, operation: String, params: List<Pair<String, String>>): List<JsonObject> {
        val root = transport.get("TAGO", base, operation, params + ("_type" to "json"))
        val response = root.field("response") ?: throw malformed()
        val header = response.field("header") ?: throw malformed()
        val code = header.text("resultCode")
        if (code != "00" && code != "0") throw BusApiException(BusApiError.ProviderError(code ?: "INVALID_ENVELOPE", "TAGO error"))
        val body = response.field("body") as? JsonObject ?: throw malformed()
        val count = body.number("totalCount") ?: throw malformed()
        if (count == 0) return emptyList()
        val items = body.field("items") ?: throw malformed()
        val rows = items.field("item").rows()
        if (rows.isEmpty()) throw malformed()
        return rows
    }
    suspend fun cities(): List<TransitRegion.TagoCity> = request(stationBase, "getCtyCodeList", emptyList()).map { row ->
        TransitRegion.TagoCity(row.requiredText("citycode"), row.requiredText("cityname"))
    }
    override suspend fun searchStops(region: TransitRegion, query: String): List<BusStop> {
        val city = region as? TransitRegion.TagoCity ?: throw IllegalArgumentException("TAGO city required")
        val search = if (query.all(Char::isDigit)) "nodeNo" else "nodeNm"
        return request(stationBase, "getSttnNoList", listOf("cityCode" to city.cityCode, search to query, "numOfRows" to "50")).map { row ->
            BusStop(city, row.requiredText("nodeid"), row.text("nodeno"), row.requiredText("nodenm"))
        }
    }
    override suspend fun routesAtStop(stop: BusStop): List<BusRoute> {
        val city = stop.region as? TransitRegion.TagoCity ?: throw IllegalArgumentException("TAGO city required")
        return request(stationBase, "getSttnThrghRouteList", listOf("cityCode" to city.cityCode, "nodeid" to stop.stopId, "numOfRows" to "100")).map { row ->
            BusRoute(row.requiredText("routeid"), row.requiredText("routeno"), category(row.text("routetp")), row.text("endnodenm"))
        }
    }
    override suspend fun arrivalsAtStop(stop: BusStop): List<BusArrivalRow> {
        val city = stop.region as? TransitRegion.TagoCity ?: throw IllegalArgumentException("TAGO city required")
        val rows = request(arrivalBase, "getSttnAcctoArvlPrearngeInfoList", listOf("cityCode" to city.cityCode, "nodeId" to stop.stopId, "numOfRows" to "100"))
        return rows.groupBy { it.requiredText("routeid") }.map { (routeId, group) ->
            val buses = group.map { row ->
                val eta = row.number("arrtime")?.takeIf { it >= 0 } ?: throw malformed()
                ApproachingBus(eta, row.number("arrprevstationcnt"), null, null, null, null,
                    row.text("vehicletp") == "저상버스", false, null, row.number("arrprevstationcnt") == 0)
            }.sortedBy { it.etaSeconds }
            val type = group.firstNotNullOfOrNull { row ->
                category(row.text("routetp")).takeUnless { it == BusRouteType.OTHER }
            }
            BusArrivalRow(routeId, null, RouteServiceStatus.RUNNING, null, buses.firstOrNull(), buses.getOrNull(1), type)
        }
    }
}

package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwwhangbo.tossfront_custom_launcher.ui.components.*
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.tabular
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

internal fun List<PinnedBusRoute>.byStop() = groupBy { StopKey(it.key.regionKey, it.key.stopId) }

internal data class BusPrediction(val bus: ApproachingBus, val minutes: Long)

// Allow a short at-stop indication, then retire the prediction until the next successful snapshot.
internal fun LiveBusArrival.predictions(now: Long): List<BusPrediction> {
    val elapsed = (now - fetchedAtEpochMs).coerceAtLeast(0) / 1000
    if (serviceStatus != RouteServiceStatus.RUNNING || elapsed > 330) return emptyList()
    return listOfNotNull(firstBus, secondBus).mapNotNull { bus ->
        val remaining = bus.etaSeconds - elapsed
        when {
            bus.isAtStop && elapsed > 30 -> null
            bus.isAtStop || remaining in -30L..60L -> BusPrediction(bus, 0)
            remaining < 0 -> null
            else -> BusPrediction(bus, (remaining + 59) / 60)
        }
    }
}

@Composable
internal fun BusArrivalsSection(
    service: BusArrivalService,
    pins: List<PinnedBusRoute>,
    interactive: StateFlow<Boolean>,
    onManage: () -> Unit,
    onSettings: () -> Unit,
) {
    val live by service.liveArrivals.collectAsState()
    val active by interactive.collectAsState()
    val scope = rememberCoroutineScope()
    val now by produceState(System.currentTimeMillis(), active) {
        while (active) {
            value = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val groups = remember(pins) { pins.byStop() }
    val states = pins.mapNotNull { live[it.key] }
    val oldest = states.mapNotNull { it.latestArrival?.fetchedAtEpochMs }.minOrNull()
    val label = when {
        states.any { it.isRefreshing } -> stringResource(R.string.public_transit_times_refreshing)
        oldest == null || states.any { it.lastError != null } -> stringResource(R.string.public_transit_times_refresh)
        now - oldest < 60_000 -> stringResource(R.string.public_transit_times_updated_seconds, ((now - oldest) / 1000).coerceAtLeast(0))
        else -> stringResource(R.string.public_transit_times_updated_minutes, (now - oldest) / 60_000)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TdsSectionHeader(title = stringResource(R.string.public_transit_times_name)) {
            TdsPill(
                modifier = Modifier.heightIn(min = 48.dp),
                onClick = { scope.launch { service.refreshNow() } },
            ) {
                Text(label, style = TdsTheme.typography.t7.tabular(), color = TdsTheme.colors.inkSecondary)
                Spacer(Modifier.width(6.dp))
                Text("↻", fontSize = 20.sp, color = TdsTheme.colors.inkSecondary)
            }
        }
        groups.forEach { (stopKey, routes) ->
            key(stopKey) {
                BusStopCard(routes, live, now, onManage)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TdsButton(stringResource(R.string.public_transit_times_home_cta_manage_stops), onManage,
                Modifier.weight(1f), TdsButtonVariant.BrandSoft)
            TdsButton(stringResource(R.string.public_transit_times_home_cta_settings), onSettings,
                Modifier.weight(1f), TdsButtonVariant.Weak)
        }
    }
}

@Composable
private fun BusStopCard(
    routes: List<PinnedBusRoute>,
    live: Map<PinnedKey, PinnedArrivalState>,
    now: Long,
    onManage: () -> Unit,
) {
    val stop = routes.first().stop
    val commonDirection = routes.map { it.route.direction }.distinct().singleOrNull()
    val number = stop.stopNumber?.let { stringResource(R.string.public_transit_times_stop_number, it) }
    val subtitle = listOfNotNull(number ?: stop.region.displayName, commonDirection).joinToString(" · ")
    TdsCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp), onClick = onManage) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(stop.name, style = TdsTheme.typography.t6, fontWeight = FontWeight.Bold,
                    color = TdsTheme.colors.inkPrimary)
                Text(subtitle, style = TdsTheme.typography.t7.tabular(), color = TdsTheme.colors.inkMuted)
            }
            TdsStatusBadge(stringResource(R.string.public_transit_times_bus), tone = TdsBadgeTone.Neutral)
        }
        Spacer(Modifier.height(12.dp))
        routes.forEachIndexed { index, pin ->
            if (index > 0) HorizontalDivider(Modifier.padding(vertical = 12.dp), color = TdsTheme.colors.divider)
            val repeated = routes.count { it.key.routeId == pin.key.routeId } > 1
            val sequence = if (repeated) pin.key.stopSequence?.let {
                stringResource(R.string.public_transit_times_sequence, it)
            } else null
            val detail = listOfNotNull(pin.route.direction.takeIf { commonDirection == null }, sequence)
                .joinToString(" · ")
            BusRouteRow(pin, detail, live[pin.key], now)
        }
    }
}

// Seoul bus.go.kr/app/app.js (tpArr) and GBIS resources/css/sub_2025.css (.mini-icon).
// TAGO supplies a type but no palette. Use matching regional categories as fallbacks.
internal fun BusRouteType.badgeColor(region: TransitRegion): Color {
    val gbis = region == TransitRegion.Gyeonggi
    return when (this) {
        BusRouteType.AIRPORT -> if (gbis) Color(0xFF808080) else Color(0xFFC3EFF8)
        BusRouteType.TOWN -> if (gbis) Color(0xFFEFE600) else Color(0xFF9DEC6F)
        BusRouteType.TRUNK -> Color(0xFF4569CF)
        BusRouteType.BRANCH -> Color(0xFF1E7909)
        BusRouteType.CIRCULAR -> Color(0xFFDBBB3B)
        BusRouteType.EXPRESS -> if (gbis) Color(0xFFFF0000) else Color(0xFFBD1D1E)
        BusRouteType.INCHEON -> Color(0xFF243D9A)
        BusRouteType.GYEONGGI -> Color(0xFFFF921D)
        BusRouteType.TOUR -> Color(0xFFAE3F1D)
        BusRouteType.AUTONOMOUS -> Color(0xFFDBD8DE)
        BusRouteType.COMPANION -> Color(0xFF4569FF)
        BusRouteType.HANGANG -> Color(0xFFB7D5F8)
        BusRouteType.NIGHT -> Color(0xFF01549A)
        BusRouteType.REGULAR -> Color(0xFF0B7240)
        BusRouteType.SEATED -> Color(0xFF0000FF)
        BusRouteType.INTERCITY -> Color(0xFF8400FF)
        BusRouteType.OTHER -> Color(0xFF596575)
    }
}

@Composable
internal fun RouteBadge(pin: PinnedBusRoute) {
    val background = pin.route.routeType.badgeColor(pin.stop.region)
    Text(
        pin.route.routeNumber,
        modifier = Modifier.widthIn(min = 52.dp, max = 96.dp)
            .background(background, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 5.dp),
        style = TdsTheme.typography.t7.tabular(),
        fontWeight = FontWeight.ExtraBold,
        textAlign = TextAlign.Center,
        color = if (background.luminance() > 0.179f) Color.Black else Color.White,
    )
}

@Composable
private fun BusRouteRow(pin: PinnedBusRoute, detail: String, state: PinnedArrivalState?, now: Long) {
    val colors = TdsTheme.colors
    val arrival = state?.latestArrival
    val predictions = arrival?.predictions(now).orEmpty()
    val first = predictions.firstOrNull()
    val bus = first?.bus
    val second = predictions.getOrNull(1)
    val stale = state?.lastError != null
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        RouteBadge(pin)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (detail.isNotBlank()) Text(detail, style = TdsTheme.typography.t7, color = colors.inkSecondary,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (stale) {
                Text(stringResource(errorLabel(state?.lastError)), color = colors.red, style = TdsTheme.typography.t7)
            } else if (bus?.stopsRemaining != null && bus.stopsRemaining > 0) {
                Text(stringResource(R.string.public_transit_times_stops_away, bus.stopsRemaining),
                    style = TdsTheme.typography.t7.tabular(), color = colors.inkSecondary)
            }
            if (second != null && !stale) {
                val next = if (second.minutes == 0L) stringResource(R.string.public_transit_times_next_soon)
                    else stringResource(R.string.public_transit_times_next_bus, second.minutes)
                Text(next, style = TdsTheme.typography.t7.tabular(), color = colors.inkMuted, fontSize = 12.sp)
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            val eta = when {
                stale && arrival != null -> stringResource(R.string.public_transit_times_old,
                    ((now - arrival.fetchedAtEpochMs) / 60_000).coerceAtLeast(0))
                stale -> "—"
                first?.minutes == 0L -> stringResource(R.string.public_transit_times_imminent)
                first != null -> stringResource(R.string.public_transit_times_eta, first.minutes)
                arrival == null -> stringResource(R.string.public_transit_times_refreshing)
                arrival.serviceStatus == RouteServiceStatus.SERVICE_ENDED -> stringResource(R.string.public_transit_times_ended)
                arrival.serviceStatus == RouteServiceStatus.WAITING_AT_TERMINUS -> stringResource(R.string.public_transit_times_waiting)
                else -> stringResource(R.string.public_transit_times_no_arrival)
            }
            Text(
                eta,
                style = if (first == null || stale) TdsTheme.typography.t7.tabular() else TdsTheme.typography.t5.tabular(),
                fontWeight = FontWeight.Bold,
                color = when {
                    stale || first == null -> colors.inkMuted
                    first.minutes == 0L -> colors.red
                    else -> colors.brand
                },
            )
            if (!stale && bus != null) Capacity(bus)
        }
    }
}

@Composable
private fun Capacity(bus: ApproachingBus) {
    val colors = TdsTheme.colors
    val (label, color) = when {
        bus.remainingSeats == 0 -> stringResource(R.string.public_transit_times_full) to colors.red
        bus.remainingSeats != null -> stringResource(R.string.public_transit_times_seats, bus.remainingSeats) to colors.inkMuted
        bus.crowding == BusCrowding.LOW -> stringResource(R.string.public_transit_times_low) to colors.green
        bus.crowding == BusCrowding.NORMAL -> stringResource(R.string.public_transit_times_normal) to colors.inkMuted
        bus.crowding == BusCrowding.CROWDED -> stringResource(R.string.public_transit_times_crowded) to colors.red
        bus.crowding == BusCrowding.VERY_CROWDED -> stringResource(R.string.public_transit_times_very_crowded) to colors.red
        else -> return
    }
    Text(label, color = color, fontSize = 12.sp, style = TdsTheme.typography.t7.tabular())
}

private fun errorLabel(error: BusApiError?) = when (error) {
    BusApiError.MissingApiKey, is BusApiError.InvalidApiKey -> R.string.public_transit_times_check_key
    is BusApiError.ServiceAccessDenied -> R.string.public_transit_times_subscription
    is BusApiError.QuotaExceeded -> R.string.public_transit_times_limit
    is BusApiError.NetworkError -> R.string.public_transit_times_connection
    else -> R.string.public_transit_times_error
}

@TdsComponentPreview
@Composable
private fun BusStopCardArrivalsPreview() {
    BusStopCardPreviewContent(showServiceStates = false)
}

@TdsComponentPreview
@Composable
private fun BusStopCardServiceStatesPreview() {
    BusStopCardPreviewContent(showServiceStates = true)
}

@Composable
private fun BusStopCardPreviewContent(showServiceStates: Boolean) {
    val stop = BusStop(TransitRegion.Seoul, "22009", "22-009", "강남역 중앙차로")
    val now = 600_000L
    fun pin(number: String, type: BusRouteType): PinnedBusRoute {
        val route = BusRoute(number, number, type, direction = "신논현 방면")
        return PinnedBusRoute(PinnedKey.of(stop, route), stop, route, pinnedAtEpochMs = 0L)
    }

    val trunk = pin("146", BusRouteType.TRUNK)
    val express = pin("9404", BusRouteType.EXPRESS)
    val first = ApproachingBus(
        etaSeconds = 180,
        stopsRemaining = 2,
        remainingSeats = null,
        crowding = BusCrowding.LOW,
        vehicleId = null,
        plateNumber = null,
        isLowFloor = true,
        isDoubleDecker = false,
        isLastBus = false,
        isAtStop = false,
    )
    val imminent = first.copy(etaSeconds = 45, stopsRemaining = 1, remainingSeats = 12, crowding = null)
    fun snapshot(pin: PinnedBusRoute, bus: ApproachingBus, nextMinutes: Int) = LiveBusArrival(
        pinnedKey = pin.key,
        serviceStatus = RouteServiceStatus.RUNNING,
        firstBus = bus,
        secondBus = bus.copy(etaSeconds = nextMinutes * 60),
        statusMessage = null,
        fetchedAtEpochMs = now,
    )

    val live = if (showServiceStates) {
        val ended = pin("341", BusRouteType.TRUNK)
        val waiting = pin("서초03", BusRouteType.TOWN)
        fun status(pin: PinnedBusRoute, value: RouteServiceStatus) = PinnedArrivalState(
            latestArrival = LiveBusArrival(pin.key, value, null, null, null, now),
        )
        linkedMapOf(
            trunk to status(trunk, RouteServiceStatus.NO_ARRIVAL_INFO),
            express to PinnedArrivalState(
                latestArrival = snapshot(express, imminent, 18).copy(fetchedAtEpochMs = now - 180_000L),
                lastError = BusApiError.NetworkError("Preview"),
            ),
            ended to status(ended, RouteServiceStatus.SERVICE_ENDED),
            waiting to status(waiting, RouteServiceStatus.WAITING_AT_TERMINUS),
        )
    } else {
        linkedMapOf(
            trunk to PinnedArrivalState(latestArrival = snapshot(trunk, first, 11)),
            express to PinnedArrivalState(latestArrival = snapshot(express, imminent, 18)),
        )
    }
    TdsTheme {
        Box(Modifier.width(400.dp).background(TdsTheme.colors.canvas).padding(16.dp)) {
            BusStopCard(
                routes = live.keys.toList(),
                live = live.mapKeys { it.key.key },
                now = now,
                onManage = {},
            )
        }
    }
}

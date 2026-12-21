package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginHostContext
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginUiContext
import com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times.BusStopSettingsState.Page
import com.jwwhangbo.tossfront_custom_launcher.ui.components.*
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme

@Composable
internal fun BusStopSettings(
    service: DefaultBusArrivalService,
    host: PluginHostContext,
    uiContext: PluginUiContext,
    startAdding: Boolean,
    onExit: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val state = remember(service, startAdding) { BusStopSettingsState(service, scope, startAdding) }
    val pins by service.savedPins.collectAsState(initial = emptyList())
    val hasKey by remember(host) {
        host.secretStore.hasSecretFlow(PluginEntrypoint.KEY_API_KEY)
    }.collectAsState(initial = false)
    val onFailure = { host.showSnackbar(R.string.public_transit_times_save_failed) }
    val searchScroll = rememberLazyListState()
    val page = state.page
    val title = when (page) {
        Page.Pins -> R.string.public_transit_times_stops_title
        Page.Search -> R.string.public_transit_times_add_stop_title
        Page.Cities -> R.string.public_transit_times_city_title
        Page.Routes -> R.string.public_transit_times_routes_title
    }
    TdsPluginScaffold(
        title = stringResource(title),
        subtitle = when (page) {
            Page.Pins -> stringResource(R.string.public_transit_times_pin_count, pins.size)
            Page.Routes -> state.stop?.name
            else -> null
        },
        onBackClick = { state.back(onExit) },
        applySystemBarPadding = uiContext.applySystemBarPadding,
    ) {
        Column(
            Modifier.fillMaxSize().imePadding().padding(horizontal = TdsTheme.spacing.screenHorizontal),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                page == Page.Pins -> {
                    PinnedList(pins, state, onFailure, Modifier.weight(1f))
                    TdsButton(
                        text = stringResource(if (hasKey) R.string.public_transit_times_stops_add_cta
                            else R.string.public_transit_times_set_key),
                        onClick = if (hasKey) state::add else uiContext.openPluginSettings,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp),
                    )
                }
                !hasKey -> Notice(R.string.public_transit_times_key_required,
                    R.string.public_transit_times_set_key, uiContext.openPluginSettings)
                page == Page.Search -> {
                    StopSearch(state)
                    val lookup = state.stops.state
                    LaunchedEffect(lookup) {
                        if (lookup == Lookup.Loading) searchScroll.scrollToItem(0)
                    }
                    Results(lookup, R.string.public_transit_times_no_stops, state::search,
                        uiContext.openPluginSettings, scroll = searchScroll) { stop ->
                        TdsListRow(
                            title = stop.name,
                            subtitle = stop.details(),
                            trailing = { Text("›", color = TdsTheme.colors.inkMuted) },
                            onClick = { state.open(stop) },
                        )
                    }
                }
                page == Page.Cities -> {
                    var filter by remember { mutableStateOf("") }
                    TdsTextField(
                        value = filter, onValueChange = { filter = it },
                        placeholder = stringResource(R.string.public_transit_times_city_search),
                        leadingIcon = TdsIconAsset.Search, modifier = Modifier.fillMaxWidth(),
                    )
                    val cities = state.cities.state
                    val filtered = if (cities is Lookup.Ready && cities.items.isNotEmpty()) {
                        Lookup.Ready(cities.items.filter { it.cityName.contains(filter.trim()) })
                    } else cities
                    if (cities is Lookup.Ready && cities.items.isEmpty()) {
                        Notice(R.string.public_transit_times_city_unavailable, R.string.public_transit_times_retry) {
                            state.chooseCity(force = true)
                        }
                    } else {
                        Results(filtered, R.string.public_transit_times_no_cities, { state.chooseCity(true) },
                            uiContext.openPluginSettings) { city ->
                            TdsListRow(
                                title = city.cityName,
                                trailing = { TdsCheckCircle(city == state.region) },
                                onClick = { state.select(city) },
                            )
                        }
                    }
                }
                page == Page.Routes -> {
                    val stop = requireNotNull(state.stop)
                    val keys = pins.mapTo(mutableSetOf()) { it.key }
                    Column(Modifier.weight(1f)) {
                        Results(state.routes.state, R.string.public_transit_times_no_routes,
                            { state.open(stop) }, uiContext.openPluginSettings) { route ->
                            val key = PinnedKey.of(stop, route)
                            val pinned = key in keys
                            TdsListRow(
                                title = route.routeNumber,
                                leading = { Box(Modifier.size(12.dp).background(route.routeType.badgeColors(stop.region).background, CircleShape)) },
                                subtitle = route.details(),
                                enabled = !state.saving,
                                trailing = {
                                    Text(
                                        stringResource(if (pinned) R.string.public_transit_times_pinned
                                            else R.string.public_transit_times_pin),
                                        color = if (pinned) TdsTheme.colors.inkMuted else TdsTheme.colors.brand,
                                    )
                                },
                                onClick = if (pinned) null else ({
                                    state.save(onFailure) { pinRoute(stop, route) }
                                }),
                            )
                        }
                    }
                    TdsButton(
                        text = stringResource(R.string.public_transit_times_view_pins),
                        onClick = state::done,
                        enabled = !state.saving,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun StopSearch(state: BusStopSettingsState) {
    val focus = LocalFocusManager.current
    fun submit() {
        focus.clearFocus()
        state.search()
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (region in listOf(TransitRegion.Seoul, TransitRegion.Gyeonggi)) {
            TdsFilterChip(region.displayName, state.region == region, { state.select(region) })
        }
        val city = state.region as? TransitRegion.TagoCity
        TdsFilterChip(
            text = city?.cityName ?: stringResource(R.string.public_transit_times_other_region),
            selected = city != null,
            onClick = { state.chooseCity() },
            modifier = Modifier.weight(1f, fill = false),
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TdsTextField(
            value = state.query,
            onValueChange = state::edit,
            placeholder = stringResource(R.string.public_transit_times_add_stop_placeholder),
            leadingIcon = TdsIconAsset.Search,
            containerColor = TdsTheme.colors.surface,
            modifier = Modifier.weight(1f),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit() }),
        )
        TdsButton(
            text = stringResource(R.string.public_transit_times_search),
            onClick = ::submit,
            enabled = state.query.isNotBlank() && state.stops.state != Lookup.Loading,
            modifier = Modifier.width(86.dp),
        )
    }
    if (state.stops.state == Lookup.Idle) {
        Hint(stringResource(R.string.public_transit_times_search_hint))
    }
}

@Composable
private fun PinnedList(
    pins: List<PinnedBusRoute>,
    state: BusStopSettingsState,
    onFailure: () -> Unit,
    modifier: Modifier,
) {
    var removing by remember { mutableStateOf<PinnedBusRoute?>(null) }
    LazyColumn(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (pins.isEmpty()) item {
            TdsCard(Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.public_transit_times_stops_empty_title),
                    style = TdsTheme.typography.t6, color = TdsTheme.colors.inkPrimary)
                Spacer(Modifier.height(6.dp))
                Hint(stringResource(R.string.public_transit_times_stops_empty_subtitle))
            }
        }
        itemsIndexed(pins, key = { _, pin -> pin.key.toStorageKey() }) { index, pin ->
            TdsCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)) {
                TdsListRow(
                    title = pin.stop.name,
                    subtitle = listOfNotNull(pin.stop.details(), pin.route.details()).joinToString(" · "),
                    leading = { RouteBadge(pin) },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    for (delta in listOf(-1, 1)) {
                        TextButton(
                            enabled = !state.saving && index + delta in pins.indices,
                            onClick = { state.save(onFailure) { reorderPinnedRoutes(pins.movePin(pin.key, delta)) } },
                        ) {
                            Text(stringResource(if (delta < 0) R.string.public_transit_times_up
                                else R.string.public_transit_times_down))
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { removing = pin }, enabled = !state.saving) {
                        Text(stringResource(R.string.public_transit_times_remove), color = TdsTheme.colors.red)
                    }
                }
            }
        }
    }
    removing?.let { pin ->
        AlertDialog(
            onDismissRequest = { removing = null },
            containerColor = TdsTheme.colors.surface,
            title = { Text(stringResource(R.string.public_transit_times_remove_title, pin.stop.name, pin.route.routeNumber)) },
            text = { Text(stringResource(R.string.public_transit_times_remove_hint)) },
            confirmButton = {
                TextButton(onClick = {
                    removing = null
                    state.save(onFailure) { unpinRoute(pin.key) }
                }) { Text(stringResource(R.string.public_transit_times_remove), color = TdsTheme.colors.red) }
            },
            dismissButton = {
                TextButton(onClick = { removing = null }) { Text(stringResource(R.string.public_transit_times_cancel)) }
            },
        )
    }
}

@Composable
private fun BusRoute.details(): String? {
    val sequence = stopSequence?.let { stringResource(R.string.public_transit_times_sequence, it) }
    return listOfNotNull(direction, sequence).joinToString(" · ").ifBlank { null }
}

private fun BusStop.details() = listOfNotNull(region.displayName, districtName, stopNumber).joinToString(" · ")

@Composable
private fun Hint(text: String) {
    Text(text, style = TdsTheme.typography.t7, color = TdsTheme.colors.inkMuted)
}

@Composable
private fun Notice(message: Int, action: Int, onClick: () -> Unit) {
    TdsCard(Modifier.fillMaxWidth()) {
        Hint(stringResource(message))
        Spacer(Modifier.height(14.dp))
        TdsButton(stringResource(action), onClick, Modifier.fillMaxWidth(), TdsButtonVariant.BrandSoft)
    }
}

@Composable
private fun <T> Results(
    lookup: Lookup<T>,
    emptyMessage: Int,
    retry: () -> Unit,
    settings: () -> Unit,
    scroll: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
    row: @Composable (T) -> Unit,
) {
    when (lookup) {
        Lookup.Idle -> Unit
        Lookup.Loading -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = TdsTheme.colors.brand)
        }
        is Lookup.Failed -> {
            val message = when (lookup.error) {
                BusApiError.MissingApiKey, is BusApiError.InvalidApiKey -> R.string.public_transit_times_key_required
                is BusApiError.ServiceAccessDenied -> R.string.public_transit_times_denied
                is BusApiError.QuotaExceeded -> R.string.public_transit_times_quota
                is BusApiError.NetworkError -> R.string.public_transit_times_offline
                else -> R.string.public_transit_times_lookup_failed
            }
            if (message == R.string.public_transit_times_key_required) {
                Notice(message, R.string.public_transit_times_set_key, settings)
            } else {
                Notice(message, R.string.public_transit_times_retry, retry)
            }
        }
        is Lookup.Ready -> {
            if (lookup.items.isEmpty()) {
                Hint(stringResource(emptyMessage))
            } else {
                LazyColumn(state = scroll, verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)) {
                    itemsIndexed(lookup.items) { _, item ->
                        TdsCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp)) {
                            row(item)
                        }
                    }
                }
            }
        }
    }
}

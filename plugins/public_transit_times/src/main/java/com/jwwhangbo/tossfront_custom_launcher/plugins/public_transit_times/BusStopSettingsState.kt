package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

internal sealed interface Lookup<out T> {
    data object Idle : Lookup<Nothing>
    data object Loading : Lookup<Nothing>
    data class Ready<T>(val items: List<T>) : Lookup<T>
    data class Failed(val error: BusApiError?) : Lookup<Nothing>
}

internal class SettingsLookup<T>(private val scope: CoroutineScope) {
    var state by mutableStateOf<Lookup<T>>(Lookup.Idle)
        private set
    private var job: Job? = null

    fun clear() {
        job?.cancel()
        state = Lookup.Idle
    }

    fun load(request: suspend () -> Result<List<T>>) {
        clear()
        state = Lookup.Loading
        job = scope.launch {
            val result = try {
                request().getOrThrow().let { Lookup.Ready(it) }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: BusApiException) {
                Lookup.Failed(failure.error)
            } catch (_: IOException) {
                Lookup.Failed(null)
            }
            ensureActive()
            state = result
        }
    }
}

internal fun List<PinnedBusRoute>.movePin(key: PinnedKey, delta: Int): List<PinnedKey> {
    val keys = map { it.key }.toMutableList()
    val index = keys.indexOf(key)
    require(index >= 0 && index + delta in keys.indices)
    keys.add(index + delta, keys.removeAt(index))
    return keys
}

internal class BusStopSettingsState(
    private val service: BusArrivalService,
    private val scope: CoroutineScope,
    private val startAdding: Boolean,
) {
    enum class Page { Pins, Search, Cities, Routes }

    var page by mutableStateOf(if (startAdding) Page.Search else Page.Pins)
        private set
    var region by mutableStateOf<TransitRegion>(TransitRegion.Seoul)
        private set
    var query by mutableStateOf("")
        private set
    var stop by mutableStateOf<BusStop?>(null)
        private set
    var saving by mutableStateOf(false)
        private set
    val cities = SettingsLookup<TransitRegion.TagoCity>(scope)
    val stops = SettingsLookup<BusStop>(scope)
    val routes = SettingsLookup<BusRoute>(scope)

    fun back(exit: () -> Unit) {
        when (page) {
            Page.Pins -> exit()
            Page.Search -> {
                stops.clear()
                if (startAdding) exit() else page = Page.Pins
            }
            Page.Cities -> {
                cities.clear()
                page = Page.Search
            }
            Page.Routes -> {
                routes.clear()
                page = Page.Search
            }
        }
    }

    fun add() { page = Page.Search }

    fun chooseCity(force: Boolean = false) {
        page = Page.Cities
        cities.load { service.getRegions(force).map { it.filterIsInstance<TransitRegion.TagoCity>() } }
    }

    fun select(value: TransitRegion) {
        cities.clear()
        if (region != value) {
            region = value
            edit("")
        }
        page = Page.Search
    }

    fun edit(value: String) {
        query = value
        stops.clear()
    }

    fun search() {
        val term = query.trim()
        val area = region
        if (term.isNotEmpty()) stops.load {
            service.searchStops(area, term).map { found -> found.distinctBy { it.stopId } }
        }
    }

    fun open(value: BusStop) {
        stop = value
        page = Page.Routes
        routes.load {
            service.getRoutesAtStop(value).map { found -> found.distinctBy { PinnedKey.of(value, it) } }
        }
    }

    fun done() {
        routes.clear()
        stops.clear()
        query = ""
        page = Page.Pins
    }

    fun save(onFailure: () -> Unit, operation: suspend BusArrivalService.() -> Unit) {
        if (saving) return
        saving = true
        scope.launch {
            try {
                service.operation()
            } catch (_: IOException) {
                onFailure()
            } catch (_: IllegalArgumentException) {
                // The stored order may have changed while this screen was open.
                onFailure()
            } finally {
                saving = false
            }
        }
    }
}

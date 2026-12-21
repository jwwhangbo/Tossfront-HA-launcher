package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import androidx.datastore.core.DataStore
import java.time.Clock
import kotlinx.coroutines.flow.Flow

internal class PinnedRoutes(private val store: DataStore<PinnedRoutesDocument>, private val clock: Clock) {
    val routes: Flow<List<PinnedBusRoute>> = store.data

    suspend fun pin(stop: BusStop, route: BusRoute): PinnedBusRoute {
        val key = PinnedKey.of(stop, route)
        var committed: PinnedBusRoute? = null
        store.updateData { document ->
            val index = document.indexOfFirst { it.key == key }
            val pin = PinnedBusRoute(key, stop, route, if (index >= 0) document[index].pinnedAtEpochMs else clock.millis())
            committed = pin
            val next = document.toMutableList()
            if (index >= 0) next[index] = pin else next.add(pin)
            next
        }
        return checkNotNull(committed)
    }

    suspend fun updateTypes(types: Map<PinnedKey, BusRouteType>) {
        store.updateData { document ->
            document.map { pin ->
                val type = types[pin.key] ?: return@map pin
                pin.copy(route = pin.route.copy(routeType = type))
            }
        }
    }

    suspend fun unpin(key: PinnedKey) {
        store.updateData { it.filterNot { pin -> pin.key == key } }
    }

    suspend fun reorder(keys: List<PinnedKey>) {
        store.updateData { document ->
            require(keys.size == document.size && keys.toSet().size == keys.size && keys.toSet() == document.map { it.key }.toSet()) {
                "Reorder must contain every pinned key exactly once"
            }
            val byKey = document.associateBy { it.key }
            keys.map { byKey.getValue(it) }
        }
    }
}

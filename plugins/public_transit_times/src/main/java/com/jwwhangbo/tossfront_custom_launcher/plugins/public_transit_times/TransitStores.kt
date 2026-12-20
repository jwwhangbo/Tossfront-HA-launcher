package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginHostContext
import java.io.InputStream
import java.io.OutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString

internal typealias PinnedRoutesDocument = List<PinnedBusRoute>
internal typealias ArrivalHistoryDocument = Map<String, Map<String, List<Long>>>
@Serializable internal data class TagoCitiesDocument(val fetchedAtEpochMs: Long? = null, val cities: List<TransitRegion.TagoCity> = emptyList())

private val storeJson = Json { ignoreUnknownKeys = true }

internal abstract class JsonStoreSerializer<T> : Serializer<T> {
    protected abstract fun decode(value: String): T
    protected abstract fun encode(value: T): String
    override suspend fun readFrom(input: InputStream): T = try {
        decode(input.readBytes().toString(Charsets.UTF_8))
    } catch (error: SerializationException) {
        throw CorruptionException("Malformed transit store", error)
    } catch (error: IllegalArgumentException) {
        throw CorruptionException("Malformed transit store", error)
    }
    override suspend fun writeTo(t: T, output: OutputStream) {
        output.write(encode(t).toByteArray(Charsets.UTF_8))
    }
}

// This marker contains only a boolean. The key itself belongs in the host secret store.
internal object KeyInitializedSerializer : JsonStoreSerializer<Boolean>() {
    override val defaultValue = false
    override fun decode(value: String) = storeJson.decodeFromString<Boolean>(value)
    override fun encode(value: Boolean) = storeJson.encodeToString(value)
}

internal object PinnedRoutesSerializer : JsonStoreSerializer<PinnedRoutesDocument>() {
    override val defaultValue: PinnedRoutesDocument = emptyList()
    override fun decode(value: String) = storeJson.decodeFromString<PinnedRoutesDocument>(value)
    override fun encode(value: PinnedRoutesDocument) = storeJson.encodeToString(value)
}
internal object ArrivalHistorySerializer : JsonStoreSerializer<ArrivalHistoryDocument>() {
    override val defaultValue: ArrivalHistoryDocument = emptyMap()
    override fun decode(value: String) = storeJson.decodeFromString<ArrivalHistoryDocument>(value)
    override fun encode(value: ArrivalHistoryDocument) = storeJson.encodeToString(value)
}
internal object TagoCitiesSerializer : JsonStoreSerializer<TagoCitiesDocument>() {
    override val defaultValue = TagoCitiesDocument()
    override fun decode(value: String) = storeJson.decodeFromString<TagoCitiesDocument>(value)
    override fun encode(value: TagoCitiesDocument) = storeJson.encodeToString(value)
}

internal class TransitStores(host: PluginHostContext) {
    val pins: DataStore<PinnedRoutesDocument> = host.dataStore("pinned_bus_routes.json", PinnedRoutesSerializer)
    val history: DataStore<ArrivalHistoryDocument> = host.dataStore("arrival_history.json", ArrivalHistorySerializer)
    val cities: DataStore<TagoCitiesDocument> = host.dataStore("tago_cities_cache.json", TagoCitiesSerializer)
}

package com.jwwhangbo.tossfront_custom_launcher.ha.store

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import com.jwwhangbo.tossfront_custom_launcher.core.log.AppLogger
import com.jwwhangbo.tossfront_custom_launcher.core.log.w
import com.jwwhangbo.tossfront_custom_launcher.ha.model.EntityDisplayMetadata
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaDomainPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.io.OutputStream

@Serializable
data class HaPersistedData(
    val activeSession: PersistedActiveSession? = null,
    val serverProfiles: Map<String, PersistedServerProfile> = emptyMap(),
)

@Serializable
data class PersistedActiveSession(
    val serverId: String,
    val mdnsUuid: String?,
    val baseUrl: String,
    val locationName: String,
    val version: String?,
    val clientId: String,
    val encryptedAccessToken: EncryptedPayload,
    val encryptedRefreshToken: EncryptedPayload,
    val accessTokenExpiresAtEpochMs: Long,
)

@Serializable
data class PersistedServerProfile(
    val serverId: String,
    val lastKnownName: String,
    val lastKnownUrl: String,
    val pinnedEntityIds: List<String> = emptyList(),
    val entityMetadata: Map<String, EntityDisplayMetadata> = emptyMap(),
    val discoveryWhitelist: List<String> = emptyList(),
    val discoveryBlacklist: List<String> = HaDomainPolicy.DEFAULT_BLACKLIST,
)

internal class HaPersistedDataSerializer(
    private val logger: AppLogger,
) : Serializer<HaPersistedData> {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override val defaultValue: HaPersistedData = HaPersistedData()

    override suspend fun readFrom(input: InputStream): HaPersistedData {
        val raw = input.readBytes().toString(Charsets.UTF_8)
        if (raw.isBlank()) return defaultValue
        return try {
            json.decodeFromString(HaPersistedData.serializer(), raw)
        } catch (e: Exception) {
            logger.w(TAG, "Corrupt HA store JSON; falling back to empty state", e)
            defaultValue
        }
    }

    override suspend fun writeTo(t: HaPersistedData, output: OutputStream) {
        val encoded = json.encodeToString(HaPersistedData.serializer(), t)
        output.write(encoded.toByteArray(Charsets.UTF_8))
    }

    private companion object {
        private const val TAG = "HaLocalStore"
    }
}

class HaLocalStore internal constructor(
    private val dataStore: DataStore<HaPersistedData>,
) {
    val data: Flow<HaPersistedData> = dataStore.data

    suspend fun readSnapshot(): HaPersistedData = dataStore.data.first()

    suspend fun saveActiveSession(session: PersistedActiveSession) {
        dataStore.updateData { current ->
            val existingProfile = current.serverProfiles[session.serverId]
            val updatedProfile = existingProfile?.copy(
                lastKnownName = session.locationName,
                lastKnownUrl = session.baseUrl,
            ) ?: PersistedServerProfile(
                serverId = session.serverId,
                lastKnownName = session.locationName,
                lastKnownUrl = session.baseUrl,
            )
            current.copy(
                activeSession = session,
                serverProfiles = current.serverProfiles + (session.serverId to updatedProfile),
            )
        }
    }

    suspend fun updateActiveSessionTokens(
        encryptedAccessToken: EncryptedPayload,
        encryptedRefreshToken: EncryptedPayload? = null,
        accessTokenExpiresAtEpochMs: Long,
    ) {
        dataStore.updateData { current ->
            val session = current.activeSession ?: return@updateData current
            current.copy(
                activeSession = session.copy(
                    encryptedAccessToken = encryptedAccessToken,
                    encryptedRefreshToken = encryptedRefreshToken ?: session.encryptedRefreshToken,
                    accessTokenExpiresAtEpochMs = accessTokenExpiresAtEpochMs,
                ),
            )
        }
    }

    suspend fun updateActiveSessionServerInfo(
        baseUrl: String? = null,
        locationName: String? = null,
        version: String? = null,
    ) {
        dataStore.updateData { current ->
            val session = current.activeSession ?: return@updateData current
            val updatedSession = session.copy(
                baseUrl = baseUrl ?: session.baseUrl,
                locationName = locationName ?: session.locationName,
                version = version ?: session.version,
            )
            val existingProfile = current.serverProfiles[session.serverId]
            val updatedProfile = existingProfile?.copy(
                lastKnownName = updatedSession.locationName,
                lastKnownUrl = updatedSession.baseUrl,
            ) ?: PersistedServerProfile(
                serverId = updatedSession.serverId,
                lastKnownName = updatedSession.locationName,
                lastKnownUrl = updatedSession.baseUrl,
            )
            current.copy(
                activeSession = updatedSession,
                serverProfiles = current.serverProfiles + (updatedSession.serverId to updatedProfile),
            )
        }
    }

    suspend fun clearActiveSession() {
        dataStore.updateData { current ->
            current.copy(activeSession = null)
        }
    }

    suspend fun migrateUrlProfileToUuid(normalizedBaseUrl: String, mdnsUuid: String) {
        val urlKey = "url:$normalizedBaseUrl"
        if (mdnsUuid.isBlank() || urlKey == mdnsUuid) return

        dataStore.updateData { current ->
            val urlProfile = current.serverProfiles[urlKey]
            val activeMatches = current.activeSession?.serverId == urlKey
            if (urlProfile == null && !activeMatches) return@updateData current

            val updatedProfiles = current.serverProfiles.toMutableMap()
            if (urlProfile != null) {
                updatedProfiles.remove(urlKey)
                val existingTarget = updatedProfiles[mdnsUuid]
                updatedProfiles[mdnsUuid] = if (existingTarget == null) {
                    urlProfile.copy(serverId = mdnsUuid)
                } else {
                    val mergedPins = (existingTarget.pinnedEntityIds + urlProfile.pinnedEntityIds).distinct()
                    val mergedMetadata = urlProfile.entityMetadata + existingTarget.entityMetadata
                    existingTarget.copy(
                        lastKnownName = urlProfile.lastKnownName,
                        lastKnownUrl = urlProfile.lastKnownUrl,
                        pinnedEntityIds = mergedPins,
                        entityMetadata = mergedMetadata,
                    )
                }
            }

            val updatedSession = if (activeMatches) {
                current.activeSession?.copy(serverId = mdnsUuid, mdnsUuid = mdnsUuid)
            } else {
                current.activeSession
            }

            current.copy(
                activeSession = updatedSession,
                serverProfiles = updatedProfiles,
            )
        }
    }

    suspend fun setPinnedEntityIds(
        serverId: String,
        entityIds: List<String>,
        metadataForNewPins: Map<String, EntityDisplayMetadata>,
    ) {
        val deduplicated = entityIds.distinct()
        dataStore.updateData { current ->
            val profile = current.serverProfiles[serverId] ?: return@updateData current
            val updatedMetadata = profile.entityMetadata.toMutableMap()
            for (entityId in deduplicated) {
                if (entityId !in updatedMetadata) {
                    metadataForNewPins[entityId]?.let { updatedMetadata[entityId] = it }
                }
            }
            val updatedProfile = profile.copy(
                pinnedEntityIds = deduplicated,
                entityMetadata = updatedMetadata,
            )
            current.copy(serverProfiles = current.serverProfiles + (serverId to updatedProfile))
        }
    }

    suspend fun pinEntity(
        serverId: String,
        entityId: String,
        importedMetadata: EntityDisplayMetadata?,
    ) {
        dataStore.updateData { current ->
            val profile = current.serverProfiles[serverId] ?: return@updateData current
            val updatedPins = if (entityId in profile.pinnedEntityIds) {
                profile.pinnedEntityIds
            } else {
                profile.pinnedEntityIds + entityId
            }
            val updatedMetadata = if (entityId !in profile.entityMetadata && importedMetadata != null) {
                profile.entityMetadata + (entityId to importedMetadata)
            } else {
                profile.entityMetadata
            }
            val updatedProfile = profile.copy(
                pinnedEntityIds = updatedPins,
                entityMetadata = updatedMetadata,
            )
            current.copy(serverProfiles = current.serverProfiles + (serverId to updatedProfile))
        }
    }

    suspend fun unpinEntity(serverId: String, entityId: String) {
        dataStore.updateData { current ->
            val profile = current.serverProfiles[serverId] ?: return@updateData current
            if (entityId !in profile.pinnedEntityIds) return@updateData current
            val updatedProfile = profile.copy(
                pinnedEntityIds = profile.pinnedEntityIds.filterNot { it == entityId },
            )
            current.copy(serverProfiles = current.serverProfiles + (serverId to updatedProfile))
        }
    }

    suspend fun updateEntityMetadata(
        serverId: String,
        entityId: String,
        metadata: EntityDisplayMetadata,
    ) {
        dataStore.updateData { current ->
            val profile = current.serverProfiles[serverId] ?: return@updateData current
            val updatedProfile = profile.copy(
                entityMetadata = profile.entityMetadata + (entityId to metadata),
            )
            current.copy(serverProfiles = current.serverProfiles + (serverId to updatedProfile))
        }
    }

    suspend fun updateDiscoveryWhitelist(serverId: String, patterns: List<String>) {
        dataStore.updateData { current ->
            val profile = current.serverProfiles[serverId] ?: return@updateData current
            val updatedProfile = profile.copy(discoveryWhitelist = patterns)
            current.copy(serverProfiles = current.serverProfiles + (serverId to updatedProfile))
        }
    }

    suspend fun updateDiscoveryBlacklist(serverId: String, patterns: List<String>) {
        dataStore.updateData { current ->
            val profile = current.serverProfiles[serverId] ?: return@updateData current
            val updatedProfile = profile.copy(discoveryBlacklist = patterns)
            current.copy(serverProfiles = current.serverProfiles + (serverId to updatedProfile))
        }
    }

    suspend fun purgeServerProfile(serverId: String) {
        dataStore.updateData { current ->
            val updatedSession = if (current.activeSession?.serverId == serverId) {
                null
            } else {
                current.activeSession
            }
            current.copy(
                activeSession = updatedSession,
                serverProfiles = current.serverProfiles - serverId,
            )
        }
    }

    suspend fun clearAllData() {
        dataStore.updateData { HaPersistedData() }
    }

    companion object {
        const val STORE_RELATIVE_PATH = "datastore/ha_system_store.json"

        fun create(
            context: Context,
            scope: CoroutineScope,
            logger: AppLogger,
        ): HaLocalStore {
            val file = File(context.applicationContext.filesDir, STORE_RELATIVE_PATH)
            return createForFile(file, scope, logger)
        }

        internal fun createForFile(
            file: File,
            scope: CoroutineScope,
            logger: AppLogger,
        ): HaLocalStore {
            val dataStore = DataStoreFactory.create(
                serializer = HaPersistedDataSerializer(logger),
                scope = scope,
                produceFile = {
                    file.parentFile?.mkdirs()
                    file
                },
            )
            return HaLocalStore(dataStore)
        }
    }
}

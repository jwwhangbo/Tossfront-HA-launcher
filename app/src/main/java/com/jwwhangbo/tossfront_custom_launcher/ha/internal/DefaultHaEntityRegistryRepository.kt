package com.jwwhangbo.tossfront_custom_launcher.ha.internal

import com.jwwhangbo.tossfront_custom_launcher.ha.api.HaEntityRegistryRepository
import com.jwwhangbo.tossfront_custom_launcher.ha.model.EntityDisplayMetadata
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaControlException
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaDiscoveredEntity
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaDiscoveryFilterLists
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaDomainPolicy
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaPinnedEntitySummary
import com.jwwhangbo.tossfront_custom_launcher.ha.store.HaLocalStore
import com.jwwhangbo.tossfront_custom_launcher.ha.ws.HaRegistrySnapshot
import com.jwwhangbo.tossfront_custom_launcher.ha.ws.HaWebSocketSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

internal class DefaultHaEntityRegistryRepository(
    private val wsSession: HaWebSocketSession,
    private val localStore: HaLocalStore,
) : HaEntityRegistryRepository {

    private val discoveryCache = MutableStateFlow<Map<String, HaDiscoveredEntity>>(emptyMap())

    override suspend fun fetchDiscoveredEntities(): Result<List<HaDiscoveredEntity>> {
        val snapshot = wsSession.fetchRegistrySnapshot().getOrElse { return Result.failure(it) }
        val persisted = localStore.readSnapshot()
        val activeServerId = persisted.activeSession?.serverId
        val activeProfile = activeServerId?.let { persisted.serverProfiles[it] }
        val pinnedIds = activeProfile?.pinnedEntityIds.orEmpty().toSet()

        val compiledWhitelist = (activeProfile?.discoveryWhitelist ?: emptyList())
            .mapNotNull { runCatching { HaDomainPolicy.compilePattern(it) }.getOrNull() }
        val compiledBlacklist = (activeProfile?.discoveryBlacklist ?: HaDomainPolicy.DEFAULT_BLACKLIST)
            .mapNotNull { runCatching { HaDomainPolicy.compilePattern(it) }.getOrNull() }

        val areasById = snapshot.areas.associateBy { it.areaId }
        val devicesById = snapshot.devices.associateBy { it.id }
        val registryByEntityId = snapshot.entities.associateBy { it.entityId }

        val discovered = snapshot.states.values
            .mapNotNull { state ->
                val entityId = state.entityId
                val reg = registryByEntityId[entityId]
                if (!HaDomainPolicy.isDiscoveryEligible(
                        entityId = entityId,
                        disabledBy = reg?.disabledBy,
                        hiddenBy = reg?.hiddenBy,
                        entityCategory = reg?.entityCategory,
                        compiledWhitelist = compiledWhitelist,
                        compiledBlacklist = compiledBlacklist,
                    )
                ) {
                    return@mapNotNull null
                }

                val domain = HaDomainPolicy.domainOf(entityId)
                val serverName = state.friendlyNameOrNull()
                    ?: reg?.name?.trim()?.takeIf { it.isNotEmpty() }
                    ?: reg?.originalName?.trim()?.takeIf { it.isNotEmpty() }
                    ?: entityId
                val areaId = reg?.areaId ?: reg?.deviceId?.let { devicesById[it]?.areaId }
                val serverArea = areaId?.let { areasById[it]?.name?.trim()?.takeIf { name -> name.isNotEmpty() } }

                HaDiscoveredEntity(
                    entityId = entityId,
                    domain = domain,
                    serverName = serverName,
                    serverArea = serverArea,
                    rawState = state.state,
                    isAvailable = state.state != "unavailable" && state.state != "unknown",
                    isSupported = HaDomainPolicy.isSupportedDomain(domain),
                    isPinned = entityId in pinnedIds,
                )
            }
            .sortedWith(
                compareBy<HaDiscoveredEntity> { it.serverArea.isNullOrBlank() }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.serverArea.orEmpty() }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.serverName }
                    .thenBy { it.entityId },
            )

        discoveryCache.value = discovered.associateBy { it.entityId }
        return Result.success(discovered)
    }

    override suspend fun getDiscoveryFilterLists(): HaDiscoveryFilterLists {
        val persisted = localStore.readSnapshot()
        val serverId = persisted.activeSession?.serverId
        val profile = serverId?.let { persisted.serverProfiles[it] }
        return HaDiscoveryFilterLists(
            whitelist = profile?.discoveryWhitelist ?: emptyList(),
            blacklist = profile?.discoveryBlacklist ?: HaDomainPolicy.DEFAULT_BLACKLIST,
        )
    }

    override fun observeDiscoveryFilterLists(): Flow<HaDiscoveryFilterLists> {
        return localStore.data.map { persisted ->
            val serverId = persisted.activeSession?.serverId
            val profile = serverId?.let { persisted.serverProfiles[it] }
            HaDiscoveryFilterLists(
                whitelist = profile?.discoveryWhitelist ?: emptyList(),
                blacklist = profile?.discoveryBlacklist ?: HaDomainPolicy.DEFAULT_BLACKLIST,
            )
        }
    }

    override suspend fun setDiscoveryWhitelist(patterns: List<String>): Result<Unit> {
        val validated = HaDomainPolicy.validatePatterns(patterns).getOrElse { return Result.failure(it) }
        val serverId = localStore.readSnapshot().activeSession?.serverId
            ?: return Result.failure(HaControlException.Disconnected())
        localStore.updateDiscoveryWhitelist(serverId, validated)
        return Result.success(Unit)
    }

    override suspend fun setDiscoveryBlacklist(patterns: List<String>): Result<Unit> {
        val validated = HaDomainPolicy.validatePatterns(patterns).getOrElse { return Result.failure(it) }
        val serverId = localStore.readSnapshot().activeSession?.serverId
            ?: return Result.failure(HaControlException.Disconnected())
        localStore.updateDiscoveryBlacklist(serverId, validated)
        return Result.success(Unit)
    }

    override fun observePinnedEntities(): Flow<List<HaPinnedEntitySummary>> {
        return combine(localStore.data, wsSession.states) { persisted, liveStates ->
            val serverId = persisted.activeSession?.serverId ?: return@combine emptyList()
            val profile = persisted.serverProfiles[serverId] ?: return@combine emptyList()

            profile.pinnedEntityIds.map { entityId ->
                val domain = HaDomainPolicy.domainOf(entityId)
                val savedMeta = profile.entityMetadata[entityId]
                val liveState = liveStates[entityId]
                val name = savedMeta?.name ?: liveState?.friendlyNameOrNull() ?: entityId
                val area = savedMeta?.area
                val rawState = liveState?.state ?: "unavailable"
                val isAvailable = liveState != null && rawState != "unavailable" && rawState != "unknown"
                HaPinnedEntitySummary(
                    entityId = entityId,
                    domain = domain,
                    name = name,
                    area = area,
                    rawState = rawState,
                    isAvailable = isAvailable,
                    isSupported = HaDomainPolicy.isSupportedDomain(domain),
                )
            }
        }
    }

    override fun observePinnedEntityIds(): Flow<List<String>> {
        return localStore.data.map { persisted ->
            val serverId = persisted.activeSession?.serverId ?: return@map emptyList()
            persisted.serverProfiles[serverId]?.pinnedEntityIds.orEmpty()
        }
    }

    override fun observeKnownAreas(): Flow<List<String>> {
        return combine(localStore.data, discoveryCache) { persisted, cached ->
            val areas = LinkedHashSet<String>()
            val serverId = persisted.activeSession?.serverId
            if (serverId != null) {
                persisted.serverProfiles[serverId]?.entityMetadata?.values?.forEach { meta ->
                    meta.area?.trim()?.takeIf { it.isNotEmpty() }?.let { areas.add(it) }
                }
            }
            cached.values.forEach { entity ->
                entity.serverArea?.trim()?.takeIf { it.isNotEmpty() }?.let { areas.add(it) }
            }
            areas.sortedWith(String.CASE_INSENSITIVE_ORDER)
        }
    }

    override suspend fun setPinnedEntityIds(entityIds: List<String>) {
        val persisted = localStore.readSnapshot()
        val serverId = persisted.activeSession?.serverId ?: return
        val existingMeta = persisted.serverProfiles[serverId]?.entityMetadata.orEmpty()
        val deduplicated = entityIds.distinct()
        val missingIds = deduplicated.filter { it !in existingMeta }

        val metadataForNewPins = resolveMetadataForUnimportedIds(missingIds)
        localStore.setPinnedEntityIds(
            serverId = serverId,
            entityIds = deduplicated,
            metadataForNewPins = metadataForNewPins,
        )
    }

    override suspend fun pinEntity(entityId: String) {
        val persisted = localStore.readSnapshot()
        val serverId = persisted.activeSession?.serverId ?: return
        val existingMeta = persisted.serverProfiles[serverId]?.entityMetadata.orEmpty()
        val imported = if (entityId in existingMeta) {
            null
        } else {
            resolveMetadataForUnimportedIds(listOf(entityId))[entityId]
        }
        localStore.pinEntity(
            serverId = serverId,
            entityId = entityId,
            importedMetadata = imported,
        )
    }

    override suspend fun unpinEntity(entityId: String) {
        val serverId = localStore.readSnapshot().activeSession?.serverId ?: return
        localStore.unpinEntity(serverId, entityId)
    }

    override suspend fun updateEntityMetadata(entityId: String, name: String, area: String?) {
        val serverId = localStore.readSnapshot().activeSession?.serverId ?: return
        val normalizedName = name.trim().ifEmpty { entityId }
        val normalizedArea = area?.trim()?.takeIf { it.isNotEmpty() }
        localStore.updateEntityMetadata(
            serverId = serverId,
            entityId = entityId,
            metadata = EntityDisplayMetadata(name = normalizedName, area = normalizedArea),
        )
    }

    override suspend fun reimportEntityMetadataFromServer(entityId: String): Result<EntityDisplayMetadata> {
        val serverId = localStore.readSnapshot().activeSession?.serverId
            ?: return Result.failure(HaControlException.Disconnected())
        val snapshot = wsSession.fetchRegistrySnapshot().getOrElse { return Result.failure(it) }
        val metadata = extractMetadataFromSnapshot(snapshot, entityId)
        localStore.updateEntityMetadata(serverId, entityId, metadata)
        return Result.success(metadata)
    }

    private suspend fun resolveMetadataForUnimportedIds(
        entityIds: List<String>,
    ): Map<String, EntityDisplayMetadata> {
        if (entityIds.isEmpty()) return emptyMap()

        val cached = discoveryCache.value
        val result = LinkedHashMap<String, EntityDisplayMetadata>()
        val uncachedIds = ArrayList<String>()

        for (id in entityIds) {
            val hit = cached[id]
            if (hit != null) {
                result[id] = EntityDisplayMetadata(name = hit.serverName, area = hit.serverArea)
            } else {
                uncachedIds.add(id)
            }
        }

        if (uncachedIds.isNotEmpty()) {
            val snapshot = wsSession.fetchRegistrySnapshot().getOrNull()
            if (snapshot != null) {
                for (id in uncachedIds) {
                    result[id] = extractMetadataFromSnapshot(snapshot, id)
                }
            } else {
                val liveStates = wsSession.states.value
                for (id in uncachedIds) {
                    val fallbackName = liveStates[id]?.friendlyNameOrNull() ?: id
                    result[id] = EntityDisplayMetadata(name = fallbackName, area = null)
                }
            }
        }

        return result
    }

    private fun extractMetadataFromSnapshot(
        snapshot: HaRegistrySnapshot,
        entityId: String,
    ): EntityDisplayMetadata {
        val areasById = snapshot.areas.associateBy { it.areaId }
        val devicesById = snapshot.devices.associateBy { it.id }
        val reg = snapshot.entities.firstOrNull { it.entityId == entityId }
        val state = snapshot.states[entityId]

        val serverName = state?.friendlyNameOrNull()
            ?: reg?.name?.trim()?.takeIf { it.isNotEmpty() }
            ?: reg?.originalName?.trim()?.takeIf { it.isNotEmpty() }
            ?: entityId
        val areaId = reg?.areaId ?: reg?.deviceId?.let { devicesById[it]?.areaId }
        val serverArea = areaId?.let { areasById[it]?.name?.trim()?.takeIf { name -> name.isNotEmpty() } }

        return EntityDisplayMetadata(name = serverName, area = serverArea)
    }
}

package com.jwwhangbo.tossfront_custom_launcher.ha.api

import com.jwwhangbo.tossfront_custom_launcher.ha.model.EntityDisplayMetadata
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaDiscoveredEntity
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaPinnedEntitySummary
import kotlinx.coroutines.flow.Flow

interface HaEntityRegistryRepository {
    suspend fun fetchDiscoveredEntities(): Result<List<HaDiscoveredEntity>>
    fun observePinnedEntities(): Flow<List<HaPinnedEntitySummary>>
    fun observePinnedEntityIds(): Flow<List<String>>
    fun observeKnownAreas(): Flow<List<String>>

    suspend fun setPinnedEntityIds(entityIds: List<String>)
    suspend fun pinEntity(entityId: String)
    suspend fun unpinEntity(entityId: String)

    suspend fun updateEntityMetadata(entityId: String, name: String, area: String?)
    suspend fun reimportEntityMetadataFromServer(entityId: String): Result<EntityDisplayMetadata>
}

package com.jwwhangbo.tossfront_custom_launcher.ha.model

import kotlinx.serialization.Serializable

@Serializable
data class EntityDisplayMetadata(
    val name: String,
    val area: String?,
)

data class HaDiscoveredEntity(
    val entityId: String,
    val domain: String,
    val serverName: String,
    val serverArea: String?,
    val rawState: String,
    val isAvailable: Boolean,
    val isSupported: Boolean,
    val isPinned: Boolean,
)

data class HaPinnedEntitySummary(
    val entityId: String,
    val domain: String,
    val name: String,
    val area: String?,
    val rawState: String,
    val isAvailable: Boolean,
    val isSupported: Boolean,
)

object HaDomainPolicy {
    val EXCLUDED_DOMAINS: Set<String> = setOf(
        "sensor",
        "binary_sensor",
        "sun",
        "person",
        "zone",
        "weather",
        "tts",
        "stt",
        "wake_word",
        "conversation",
        "ai_task",
        "todo",
        "calendar",
        "persistent_notification",
        "automation",
        "script",
        "update",
        "event",
        "image",
        "camera",
        "device_tracker",
        "tag",
    )

    val SUPPORTED_CONTROL_DOMAINS: Set<String> = setOf("light")

    private val EXCLUDED_ENTITY_CATEGORIES: Set<String> = setOf("config", "diagnostic")

    fun domainOf(entityId: String): String = entityId.substringBefore('.', missingDelimiterValue = "")

    fun isSupportedDomain(domain: String): Boolean = domain in SUPPORTED_CONTROL_DOMAINS

    fun isDiscoveryEligible(
        entityId: String,
        disabledBy: String?,
        hiddenBy: String?,
        entityCategory: String?,
    ): Boolean {
        val domain = domainOf(entityId)
        if (domain.isBlank() || domain in EXCLUDED_DOMAINS) return false
        if (disabledBy != null) return false
        if (hiddenBy != null) return false
        if (entityCategory != null && entityCategory in EXCLUDED_ENTITY_CATEGORIES) return false
        return true
    }
}

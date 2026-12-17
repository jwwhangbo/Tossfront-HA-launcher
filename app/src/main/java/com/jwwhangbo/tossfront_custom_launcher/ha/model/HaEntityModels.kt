package com.jwwhangbo.tossfront_custom_launcher.ha.model

import kotlinx.serialization.Serializable
import java.util.regex.PatternSyntaxException

@Serializable
data class EntityDisplayMetadata(
    val name: String,
    val area: String?,
)

data class HaDiscoveryFilterLists(
    val whitelist: List<String>,
    val blacklist: List<String>,
)

class HaInvalidFilterPatternException(
    val pattern: String,
    message: String,
    cause: Throwable? = null,
) : IllegalArgumentException(message, cause)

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
    val EXCLUDED_DOMAINS: Set<String> = linkedSetOf(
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

    val DEFAULT_BLACKLIST: List<String> = EXCLUDED_DOMAINS.map { "$it.*" }

    val SUPPORTED_CONTROL_DOMAINS: Set<String> = setOf("light")

    private val EXCLUDED_ENTITY_CATEGORIES: Set<String> = setOf("config", "diagnostic")

    fun domainOf(entityId: String): String = entityId.substringBefore('.', missingDelimiterValue = "")

    fun isSupportedDomain(domain: String): Boolean = domain in SUPPORTED_CONTROL_DOMAINS

    fun validatePatterns(patterns: List<String>): Result<List<String>> {
        val cleaned = ArrayList<String>(patterns.size)
        for (raw in patterns) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) continue
            try {
                compilePattern(trimmed)
            } catch (e: HaInvalidFilterPatternException) {
                return Result.failure(e)
            }
            cleaned.add(trimmed)
        }
        return Result.success(cleaned)
    }

    fun compilePattern(rawPattern: String): Regex {
        val trimmed = rawPattern.trim()
        if (trimmed.isEmpty()) {
            throw HaInvalidFilterPatternException(rawPattern, "Filter pattern must not be blank")
        }
        if (trimmed.startsWith("/") && trimmed.endsWith("/") && trimmed.length >= 2) {
            val inner = trimmed.substring(1, trimmed.length - 1)
            if (inner.isEmpty()) {
                throw HaInvalidFilterPatternException(trimmed, "Regex filter pattern must not be empty")
            }
            return try {
                Regex(inner, RegexOption.IGNORE_CASE)
            } catch (e: PatternSyntaxException) {
                throw HaInvalidFilterPatternException(trimmed, "Invalid regex pattern '$trimmed': ${e.description}", e)
            }
        }

        val glob = if ('.' !in trimmed && '*' !in trimmed && '?' !in trimmed) {
            "$trimmed.*"
        } else {
            trimmed
        }
        val regexString = buildString {
            append('^')
            for (ch in glob) {
                when (ch) {
                    '*' -> append(".*")
                    '?' -> append('.')
                    else -> append(Regex.escape(ch.toString()))
                }
            }
            append('$')
        }
        return Regex(regexString, RegexOption.IGNORE_CASE)
    }

    fun isDiscoveryEligible(
        entityId: String,
        disabledBy: String?,
        hiddenBy: String?,
        entityCategory: String?,
        compiledWhitelist: List<Regex>,
        compiledBlacklist: List<Regex>,
    ): Boolean {
        val domain = domainOf(entityId)
        if (domain.isBlank()) return false
        if (disabledBy != null) return false
        if (hiddenBy != null) return false
        if (entityCategory != null && entityCategory in EXCLUDED_ENTITY_CATEGORIES) return false

        if (compiledWhitelist.any { it.containsMatchIn(entityId) }) return true
        if (compiledBlacklist.any { it.containsMatchIn(entityId) }) return false
        return true
    }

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

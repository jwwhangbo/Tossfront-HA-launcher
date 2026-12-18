package com.jwwhangbo.tossfront_custom_launcher.core.log

import android.util.Log
import java.util.concurrent.ConcurrentHashMap

enum class LogLevel {
    DEBUG,
    INFO,
    WARN,
    ERROR,
}

fun interface AppLogger {
    fun log(level: LogLevel, tag: String, message: String, throwable: Throwable?)
}

fun AppLogger.d(tag: String, message: String, throwable: Throwable? = null) =
    log(LogLevel.DEBUG, tag, message, throwable)

fun AppLogger.i(tag: String, message: String, throwable: Throwable? = null) =
    log(LogLevel.INFO, tag, message, throwable)

fun AppLogger.w(tag: String, message: String, throwable: Throwable? = null) =
    log(LogLevel.WARN, tag, message, throwable)

fun AppLogger.e(tag: String, message: String, throwable: Throwable? = null) =
    log(LogLevel.ERROR, tag, message, throwable)

object LogRedactor {
    private const val REDACTED = "[REDACTED]"
    private const val MIN_DYNAMIC_SECRET_LENGTH = 4

    private val dynamicSecrets = ConcurrentHashMap.newKeySet<String>()

    private val jsonSecretRegex = Regex(
        pattern = """("(?:access_token|refresh_token|code|token|api_key|apikey|service_key|servicekey|client_secret|secret|password)"\s*:\s*")([^"]*)(")""",
        option = RegexOption.IGNORE_CASE,
    )
    private val queryOrFormSecretRegex = Regex(
        pattern = """(\b(?:access_token|refresh_token|code|token|api_key|apikey|service_key|servicekey|client_secret|secret|password)=)([^&\s,;"]+)""",
        option = RegexOption.IGNORE_CASE,
    )
    private val bearerRegex = Regex(
        pattern = """(\bBearer\s+)([^\s,;"]+)""",
        option = RegexOption.IGNORE_CASE,
    )

    /**
     * Registers a runtime secret value (such as a plugin SecretText credential) so any literal
     * occurrence is scrubbed from log output even if not paired with a known key name.
     */
    fun registerSecret(secret: String) {
        val trimmed = secret.trim()
        if (trimmed.length >= MIN_DYNAMIC_SECRET_LENGTH) {
            dynamicSecrets.add(trimmed)
        }
    }

    fun unregisterSecret(secret: String) {
        val trimmed = secret.trim()
        if (trimmed.isNotEmpty()) {
            dynamicSecrets.remove(trimmed)
        }
    }

    fun clearDynamicSecrets() {
        dynamicSecrets.clear()
    }

    fun redact(message: String): String {
        var result = message
            .let { jsonSecretRegex.replace(it, "$1$REDACTED$3") }
            .let { queryOrFormSecretRegex.replace(it, "$1$REDACTED") }
            .let { bearerRegex.replace(it, "$1$REDACTED") }

        if (dynamicSecrets.isNotEmpty()) {
            val sorted = dynamicSecrets.sortedByDescending { it.length }
            for (secret in sorted) {
                if (result.contains(secret)) {
                    result = result.replace(secret, REDACTED)
                }
            }
        }
        return result
    }
}

class AndroidAppLogger(
    private val isDebuggable: Boolean,
    private val tagPrefix: String = "TossFront",
) : AppLogger {
    override fun log(level: LogLevel, tag: String, message: String, throwable: Throwable?) {
        if (!isDebuggable) return
        val fullTag = "$tagPrefix.$tag"
        val safeMessage = LogRedactor.redact(message)
        when (level) {
            LogLevel.DEBUG -> Log.d(fullTag, safeMessage, throwable)
            LogLevel.INFO -> Log.i(fullTag, safeMessage, throwable)
            LogLevel.WARN -> Log.w(fullTag, safeMessage, throwable)
            LogLevel.ERROR -> Log.e(fullTag, safeMessage, throwable)
        }
    }
}

object NoOpAppLogger : AppLogger {
    override fun log(level: LogLevel, tag: String, message: String, throwable: Throwable?) = Unit
}

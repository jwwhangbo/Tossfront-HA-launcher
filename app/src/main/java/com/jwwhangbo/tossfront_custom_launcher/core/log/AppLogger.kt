package com.jwwhangbo.tossfront_custom_launcher.core.log

import android.util.Log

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

    private val jsonSecretRegex = Regex(
        pattern = """("(?:access_token|refresh_token|code|token)"\s*:\s*")([^"]*)(")""",
        option = RegexOption.IGNORE_CASE,
    )
    private val queryOrFormSecretRegex = Regex(
        pattern = """(\b(?:access_token|refresh_token|code|token)=)([^&\s,;]+)""",
        option = RegexOption.IGNORE_CASE,
    )
    private val bearerRegex = Regex(
        pattern = """(\bBearer\s+)([^\s,;"]+)""",
        option = RegexOption.IGNORE_CASE,
    )

    fun redact(message: String): String {
        return message
            .let { jsonSecretRegex.replace(it, "$1$REDACTED$3") }
            .let { queryOrFormSecretRegex.replace(it, "$1$REDACTED") }
            .let { bearerRegex.replace(it, "$1$REDACTED") }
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

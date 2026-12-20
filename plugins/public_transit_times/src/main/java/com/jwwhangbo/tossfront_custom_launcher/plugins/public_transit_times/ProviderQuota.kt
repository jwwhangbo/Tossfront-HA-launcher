package com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times

import com.jwwhangbo.tossfront_custom_launcher.core.log.AppLogger
import com.jwwhangbo.tossfront_custom_launcher.core.log.w
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

internal class ProviderQuota(private val clock: Clock, private val logger: AppLogger) {
    private data class Pause(val until: Long, val keyVersion: String)
    private val pauses = mutableMapOf<String, Pause>()
    fun clear() { pauses.clear() }
    fun allowed(provider: String, keyVersion: String): Boolean {
        val pause = pauses[provider] ?: return true
        if (pause.until <= clock.millis() || pause.keyVersion != keyVersion) { pauses.remove(provider); return true }
        return false
    }
    fun deadline(provider: String): Long? = pauses[provider]?.until
    fun register(provider: String, keyVersion: String): Long {
        if (!allowed(provider, keyVersion)) return pauses.getValue(provider).until
        val zone = ZoneId.of("Asia/Seoul")
        val until = LocalDate.now(clock.withZone(zone)).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        pauses[provider] = Pause(until, keyVersion)
        logger.w("BusQuota", "$provider quota paused until next KST midnight")
        return until
    }
}

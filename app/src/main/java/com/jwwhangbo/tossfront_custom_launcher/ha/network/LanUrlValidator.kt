package com.jwwhangbo.tossfront_custom_launcher.ha.network

import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaAuthException
import java.net.URI
import java.util.Locale

object LanUrlValidator {

    private val ipv4Regex = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""")

    fun normalizeAndValidateLocalUrl(rawUrl: String): Result<String> {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(HaAuthException.InvalidUrl("Server URL must not be blank"))
        }

        val uri = try {
            URI(trimmed)
        } catch (e: Exception) {
            return Result.failure(HaAuthException.InvalidUrl("Malformed URL: $trimmed"))
        }

        val scheme = uri.scheme?.lowercase(Locale.ROOT)
            ?: return Result.failure(HaAuthException.InvalidUrl("Missing scheme in URL: $trimmed"))
        if (scheme != "http" && scheme != "https") {
            return Result.failure(HaAuthException.InvalidUrl("Unsupported scheme '$scheme'"))
        }

        if (uri.rawUserInfo != null) {
            return Result.failure(HaAuthException.InvalidUrl("Credentials in URL are not allowed"))
        }
        if (uri.rawQuery != null || uri.rawFragment != null) {
            return Result.failure(HaAuthException.InvalidUrl("Query strings and fragments are not allowed"))
        }

        val rawPath = uri.rawPath.orEmpty()
        if (rawPath.isNotEmpty() && rawPath.any { it != '/' }) {
            return Result.failure(HaAuthException.InvalidUrl("Non-root URL path '$rawPath' is not allowed"))
        }

        val rawHost = uri.host
            ?: return Result.failure(HaAuthException.InvalidUrl("Missing host in URL: $trimmed"))
        val hostLower = rawHost.lowercase(Locale.ROOT)

        if (!isLocalHost(hostLower)) {
            return Result.failure(
                HaAuthException.NonLocalUrl("Host '$rawHost' is not a local LAN address"),
            )
        }

        val portPart = if (uri.port != -1) ":${uri.port}" else ""
        return Result.success("$scheme://$hostLower$portPart")
    }

    fun toWebSocketUrl(normalizedHttpUrl: String): String {
        val wsBase = when {
            normalizedHttpUrl.startsWith("https://", ignoreCase = true) ->
                "wss://" + normalizedHttpUrl.substring("https://".length)
            normalizedHttpUrl.startsWith("http://", ignoreCase = true) ->
                "ws://" + normalizedHttpUrl.substring("http://".length)
            else -> throw IllegalArgumentException("Expected normalized http(s) URL, got: $normalizedHttpUrl")
        }
        return "${wsBase.trimEnd('/')}/api/websocket"
    }

    fun isIpv4Literal(host: String): Boolean = parseIpv4Octets(host) != null

    private fun isLocalHost(hostLower: String): Boolean {
        if (hostLower.startsWith("[") && hostLower.endsWith("]")) {
            val bareIpv6 = hostLower.substring(1, hostLower.length - 1).substringBefore('%')
            return isLocalIpv6(bareIpv6)
        }
        if (':' in hostLower) {
            return isLocalIpv6(hostLower.substringBefore('%'))
        }

        val octets = parseIpv4Octets(hostLower)
        if (octets != null) {
            return isLocalIpv4(octets)
        }

        // Single-label hostname (no dots) or .local mDNS hostname
        if ('.' !in hostLower && hostLower.isNotEmpty()) {
            return true
        }
        if (hostLower.endsWith(".local") && hostLower.length > ".local".length) {
            return true
        }

        return false
    }

    private fun parseIpv4Octets(host: String): IntArray? {
        val match = ipv4Regex.matchEntire(host) ?: return null
        val octets = IntArray(4)
        for (i in 0 until 4) {
            val value = match.groupValues[i + 1].toIntOrNull() ?: return null
            if (value !in 0..255) return null
            octets[i] = value
        }
        return octets
    }

    private fun isLocalIpv4(o: IntArray): Boolean {
        val a = o[0]
        val b = o[1]
        return when {
            a == 10 -> true // 10.0.0.0/8
            a == 172 && b in 16..31 -> true // 172.16.0.0/12
            a == 192 && b == 168 -> true // 192.168.0.0/16
            a == 127 -> true // 127.0.0.0/8 loopback
            a == 169 && b == 254 -> true // 169.254.0.0/16 link-local
            else -> false
        }
    }

    private fun isLocalIpv6(ipv6Lower: String): Boolean {
        if (ipv6Lower == "::1" || ipv6Lower == "0:0:0:0:0:0:0:1") return true
        val firstHextet = ipv6Lower.substringBefore(':').ifEmpty { return false }
        val value = firstHextet.toIntOrNull(16) ?: return false
        // Unique-local fc00::/7 (fc00..fdff)
        if ((value and 0xFE00) == 0xFC00) return true
        // Link-local fe80::/10 (fe80..febf)
        if ((value and 0xFFC0) == 0xFE80) return true
        return false
    }
}

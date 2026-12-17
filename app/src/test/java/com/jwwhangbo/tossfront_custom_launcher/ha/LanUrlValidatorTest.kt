package com.jwwhangbo.tossfront_custom_launcher.ha

import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaAuthException
import com.jwwhangbo.tossfront_custom_launcher.ha.network.LanUrlValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LanUrlValidatorTest {

    @Test
    fun `accepts and normalizes RFC1918 IPv4 addresses`() {
        assertEquals(
            "http://192.168.1.50:8123",
            LanUrlValidator.normalizeAndValidateLocalUrl("http://192.168.1.50:8123/").getOrThrow(),
        )
        assertEquals(
            "http://10.0.0.12:8123",
            LanUrlValidator.normalizeAndValidateLocalUrl("  http://10.0.0.12:8123///  ").getOrThrow(),
        )
        assertEquals(
            "http://172.16.0.1:8123",
            LanUrlValidator.normalizeAndValidateLocalUrl("http://172.16.0.1:8123").getOrThrow(),
        )
        assertEquals(
            "http://172.31.255.254:8123",
            LanUrlValidator.normalizeAndValidateLocalUrl("http://172.31.255.254:8123").getOrThrow(),
        )
    }

    @Test
    fun `accepts loopback, link-local, IPv6 local, single-label, and dot-local hosts`() {
        assertEquals(
            "http://127.0.0.1:8123",
            LanUrlValidator.normalizeAndValidateLocalUrl("http://127.0.0.1:8123/").getOrThrow(),
        )
        assertEquals(
            "http://169.254.1.2:8123",
            LanUrlValidator.normalizeAndValidateLocalUrl("http://169.254.1.2:8123").getOrThrow(),
        )
        assertEquals(
            "http://[::1]:8123",
            LanUrlValidator.normalizeAndValidateLocalUrl("http://[::1]:8123/").getOrThrow(),
        )
        assertEquals(
            "http://[fd12:3456:789a::1]:8123",
            LanUrlValidator.normalizeAndValidateLocalUrl("http://[FD12:3456:789A::1]:8123").getOrThrow(),
        )
        assertEquals(
            "http://[fe80::1]:8123",
            LanUrlValidator.normalizeAndValidateLocalUrl("http://[fe80::1]:8123").getOrThrow(),
        )
        assertEquals(
            "http://homeassistant:8123",
            LanUrlValidator.normalizeAndValidateLocalUrl("HTTP://HomeAssistant:8123/").getOrThrow(),
        )
        assertEquals(
            "https://homeassistant.local:8123",
            LanUrlValidator.normalizeAndValidateLocalUrl("https://HomeAssistant.LOCAL:8123/").getOrThrow(),
        )
    }

    @Test
    fun `rejects public domains, Nabu Casa, and public IPv4 or IPv6 addresses with NonLocalUrl`() {
        val nonLocal = listOf(
            "https://abc123.ui.nabu.casa",
            "https://example.com:8123",
            "http://8.8.8.8:8123",
            "http://172.32.0.1:8123",
            "http://172.15.255.254:8123",
            "http://[2001:4860:4860::8888]:8123",
        )
        for (url in nonLocal) {
            val failure = LanUrlValidator.normalizeAndValidateLocalUrl(url).exceptionOrNull()
            assertTrue(
                "Expected NonLocalUrl for $url, got $failure",
                failure is HaAuthException.NonLocalUrl,
            )
        }
    }

    @Test
    fun `rejects unsupported schemes, userinfo, query strings, fragments, and non-root paths with InvalidUrl`() {
        val invalid = listOf(
            "",
            "   ",
            "ftp://192.168.1.50:8123",
            "http://user:pass@192.168.1.50:8123",
            "http://192.168.1.50:8123/?foo=bar",
            "http://192.168.1.50:8123/#section",
            "http://192.168.1.50:8123/lovelace",
            "not a url",
        )
        for (url in invalid) {
            val failure = LanUrlValidator.normalizeAndValidateLocalUrl(url).exceptionOrNull()
            assertTrue(
                "Expected InvalidUrl for '$url', got $failure",
                failure is HaAuthException.InvalidUrl,
            )
        }
    }

    @Test
    fun `derives websocket URL from normalized HTTP and HTTPS base URLs`() {
        assertEquals(
            "ws://192.168.1.50:8123/api/websocket",
            LanUrlValidator.toWebSocketUrl("http://192.168.1.50:8123"),
        )
        assertEquals(
            "wss://homeassistant.local:8123/api/websocket",
            LanUrlValidator.toWebSocketUrl("https://homeassistant.local:8123"),
        )
    }
}

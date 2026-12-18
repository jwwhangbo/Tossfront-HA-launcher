package com.jwwhangbo.tossfront_custom_launcher.core.log

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogRedactorTest {

    @After
    fun tearDown() {
        LogRedactor.clearDynamicSecrets()
    }

    @Test
    fun `redacts query and json access_token, refresh_token, code, and bearer values`() {
        val raw =
            "Callback ?code=secretCode123&state=ok " +
                "body={\"access_token\":\"jwt.abc.def\",\"refresh_token\":\"ref_999\"} " +
                "Authorization: Bearer topSecretBearerToken"

        val redacted = LogRedactor.redact(raw)

        assertFalse(redacted.contains("secretCode123"))
        assertFalse(redacted.contains("jwt.abc.def"))
        assertFalse(redacted.contains("ref_999"))
        assertFalse(redacted.contains("topSecretBearerToken"))
        assertTrue(redacted.contains("[REDACTED]"))
        assertTrue(redacted.contains("state=ok"))
    }

    @Test
    fun `redacts api_key, serviceKey, client_secret, secret, and password`() {
        val raw =
            "GET /arrivals?serviceKey=KOREA_KEY_9988&api_key=abc123&station=gangnam " +
                "body={\"apikey\":\"xyz789\",\"client_secret\":\"cs_42\",\"secret\":\"s_01\",\"password\":\"pw_99\"}"

        val redacted = LogRedactor.redact(raw)

        assertFalse(redacted.contains("KOREA_KEY_9988"))
        assertFalse(redacted.contains("abc123"))
        assertFalse(redacted.contains("xyz789"))
        assertFalse(redacted.contains("cs_42"))
        assertFalse(redacted.contains("s_01"))
        assertFalse(redacted.contains("pw_99"))
        assertTrue(redacted.contains("station=gangnam"))
    }

    @Test
    fun `redacts runtime registered dynamic secrets`() {
        LogRedactor.registerSecret("my-super-secret-transit-key")

        val redacted = LogRedactor.redact("Failed call using my-super-secret-transit-key on stop 22-009")

        assertEquals("Failed call using [REDACTED] on stop 22-009", redacted)

        LogRedactor.unregisterSecret("my-super-secret-transit-key")
        assertEquals(
            "After removal my-super-secret-transit-key",
            LogRedactor.redact("After removal my-super-secret-transit-key"),
        )
    }

    @Test
    fun `leaves non-sensitive log messages untouched`() {
        val raw = "Connected to http://192.168.1.50:8123 (version 2025.1.0)"
        assertEquals(raw, LogRedactor.redact(raw))
    }
}

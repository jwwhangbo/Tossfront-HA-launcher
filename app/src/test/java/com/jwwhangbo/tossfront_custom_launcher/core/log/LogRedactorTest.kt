package com.jwwhangbo.tossfront_custom_launcher.core.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogRedactorTest {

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
    fun `leaves non-sensitive log messages untouched`() {
        val raw = "Connected to http://192.168.1.50:8123 (version 2025.1.0)"
        assertEquals(raw, LogRedactor.redact(raw))
    }
}

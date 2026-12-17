package com.jwwhangbo.tossfront_custom_launcher.ha

import com.jwwhangbo.tossfront_custom_launcher.core.log.NoOpAppLogger
import com.jwwhangbo.tossfront_custom_launcher.ha.auth.HaOAuthClient
import com.jwwhangbo.tossfront_custom_launcher.ha.auth.LoopbackOAuthServer
import com.jwwhangbo.tossfront_custom_launcher.ha.model.EntityDisplayMetadata
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaAuthException
import com.jwwhangbo.tossfront_custom_launcher.ha.store.EncryptedPayload
import com.jwwhangbo.tossfront_custom_launcher.ha.store.HaLocalStore
import com.jwwhangbo.tossfront_custom_launcher.ha.store.PersistedActiveSession
import com.jwwhangbo.tossfront_custom_launcher.ha.store.TokenCipher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.URI
import java.security.GeneralSecurityException
import java.util.Base64

class HaOAuthAndStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var mockWebServer: MockWebServer
    private lateinit var okHttpClient: OkHttpClient

    private class FakeTokenCipher(var failDecrypt: Boolean = false) : TokenCipher {
        override fun encrypt(plaintext: String): EncryptedPayload {
            val encoded = Base64.getEncoder().encodeToString(plaintext.toByteArray(Charsets.UTF_8))
            return EncryptedPayload(ivBase64 = "ZmFrZS1pdg==", ciphertextBase64 = encoded)
        }

        override fun decrypt(payload: EncryptedPayload): String {
            if (failDecrypt) throw GeneralSecurityException("Simulated Keystore key invalidation")
            return Base64.getDecoder().decode(payload.ciphertextBase64).toString(Charsets.UTF_8)
        }
    }

    @Before
    fun setUp() {
        mockWebServer = MockWebServer()
        mockWebServer.start()
        okHttpClient = OkHttpClient.Builder().build()
    }

    @After
    fun tearDown() {
        mockWebServer.shutdown()
    }

    @Test
    fun `constructs same-origin loopback authorize URL and exchanges code via real 127_0_0_1 callback`() = runBlocking {
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"access_token":"acc-123","refresh_token":"ref-456","expires_in":1800,"token_type":"Bearer"}"""),
        )

        val baseUrl = mockWebServer.url("/").toString().trimEnd('/')
        val loopback = LoopbackOAuthServer(NoOpAppLogger)
        val oauthClient = HaOAuthClient(okHttpClient, NoOpAppLogger)

        val session = loopback.start(serverBaseUrl = baseUrl, timeoutMs = 10_000L)
        try {
            val prompt = session.prompt
            val authorizeUri = URI(prompt.authorizeUrl)
            assertEquals("/auth/authorize", authorizeUri.path)
            assertTrue(prompt.redirectUri.startsWith("http://127.0.0.1:"))
            assertTrue(prompt.redirectUri.endsWith("/auth/callback"))
            assertTrue(prompt.authorizeUrl.contains("state=${prompt.state}"))

            val callbackDeferred = async(Dispatchers.IO) { session.awaitCode() }

            // Simulate browser redirecting to 127.0.0.1:<port>/auth/callback?code=...&state=...
            val callbackUrl = "${prompt.redirectUri}?code=authCode789&state=${prompt.state}"
            val response = okHttpClient.newCall(Request.Builder().url(callbackUrl).build()).execute()
            response.use {
                assertEquals(200, it.code)
                assertTrue(it.body?.string().orEmpty().contains("Sign-in complete"))
            }

            val code = callbackDeferred.await().getOrThrow()
            assertEquals("authCode789", code)

            val tokenResult = oauthClient.exchangeAuthorizationCode(
                baseUrl = baseUrl,
                code = code,
                clientId = session.clientId,
            ).getOrThrow()

            assertEquals("acc-123", tokenResult.accessToken)
            assertEquals("ref-456", tokenResult.refreshToken)
            assertEquals(1800L, tokenResult.expiresInSeconds)

            val recorded = mockWebServer.takeRequest()
            assertEquals("/auth/token", recorded.path)
            val body = recorded.body.readUtf8()
            assertTrue(body.contains("grant_type=authorization_code"))
            assertTrue(body.contains("code=authCode789"))
            assertTrue(body.contains("client_id="))
        } finally {
            session.close()
        }
    }

    @Test
    fun `single-consumption guard prevents duplicate code delivery between loopback HTTP and manual callback URI`() = runBlocking {
        val baseUrl = mockWebServer.url("/").toString().trimEnd('/')
        val loopback = LoopbackOAuthServer(NoOpAppLogger)
        val session = loopback.start(serverBaseUrl = baseUrl, timeoutMs = 10_000L)
        try {
            val prompt = session.prompt
            val callbackUri = "${prompt.redirectUri}?code=onceOnlyCode&state=${prompt.state}"

            val firstResult = session.completeFromCallbackUri(callbackUri)
            val secondResult = session.completeFromCallbackUri(callbackUri)

            assertEquals("onceOnlyCode", firstResult.getOrThrow())
            assertTrue(secondResult.isFailure)
            assertTrue(secondResult.exceptionOrNull() is HaAuthException.Cancelled)
        } finally {
            session.close()
        }
    }

    @Test
    fun `rejects CSRF state mismatch on callback`() = runBlocking {
        val baseUrl = mockWebServer.url("/").toString().trimEnd('/')
        val loopback = LoopbackOAuthServer(NoOpAppLogger)
        val session = loopback.start(serverBaseUrl = baseUrl, timeoutMs = 10_000L)
        try {
            val badCallback = "${session.prompt.redirectUri}?code=abc&state=wrong-state"
            val result = session.completeFromCallbackUri(badCallback)
            assertTrue(result.exceptionOrNull() is HaAuthException.StateMismatch)
        } finally {
            session.close()
        }
    }

    @Test
    fun `closes socket and fails with CallbackTimeout when callback never arrives`() = runBlocking {
        val baseUrl = mockWebServer.url("/").toString().trimEnd('/')
        val loopback = LoopbackOAuthServer(NoOpAppLogger)
        val session = loopback.start(serverBaseUrl = baseUrl, timeoutMs = 150L)
        try {
            val result = session.awaitCode()
            assertTrue(
                "Expected CallbackTimeout, got ${result.exceptionOrNull()}",
                result.exceptionOrNull() is HaAuthException.CallbackTimeout,
            )
            assertTrue(session.isClosed)
        } finally {
            session.close()
        }
    }

    @Test
    fun `refreshes token using persisted clientId and revokes refresh token on sign-out`() = runBlocking {
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"access_token":"new-access","expires_in":1800,"token_type":"Bearer"}"""),
        )
        mockWebServer.enqueue(MockResponse().setResponseCode(200).setBody(""))

        val baseUrl = mockWebServer.url("/").toString().trimEnd('/')
        val oauthClient = HaOAuthClient(okHttpClient, NoOpAppLogger)

        val refreshed = oauthClient.refreshAccessToken(
            baseUrl = baseUrl,
            refreshToken = "persisted-refresh",
            clientId = "http://127.0.0.1:43210",
        ).getOrThrow()

        assertEquals("new-access", refreshed.accessToken)
        assertNull(refreshed.refreshToken)

        val refreshReq = mockWebServer.takeRequest()
        val refreshBody = refreshReq.body.readUtf8()
        assertTrue(refreshBody.contains("grant_type=refresh_token"))
        assertTrue(refreshBody.contains("refresh_token=persisted-refresh"))
        assertTrue(refreshBody.contains("client_id=http%3A%2F%2F127.0.0.1%3A43210"))

        val revokeResult = oauthClient.revokeRefreshToken(baseUrl, "persisted-refresh")
        assertTrue(revokeResult.isSuccess)
        val revokeReq = mockWebServer.takeRequest()
        val revokeBody = revokeReq.body.readUtf8()
        assertTrue(revokeBody.contains("token=persisted-refresh"))
        assertTrue(revokeBody.contains("action=revoke"))
    }

    @Test
    fun `persists encrypted tokens, survives Keystore decryption failure without losing profiles, migrates url key to uuid, retains multi-server profiles, and purges single profile`() = runBlocking {
        val storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val storeFile = File(tempFolder.root, "datastore/ha_system_store.json")
            val store = HaLocalStore.createForFile(storeFile, storeScope, NoOpAppLogger)
            val cipher = FakeTokenCipher()

            // 1. Save manual-URL Server A ("url:http://192.168.1.50:8123")
            val urlA = "http://192.168.1.50:8123"
            store.saveActiveSession(
                PersistedActiveSession(
                    serverId = "url:$urlA",
                    mdnsUuid = null,
                    baseUrl = urlA,
                    locationName = "Home A",
                    version = "2025.2.0",
                    clientId = "http://127.0.0.1:50001",
                    encryptedAccessToken = cipher.encrypt("acc-A"),
                    encryptedRefreshToken = cipher.encrypt("ref-A"),
                    accessTokenExpiresAtEpochMs = 9_999_999_999L,
                ),
            )
            store.pinEntity(
                serverId = "url:$urlA",
                entityId = "light.living",
                importedMetadata = EntityDisplayMetadata(name = "거실등", area = "거실"),
            )

            // 2. Migrate "url:..." profile to mDNS UUID in place
            store.migrateUrlProfileToUuid(normalizedBaseUrl = urlA, mdnsUuid = "uuid-server-a")
            val afterMigration = store.readSnapshot()
            assertEquals("uuid-server-a", afterMigration.activeSession?.serverId)
            assertEquals("uuid-server-a", afterMigration.activeSession?.mdnsUuid)
            assertNull(afterMigration.serverProfiles["url:$urlA"])
            assertEquals(
                EntityDisplayMetadata(name = "거실등", area = "거실"),
                afterMigration.serverProfiles["uuid-server-a"]?.entityMetadata?.get("light.living"),
            )

            // 3. Simulate Keystore GeneralSecurityException -> clearActiveSession preserves profiles
            cipher.failDecrypt = true
            var caughtSecurityException = false
            try {
                cipher.decrypt(afterMigration.activeSession!!.encryptedRefreshToken)
            } catch (_: GeneralSecurityException) {
                caughtSecurityException = true
                store.clearActiveSession()
            }
            assertTrue(caughtSecurityException)
            val afterKeyFailure = store.readSnapshot()
            assertNull(afterKeyFailure.activeSession)
            assertNotNull(afterKeyFailure.serverProfiles["uuid-server-a"])
            assertEquals(
                listOf("light.living"),
                afterKeyFailure.serverProfiles["uuid-server-a"]?.pinnedEntityIds,
            )

            // 4. Switch to Server B -> Server A profile stays retained; purge Server B removes only B
            cipher.failDecrypt = false
            store.saveActiveSession(
                PersistedActiveSession(
                    serverId = "uuid-server-b",
                    mdnsUuid = "uuid-server-b",
                    baseUrl = "http://192.168.1.99:8123",
                    locationName = "Test Server B",
                    version = "2025.2.0",
                    clientId = "http://127.0.0.1:50002",
                    encryptedAccessToken = cipher.encrypt("acc-B"),
                    encryptedRefreshToken = cipher.encrypt("ref-B"),
                    accessTokenExpiresAtEpochMs = 9_999_999_999L,
                ),
            )
            assertEquals(2, store.readSnapshot().serverProfiles.size)

            store.purgeServerProfile("uuid-server-b")
            val afterPurge = store.readSnapshot()
            assertNull(afterPurge.activeSession)
            assertFalse("uuid-server-b" in afterPurge.serverProfiles)
            assertTrue("uuid-server-a" in afterPurge.serverProfiles)
        } finally {
            storeScope.cancel()
        }
    }
}

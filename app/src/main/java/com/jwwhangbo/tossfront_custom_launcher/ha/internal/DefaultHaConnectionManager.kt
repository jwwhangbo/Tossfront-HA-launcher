package com.jwwhangbo.tossfront_custom_launcher.ha.internal

import com.jwwhangbo.tossfront_custom_launcher.core.log.AppLogger
import com.jwwhangbo.tossfront_custom_launcher.core.log.i
import com.jwwhangbo.tossfront_custom_launcher.core.log.w
import com.jwwhangbo.tossfront_custom_launcher.ha.api.HaConnectionManager
import com.jwwhangbo.tossfront_custom_launcher.ha.auth.HaOAuthClient
import com.jwwhangbo.tossfront_custom_launcher.ha.auth.LoopbackOAuthServer
import com.jwwhangbo.tossfront_custom_launcher.ha.auth.LoopbackOAuthSession
import com.jwwhangbo.tossfront_custom_launcher.ha.discovery.NsdDiscoveryEngine
import com.jwwhangbo.tossfront_custom_launcher.ha.model.ConnectionState
import com.jwwhangbo.tossfront_custom_launcher.ha.model.DiscoveryState
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaAuthException
import com.jwwhangbo.tossfront_custom_launcher.ha.model.OAuthPrompt
import com.jwwhangbo.tossfront_custom_launcher.ha.model.SavedServer
import com.jwwhangbo.tossfront_custom_launcher.ha.model.SavedServerProfileSummary
import com.jwwhangbo.tossfront_custom_launcher.ha.network.LanUrlValidator
import com.jwwhangbo.tossfront_custom_launcher.ha.store.HaLocalStore
import com.jwwhangbo.tossfront_custom_launcher.ha.store.PersistedActiveSession
import com.jwwhangbo.tossfront_custom_launcher.ha.store.TokenCipher
import com.jwwhangbo.tossfront_custom_launcher.ha.ws.HaWebSocketSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.security.GeneralSecurityException

internal class DefaultHaConnectionManager(
    private val discoveryEngine: NsdDiscoveryEngine,
    private val loopbackOAuthServer: LoopbackOAuthServer,
    private val oauthClient: HaOAuthClient,
    private val tokenCipher: TokenCipher,
    private val localStore: HaLocalStore,
    private val wsSession: HaWebSocketSession,
    private val scope: CoroutineScope,
    private val logger: AppLogger,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) : HaConnectionManager {

    private data class PendingOAuthFlow(
        val session: LoopbackOAuthSession,
        val normalizedBaseUrl: String,
        val mdnsUuid: String?,
        val initialName: String?,
    )

    @Volatile
    private var pendingOAuth: PendingOAuthFlow? = null

    override val discoveryState: StateFlow<DiscoveryState> = discoveryEngine.discoveryState

    override val connectionState: StateFlow<ConnectionState> = wsSession.connectionState

    override val activeServer: StateFlow<SavedServer?> = localStore.data
        .map { data ->
            data.activeSession?.let { s ->
                SavedServer(
                    serverId = s.serverId,
                    mdnsUuid = s.mdnsUuid,
                    baseUrl = s.baseUrl,
                    locationName = s.locationName,
                    version = s.version,
                )
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, null)

    override val savedServerProfiles: StateFlow<List<SavedServerProfileSummary>> = localStore.data
        .map { data ->
            val activeId = data.activeSession?.serverId
            data.serverProfiles.values
                .map { profile ->
                    SavedServerProfileSummary(
                        serverId = profile.serverId,
                        lastKnownName = profile.lastKnownName,
                        lastKnownUrl = profile.lastKnownUrl,
                        pinnedCount = profile.pinnedEntityIds.size,
                        savedEntityMetadataCount = profile.entityMetadata.size,
                        isActiveServer = profile.serverId == activeId,
                    )
                }
                .sortedWith(
                    compareByDescending<SavedServerProfileSummary> { it.isActiveServer }
                        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.lastKnownName },
                )
        }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    init {
        scope.launch {
            discoveryEngine.discoveryState.collect { state ->
                val servers = when (state) {
                    is DiscoveryState.Scanning -> state.servers
                    is DiscoveryState.Completed -> state.servers
                    else -> emptyList()
                }
                for (server in servers) {
                    val uuid = server.mdnsUuid ?: continue
                    localStore.migrateUrlProfileToUuid(server.baseUrl, uuid)
                }
            }
        }
    }

    override fun initialize() {
        wsSession.start()
    }

    override fun startDiscovery(timeoutSeconds: Int) {
        discoveryEngine.startDiscovery(timeoutSeconds)
    }

    override fun stopDiscovery() {
        discoveryEngine.stopDiscovery()
    }

    override suspend fun startOAuthSignIn(
        serverUrl: String,
        mdnsUuid: String?,
        initialName: String?,
    ): Result<OAuthPrompt> {
        val normalizedUrl = LanUrlValidator.normalizeAndValidateLocalUrl(serverUrl)
            .getOrElse { return Result.failure(it) }

        pendingOAuth?.session?.cancel()
        pendingOAuth = null

        val matchedDiscovered = currentDiscoveredServers().firstOrNull { it.baseUrl == normalizedUrl }
        val resolvedUuid = mdnsUuid?.trim()?.takeIf { it.isNotEmpty() } ?: matchedDiscovered?.mdnsUuid
        val resolvedName = initialName?.trim()?.takeIf { it.isNotEmpty() }
            ?: matchedDiscovered?.locationName
            ?: normalizedUrl

        return try {
            val session = loopbackOAuthServer.start(normalizedUrl)
            pendingOAuth = PendingOAuthFlow(
                session = session,
                normalizedBaseUrl = normalizedUrl,
                mdnsUuid = resolvedUuid,
                initialName = resolvedName,
            )
            Result.success(session.prompt)
        } catch (e: Exception) {
            logger.w(TAG, "Failed starting loopback OAuth server", e)
            Result.failure(HaAuthException.NetworkError("Failed starting local OAuth listener", e))
        }
    }

    override suspend fun awaitOAuthCompletion(): Result<SavedServer> {
        val flow = pendingOAuth ?: return Result.failure(HaAuthException.Cancelled("No active OAuth sign-in"))
        val code = flow.session.awaitCode().getOrElse {
            pendingOAuth = null
            return Result.failure(it)
        }
        return exchangeCodeAndConnect(flow, code)
    }

    override suspend fun completeOAuthFromCallbackUri(callbackUri: String): Result<SavedServer> {
        val flow = pendingOAuth ?: return Result.failure(HaAuthException.Cancelled("No active OAuth sign-in"))
        val code = flow.session.completeFromCallbackUri(callbackUri).getOrElse {
            return Result.failure(it)
        }
        return exchangeCodeAndConnect(flow, code)
    }

    override fun cancelOAuthSignIn() {
        pendingOAuth?.session?.cancel()
        pendingOAuth = null
    }

    override suspend fun signOut() {
        wsSession.stop()
        val session = localStore.readSnapshot().activeSession
        if (session != null) {
            val refreshToken = try {
                tokenCipher.decrypt(session.encryptedRefreshToken)
            } catch (_: GeneralSecurityException) {
                null
            }
            if (!refreshToken.isNullOrBlank()) {
                oauthClient.revokeRefreshToken(session.baseUrl, refreshToken)
            }
        }
        localStore.clearActiveSession()
        logger.i(TAG, "Signed out of Home Assistant (server profiles retained)")
    }

    override suspend fun purgeServerProfile(serverId: String) {
        if (localStore.readSnapshot().activeSession?.serverId == serverId) {
            signOut()
        }
        localStore.purgeServerProfile(serverId)
    }

    override suspend fun clearAllData() {
        signOut()
        localStore.clearAllData()
    }

    private suspend fun exchangeCodeAndConnect(
        flow: PendingOAuthFlow,
        code: String,
    ): Result<SavedServer> {
        pendingOAuth = null
        val tokenResponse = oauthClient.exchangeAuthorizationCode(
            baseUrl = flow.normalizedBaseUrl,
            code = code,
            clientId = flow.session.clientId,
        ).getOrElse { return Result.failure(it) }

        val refreshToken = tokenResponse.refreshToken
            ?: return Result.failure(
                HaAuthException.TokenExchangeFailed(null, "Missing refresh_token in OAuth response"),
            )

        val serverId = flow.mdnsUuid ?: "url:${flow.normalizedBaseUrl}"
        val locationName = flow.initialName ?: flow.normalizedBaseUrl
        val expiresAt = clockMs() + tokenResponse.expiresInSeconds * 1_000L

        localStore.saveActiveSession(
            PersistedActiveSession(
                serverId = serverId,
                mdnsUuid = flow.mdnsUuid,
                baseUrl = flow.normalizedBaseUrl,
                locationName = locationName,
                version = null,
                clientId = flow.session.clientId,
                encryptedAccessToken = tokenCipher.encrypt(tokenResponse.accessToken),
                encryptedRefreshToken = tokenCipher.encrypt(refreshToken),
                accessTokenExpiresAtEpochMs = expiresAt,
            ),
        )

        wsSession.start()
        return Result.success(
            SavedServer(
                serverId = serverId,
                mdnsUuid = flow.mdnsUuid,
                baseUrl = flow.normalizedBaseUrl,
                locationName = locationName,
                version = null,
            ),
        )
    }

    private fun currentDiscoveredServers() = when (val state = discoveryEngine.discoveryState.value) {
        is DiscoveryState.Scanning -> state.servers
        is DiscoveryState.Completed -> state.servers
        else -> emptyList()
    }

    private companion object {
        private const val TAG = "HaConnectionManager"
    }
}

package com.jwwhangbo.tossfront_custom_launcher.ha.ws

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.jwwhangbo.tossfront_custom_launcher.core.log.AppLogger
import com.jwwhangbo.tossfront_custom_launcher.core.log.d
import com.jwwhangbo.tossfront_custom_launcher.core.log.i
import com.jwwhangbo.tossfront_custom_launcher.core.log.w
import com.jwwhangbo.tossfront_custom_launcher.ha.auth.HaOAuthClient
import com.jwwhangbo.tossfront_custom_launcher.ha.discovery.NsdDiscoveryEngine
import com.jwwhangbo.tossfront_custom_launcher.ha.model.ConnectionState
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaAuthException
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaControlException
import com.jwwhangbo.tossfront_custom_launcher.ha.model.SavedServer
import com.jwwhangbo.tossfront_custom_launcher.ha.network.LanUrlValidator
import com.jwwhangbo.tossfront_custom_launcher.ha.store.HaLocalStore
import com.jwwhangbo.tossfront_custom_launcher.ha.store.PersistedActiveSession
import com.jwwhangbo.tossfront_custom_launcher.ha.store.TokenCipher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.IOException
import java.security.GeneralSecurityException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.random.Random

internal interface WifiNetworkMonitor {
    val isWifiConnected: Flow<Boolean>
}

internal class AndroidWifiNetworkMonitor(
    context: Context,
) : WifiNetworkMonitor {
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    override val isWifiConnected: Flow<Boolean> = callbackFlow {
        val manager = connectivityManager
        if (manager == null) {
            trySend(false)
            awaitClose {}
            return@callbackFlow
        }

        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(true)
            }

            override fun onLost(network: Network) {
                val activeCaps = manager.getNetworkCapabilities(manager.activeNetwork)
                val stillWifi = activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
                trySend(stillWifi)
            }
        }

        manager.registerNetworkCallback(request, callback)
        awaitClose {
            try {
                manager.unregisterNetworkCallback(callback)
            } catch (_: Exception) {
            }
        }
    }
}

internal class HaWebSocketSession(
    private val okHttpClient: OkHttpClient,
    private val oauthClient: HaOAuthClient,
    private val localStore: HaLocalStore,
    private val tokenCipher: TokenCipher,
    private val discoveryEngine: NsdDiscoveryEngine,
    private val wifiMonitor: WifiNetworkMonitor,
    private val scope: CoroutineScope,
    private val logger: AppLogger,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val commandTimeoutMs: Long = DEFAULT_COMMAND_TIMEOUT_MS,
    private val baseRetryDelayMs: Long = DEFAULT_BASE_RETRY_DELAY_MS,
    private val maxRetryDelayMs: Long = DEFAULT_MAX_RETRY_DELAY_MS,
    private val dhcpLookupTimeoutMs: Long = DEFAULT_DHCP_LOOKUP_TIMEOUT_MS,
    private val jitterFactor: () -> Double = { Random.nextDouble(-0.2, 0.2) },
) {
    private val json = Json { ignoreUnknownKeys = true }

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _states = MutableStateFlow<Map<String, HaStateDto>>(emptyMap())
    val states: StateFlow<Map<String, HaStateDto>> = _states.asStateFlow()

    private val messageIdCounter = AtomicInteger(0)
    private val pendingCommands = ConcurrentHashMap<Int, CompletableDeferred<Result<JsonElement?>>>()

    @Volatile
    private var activeWebSocket: WebSocket? = null

    private var supervisorJob: Job? = null

    fun start() {
        supervisorJob?.cancel()
        supervisorJob = scope.launch {
            runSessionLoop()
        }
    }

    fun stop() {
        supervisorJob?.cancel()
        supervisorJob = null
        closeSocketAndFailPending("Session stopped")
        _states.value = emptyMap()
        _connectionState.value = ConnectionState.Disconnected
    }

    suspend fun fetchRegistrySnapshot(): Result<HaRegistrySnapshot> {
        if (_connectionState.value !is ConnectionState.Connected) {
            return Result.failure(HaControlException.Disconnected())
        }

        val statesResult = sendCommand(buildJsonObject { put("type", JsonPrimitive("get_states")) })
        val statesElement = statesResult.getOrElse { return Result.failure(it) }
        val areasElement = sendCommand(
            buildJsonObject { put("type", JsonPrimitive("config/area_registry/list")) },
        ).getOrElse { return Result.failure(it) }
        val devicesElement = sendCommand(
            buildJsonObject { put("type", JsonPrimitive("config/device_registry/list")) },
        ).getOrElse { return Result.failure(it) }
        val entitiesElement = sendCommand(
            buildJsonObject { put("type", JsonPrimitive("config/entity_registry/list")) },
        ).getOrElse { return Result.failure(it) }

        return try {
            val stateList = decodeList(statesElement, HaStateDto.serializer())
            val stateMap = stateList.associateBy { it.entityId }
            _states.value = stateMap
            val areas = decodeList(areasElement, HaAreaRegistryDto.serializer())
            val devices = decodeList(devicesElement, HaDeviceRegistryDto.serializer())
            val entities = decodeList(entitiesElement, HaEntityRegistryDto.serializer())
            Result.success(
                HaRegistrySnapshot(
                    states = stateMap,
                    areas = areas,
                    devices = devices,
                    entities = entities,
                ),
            )
        } catch (e: Exception) {
            logger.w(TAG, "Failed decoding registry snapshot", e)
            Result.failure(e)
        }
    }

    suspend fun callService(
        domain: String,
        service: String,
        serviceData: JsonObject,
    ): Result<Unit> {
        if (_connectionState.value !is ConnectionState.Connected) {
            return Result.failure(HaControlException.Disconnected())
        }
        val payload = buildJsonObject {
            put("type", JsonPrimitive("call_service"))
            put("domain", JsonPrimitive(domain))
            put("service", JsonPrimitive(service))
            put("service_data", serviceData)
        }
        return sendCommand(payload).map { Unit }
    }

    suspend fun callServiceWithResponse(
        domain: String,
        service: String,
        serviceData: JsonObject,
    ): Result<JsonElement?> {
        if (_connectionState.value !is ConnectionState.Connected) {
            return Result.failure(HaControlException.Disconnected())
        }
        val payload = buildJsonObject {
            put("type", JsonPrimitive("call_service"))
            put("domain", JsonPrimitive(domain))
            put("service", JsonPrimitive(service))
            put("service_data", serviceData)
            put("return_response", JsonPrimitive(true))
        }
        return sendCommand(payload)
    }

    private suspend fun runSessionLoop() {
        var attempt = 0
        var forceRefreshBeforeNextConnect = false

        while (true) {
            val session = localStore.readSnapshot().activeSession
            if (session == null) {
                closeSocketAndFailPending("No active session")
                _states.value = emptyMap()
                _connectionState.value = ConnectionState.Disconnected
                return
            }

            val credentials = decryptCredentials(session)
            if (credentials == null) {
                localStore.clearActiveSession()
                closeSocketAndFailPending("Keystore decryption failed")
                _states.value = emptyMap()
                _connectionState.value = ConnectionState.AuthFailed(
                    serverUrl = session.baseUrl,
                    reason = "Stored credentials could not be decrypted; please sign in again",
                )
                return
            }

            var accessToken = credentials.first
            val refreshToken = credentials.second
            val needsRefresh = forceRefreshBeforeNextConnect ||
                (clockMs() + TOKEN_REFRESH_LEAD_MS >= session.accessTokenExpiresAtEpochMs)

            var refreshedThisAttempt = false
            if (needsRefresh) {
                val refreshResult = oauthClient.refreshAccessToken(
                    baseUrl = session.baseUrl,
                    refreshToken = refreshToken,
                    clientId = session.clientId,
                )
                val tokenResponse = refreshResult.getOrNull()
                if (tokenResponse != null) {
                    accessToken = tokenResponse.accessToken
                    refreshedThisAttempt = true
                    forceRefreshBeforeNextConnect = false
                    val newExpiresAt = clockMs() + tokenResponse.expiresInSeconds * 1_000L
                    localStore.updateActiveSessionTokens(
                        encryptedAccessToken = tokenCipher.encrypt(tokenResponse.accessToken),
                        encryptedRefreshToken = tokenResponse.refreshToken?.let { tokenCipher.encrypt(it) },
                        accessTokenExpiresAtEpochMs = newExpiresAt,
                    )
                } else {
                    val error = refreshResult.exceptionOrNull()
                    if (error is HaAuthException.TokenExchangeFailed &&
                        (error.httpCode == 400 || error.httpCode == 401)
                    ) {
                        closeSocketAndFailPending("Refresh token rejected")
                        _connectionState.value = ConnectionState.AuthFailed(
                            serverUrl = session.baseUrl,
                            reason = "Refresh token rejected (HTTP ${error.httpCode})",
                        )
                        return
                    }
                    // Transient network failure while refreshing: attempt DHCP heal if possible, then backoff
                    if (attemptDhcpHeal(session)) {
                        continue
                    }
                    attempt++
                    val retryMs = computeBackoffMs(attempt)
                    awaitBackoffOrWifiRecovery(
                        delayMs = retryMs,
                        onWaiting = {
                            _connectionState.value = ConnectionState.Reconnecting(
                                serverUrl = session.baseUrl,
                                attempt = attempt,
                                nextRetryMs = retryMs,
                                reason = error?.message ?: "Token refresh network failure",
                            )
                        },
                    )
                    continue
                }
            }

            if (attempt == 0) {
                _connectionState.value = ConnectionState.Connecting(session.baseUrl)
            }

            val outcome = runSingleConnection(session, accessToken)
            closeSocketAndFailPending("WebSocket attempt ended")

            when (outcome) {
                is AttemptOutcome.AuthInvalid -> {
                    if (!refreshedThisAttempt) {
                        logger.i(TAG, "auth_invalid received; retrying once after token refresh")
                        forceRefreshBeforeNextConnect = true
                        continue
                    }
                    _connectionState.value = ConnectionState.AuthFailed(
                        serverUrl = session.baseUrl,
                        reason = outcome.message.ifBlank { "Authentication rejected by Home Assistant" },
                    )
                    return
                }

                is AttemptOutcome.Disconnected -> {
                    if (outcome.wasConnected) {
                        attempt = 0
                    }
                    if (!outcome.wasConnected && outcome.isConnectError && attemptDhcpHeal(session)) {
                        attempt = 0
                        continue
                    }
                    attempt++
                    val retryMs = computeBackoffMs(attempt)
                    awaitBackoffOrWifiRecovery(
                        delayMs = retryMs,
                        onWaiting = {
                            _connectionState.value = ConnectionState.Reconnecting(
                                serverUrl = session.baseUrl,
                                attempt = attempt,
                                nextRetryMs = retryMs,
                                reason = outcome.reason,
                            )
                        },
                    )
                }
            }
        }
    }

    private suspend fun runSingleConnection(
        session: PersistedActiveSession,
        accessToken: String,
    ): AttemptOutcome {
        val wsUrl = LanUrlValidator.toWebSocketUrl(session.baseUrl)
        val authResult = CompletableDeferred<AuthHandshakeResult>()
        val closedDeferred = CompletableDeferred<AttemptOutcome>()
        var reachedConnected = false

        val listener = object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                val frame = try {
                    json.decodeFromString(HaWsIncomingEnvelope.serializer(), text)
                } catch (e: Exception) {
                    logger.w(TAG, "Failed parsing WS frame", e)
                    return
                }

                when (frame.type) {
                    "auth_required" -> {
                        _connectionState.value = ConnectionState.Authenticating(session.baseUrl)
                        val authFrame = buildJsonObject {
                            put("type", JsonPrimitive("auth"))
                            put("access_token", JsonPrimitive(accessToken))
                        }
                        webSocket.send(authFrame.toString())
                    }

                    "auth_ok" -> {
                        authResult.complete(AuthHandshakeResult.Ok)
                    }

                    "auth_invalid" -> {
                        authResult.complete(AuthHandshakeResult.Invalid(frame.message.orEmpty()))
                    }

                    "result" -> {
                        val id = frame.id ?: return
                        val deferred = pendingCommands.remove(id) ?: return
                        if (frame.success == true) {
                            deferred.complete(Result.success(frame.result))
                        } else {
                            val err = frame.error
                            deferred.complete(
                                Result.failure(
                                    HaControlException.ServerRejected(
                                        code = err?.code ?: "unknown",
                                        remoteMessage = err?.message ?: "Command failed",
                                    ),
                                ),
                            )
                        }
                    }

                    "event" -> {
                        val event = frame.event ?: return
                        if (event.eventType == "state_changed" && event.data != null) {
                            handleStateChanged(event.data)
                        }
                    }
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                val msg = reason.ifBlank { "WebSocket closed (code=$code)" }
                authResult.complete(AuthHandshakeResult.Failed(msg, isConnectError = false))
                closedDeferred.complete(
                    AttemptOutcome.Disconnected(
                        reason = msg,
                        wasConnected = reachedConnected,
                        isConnectError = false,
                    ),
                )
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val msg = t.message ?: "WebSocket failure"
                val isConnectErr = t is IOException && response == null
                authResult.complete(AuthHandshakeResult.Failed(msg, isConnectError = isConnectErr))
                closedDeferred.complete(
                    AttemptOutcome.Disconnected(
                        reason = msg,
                        wasConnected = reachedConnected,
                        isConnectError = isConnectErr,
                    ),
                )
            }
        }

        val request = Request.Builder().url(wsUrl).build()
        val socket = okHttpClient.newWebSocket(request, listener)
        activeWebSocket = socket

        val handshake = withTimeoutOrNull(commandTimeoutMs) { authResult.await() }
            ?: AuthHandshakeResult.Failed("WebSocket auth handshake timed out", isConnectError = true)

        when (handshake) {
            is AuthHandshakeResult.Invalid -> {
                socket.close(1000, "auth_invalid")
                return AttemptOutcome.AuthInvalid(handshake.message)
            }

            is AuthHandshakeResult.Failed -> {
                socket.cancel()
                return AttemptOutcome.Disconnected(
                    reason = handshake.reason,
                    wasConnected = false,
                    isConnectError = handshake.isConnectError,
                )
            }

            AuthHandshakeResult.Ok -> Unit
        }

        // Lightweight 3-step startup handshake: get_config, get_states, subscribe_events("state_changed")
        val startupResult = runCatching {
            val configElement = sendCommand(
                buildJsonObject { put("type", JsonPrimitive("get_config")) },
            ).getOrThrow()
            val config = configElement?.let {
                json.decodeFromJsonElement(HaConfigDto.serializer(), it)
            }

            val statesElement = sendCommand(
                buildJsonObject { put("type", JsonPrimitive("get_states")) },
            ).getOrThrow()
            val stateList = decodeList(statesElement, HaStateDto.serializer())
            _states.value = stateList.associateBy { it.entityId }

            sendCommand(
                buildJsonObject {
                    put("type", JsonPrimitive("subscribe_events"))
                    put("event_type", JsonPrimitive("state_changed"))
                },
            ).getOrThrow()

            val resolvedName = config?.locationName?.takeIf { it.isNotBlank() } ?: session.locationName
            val resolvedVersion = config?.version ?: session.version
            localStore.updateActiveSessionServerInfo(
                locationName = resolvedName,
                version = resolvedVersion,
            )

            SavedServer(
                serverId = session.serverId,
                mdnsUuid = session.mdnsUuid,
                baseUrl = session.baseUrl,
                locationName = resolvedName,
                version = resolvedVersion,
            )
        }

        val connectedServer = startupResult.getOrElse { err ->
            if (err is CancellationException) throw err
            logger.w(TAG, "WebSocket startup handshake failed", err)
            socket.cancel()
            return AttemptOutcome.Disconnected(
                reason = err.message ?: "Startup handshake failed",
                wasConnected = false,
                isConnectError = false,
            )
        }

        reachedConnected = true
        _connectionState.value = ConnectionState.Connected(connectedServer)
        logger.i(TAG, "Connected to Home Assistant ${connectedServer.locationName} (${connectedServer.baseUrl})")

        return closedDeferred.await()
    }

    private fun handleStateChanged(data: JsonObject) {
        val payload = try {
            json.decodeFromJsonElement(HaStateChangedDataDto.serializer(), data)
        } catch (e: Exception) {
            logger.w(TAG, "Failed decoding state_changed payload", e)
            return
        }
        val current = _states.value
        _states.value = if (payload.newState != null) {
            current + (payload.entityId to payload.newState)
        } else {
            current - payload.entityId
        }
    }

    private suspend fun sendCommand(payloadWithoutId: JsonObject): Result<JsonElement?> {
        val socket = activeWebSocket ?: return Result.failure(HaControlException.Disconnected())
        val id = messageIdCounter.incrementAndGet()
        val deferred = CompletableDeferred<Result<JsonElement?>>()
        pendingCommands[id] = deferred

        val frame = buildJsonObject {
            put("id", JsonPrimitive(id))
            for ((k, v) in payloadWithoutId) {
                put(k, v)
            }
        }

        val sent = try {
            socket.send(frame.toString())
        } catch (_: Exception) {
            false
        }
        if (!sent) {
            pendingCommands.remove(id)
            return Result.failure(HaControlException.Disconnected())
        }

        val result = withTimeoutOrNull(commandTimeoutMs) { deferred.await() }
        if (result == null) {
            pendingCommands.remove(id)
            return Result.failure(HaControlException.CommandTimeout())
        }
        return result
    }

    private suspend fun attemptDhcpHeal(session: PersistedActiveSession): Boolean {
        val uuid = session.mdnsUuid ?: return false
        logger.i(TAG, "Attempting DHCP auto-heal via mDNS for uuid=$uuid")
        val resolvedUrl = discoveryEngine.findServerUrlByUuid(uuid, timeoutMs = dhcpLookupTimeoutMs)
            ?: return false
        if (resolvedUrl == session.baseUrl) return false

        logger.i(TAG, "DHCP auto-heal updated server URL from ${session.baseUrl} to $resolvedUrl")
        localStore.updateActiveSessionServerInfo(baseUrl = resolvedUrl)
        return true
    }

    private suspend fun awaitBackoffOrWifiRecovery(
        delayMs: Long,
        onWaiting: () -> Unit,
    ) {
        val wifiJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            wifiMonitor.isWifiConnected.filter { it }.first()
        }
        val timerJob = scope.launch { delay(delayMs) }
        onWaiting()
        try {
            select<Unit> {
                timerJob.onJoin {}
                wifiJob.onJoin {}
            }
        } finally {
            timerJob.cancel()
            wifiJob.cancel()
        }
    }

    private fun computeBackoffMs(attempt: Int): Long {
        val shift = (attempt - 1).coerceIn(0, 10)
        val raw = min(maxRetryDelayMs, baseRetryDelayMs * (1L shl shift))
        val jitter = jitterFactor().coerceIn(-0.2, 0.2)
        return (raw * (1.0 + jitter)).roundToLong().coerceAtLeast(1L)
    }

    private fun decryptCredentials(session: PersistedActiveSession): Pair<String, String>? {
        return try {
            val access = tokenCipher.decrypt(session.encryptedAccessToken)
            val refresh = tokenCipher.decrypt(session.encryptedRefreshToken)
            access to refresh
        } catch (e: GeneralSecurityException) {
            logger.w(TAG, "Keystore failed decrypting stored tokens", e)
            null
        }
    }

    private fun closeSocketAndFailPending(reason: String) {
        activeWebSocket?.close(1000, reason)
        activeWebSocket = null
        val failure = Result.failure<JsonElement?>(HaControlException.Disconnected(reason))
        for (entry in pendingCommands.entries) {
            if (pendingCommands.remove(entry.key, entry.value)) {
                entry.value.complete(failure)
            }
        }
    }

    private fun <T> decodeList(
        element: JsonElement?,
        itemSerializer: kotlinx.serialization.KSerializer<T>,
    ): List<T> {
        if (element == null) return emptyList()
        return json.decodeFromJsonElement(ListSerializer(itemSerializer), element)
    }

    private sealed interface AuthHandshakeResult {
        data object Ok : AuthHandshakeResult
        data class Invalid(val message: String) : AuthHandshakeResult
        data class Failed(val reason: String, val isConnectError: Boolean) : AuthHandshakeResult
    }

    private sealed interface AttemptOutcome {
        data class AuthInvalid(val message: String) : AttemptOutcome
        data class Disconnected(
            val reason: String,
            val wasConnected: Boolean,
            val isConnectError: Boolean,
        ) : AttemptOutcome
    }

    companion object {
        private const val TAG = "HaWebSocketSession"
        private const val TOKEN_REFRESH_LEAD_MS = 60_000L
        const val DEFAULT_COMMAND_TIMEOUT_MS = 10_000L
        const val DEFAULT_BASE_RETRY_DELAY_MS = 1_000L
        const val DEFAULT_MAX_RETRY_DELAY_MS = 30_000L
        const val DEFAULT_DHCP_LOOKUP_TIMEOUT_MS = 10_000L
    }
}

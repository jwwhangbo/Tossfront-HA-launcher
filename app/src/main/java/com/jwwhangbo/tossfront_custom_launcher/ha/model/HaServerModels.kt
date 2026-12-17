package com.jwwhangbo.tossfront_custom_launcher.ha.model

data class DiscoveredServer(
    val serverId: String,
    val mdnsUuid: String?,
    val locationName: String,
    val baseUrl: String,
    val version: String?,
)

sealed interface DiscoveryState {
    data object Idle : DiscoveryState
    data class Scanning(val servers: List<DiscoveredServer>) : DiscoveryState
    data class Completed(val servers: List<DiscoveredServer>) : DiscoveryState
    data class Failed(val reason: String) : DiscoveryState
}

data class SavedServer(
    val serverId: String,
    val mdnsUuid: String?,
    val baseUrl: String,
    val locationName: String,
    val version: String?,
)

data class SavedServerProfileSummary(
    val serverId: String,
    val lastKnownName: String,
    val lastKnownUrl: String,
    val pinnedCount: Int,
    val savedEntityMetadataCount: Int,
    val isActiveServer: Boolean,
)

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data class Connecting(val serverUrl: String) : ConnectionState
    data class Authenticating(val serverUrl: String) : ConnectionState
    data class Connected(val server: SavedServer) : ConnectionState
    data class Reconnecting(
        val serverUrl: String,
        val attempt: Int,
        val nextRetryMs: Long,
        val reason: String,
    ) : ConnectionState
    data class AuthFailed(val serverUrl: String, val reason: String) : ConnectionState
}

data class OAuthPrompt(
    val authorizeUrl: String,
    val redirectUri: String,
    val state: String,
)

sealed class HaAuthException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class InvalidUrl(message: String) : HaAuthException(message)
    class NonLocalUrl(message: String) : HaAuthException(message)
    class CallbackTimeout(message: String = "OAuth callback timed out") : HaAuthException(message)
    class StateMismatch(message: String = "OAuth state mismatch") : HaAuthException(message)
    class AuthorizationDenied(message: String) : HaAuthException(message)
    class TokenExchangeFailed(
        val httpCode: Int?,
        val detail: String,
    ) : HaAuthException("Token exchange failed (httpCode=$httpCode): $detail")
    class Cancelled(message: String = "OAuth sign-in cancelled") : HaAuthException(message)
    class NetworkError(message: String, cause: Throwable? = null) : HaAuthException(message, cause)
}

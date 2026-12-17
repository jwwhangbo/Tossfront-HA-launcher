package com.jwwhangbo.tossfront_custom_launcher.ha.api

import com.jwwhangbo.tossfront_custom_launcher.ha.model.ConnectionState
import com.jwwhangbo.tossfront_custom_launcher.ha.model.DiscoveryState
import com.jwwhangbo.tossfront_custom_launcher.ha.model.OAuthPrompt
import com.jwwhangbo.tossfront_custom_launcher.ha.model.SavedServer
import com.jwwhangbo.tossfront_custom_launcher.ha.model.SavedServerProfileSummary
import kotlinx.coroutines.flow.StateFlow

interface HaConnectionManager {
    val discoveryState: StateFlow<DiscoveryState>
    val connectionState: StateFlow<ConnectionState>
    val activeServer: StateFlow<SavedServer?>
    val savedServerProfiles: StateFlow<List<SavedServerProfileSummary>>

    fun initialize()
    fun startDiscovery(timeoutSeconds: Int = 10)
    fun stopDiscovery()

    suspend fun startOAuthSignIn(
        serverUrl: String,
        mdnsUuid: String? = null,
        initialName: String? = null,
    ): Result<OAuthPrompt>

    suspend fun awaitOAuthCompletion(): Result<SavedServer>
    suspend fun completeOAuthFromCallbackUri(callbackUri: String): Result<SavedServer>
    fun cancelOAuthSignIn()

    suspend fun signOut()
    suspend fun purgeServerProfile(serverId: String)
    suspend fun clearAllData()
}

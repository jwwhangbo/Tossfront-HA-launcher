package com.jwwhangbo.tossfront_custom_launcher.plugin.api

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Read-only view of a plugin's declarative settings values managed by the launcher host.
 */
interface PluginSettingsReader {
    val values: StateFlow<Map<String, String>>

    fun getString(key: String, defaultValue: String = ""): String =
        values.value[key] ?: defaultValue

    fun getBoolean(key: String, defaultValue: Boolean = false): Boolean =
        values.value[key]?.toBooleanStrictOrNull() ?: defaultValue

    fun stringFlow(key: String, defaultValue: String = ""): Flow<String> =
        values.map { it[key] ?: defaultValue }.distinctUntilChanged()

    fun booleanFlow(key: String, defaultValue: Boolean = false): Flow<Boolean> =
        values.map { it[key]?.toBooleanStrictOrNull() ?: defaultValue }.distinctUntilChanged()
}

/**
 * Per-plugin encrypted secret store backed by an isolated Android Keystore AES-GCM key.
 */
interface PluginSecretStore {
    suspend fun getSecret(key: String): String?

    suspend fun putSecret(key: String, value: String)

    suspend fun removeSecret(key: String)

    fun hasSecretFlow(key: String): Flow<Boolean>

    suspend fun wipeAll()
}

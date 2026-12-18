package com.jwwhangbo.tossfront_custom_launcher.plugin

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import com.jwwhangbo.tossfront_custom_launcher.core.log.AppLogger
import com.jwwhangbo.tossfront_custom_launcher.core.log.LogRedactor
import com.jwwhangbo.tossfront_custom_launcher.core.log.w
import com.jwwhangbo.tossfront_custom_launcher.ha.store.AndroidKeystoreTokenCipher
import com.jwwhangbo.tossfront_custom_launcher.ha.store.EncryptedPayload
import com.jwwhangbo.tossfront_custom_launcher.ha.store.TokenCipher
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginSecretStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.concurrent.ConcurrentHashMap

@Serializable
internal data class PluginSecretsDocument(
    val entries: Map<String, EncryptedPayload> = emptyMap(),
)

private object PluginSecretsSerializer : Serializer<PluginSecretsDocument> {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override val defaultValue: PluginSecretsDocument = PluginSecretsDocument()

    override suspend fun readFrom(input: InputStream): PluginSecretsDocument {
        val text = input.readBytes().toString(Charsets.UTF_8)
        if (text.isBlank()) return defaultValue
        return try {
            json.decodeFromString(PluginSecretsDocument.serializer(), text)
        } catch (e: SerializationException) {
            throw CorruptionException("Corrupted plugin secrets store", e)
        }
    }

    override suspend fun writeTo(t: PluginSecretsDocument, output: OutputStream) {
        output.write(json.encodeToString(PluginSecretsDocument.serializer(), t).toByteArray(Charsets.UTF_8))
    }
}

/**
 * Per-plugin encrypted secret store isolated to its own Android Keystore AES-GCM alias
 * (`plugin_<pluginId>_aes_gcm_v1`) and file (`files/datastore/plugins/<pluginId>/_secrets.json`).
 */
internal class AndroidPluginSecretStore(
    private val pluginId: String,
    private val pluginDir: File,
    scope: CoroutineScope,
    private val logger: AppLogger,
    private val tokenCipher: TokenCipher = AndroidKeystoreTokenCipher(keyAlias = keystoreAliasFor(pluginId)),
    private val deleteKeystoreAlias: () -> Unit = { deleteAndroidKeystoreEntry(keystoreAliasFor(pluginId), logger) },
) : PluginSecretStore {

    private val registeredPlaintexts = ConcurrentHashMap<String, String>()

    private val dataStore: DataStore<PluginSecretsDocument> = DataStoreFactory.create(
        serializer = PluginSecretsSerializer,
        corruptionHandler = ReplaceFileCorruptionHandler {
            logger.w(TAG, "Corrupted secret store for plugin '$pluginId'; resetting")
            PluginSecretsDocument()
        },
        scope = scope,
        produceFile = {
            pluginDir.mkdirs()
            pluginDir.resolve(SECRETS_FILE_NAME)
        },
    )

    suspend fun warmRedactor() {
        val entries = runCatching { dataStore.data.first().entries }.getOrDefault(emptyMap())
        entries.forEach { (key, payload) ->
            runCatching { tokenCipher.decrypt(payload) }
                .onSuccess { plaintext ->
                    registeredPlaintexts[key] = plaintext
                    LogRedactor.registerSecret(plaintext)
                }
        }
    }

    override suspend fun getSecret(key: String): String? {
        val payload = dataStore.data.first().entries[key] ?: return null
        return try {
            val plaintext = tokenCipher.decrypt(payload)
            registeredPlaintexts[key] = plaintext
            LogRedactor.registerSecret(plaintext)
            plaintext
        } catch (e: GeneralSecurityException) {
            logger.w(TAG, "Failed to decrypt secret '$key' for plugin '$pluginId'; clearing entry", e)
            removeSecret(key)
            null
        } catch (e: IllegalArgumentException) {
            logger.w(TAG, "Invalid encrypted secret '$key' for plugin '$pluginId'; clearing entry", e)
            removeSecret(key)
            null
        }
    }

    override suspend fun putSecret(key: String, value: String) {
        val previous = registeredPlaintexts.remove(key)
        if (previous != null) {
            LogRedactor.unregisterSecret(previous)
        }
        val encrypted = tokenCipher.encrypt(value)
        dataStore.updateData { doc ->
            doc.copy(entries = doc.entries + (key to encrypted))
        }
        registeredPlaintexts[key] = value
        LogRedactor.registerSecret(value)
    }

    override suspend fun removeSecret(key: String) {
        val previous = registeredPlaintexts.remove(key)
        if (previous != null) {
            LogRedactor.unregisterSecret(previous)
        }
        dataStore.updateData { doc ->
            doc.copy(entries = doc.entries - key)
        }
    }

    override fun hasSecretFlow(key: String): Flow<Boolean> =
        dataStore.data.map { it.entries.containsKey(key) }.distinctUntilChanged()

    override suspend fun wipeAll() {
        registeredPlaintexts.values.forEach { LogRedactor.unregisterSecret(it) }
        registeredPlaintexts.clear()
        dataStore.updateData { PluginSecretsDocument() }
        deleteKeystoreAlias()
    }

    companion object {
        private const val TAG = "PluginSecretStore"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val SECRETS_FILE_NAME = "_secrets.json"

        fun keystoreAliasFor(pluginId: String): String = "plugin_${pluginId}_aes_gcm_v1"

        private fun deleteAndroidKeystoreEntry(alias: String, logger: AppLogger) {
            runCatching {
                val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
                if (keyStore.containsAlias(alias)) {
                    keyStore.deleteEntry(alias)
                }
            }.onFailure { error ->
                logger.w(TAG, "Failed to delete keystore alias '$alias'", error)
            }
        }
    }
}

package com.jwwhangbo.tossfront_custom_launcher.ha.auth

import com.jwwhangbo.tossfront_custom_launcher.core.log.AppLogger
import com.jwwhangbo.tossfront_custom_launcher.core.log.d
import com.jwwhangbo.tossfront_custom_launcher.core.log.w
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaAuthException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

internal data class OAuthTokenResponse(
    val accessToken: String,
    val refreshToken: String?,
    val expiresInSeconds: Long,
)

@Serializable
private data class OAuthTokenWireResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("expires_in") val expiresIn: Long = 1800L,
    @SerialName("token_type") val tokenType: String? = null,
)

internal class HaOAuthClient(
    private val okHttpClient: OkHttpClient,
    private val logger: AppLogger,
) {
    private val refreshMutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun exchangeAuthorizationCode(
        baseUrl: String,
        code: String,
        clientId: String,
    ): Result<OAuthTokenResponse> = withContext(Dispatchers.IO) {
        val form = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("client_id", clientId)
            .build()
        executeTokenRequest(baseUrl, form, operation = "authorization_code")
    }

    suspend fun refreshAccessToken(
        baseUrl: String,
        refreshToken: String,
        clientId: String,
    ): Result<OAuthTokenResponse> = refreshMutex.withLock {
        withContext(Dispatchers.IO) {
            val form = FormBody.Builder()
                .add("grant_type", "refresh_token")
                .add("refresh_token", refreshToken)
                .add("client_id", clientId)
                .build()
            executeTokenRequest(baseUrl, form, operation = "refresh_token")
        }
    }

    suspend fun revokeRefreshToken(
        baseUrl: String,
        refreshToken: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val form = FormBody.Builder()
            .add("token", refreshToken)
            .add("action", "revoke")
            .build()
        val request = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/auth/token")
            .post(form)
            .build()
        val revokeClient = okHttpClient.newBuilder()
            .callTimeout(REVOKE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
        try {
            revokeClient.newCall(request).execute().use { response ->
                logger.d(TAG, "Revoke token HTTP status=${response.code}")
                if (response.isSuccessful) {
                    Result.success(Unit)
                } else {
                    Result.failure(
                        HaAuthException.TokenExchangeFailed(
                            httpCode = response.code,
                            detail = response.body?.string().orEmpty(),
                        ),
                    )
                }
            }
        } catch (e: IOException) {
            logger.w(TAG, "Best-effort token revoke failed", e)
            Result.failure(HaAuthException.NetworkError("Token revoke network error", e))
        }
    }

    private fun executeTokenRequest(
        baseUrl: String,
        form: FormBody,
        operation: String,
    ): Result<OAuthTokenResponse> {
        val request = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/auth/token")
            .post(form)
            .build()

        return try {
            okHttpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    logger.w(TAG, "OAuth $operation failed: HTTP ${response.code}")
                    return Result.failure(
                        HaAuthException.TokenExchangeFailed(
                            httpCode = response.code,
                            detail = rawBody.ifBlank { response.message },
                        ),
                    )
                }
                val parsed = json.decodeFromString(OAuthTokenWireResponse.serializer(), rawBody)
                Result.success(
                    OAuthTokenResponse(
                        accessToken = parsed.accessToken,
                        refreshToken = parsed.refreshToken,
                        expiresInSeconds = parsed.expiresIn,
                    ),
                )
            }
        } catch (e: IOException) {
            logger.w(TAG, "OAuth $operation network error", e)
            Result.failure(HaAuthException.NetworkError("Network error during $operation", e))
        } catch (e: Exception) {
            logger.w(TAG, "OAuth $operation parse error", e)
            Result.failure(HaAuthException.TokenExchangeFailed(httpCode = null, detail = e.message ?: "Parse error"))
        }
    }

    private companion object {
        private const val TAG = "HaOAuthClient"
        private const val REVOKE_TIMEOUT_SECONDS = 3L
    }
}

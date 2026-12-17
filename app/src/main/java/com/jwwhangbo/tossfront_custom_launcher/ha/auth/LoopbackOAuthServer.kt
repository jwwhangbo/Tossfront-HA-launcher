package com.jwwhangbo.tossfront_custom_launcher.ha.auth

import com.jwwhangbo.tossfront_custom_launcher.core.log.AppLogger
import com.jwwhangbo.tossfront_custom_launcher.core.log.d
import com.jwwhangbo.tossfront_custom_launcher.core.log.w
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaAuthException
import com.jwwhangbo.tossfront_custom_launcher.ha.model.OAuthPrompt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.atomic.AtomicBoolean

internal class LoopbackOAuthSession(
    val prompt: OAuthPrompt,
    val clientId: String,
    private val serverSocket: ServerSocket,
    private val timeoutMs: Long,
    private val logger: AppLogger,
) : AutoCloseable {

    private val sessionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val consumed = AtomicBoolean(false)
    private val closed = AtomicBoolean(false)
    private val codeDeferred = CompletableDeferred<Result<String>>()

    val isClosed: Boolean
        get() = closed.get() || serverSocket.isClosed

    init {
        startTimeoutJob()
        startAcceptLoop()
    }

    suspend fun awaitCode(): Result<String> = codeDeferred.await()

    fun completeFromCallbackUri(callbackUri: String): Result<String> {
        val uri = try {
            URI(callbackUri)
        } catch (_: Exception) {
            return Result.failure(HaAuthException.InvalidUrl("Invalid callback URI"))
        }
        val params = parseQueryParams(uri.rawQuery.orEmpty())
        return deliverCallbackParams(params)
    }

    fun cancel() {
        if (consumed.compareAndSet(false, true)) {
            codeDeferred.complete(Result.failure(HaAuthException.Cancelled()))
        }
        close()
    }

    override fun close() {
        if (closed.compareAndSet(false, true)) {
            try {
                serverSocket.close()
            } catch (_: Exception) {
            }
            sessionScope.cancel()
        }
    }

    private fun startTimeoutJob() {
        sessionScope.launch {
            delay(timeoutMs)
            if (consumed.compareAndSet(false, true)) {
                logger.w(TAG, "Loopback OAuth listener timed out after ${timeoutMs}ms")
                codeDeferred.complete(Result.failure(HaAuthException.CallbackTimeout()))
            }
            close()
        }
    }

    private fun startAcceptLoop() {
        sessionScope.launch {
            while (!closed.get() && !consumed.get()) {
                val socket = try {
                    serverSocket.accept()
                } catch (_: SocketException) {
                    break
                } catch (e: Exception) {
                    if (!closed.get()) {
                        logger.w(TAG, "Loopback OAuth accept error", e)
                    }
                    break
                }

                socket.use { client ->
                    try {
                        client.soTimeout = 5_000
                        val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.UTF_8))
                        val requestLine = reader.readLine() ?: return@use
                        val parts = requestLine.split(' ')
                        val target = parts.getOrNull(1).orEmpty()

                        // Drain headers
                        while (true) {
                            val line = reader.readLine()
                            if (line.isNullOrEmpty()) break
                        }

                        if (!target.startsWith(CALLBACK_PATH)) {
                            writeHttpResponse(client, 404, "Not Found", "<h1>Not Found</h1>")
                            return@use
                        }

                        val rawQuery = target.substringAfter('?', missingDelimiterValue = "")
                        val params = parseQueryParams(rawQuery)
                        val result = deliverCallbackParams(params)
                        if (result.isSuccess) {
                            writeHttpResponse(
                                client,
                                200,
                                "OK",
                                "<!DOCTYPE html><html><body><h1>Sign-in complete</h1><p>You may return to the launcher.</p></body></html>",
                            )
                        } else {
                            writeHttpResponse(
                                client,
                                400,
                                "Bad Request",
                                "<!DOCTYPE html><html><body><h1>Sign-in failed</h1><p>Please return to the launcher and try again.</p></body></html>",
                            )
                        }
                    } catch (e: Exception) {
                        logger.w(TAG, "Failed handling loopback OAuth HTTP request", e)
                    }
                }
            }
        }
    }

    private fun deliverCallbackParams(params: Map<String, String>): Result<String> {
        val error = params["error"]
        if (!error.isNullOrBlank()) {
            val failure = Result.failure<String>(HaAuthException.AuthorizationDenied("Authorization denied: $error"))
            if (consumed.compareAndSet(false, true)) {
                codeDeferred.complete(failure)
                close()
                return failure
            }
            return Result.failure(HaAuthException.Cancelled("OAuth callback already consumed"))
        }

        val receivedState = params["state"]
        if (receivedState != prompt.state) {
            return Result.failure(HaAuthException.StateMismatch())
        }

        val code = params["code"]?.takeIf { it.isNotBlank() }
            ?: return Result.failure(HaAuthException.AuthorizationDenied("Missing authorization code"))

        if (!consumed.compareAndSet(false, true)) {
            return Result.failure(HaAuthException.Cancelled("OAuth callback already consumed"))
        }

        logger.d(TAG, "Received valid OAuth authorization code via callback")
        val success = Result.success(code)
        codeDeferred.complete(success)
        close()
        return success
    }

    private fun writeHttpResponse(
        socket: java.net.Socket,
        statusCode: Int,
        reason: String,
        htmlBody: String,
    ) {
        val bodyBytes = htmlBody.toByteArray(Charsets.UTF_8)
        val header = buildString {
            append("HTTP/1.1 $statusCode $reason\r\n")
            append("Content-Type: text/html; charset=utf-8\r\n")
            append("Content-Length: ${bodyBytes.size}\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }.toByteArray(Charsets.US_ASCII)
        val out = socket.getOutputStream()
        out.write(header)
        out.write(bodyBytes)
        out.flush()
    }

    private fun parseQueryParams(rawQuery: String): Map<String, String> {
        if (rawQuery.isBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            if (pair.isBlank()) continue
            val idx = pair.indexOf('=')
            val key = if (idx >= 0) pair.substring(0, idx) else pair
            val value = if (idx >= 0) pair.substring(idx + 1) else ""
            val decodedKey = URLDecoder.decode(key, Charsets.UTF_8.name())
            val decodedValue = URLDecoder.decode(value, Charsets.UTF_8.name())
            result[decodedKey] = decodedValue
        }
        return result
    }

    private companion object {
        private const val TAG = "LoopbackOAuthServer"
        private const val CALLBACK_PATH = "/auth/callback"
    }
}

internal class LoopbackOAuthServer(
    private val logger: AppLogger,
) {
    private val secureRandom = SecureRandom()

    fun start(
        serverBaseUrl: String,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    ): LoopbackOAuthSession {
        val serverSocket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val stateBytes = ByteArray(32).also { secureRandom.nextBytes(it) }
        val state = Base64.getUrlEncoder().withoutPadding().encodeToString(stateBytes)

        val clientId = "http://127.0.0.1:$port"
        val redirectUri = "$clientId/auth/callback"
        val authorizeUrl = buildString {
            append(serverBaseUrl.trimEnd('/'))
            append("/auth/authorize?client_id=")
            append(urlEncode(clientId))
            append("&redirect_uri=")
            append(urlEncode(redirectUri))
            append("&state=")
            append(urlEncode(state))
        }

        val prompt = OAuthPrompt(
            authorizeUrl = authorizeUrl,
            redirectUri = redirectUri,
            state = state,
        )
        return LoopbackOAuthSession(
            prompt = prompt,
            clientId = clientId,
            serverSocket = serverSocket,
            timeoutMs = timeoutMs,
            logger = logger,
        )
    }

    private fun urlEncode(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name())

    companion object {
        const val DEFAULT_TIMEOUT_MS = 5 * 60 * 1_000L
    }
}

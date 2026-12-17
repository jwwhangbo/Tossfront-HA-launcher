package com.jwwhangbo.tossfront_custom_launcher.ha.discovery

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import com.jwwhangbo.tossfront_custom_launcher.core.log.AppLogger
import com.jwwhangbo.tossfront_custom_launcher.core.log.d
import com.jwwhangbo.tossfront_custom_launcher.core.log.w
import com.jwwhangbo.tossfront_custom_launcher.ha.model.DiscoveredServer
import com.jwwhangbo.tossfront_custom_launcher.ha.model.DiscoveryState
import com.jwwhangbo.tossfront_custom_launcher.ha.network.LanUrlValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Inet4Address
import java.net.InetAddress
import java.net.URI
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

internal data class NsdServiceRef(
    val serviceName: String,
    val serviceType: String,
)

internal data class ResolvedNsdService(
    val serviceName: String,
    val hostAddresses: List<InetAddress>,
    val port: Int,
    val txtRecords: Map<String, String>,
)

internal interface NsdPlatformAdapter {
    fun discoverServices(serviceType: String): Flow<NsdServiceRef>
    suspend fun resolveService(ref: NsdServiceRef): ResolvedNsdService?
}

internal class AndroidNsdPlatformAdapter(
    context: Context,
    private val logger: AppLogger,
) : NsdPlatformAdapter {

    private val nsdManager: NsdManager? =
        context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager

    override fun discoverServices(serviceType: String): Flow<NsdServiceRef> = callbackFlow {
        val manager = nsdManager
        if (manager == null) {
            close(IllegalStateException("NsdManager unavailable"))
            return@callbackFlow
        }

        val stopped = AtomicBoolean(false)
        val listener = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                logger.w(TAG, "mDNS start discovery failed: code=$errorCode")
                close(IllegalStateException("mDNS start discovery failed (code=$errorCode)"))
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                logger.w(TAG, "mDNS stop discovery failed: code=$errorCode")
            }

            override fun onDiscoveryStarted(regType: String) {
                logger.d(TAG, "mDNS discovery started for $regType")
            }

            override fun onDiscoveryStopped(serviceType: String) {
                logger.d(TAG, "mDNS discovery stopped for $serviceType")
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                trySend(
                    NsdServiceRef(
                        serviceName = serviceInfo.serviceName,
                        serviceType = serviceInfo.serviceType,
                    ),
                )
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                logger.d(TAG, "mDNS service lost: ${serviceInfo.serviceName}")
            }
        }

        try {
            manager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (e: Exception) {
            close(e)
            return@callbackFlow
        }

        awaitClose {
            if (stopped.compareAndSet(false, true)) {
                try {
                    manager.stopServiceDiscovery(listener)
                } catch (e: Exception) {
                    logger.w(TAG, "Error stopping mDNS discovery", e)
                }
            }
        }
    }

    override suspend fun resolveService(ref: NsdServiceRef): ResolvedNsdService? {
        val manager = nsdManager ?: return null
        val request = NsdServiceInfo().apply {
            serviceName = ref.serviceName
            serviceType = ref.serviceType
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            resolveServiceApi34(manager, request)
        } else {
            resolveServiceLegacy(manager, request)
        }
    }

    private suspend fun resolveServiceApi34(
        manager: NsdManager,
        request: NsdServiceInfo,
    ): ResolvedNsdService? = withTimeoutOrNull(RESOLVE_TIMEOUT_MS) {
        suspendCancellableCoroutine { cont ->
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                cont.resume(null)
                return@suspendCancellableCoroutine
            }
            val finished = AtomicBoolean(false)
            val directExecutor = Executor { runnable -> runnable.run() }
            val callback = object : NsdManager.ServiceInfoCallback {
                override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {
                    if (finished.compareAndSet(false, true)) {
                        cont.resume(null)
                    }
                }

                override fun onServiceUpdated(serviceInfo: NsdServiceInfo) {
                    if (finished.compareAndSet(false, true)) {
                        try {
                            manager.unregisterServiceInfoCallback(this)
                        } catch (_: Exception) {
                        }
                        cont.resume(serviceInfo.toResolved())
                    }
                }

                override fun onServiceLost() {
                    if (finished.compareAndSet(false, true)) {
                        try {
                            manager.unregisterServiceInfoCallback(this)
                        } catch (_: Exception) {
                        }
                        cont.resume(null)
                    }
                }

                override fun onServiceInfoCallbackUnregistered() = Unit
            }

            cont.invokeOnCancellation {
                if (finished.compareAndSet(false, true)) {
                    try {
                        manager.unregisterServiceInfoCallback(callback)
                    } catch (_: Exception) {
                    }
                }
            }

            try {
                manager.registerServiceInfoCallback(request, directExecutor, callback)
            } catch (e: Exception) {
                if (finished.compareAndSet(false, true)) {
                    logger.w(TAG, "registerServiceInfoCallback failed", e)
                    cont.resume(null)
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun resolveServiceLegacy(
        manager: NsdManager,
        request: NsdServiceInfo,
    ): ResolvedNsdService? = withTimeoutOrNull(RESOLVE_TIMEOUT_MS) {
        suspendCancellableCoroutine { cont ->
            val finished = AtomicBoolean(false)
            val listener = object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    if (finished.compareAndSet(false, true)) {
                        logger.w(TAG, "mDNS resolve failed for ${serviceInfo.serviceName}: code=$errorCode")
                        cont.resume(null)
                    }
                }

                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                    if (finished.compareAndSet(false, true)) {
                        cont.resume(serviceInfo.toResolved())
                    }
                }
            }

            try {
                manager.resolveService(request, listener)
            } catch (e: Exception) {
                if (finished.compareAndSet(false, true)) {
                    logger.w(TAG, "resolveService threw", e)
                    cont.resume(null)
                }
            }
        }
    }

    private fun NsdServiceInfo.toResolved(): ResolvedNsdService {
        val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            hostAddresses
        } else {
            @Suppress("DEPRECATION")
            listOfNotNull(host)
        }
        val txt = attributes.mapNotNull { (key, bytes) ->
            if (bytes == null) null else key to bytes.toString(Charsets.UTF_8)
        }.toMap()
        return ResolvedNsdService(
            serviceName = serviceName,
            hostAddresses = addresses,
            port = port,
            txtRecords = txt,
        )
    }

    private companion object {
        private const val TAG = "AndroidNsdAdapter"
        private const val RESOLVE_TIMEOUT_MS = 3_000L
    }
}

internal class NsdDiscoveryEngine(
    private val adapter: NsdPlatformAdapter,
    private val scope: CoroutineScope,
    private val logger: AppLogger,
) {
    private val _discoveryState = MutableStateFlow<DiscoveryState>(DiscoveryState.Idle)
    val discoveryState: StateFlow<DiscoveryState> = _discoveryState.asStateFlow()

    private var activeScanJob: Job? = null

    fun startDiscovery(timeoutSeconds: Int = 10) {
        activeScanJob?.cancel()
        val boundedSeconds = timeoutSeconds.coerceAtLeast(1)
        val discoveredById = LinkedHashMap<String, DiscoveredServer>()
        _discoveryState.value = DiscoveryState.Scanning(emptyList())

        activeScanJob = scope.launch {
            try {
                withTimeoutOrNull(boundedSeconds * 1_000L) {
                    val queue = Channel<NsdServiceRef>(Channel.UNLIMITED)
                    val producer = launch {
                        try {
                            adapter.discoverServices(HA_SERVICE_TYPE).collect { ref ->
                                queue.trySend(ref)
                            }
                        } finally {
                            queue.close()
                        }
                    }

                    try {
                        for (ref in queue) {
                            val resolved = adapter.resolveService(ref) ?: continue
                            val server = mapToDiscoveredServer(resolved) ?: continue
                            discoveredById[server.serverId] = server
                            _discoveryState.value = DiscoveryState.Scanning(discoveredById.values.toList())
                        }
                    } finally {
                        producer.cancel()
                    }
                }
                _discoveryState.value = DiscoveryState.Completed(discoveredById.values.toList())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.w(TAG, "mDNS discovery failed", e)
                _discoveryState.value = DiscoveryState.Failed(e.message ?: "mDNS discovery failed")
            }
        }
    }

    fun stopDiscovery() {
        activeScanJob?.cancel()
        activeScanJob = null
        val current = _discoveryState.value
        if (current is DiscoveryState.Scanning) {
            _discoveryState.value = DiscoveryState.Completed(current.servers)
        }
    }

    suspend fun findServerUrlByUuid(targetUuid: String, timeoutMs: Long = 10_000L): String? {
        if (targetUuid.isBlank()) return null
        return withTimeoutOrNull(timeoutMs.coerceAtLeast(1L)) {
            val queue = Channel<NsdServiceRef>(Channel.UNLIMITED)
            val producer = kotlinx.coroutines.coroutineScope {
                var matchedUrl: String? = null
                val discoveryJob = launch {
                    try {
                        adapter.discoverServices(HA_SERVICE_TYPE).collect { ref ->
                            queue.trySend(ref)
                        }
                    } finally {
                        queue.close()
                    }
                }
                try {
                    for (ref in queue) {
                        val resolved = adapter.resolveService(ref) ?: continue
                        val server = mapToDiscoveredServer(resolved) ?: continue
                        if (server.mdnsUuid == targetUuid) {
                            matchedUrl = server.baseUrl
                            break
                        }
                    }
                } finally {
                    discoveryJob.cancel()
                }
                matchedUrl
            }
            producer
        }
    }

    private fun mapToDiscoveredServer(resolved: ResolvedNsdService): DiscoveredServer? {
        val baseUrl = resolveIpv4BaseUrl(resolved) ?: return null
        val mdnsUuid = resolved.txtRecords["uuid"]?.trim()?.takeIf { it.isNotEmpty() }
        val serverId = mdnsUuid ?: "url:$baseUrl"
        val locationName = resolved.txtRecords["location_name"]
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: resolved.serviceName
        val version = resolved.txtRecords["version"]?.trim()?.takeIf { it.isNotEmpty() }

        return DiscoveredServer(
            serverId = serverId,
            mdnsUuid = mdnsUuid,
            locationName = locationName,
            baseUrl = baseUrl,
            version = version,
        )
    }

    private fun resolveIpv4BaseUrl(resolved: ResolvedNsdService): String? {
        val ipv4Address = resolved.hostAddresses
            .filterIsInstance<Inet4Address>()
            .firstOrNull { !it.isAnyLocalAddress }

        if (ipv4Address != null && resolved.port in 1..65535) {
            val candidate = "http://${ipv4Address.hostAddress}:${resolved.port}"
            val validated = LanUrlValidator.normalizeAndValidateLocalUrl(candidate).getOrNull()
            if (validated != null) return validated
        }

        // Ignore external_url and deprecated base_url; allow internal_url fallback only if IPv4 literal
        val internalUrl = resolved.txtRecords["internal_url"]?.trim() ?: return null
        val validatedInternal = LanUrlValidator.normalizeAndValidateLocalUrl(internalUrl).getOrNull()
            ?: return null
        val host = runCatching { URI(validatedInternal).host }.getOrNull() ?: return null
        return if (LanUrlValidator.isIpv4Literal(host)) validatedInternal else null
    }

    companion object {
        const val HA_SERVICE_TYPE = "_home-assistant._tcp."
        private const val TAG = "NsdDiscoveryEngine"
    }
}

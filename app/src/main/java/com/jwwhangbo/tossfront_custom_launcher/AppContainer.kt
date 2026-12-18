package com.jwwhangbo.tossfront_custom_launcher

import android.content.Context
import android.content.pm.ApplicationInfo
import com.jwwhangbo.tossfront_custom_launcher.core.log.AndroidAppLogger
import com.jwwhangbo.tossfront_custom_launcher.core.log.AppLogger
import com.jwwhangbo.tossfront_custom_launcher.ha.api.HaConnectionManager
import com.jwwhangbo.tossfront_custom_launcher.ha.api.HaEntityRegistryRepository
import com.jwwhangbo.tossfront_custom_launcher.ha.api.HaLightController
import com.jwwhangbo.tossfront_custom_launcher.ha.api.HaWeatherRepository
import com.jwwhangbo.tossfront_custom_launcher.ha.auth.HaOAuthClient
import com.jwwhangbo.tossfront_custom_launcher.ha.auth.LoopbackOAuthServer
import com.jwwhangbo.tossfront_custom_launcher.ha.discovery.AndroidNsdPlatformAdapter
import com.jwwhangbo.tossfront_custom_launcher.ha.discovery.NsdDiscoveryEngine
import com.jwwhangbo.tossfront_custom_launcher.ha.internal.DefaultHaConnectionManager
import com.jwwhangbo.tossfront_custom_launcher.ha.internal.DefaultHaEntityRegistryRepository
import com.jwwhangbo.tossfront_custom_launcher.ha.internal.DefaultHaLightController
import com.jwwhangbo.tossfront_custom_launcher.ha.internal.DefaultHaWeatherRepository
import com.jwwhangbo.tossfront_custom_launcher.ha.store.AndroidKeystoreTokenCipher
import com.jwwhangbo.tossfront_custom_launcher.ha.store.HaLocalStore
import com.jwwhangbo.tossfront_custom_launcher.ha.ws.AndroidWifiNetworkMonitor
import com.jwwhangbo.tossfront_custom_launcher.ha.ws.HaWebSocketSession
import com.jwwhangbo.tossfront_custom_launcher.plugin.GeneratedPluginRegistry
import com.jwwhangbo.tossfront_custom_launcher.plugin.PluginRuntimeManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
    private val appContext: Context = context.applicationContext

    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val appLogger: AppLogger = AndroidAppLogger(
        isDebuggable = (appContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0,
    )

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .pingInterval(30, TimeUnit.SECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    val haLocalStore: HaLocalStore = HaLocalStore.create(
        context = appContext,
        scope = appScope,
        logger = appLogger,
    )

    private val tokenCipher = AndroidKeystoreTokenCipher()
    private val nsdDiscoveryEngine = NsdDiscoveryEngine(
        adapter = AndroidNsdPlatformAdapter(appContext, appLogger),
        scope = appScope,
        logger = appLogger,
    )
    private val loopbackOAuthServer = LoopbackOAuthServer(appLogger)
    private val oauthClient = HaOAuthClient(okHttpClient, appLogger)
    private val wifiMonitor = AndroidWifiNetworkMonitor(appContext)

    private val wsSession = HaWebSocketSession(
        okHttpClient = okHttpClient,
        oauthClient = oauthClient,
        localStore = haLocalStore,
        tokenCipher = tokenCipher,
        discoveryEngine = nsdDiscoveryEngine,
        wifiMonitor = wifiMonitor,
        scope = appScope,
        logger = appLogger,
    )

    val haConnectionManager: HaConnectionManager = DefaultHaConnectionManager(
        discoveryEngine = nsdDiscoveryEngine,
        loopbackOAuthServer = loopbackOAuthServer,
        oauthClient = oauthClient,
        tokenCipher = tokenCipher,
        localStore = haLocalStore,
        wsSession = wsSession,
        scope = appScope,
        logger = appLogger,
    )

    val haEntityRegistryRepository: HaEntityRegistryRepository = DefaultHaEntityRegistryRepository(
        wsSession = wsSession,
        localStore = haLocalStore,
    )

    val haLightController: HaLightController = DefaultHaLightController(
        wsSession = wsSession,
        localStore = haLocalStore,
    )

    val haWeatherRepository: HaWeatherRepository = DefaultHaWeatherRepository(
        wsSession = wsSession,
        localStore = haLocalStore,
        scope = appScope,
        logger = appLogger,
    )

    val pluginRuntimeManager: PluginRuntimeManager = PluginRuntimeManager(
        plugins = GeneratedPluginRegistry.createPlugins(),
        pluginsRootDir = appContext.filesDir.resolve("datastore/plugins"),
        appScope = appScope,
        baseOkHttpClient = okHttpClient,
        appLogger = appLogger,
        stringResolver = { resId, args ->
            if (args.isEmpty()) appContext.getString(resId) else appContext.getString(resId, *args)
        },
    ).also { it.start() }
}

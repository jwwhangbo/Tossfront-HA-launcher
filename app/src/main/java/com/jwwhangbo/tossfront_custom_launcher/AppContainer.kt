package com.jwwhangbo.tossfront_custom_launcher

import android.content.Context
import android.content.pm.ApplicationInfo
import com.jwwhangbo.tossfront_custom_launcher.core.log.AndroidAppLogger
import com.jwwhangbo.tossfront_custom_launcher.core.log.AppLogger
import com.jwwhangbo.tossfront_custom_launcher.ha.store.HaLocalStore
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
}

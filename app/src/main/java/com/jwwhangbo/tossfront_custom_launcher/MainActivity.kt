package com.jwwhangbo.tossfront_custom_launcher

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Window
import android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiThemePreference
import com.jwwhangbo.tossfront_custom_launcher.ui.model.rememberHaLauncherStateHolder
import com.jwwhangbo.tossfront_custom_launcher.ui.navigation.LauncherApp
import com.jwwhangbo.tossfront_custom_launcher.ui.navigation.rememberSystemClock
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        hideNavigationBar()
        val appContainer = (applicationContext as TossFrontLauncherApp).appContainer
        val scheduler = ScreenScheduler(applicationContext)
        val initialSchedule = scheduler.read()
        if (initialSchedule.enabled) scheduler.scheduleNext(initialSchedule)
        setContent {
            var schedule by remember { mutableStateOf(initialSchedule) }
            val now = rememberSystemClock()
            ScheduledScreenOn(window, now != null && schedule.activeAt(now.toLocalTime()))
            val stateHolder = rememberHaLauncherStateHolder(appContainer)
            val darkTheme = when (stateHolder.themePreference) {
                UiThemePreference.Light -> false
                UiThemePreference.Dark -> true
                UiThemePreference.System -> isSystemInDarkTheme()
            }

            TdsTheme(darkTheme = darkTheme) {
                LauncherApp(
                    stateHolder = stateHolder,
                    now = now,
                    screenSchedule = schedule,
                    onScheduleChange = {
                        scheduler.save(it)
                        schedule = it
                    },
                    pluginRuntimeManager = appContainer.pluginRuntimeManager,
                    onOpenSystemSettings = {
                        runCatching {
                            startActivity(Intent(Settings.ACTION_SETTINGS))
                        }
                    },
                )
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideNavigationBar()
        }
    }

    private fun hideNavigationBar() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.navigationBars())
    }
}

@Composable
internal fun ScheduledScreenOn(window: Window, active: Boolean) {
    // The launcher owns this flag. Restoring a previous Compose view value can leave
    // the Toss Front window holding the display awake after the schedule ends.
    LifecycleStartEffect(window, active) {
        if (active) window.addFlags(FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(FLAG_KEEP_SCREEN_ON)
        onStopOrDispose { window.clearFlags(FLAG_KEEP_SCREEN_ON) }
    }
}

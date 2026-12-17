package com.jwwhangbo.tossfront_custom_launcher

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiThemePreference
import com.jwwhangbo.tossfront_custom_launcher.ui.model.rememberFakeLauncherStateHolder
import com.jwwhangbo.tossfront_custom_launcher.ui.navigation.LauncherApp
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val stateHolder = rememberFakeLauncherStateHolder()
            val darkTheme = when (stateHolder.themePreference) {
                UiThemePreference.Light -> false
                UiThemePreference.Dark -> true
                UiThemePreference.System -> isSystemInDarkTheme()
            }

            TdsTheme(darkTheme = darkTheme) {
                LauncherApp(
                    stateHolder = stateHolder,
                    onOpenSystemSettings = {
                        runCatching {
                            startActivity(Intent(Settings.ACTION_SETTINGS))
                        }
                    },
                )
            }
        }
    }
}

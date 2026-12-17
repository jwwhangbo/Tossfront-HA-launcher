package com.jwwhangbo.tossfront_custom_launcher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.jwwhangbo.tossfront_custom_launcher.ui.navigation.LauncherApp
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TdsTheme {
                LauncherApp()
            }
        }
    }
}

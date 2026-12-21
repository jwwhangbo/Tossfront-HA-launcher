package com.jwwhangbo.tossfront_custom_launcher

import android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ScheduledScreenOnTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun inactiveScheduleClearsStaleFlagAndReleasesAfterActiveWindow() {
        val active = mutableStateOf(false)
        val visible = mutableStateOf(true)
        val window = compose.activity.window
        compose.runOnIdle { window.addFlags(FLAG_KEEP_SCREEN_ON) }
        compose.setContent {
            if (visible.value) ScheduledScreenOn(window, active.value)
        }

        fun assertHeld(expected: Boolean) = compose.runOnIdle {
            assertEquals(expected, window.attributes.flags and FLAG_KEEP_SCREEN_ON != 0)
        }

        assertHeld(false)
        active.value = true
        assertHeld(true)
        active.value = false
        assertHeld(false)
        active.value = true
        assertHeld(true)
        visible.value = false
        assertHeld(false)
    }
}

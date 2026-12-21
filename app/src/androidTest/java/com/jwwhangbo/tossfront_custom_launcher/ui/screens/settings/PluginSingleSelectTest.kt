package com.jwwhangbo.tossfront_custom_launcher.ui.screens.settings

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.espresso.Espresso.pressBack
import com.jwwhangbo.tossfront_custom_launcher.plugin.PluginRuntimeStatus
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginDescriptor
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginSettingItem.SingleSelect
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.SelectOption
import com.jwwhangbo.tossfront_custom_launcher.plugin.api.SingleSelectVariant
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PluginSingleSelectTest {
    @get:Rule val compose = createComposeRule()

    private val item = SingleSelect(
        key = "interval",
        title = "Interval",
        options = listOf(SelectOption("1", "One"), SelectOption("2", "Two")),
        defaultValue = "1",
        variant = SingleSelectVariant.Dropdown,
    )
    private val updates = mutableListOf<Pair<String, String>>()

    private fun show(field: SingleSelect = item, stored: String = "removed", dark: Boolean = false) {
        val values = mutableStateOf(mapOf(field.key to stored))
        compose.setContent {
            TdsTheme(darkTheme = dark) {
                PluginSettingsScreen(
                    descriptor = PluginDescriptor("test", "Test", "Settings"),
                    enabled = true,
                    status = PluginRuntimeStatus.Active,
                    schema = listOf(field),
                    settingValues = values.value,
                    secretStore = null,
                    diagnostics = emptyList(),
                    onBackClick = {},
                    onToggleEnabled = {},
                    onUpdateSetting = { key, value ->
                        updates.add(key to value)
                        values.value = mapOf(key to value)
                    },
                    onUpdateSecret = { _, _ -> },
                    onNavigateDestination = {},
                    onResetPluginData = {},
                    onShowSnackbar = {},
                )
            }
        }
    }

    @Test
    fun shortChoicesSitBesideTitle() {
        show()
        compose.onNodeWithText("One").performScrollTo()
        val title = compose.onNodeWithText("Interval").fetchSemanticsNode().boundsInRoot
        val field = compose.onNodeWithText("One").fetchSemanticsNode().boundsInRoot
        assertTrue(field.left > title.right && title.center.y in field.top..field.bottom)
    }

    @Test
    fun longUnselectedChoiceMovesFieldBelowTitle() {
        show(item.copy(options = item.options + SelectOption("3", "Long option ".repeat(20))))
        compose.onNodeWithText("One").performScrollTo()
        val title = compose.onNodeWithText("Interval").fetchSemanticsNode().boundsInRoot
        val field = compose.onNodeWithText("One").fetchSemanticsNode().boundsInRoot
        assertTrue(field.top > title.bottom)
    }

    @Test
    fun staleValueShowsDefaultUntilSelection() {
        show()
        compose.onNodeWithText("One").performScrollTo().performClick()
        compose.onNode(hasText("One") and isSelected()).assertIsDisplayed()
        compose.onNodeWithText("Two").performClick()
        compose.onNodeWithText("One").assertDoesNotExist()
        compose.onNodeWithText("Two").assertIsDisplayed()
        assertEquals(listOf("interval" to "2"), updates)
    }

    @Test
    fun backDismissesWithoutChangingStoredValue() {
        show(stored = "2", dark = true)
        compose.onNodeWithText("Two").performScrollTo().performClick()
        compose.onNodeWithText("One").assertIsDisplayed()
        pressBack()
        compose.onNodeWithText("One").assertDoesNotExist()
        compose.onNodeWithText("Two").assertIsDisplayed()
        assertEquals(0, updates.size)
    }

    @Test
    fun invalidDefaultLeavesMenuAvailable() {
        show(item.copy(defaultValue = "missing"))
        compose.onNodeWithText("선택해 주세요").performScrollTo().performClick()
        compose.onNodeWithText("One").assertIsDisplayed()
        assertEquals(0, updates.size)
    }

    @Test
    fun emptyListDisablesSelection() {
        show(item.copy(options = emptyList()))
        compose.onNodeWithText("선택해 주세요").assertIsNotEnabled()
    }
}

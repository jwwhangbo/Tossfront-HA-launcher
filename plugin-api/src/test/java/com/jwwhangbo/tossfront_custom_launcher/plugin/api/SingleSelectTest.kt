package com.jwwhangbo.tossfront_custom_launcher.plugin.api

import com.jwwhangbo.tossfront_custom_launcher.plugin.api.PluginSettingItem.SingleSelect
import org.junit.Assert.assertEquals
import org.junit.Test

class SingleSelectTest {
    private val options = listOf(SelectOption("a", "A"))

    @Test
    fun constructorsDefaultToPills() {
        listOf(
            SingleSelect("key", PluginText.Raw("Title"), null, options, "a"),
            SingleSelect("key", "Title", null, options, "a"),
            SingleSelect("key", android.R.string.ok, null, options, "a"),
        ).forEach { assertEquals(SingleSelectVariant.Pill, it.variant) }
    }

    @Test
    fun constructorsPreserveDropdownAndSettingIdentity() {
        val dropdown = SingleSelectVariant.Dropdown
        listOf(
            SingleSelect("key", PluginText.Raw("Title"), null, options, "a", dropdown),
            SingleSelect("key", "Title", null, options, "a", dropdown),
            SingleSelect("key", android.R.string.ok, null, options, "a", dropdown),
        ).forEach {
            assertEquals(dropdown, it.variant)
            assertEquals("select:key", it.itemKey)
        }
    }
}

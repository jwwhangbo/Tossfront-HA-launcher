package com.jwwhangbo.tossfront_custom_launcher.plugin.api

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable

@Immutable
data class PluginDescriptor(
    val id: String,
    val displayName: PluginText,
    val description: PluginText,
    val version: String = "0.1.0",
    val iconEmoji: String = "🧩",
    val defaultEnabled: Boolean = true,
    val order: Int = 100,
) {
    /** Convenience constructor for raw String prototyping. */
    constructor(
        id: String,
        displayName: String,
        description: String,
        version: String = "0.1.0",
        iconEmoji: String = "🧩",
        defaultEnabled: Boolean = true,
        order: Int = 100,
    ) : this(
        id = id,
        displayName = PluginText.Raw(displayName),
        description = PluginText.Raw(description),
        version = version,
        iconEmoji = iconEmoji,
        defaultEnabled = defaultEnabled,
        order = order,
    )

    /** Convenience constructor for strings.xml @StringRes IDs. */
    constructor(
        id: String,
        @StringRes displayNameRes: Int,
        @StringRes descriptionRes: Int,
        version: String = "0.1.0",
        iconEmoji: String = "🧩",
        defaultEnabled: Boolean = true,
        order: Int = 100,
    ) : this(
        id = id,
        displayName = PluginText.Resource(displayNameRes),
        description = PluginText.Resource(descriptionRes),
        version = version,
        iconEmoji = iconEmoji,
        defaultEnabled = defaultEnabled,
        order = order,
    )
}

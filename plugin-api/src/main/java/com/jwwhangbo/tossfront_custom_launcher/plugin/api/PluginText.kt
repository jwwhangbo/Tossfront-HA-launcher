package com.jwwhangbo.tossfront_custom_launcher.plugin.api

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.res.stringResource

/**
 * Supports either raw Kotlin strings (quick prototyping) or Android [@StringRes] IDs from strings.xml.
 */
@Immutable
sealed interface PluginText {
    data class Raw(val value: String) : PluginText

    data class Resource(
        @param:StringRes val resId: Int,
        val formatArgs: List<Any> = emptyList(),
    ) : PluginText

    companion object {
        fun of(value: String): PluginText = Raw(value)

        fun of(@StringRes resId: Int, vararg args: Any): PluginText = Resource(resId, args.toList())
    }
}

@Composable
fun PluginText.asString(): String = when (this) {
    is PluginText.Raw -> value
    is PluginText.Resource -> if (formatArgs.isEmpty()) {
        stringResource(resId)
    } else {
        stringResource(resId, *formatArgs.toTypedArray())
    }
}

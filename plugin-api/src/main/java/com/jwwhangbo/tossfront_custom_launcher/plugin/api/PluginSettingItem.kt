package com.jwwhangbo.tossfront_custom_launcher.plugin.api

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable

@Immutable
data class SelectOption(
    val value: String,
    val label: PluginText,
) {
    constructor(value: String, label: String) : this(value = value, label = PluginText.Raw(label))

    constructor(value: String, @StringRes labelRes: Int) : this(
        value = value,
        label = PluginText.Resource(labelRes),
    )
}

enum class SingleSelectVariant { Pill, Dropdown }

/**
 * Declarative settings schema items rendered inside the host-owned Plugin Settings subpage.
 */
sealed interface PluginSettingItem {
    val itemKey: String

    data class SectionHeader(
        val id: String,
        val title: PluginText,
    ) : PluginSettingItem {
        override val itemKey: String get() = "header:$id"

        constructor(id: String, title: String) : this(id = id, title = PluginText.Raw(title))

        constructor(id: String, @StringRes titleRes: Int) : this(
            id = id,
            title = PluginText.Resource(titleRes),
        )
    }

    data class Toggle(
        val key: String,
        val title: PluginText,
        val subtitle: PluginText? = null,
        val defaultValue: Boolean = false,
    ) : PluginSettingItem {
        override val itemKey: String get() = "toggle:$key"

        constructor(
            key: String,
            title: String,
            subtitle: String? = null,
            defaultValue: Boolean = false,
        ) : this(
            key = key,
            title = PluginText.Raw(title),
            subtitle = subtitle?.let(PluginText::Raw),
            defaultValue = defaultValue,
        )

        constructor(
            key: String,
            @StringRes titleRes: Int,
            @StringRes subtitleRes: Int? = null,
            defaultValue: Boolean = false,
        ) : this(
            key = key,
            title = PluginText.Resource(titleRes),
            subtitle = subtitleRes?.let { PluginText.Resource(it) },
            defaultValue = defaultValue,
        )
    }

    data class TextInput(
        val key: String,
        val title: PluginText,
        val subtitle: PluginText? = null,
        val placeholder: PluginText = PluginText.Raw(""),
        val defaultValue: String = "",
        val validate: (String) -> String? = { null },
    ) : PluginSettingItem {
        override val itemKey: String get() = "text:$key"

        constructor(
            key: String,
            title: String,
            subtitle: String? = null,
            placeholder: String = "",
            defaultValue: String = "",
            validate: (String) -> String? = { null },
        ) : this(
            key = key,
            title = PluginText.Raw(title),
            subtitle = subtitle?.let(PluginText::Raw),
            placeholder = PluginText.Raw(placeholder),
            defaultValue = defaultValue,
            validate = validate,
        )

        constructor(
            key: String,
            @StringRes titleRes: Int,
            @StringRes subtitleRes: Int? = null,
            @StringRes placeholderRes: Int? = null,
            defaultValue: String = "",
            validate: (String) -> String? = { null },
        ) : this(
            key = key,
            title = PluginText.Resource(titleRes),
            subtitle = subtitleRes?.let { PluginText.Resource(it) },
            placeholder = placeholderRes?.let { PluginText.Resource(it) } ?: PluginText.Raw(""),
            defaultValue = defaultValue,
            validate = validate,
        )
    }

    data class SecretText(
        val key: String,
        val title: PluginText,
        val subtitle: PluginText? = null,
        val placeholder: PluginText = PluginText.Raw(""),
        val validate: (String) -> String? = { null },
    ) : PluginSettingItem {
        override val itemKey: String get() = "secret:$key"

        constructor(
            key: String,
            title: String,
            subtitle: String? = null,
            placeholder: String = "",
            validate: (String) -> String? = { null },
        ) : this(
            key = key,
            title = PluginText.Raw(title),
            subtitle = subtitle?.let(PluginText::Raw),
            placeholder = PluginText.Raw(placeholder),
            validate = validate,
        )

        constructor(
            key: String,
            @StringRes titleRes: Int,
            @StringRes subtitleRes: Int? = null,
            @StringRes placeholderRes: Int? = null,
            validate: (String) -> String? = { null },
        ) : this(
            key = key,
            title = PluginText.Resource(titleRes),
            subtitle = subtitleRes?.let { PluginText.Resource(it) },
            placeholder = placeholderRes?.let { PluginText.Resource(it) } ?: PluginText.Raw(""),
            validate = validate,
        )
    }

    data class SingleSelect(
        val key: String,
        val title: PluginText,
        val subtitle: PluginText? = null,
        val options: List<SelectOption>,
        val defaultValue: String,
        val variant: SingleSelectVariant = SingleSelectVariant.Pill,
    ) : PluginSettingItem {
        override val itemKey: String get() = "select:$key"

        constructor(
            key: String,
            title: String,
            subtitle: String? = null,
            options: List<SelectOption>,
            defaultValue: String,
            variant: SingleSelectVariant = SingleSelectVariant.Pill,
        ) : this(
            key = key,
            title = PluginText.Raw(title),
            subtitle = subtitle?.let(PluginText::Raw),
            options = options,
            defaultValue = defaultValue,
            variant = variant,
        )

        constructor(
            key: String,
            @StringRes titleRes: Int,
            @StringRes subtitleRes: Int? = null,
            options: List<SelectOption>,
            defaultValue: String,
            variant: SingleSelectVariant = SingleSelectVariant.Pill,
        ) : this(
            key = key,
            title = PluginText.Resource(titleRes),
            subtitle = subtitleRes?.let { PluginText.Resource(it) },
            options = options,
            defaultValue = defaultValue,
            variant = variant,
        )
    }

    data class NavigationRow(
        val id: String,
        val title: PluginText,
        val subtitle: PluginText? = null,
        val badgeText: PluginText? = null,
        val destination: String,
    ) : PluginSettingItem {
        override val itemKey: String get() = "nav:$id"

        constructor(
            id: String,
            title: String,
            subtitle: String? = null,
            badgeText: String? = null,
            destination: String,
        ) : this(
            id = id,
            title = PluginText.Raw(title),
            subtitle = subtitle?.let(PluginText::Raw),
            badgeText = badgeText?.let(PluginText::Raw),
            destination = destination,
        )

        constructor(
            id: String,
            @StringRes titleRes: Int,
            @StringRes subtitleRes: Int? = null,
            @StringRes badgeTextRes: Int? = null,
            destination: String,
        ) : this(
            id = id,
            title = PluginText.Resource(titleRes),
            subtitle = subtitleRes?.let { PluginText.Resource(it) },
            badgeText = badgeTextRes?.let { PluginText.Resource(it) },
            destination = destination,
        )
    }

    data class ActionRow(
        val id: String,
        val title: PluginText,
        val subtitle: PluginText? = null,
        val actionLabel: PluginText,
        val onTrigger: suspend () -> Result<String>,
    ) : PluginSettingItem {
        override val itemKey: String get() = "action:$id"

        constructor(
            id: String,
            title: String,
            subtitle: String? = null,
            actionLabel: String,
            onTrigger: suspend () -> Result<String>,
        ) : this(
            id = id,
            title = PluginText.Raw(title),
            subtitle = subtitle?.let(PluginText::Raw),
            actionLabel = PluginText.Raw(actionLabel),
            onTrigger = onTrigger,
        )

        constructor(
            id: String,
            @StringRes titleRes: Int,
            @StringRes subtitleRes: Int? = null,
            @StringRes actionLabelRes: Int,
            onTrigger: suspend () -> Result<String>,
        ) : this(
            id = id,
            title = PluginText.Resource(titleRes),
            subtitle = subtitleRes?.let { PluginText.Resource(it) },
            actionLabel = PluginText.Resource(actionLabelRes),
            onTrigger = onTrigger,
        )
    }

    /**
     * Local calendar date stored as ISO-8601 `YYYY-MM-DD` (or empty string when unset).
     */
    data class Date(
        val key: String,
        val title: PluginText,
        val subtitle: PluginText? = null,
        val placeholder: PluginText = PluginText.Raw(""),
        val defaultValue: String = "",
    ) : PluginSettingItem {
        override val itemKey: String get() = "date:$key"

        constructor(
            key: String,
            title: String,
            subtitle: String? = null,
            placeholder: String = "",
            defaultValue: String = "",
        ) : this(
            key = key,
            title = PluginText.Raw(title),
            subtitle = subtitle?.let(PluginText::Raw),
            placeholder = PluginText.Raw(placeholder),
            defaultValue = defaultValue,
        )

        constructor(
            key: String,
            @StringRes titleRes: Int,
            @StringRes subtitleRes: Int? = null,
            @StringRes placeholderRes: Int? = null,
            defaultValue: String = "",
        ) : this(
            key = key,
            title = PluginText.Resource(titleRes),
            subtitle = subtitleRes?.let { PluginText.Resource(it) },
            placeholder = placeholderRes?.let { PluginText.Resource(it) } ?: PluginText.Raw(""),
            defaultValue = defaultValue,
        )
    }

    /**
     * Local wall-clock time stored as ISO-8601 `HH:mm` (24-hour, or empty string when unset).
     */
    data class Time(
        val key: String,
        val title: PluginText,
        val subtitle: PluginText? = null,
        val placeholder: PluginText = PluginText.Raw(""),
        val defaultValue: String = "",
        val is24Hour: Boolean = true,
    ) : PluginSettingItem {
        override val itemKey: String get() = "time:$key"

        constructor(
            key: String,
            title: String,
            subtitle: String? = null,
            placeholder: String = "",
            defaultValue: String = "",
            is24Hour: Boolean = true,
        ) : this(
            key = key,
            title = PluginText.Raw(title),
            subtitle = subtitle?.let(PluginText::Raw),
            placeholder = PluginText.Raw(placeholder),
            defaultValue = defaultValue,
            is24Hour = is24Hour,
        )

        constructor(
            key: String,
            @StringRes titleRes: Int,
            @StringRes subtitleRes: Int? = null,
            @StringRes placeholderRes: Int? = null,
            defaultValue: String = "",
            is24Hour: Boolean = true,
        ) : this(
            key = key,
            title = PluginText.Resource(titleRes),
            subtitle = subtitleRes?.let { PluginText.Resource(it) },
            placeholder = placeholderRes?.let { PluginText.Resource(it) } ?: PluginText.Raw(""),
            defaultValue = defaultValue,
            is24Hour = is24Hour,
        )
    }

    /**
     * Local date and time stored as ISO-8601 `YYYY-MM-DDTHH:mm` (or empty string when unset).
     */
    data class DateTime(
        val key: String,
        val title: PluginText,
        val subtitle: PluginText? = null,
        val placeholder: PluginText = PluginText.Raw(""),
        val defaultValue: String = "",
        val is24Hour: Boolean = true,
    ) : PluginSettingItem {
        override val itemKey: String get() = "datetime:$key"

        constructor(
            key: String,
            title: String,
            subtitle: String? = null,
            placeholder: String = "",
            defaultValue: String = "",
            is24Hour: Boolean = true,
        ) : this(
            key = key,
            title = PluginText.Raw(title),
            subtitle = subtitle?.let(PluginText::Raw),
            placeholder = PluginText.Raw(placeholder),
            defaultValue = defaultValue,
            is24Hour = is24Hour,
        )

        constructor(
            key: String,
            @StringRes titleRes: Int,
            @StringRes subtitleRes: Int? = null,
            @StringRes placeholderRes: Int? = null,
            defaultValue: String = "",
            is24Hour: Boolean = true,
        ) : this(
            key = key,
            title = PluginText.Resource(titleRes),
            subtitle = subtitleRes?.let { PluginText.Resource(it) },
            placeholder = placeholderRes?.let { PluginText.Resource(it) } ?: PluginText.Raw(""),
            defaultValue = defaultValue,
            is24Hour = is24Hour,
        )
    }
}

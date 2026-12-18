package com.jwwhangbo.tossfront_custom_launcher.ui.navigation

import androidx.annotation.StringRes
import com.jwwhangbo.tossfront_custom_launcher.R
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsIconAsset
import kotlinx.serialization.Serializable

/**
 * Type-safe navigation destinations for [LauncherApp].
 */
sealed interface AppRoute {
    @Serializable
    data object Home : AppRoute

    @Serializable
    data object Automation : AppRoute

    @Serializable
    data object Settings : AppRoute

    @Serializable
    data class LightDetail(val entityId: String) : AppRoute

    @Serializable
    data class EntityEdit(val entityId: String) : AppRoute

    @Serializable
    data object PinEntities : AppRoute

    @Serializable
    data object DiscoverySettings : AppRoute

    @Serializable
    data object SavedServers : AppRoute

    @Serializable
    data class PluginSettings(val pluginId: String) : AppRoute

    @Serializable
    data class PluginScreen(val pluginId: String, val destination: String = "") : AppRoute
}

/**
 * Top-level bottom navigation tabs.
 */
enum class MainTab(
    val route: AppRoute,
    @param:StringRes val labelRes: Int,
    val icon: TdsIconAsset,
) {
    Home(route = AppRoute.Home, labelRes = R.string.tab_home, icon = TdsIconAsset.Home),
    Automation(route = AppRoute.Automation, labelRes = R.string.tab_automation, icon = TdsIconAsset.Bolt),
    Settings(route = AppRoute.Settings, labelRes = R.string.tab_settings, icon = TdsIconAsset.Settings),
}

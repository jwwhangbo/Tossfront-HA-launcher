package com.jwwhangbo.tossfront_custom_launcher.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.jwwhangbo.tossfront_custom_launcher.R
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TossFrontScreenPreview
import com.jwwhangbo.tossfront_custom_launcher.ui.model.FakeLauncherStateHolder
import com.jwwhangbo.tossfront_custom_launcher.ui.model.rememberFakeLauncherStateHolder
import com.jwwhangbo.tossfront_custom_launcher.ui.screens.automation.AutomationScreen
import com.jwwhangbo.tossfront_custom_launcher.ui.screens.discovery.DiscoverySettingsScreen
import com.jwwhangbo.tossfront_custom_launcher.ui.screens.home.HomeScreen
import com.jwwhangbo.tossfront_custom_launcher.ui.screens.home.HomeUiState
import com.jwwhangbo.tossfront_custom_launcher.ui.screens.light.LightDetailScreen
import com.jwwhangbo.tossfront_custom_launcher.ui.screens.light.LightEditScreen
import com.jwwhangbo.tossfront_custom_launcher.ui.screens.pin.PinEntitiesScreen
import com.jwwhangbo.tossfront_custom_launcher.ui.screens.settings.HaLoginBottomSheet
import com.jwwhangbo.tossfront_custom_launcher.ui.screens.settings.SettingsScreen
import com.jwwhangbo.tossfront_custom_launcher.ui.screens.settings.SettingsUiState
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme

private const val TAB_FADE_MS = 150
private const val PAGE_SLIDE_MS = 200

/**
 * Root navigation container for the launcher.
 * Displays the persistent [LauncherTopBar] and [LauncherBottomBar] on top-level tabs,
 * and hides them on pushed full-screen destinations.
 */
@Composable
fun LauncherApp(
    modifier: Modifier = Modifier,
    stateHolder: FakeLauncherStateHolder = rememberFakeLauncherStateHolder(),
    navController: NavHostController = rememberNavController(),
    onOpenSystemSettings: () -> Unit = {},
    applySystemBarPadding: Boolean = true,
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentTab = backStackEntry?.destination.toMainTabOrNull()
    var showHaLoginSheet by rememberSaveable { mutableStateOf(false) }

    val topBarState = LauncherTopBarState(
        timeText = stringResource(R.string.top_bar_sample_time),
        dateText = stringResource(R.string.top_bar_sample_date),
        haStatus = if (stateHolder.serverSummary.isConnected) {
            TopBarHaStatus.Connected
        } else {
            TopBarHaStatus.Disconnected
        },
        indoorTemperatureText = stringResource(R.string.top_bar_sample_temperature),
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TdsTheme.colors.canvas),
    ) {
        if (currentTab != null) {
            LauncherTopBar(
                state = topBarState,
                onHaStatusClick = { navController.navigateToTab(MainTab.Settings) },
                modifier = if (applySystemBarPadding) Modifier.statusBarsPadding() else Modifier,
            )
        }

        Box(modifier = Modifier.weight(1f)) {
            NavHost(
                navController = navController,
                startDestination = AppRoute.Home,
                modifier = Modifier.fillMaxSize(),
                enterTransition = { fadeIn(animationSpec = tween(TAB_FADE_MS)) },
                exitTransition = { fadeOut(animationSpec = tween(TAB_FADE_MS)) },
                popEnterTransition = { fadeIn(animationSpec = tween(TAB_FADE_MS)) },
                popExitTransition = { fadeOut(animationSpec = tween(TAB_FADE_MS)) },
            ) {
                composable<AppRoute.Home> {
                    HomeScreen(
                        state = HomeUiState(
                            isHaConnected = stateHolder.serverSummary.isConnected,
                            pinnedEntities = stateHolder.pinnedLights,
                        ),
                        onEntityClick = { entityId ->
                            navController.navigate(AppRoute.LightDetail(entityId))
                        },
                        onToggleEntityPower = { entityId ->
                            stateHolder.toggleEntityPower(entityId)
                        },
                        onOpenPinEntities = {
                            navController.navigate(AppRoute.PinEntities)
                        },
                        onConnectFromSettings = {
                            navController.navigateToTab(MainTab.Settings)
                            showHaLoginSheet = true
                        },
                    )
                }

                composable<AppRoute.Automation> {
                    AutomationScreen()
                }

                composable<AppRoute.Settings> {
                    SettingsScreen(
                        state = SettingsUiState(
                            server = stateHolder.serverSummary,
                            pinnedCount = stateHolder.pinnedLights.size,
                            discoveredCount = stateHolder.discoveredEntities.size,
                            discoveryRuleCount = stateHolder.discoveryRules.ruleCount,
                            themePreference = stateHolder.themePreference,
                        ),
                        onOpenHaLogin = { showHaLoginSheet = true },
                        onOpenPinEntities = {
                            navController.navigate(AppRoute.PinEntities)
                        },
                        onOpenDiscoverySettings = {
                            navController.navigate(AppRoute.DiscoverySettings)
                        },
                        onCycleTheme = { stateHolder.cycleThemePreference() },
                        onOpenSystemSettings = onOpenSystemSettings,
                    )
                }

                composable<AppRoute.LightDetail>(
                    enterTransition = {
                        slideIntoContainer(
                            towards = AnimatedContentTransitionScope.SlideDirection.Start,
                            animationSpec = tween(PAGE_SLIDE_MS),
                        ) + fadeIn(animationSpec = tween(PAGE_SLIDE_MS))
                    },
                    exitTransition = {
                        fadeOut(animationSpec = tween(PAGE_SLIDE_MS))
                    },
                    popEnterTransition = {
                        fadeIn(animationSpec = tween(PAGE_SLIDE_MS))
                    },
                    popExitTransition = {
                        slideOutOfContainer(
                            towards = AnimatedContentTransitionScope.SlideDirection.End,
                            animationSpec = tween(PAGE_SLIDE_MS),
                        ) + fadeOut(animationSpec = tween(PAGE_SLIDE_MS))
                    },
                ) { backStack ->
                    val route = backStack.toRoute<AppRoute.LightDetail>()
                    val light = stateHolder.findEntity(route.entityId)
                    if (light != null) {
                        LightDetailScreen(
                            light = light,
                            onBackClick = { navController.popBackStack() },
                            onEditClick = { navController.navigate(AppRoute.LightEdit(light.entityId)) },
                            onTogglePower = { stateHolder.toggleEntityPower(light.entityId) },
                            onBrightnessChange = { stateHolder.updateLightBrightness(light.entityId, it) },
                            onKelvinChange = { stateHolder.updateLightKelvin(light.entityId, it) },
                            onMoodColorSelect = { stateHolder.updateLightMoodColor(light.entityId, it) },
                            applySystemBarPadding = applySystemBarPadding,
                        )
                    }
                }

                composable<AppRoute.LightEdit>(
                    enterTransition = {
                        slideIntoContainer(
                            towards = AnimatedContentTransitionScope.SlideDirection.Start,
                            animationSpec = tween(PAGE_SLIDE_MS),
                        ) + fadeIn(animationSpec = tween(PAGE_SLIDE_MS))
                    },
                    popExitTransition = {
                        slideOutOfContainer(
                            towards = AnimatedContentTransitionScope.SlideDirection.End,
                            animationSpec = tween(PAGE_SLIDE_MS),
                        ) + fadeOut(animationSpec = tween(PAGE_SLIDE_MS))
                    },
                ) { backStack ->
                    val route = backStack.toRoute<AppRoute.LightEdit>()
                    val light = stateHolder.findEntity(route.entityId)
                    if (light != null) {
                        LightEditScreen(
                            light = light,
                            onBackClick = { navController.popBackStack() },
                            onSaveClick = { name, area ->
                                stateHolder.updateEntityMetadata(light.entityId, name, area)
                                navController.popBackStack()
                            },
                            applySystemBarPadding = applySystemBarPadding,
                        )
                    }
                }

                composable<AppRoute.PinEntities>(
                    enterTransition = {
                        slideIntoContainer(
                            towards = AnimatedContentTransitionScope.SlideDirection.Start,
                            animationSpec = tween(PAGE_SLIDE_MS),
                        ) + fadeIn(animationSpec = tween(PAGE_SLIDE_MS))
                    },
                    popExitTransition = {
                        slideOutOfContainer(
                            towards = AnimatedContentTransitionScope.SlideDirection.End,
                            animationSpec = tween(PAGE_SLIDE_MS),
                        ) + fadeOut(animationSpec = tween(PAGE_SLIDE_MS))
                    },
                ) {
                    PinEntitiesScreen(
                        discoveredEntities = stateHolder.discoveredEntities,
                        onBackClick = { navController.popBackStack() },
                        onApplyPinned = { pinnedIds ->
                            stateHolder.applyPinnedEntityIds(pinnedIds)
                            navController.popBackStack()
                            navController.navigateToTab(MainTab.Home)
                        },
                        applySystemBarPadding = applySystemBarPadding,
                    )
                }

                composable<AppRoute.DiscoverySettings>(
                    enterTransition = {
                        slideIntoContainer(
                            towards = AnimatedContentTransitionScope.SlideDirection.Start,
                            animationSpec = tween(PAGE_SLIDE_MS),
                        ) + fadeIn(animationSpec = tween(PAGE_SLIDE_MS))
                    },
                    popExitTransition = {
                        slideOutOfContainer(
                            towards = AnimatedContentTransitionScope.SlideDirection.End,
                            animationSpec = tween(PAGE_SLIDE_MS),
                        ) + fadeOut(animationSpec = tween(PAGE_SLIDE_MS))
                    },
                ) {
                    DiscoverySettingsScreen(
                        initialRules = stateHolder.discoveryRules,
                        allEntities = stateHolder.entities,
                        onBackClick = { navController.popBackStack() },
                        onSaveRules = { whitelist, blacklist ->
                            stateHolder.saveDiscoveryRules(whitelist, blacklist)
                            navController.popBackStack()
                        },
                        applySystemBarPadding = applySystemBarPadding,
                    )
                }
            }
        }

        if (currentTab != null) {
            LauncherBottomBar(
                selectedTab = currentTab,
                onSelectTab = { tab -> navController.navigateToTab(tab) },
                applySystemNavBarPadding = applySystemBarPadding,
            )
        }
    }

    if (showHaLoginSheet) {
        HaLoginBottomSheet(
            initialServerUrl = stateHolder.serverSummary.serverUrl,
            onDismiss = { showHaLoginSheet = false },
            onCompleteLogin = { serverUrl ->
                stateHolder.completeMockLogin(serverUrl)
                showHaLoginSheet = false
                navController.navigateToTab(MainTab.Home)
            },
        )
    }
}

private fun NavDestination?.toMainTabOrNull(): MainTab? = when {
    this == null -> MainTab.Home
    hasRoute<AppRoute.Home>() -> MainTab.Home
    hasRoute<AppRoute.Automation>() -> MainTab.Automation
    hasRoute<AppRoute.Settings>() -> MainTab.Settings
    else -> null
}

/**
 * Navigates to a top-level [MainTab] preserving and restoring each tab's state.
 */
fun NavHostController.navigateToTab(tab: MainTab) {
    navigate(tab.route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

@TossFrontScreenPreview
@Composable
private fun LauncherAppConnectedPreview() {
    TdsTheme {
        val stateHolder = remember { FakeLauncherStateHolder(initialConnected = true) }
        LauncherApp(
            stateHolder = stateHolder,
            applySystemBarPadding = false,
        )
    }
}

@TossFrontScreenPreview
@Composable
private fun LauncherAppDisconnectedPreview() {
    TdsTheme {
        val stateHolder = remember { FakeLauncherStateHolder(initialConnected = false) }
        LauncherApp(
            stateHolder = stateHolder,
            applySystemBarPadding = false,
        )
    }
}

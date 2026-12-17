package com.jwwhangbo.tossfront_custom_launcher.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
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
    topBarState: LauncherTopBarState = LauncherTopBarState(
        timeText = stringResource(R.string.top_bar_sample_time),
        dateText = stringResource(R.string.top_bar_sample_date),
        haStatus = TopBarHaStatus.Connected,
        indoorTemperatureText = stringResource(R.string.top_bar_sample_temperature),
    ),
    navController: NavHostController = rememberNavController(),
    applySystemBarPadding: Boolean = true,
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentTab = backStackEntry?.destination.toMainTabOrNull()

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
                    PlaceholderRouteScreen(
                        title = stringResource(R.string.tab_home),
                    )
                }

                composable<AppRoute.Automation> {
                    PlaceholderRouteScreen(
                        title = stringResource(R.string.tab_automation),
                    )
                }

                composable<AppRoute.Settings> {
                    PlaceholderRouteScreen(
                        title = stringResource(R.string.tab_settings),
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
                    PlaceholderRouteScreen(
                        title = "${stringResource(R.string.route_title_light_detail)} (${route.entityId})",
                    )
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
                    PlaceholderRouteScreen(
                        title = "${stringResource(R.string.route_title_light_edit)} (${route.entityId})",
                    )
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
                    PlaceholderRouteScreen(
                        title = stringResource(R.string.route_title_pin_entities),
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
                    PlaceholderRouteScreen(
                        title = stringResource(R.string.route_title_discovery_settings),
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

@Composable
private fun PlaceholderRouteScreen(
    title: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TdsTheme.colors.canvas)
            .padding(TdsTheme.spacing.s4),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.placeholder_route_title, title),
            style = TdsTheme.typography.t3,
            color = TdsTheme.colors.inkPrimary,
        )
        Text(
            text = stringResource(R.string.placeholder_route_subtitle),
            style = TdsTheme.typography.t7,
            color = TdsTheme.colors.inkMuted,
            modifier = Modifier.padding(top = TdsTheme.spacing.s2),
        )
    }
}

@TossFrontScreenPreview
@Composable
private fun LauncherAppShellConnectedPreview() {
    TdsTheme {
        LauncherApp(
            topBarState = LauncherTopBarState(
                timeText = "12:15",
                dateText = "12월 17일 (목)",
                haStatus = TopBarHaStatus.Connected,
                indoorTemperatureText = "22.4°C",
            ),
            applySystemBarPadding = false,
        )
    }
}

@TossFrontScreenPreview
@Composable
private fun LauncherAppShellDisconnectedPreview() {
    TdsTheme {
        LauncherApp(
            topBarState = LauncherTopBarState(
                timeText = "12:15",
                dateText = "12월 17일 (목)",
                haStatus = TopBarHaStatus.Disconnected,
                indoorTemperatureText = null,
            ),
            applySystemBarPadding = false,
        )
    }
}

package com.jwwhangbo.tossfront_custom_launcher.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.jwwhangbo.tossfront_custom_launcher.R
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme

private const val TAB_FADE_MS = 150
private const val PAGE_SLIDE_MS = 200

/**
 * Root navigation container for the launcher.
 * Top bar and bottom navigation bar will be added around [NavHost] in Phase B.
 */
@Composable
fun LauncherApp(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    NavHost(
        navController = navController,
        startDestination = AppRoute.Home,
        modifier = modifier
            .fillMaxSize()
            .background(TdsTheme.colors.canvas)
            .safeDrawingPadding(),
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
        ) { backStackEntry ->
            val route = backStackEntry.toRoute<AppRoute.LightDetail>()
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
        ) { backStackEntry ->
            val route = backStackEntry.toRoute<AppRoute.LightEdit>()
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

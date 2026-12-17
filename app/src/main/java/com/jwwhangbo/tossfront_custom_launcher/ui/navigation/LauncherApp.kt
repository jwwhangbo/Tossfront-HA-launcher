package com.jwwhangbo.tossfront_custom_launcher.ui.navigation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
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
import com.jwwhangbo.tossfront_custom_launcher.ha.model.ConnectionState
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TossFrontScreenPreview
import com.jwwhangbo.tossfront_custom_launcher.ui.model.FakeLauncherStateHolder
import com.jwwhangbo.tossfront_custom_launcher.ui.model.LauncherStateHolder
import com.jwwhangbo.tossfront_custom_launcher.ui.model.UiEntityDomain
import com.jwwhangbo.tossfront_custom_launcher.ui.model.rememberFakeLauncherStateHolder
import com.jwwhangbo.tossfront_custom_launcher.ui.screens.automation.AutomationScreen
import com.jwwhangbo.tossfront_custom_launcher.ui.screens.discovery.DiscoverySettingsScreen
import com.jwwhangbo.tossfront_custom_launcher.ui.screens.edit.EntityEditScreen
import com.jwwhangbo.tossfront_custom_launcher.ui.screens.home.HomeScreen
import com.jwwhangbo.tossfront_custom_launcher.ui.screens.home.HomeUiState
import com.jwwhangbo.tossfront_custom_launcher.ui.screens.light.LightDetailScreen
import com.jwwhangbo.tossfront_custom_launcher.ui.screens.pin.PinEntitiesScreen
import com.jwwhangbo.tossfront_custom_launcher.ui.screens.settings.HaLoginBottomSheet
import com.jwwhangbo.tossfront_custom_launcher.ui.screens.settings.SavedServersScreen
import com.jwwhangbo.tossfront_custom_launcher.ui.screens.settings.SettingsScreen
import com.jwwhangbo.tossfront_custom_launcher.ui.screens.settings.SettingsUiState
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val TAB_FADE_MS = 150
private const val PAGE_SLIDE_MS = 200
private val TOP_BAR_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.KOREAN)
private val TOP_BAR_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("M월 d일 (E)", Locale.KOREAN)

/**
 * Root navigation container for the launcher.
 * Displays the persistent [LauncherTopBar] and [LauncherBottomBar] on top-level tabs,
 * and hides them on pushed full-screen destinations.
 */
@Composable
fun LauncherApp(
    modifier: Modifier = Modifier,
    stateHolder: LauncherStateHolder = rememberFakeLauncherStateHolder(),
    navController: NavHostController = rememberNavController(),
    onOpenSystemSettings: () -> Unit = {},
    applySystemBarPadding: Boolean = true,
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentTab = backStackEntry?.destination.toMainTabOrNull()
    var showHaLoginSheet by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(stateHolder) {
        stateHolder.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val topBarHaStatus = when (stateHolder.connectionState) {
        is ConnectionState.Connected -> TopBarHaStatus.Connected
        is ConnectionState.Connecting,
        is ConnectionState.Authenticating,
        is ConnectionState.Reconnecting -> TopBarHaStatus.Connecting
        is ConnectionState.AuthFailed -> TopBarHaStatus.AuthFailed
        ConnectionState.Disconnected -> TopBarHaStatus.Disconnected
    }

    val (timeText, dateText) = rememberSystemClockTexts()

    val topBarState = LauncherTopBarState(
        timeText = timeText,
        dateText = dateText,
        haStatus = topBarHaStatus,
        indoorTemperatureText = stringResource(R.string.top_bar_sample_temperature),
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(TdsTheme.colors.canvas),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (currentTab != null) {
                LauncherTopBar(
                    state = topBarState,
                    onHaStatusClick = {
                        navController.navigateToTab(MainTab.Settings)
                        if (stateHolder.connectionState is ConnectionState.AuthFailed) {
                            showHaLoginSheet = true
                        }
                    },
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
                                connectionState = stateHolder.connectionState,
                                pinnedEntities = stateHolder.pinnedEntities,
                            ),
                            onEntityClick = { entityId ->
                                val clicked = stateHolder.pinnedEntities.find { it.entityId == entityId }
                                if (clicked?.domain == UiEntityDomain.Weather) {
                                    stateHolder.refreshWeather(entityId)
                                } else {
                                    navController.navigate(AppRoute.LightDetail(entityId))
                                }
                            },
                            onWeatherEditClick = { entityId ->
                                navController.navigate(AppRoute.EntityEdit(entityId))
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
                                connectionState = stateHolder.connectionState,
                                activeServer = stateHolder.activeServer,
                                savedServerCount = stateHolder.savedServerProfiles.size,
                                pinnedCount = stateHolder.pinnedEntityIds.size,
                                discoveredCount = stateHolder.discoveredEntities.size,
                                discoveryRuleCount = stateHolder.discoveryRules.ruleCount,
                                themePreference = stateHolder.themePreference,
                            ),
                            onStartDiscovery = { stateHolder.startDiscovery() },
                            onStopDiscovery = { stateHolder.stopDiscovery() },
                            onOpenHaLogin = { showHaLoginSheet = true },
                            onSignOut = { stateHolder.signOut() },
                            onOpenSavedServers = {
                                navController.navigate(AppRoute.SavedServers)
                            },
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
                        val initialLight = remember(route.entityId) {
                            stateHolder.pinnedEntities.find { it.entityId == route.entityId }
                        }
                        val light by remember(stateHolder, route.entityId) {
                            stateHolder.observeLightEntity(route.entityId)
                        }.collectAsState(initial = initialLight)

                        val currentLight = light
                        if (currentLight != null) {
                            LightDetailScreen(
                                light = currentLight,
                                onBackClick = { navController.popBackStack() },
                                onEditClick = { navController.navigate(AppRoute.EntityEdit(currentLight.entityId)) },
                                onTurnOn = { stateHolder.turnOnLight(currentLight.entityId) },
                                onTurnOff = { stateHolder.turnOffLight(currentLight.entityId) },
                                onBrightnessChange = { stateHolder.setLightBrightness(currentLight.entityId, it) },
                                onKelvinChange = { stateHolder.setLightColorTemperature(currentLight.entityId, it) },
                                onRgbColorSelect = { r, g, b ->
                                    stateHolder.setLightRgbColor(currentLight.entityId, r, g, b)
                                },
                                onHsColorChange = { hue, sat ->
                                    stateHolder.setLightHsColor(currentLight.entityId, hue, sat)
                                },
                                applySystemBarPadding = applySystemBarPadding,
                            )
                        }
                    }

                    composable<AppRoute.EntityEdit>(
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
                        val route = backStack.toRoute<AppRoute.EntityEdit>()
                        val initialEntity = remember(route.entityId) {
                            stateHolder.pinnedEntities.find { it.entityId == route.entityId }
                                ?: stateHolder.discoveredEntities.find { it.entityId == route.entityId }
                        }
                        val entity by remember(stateHolder, route.entityId) {
                            stateHolder.observeEntity(route.entityId)
                        }.collectAsState(initial = initialEntity)

                        val currentEntity = entity
                        if (currentEntity != null) {
                            EntityEditScreen(
                                entity = currentEntity,
                                knownAreas = stateHolder.knownAreas,
                                onBackClick = { navController.popBackStack() },
                                onSaveClick = { name, area ->
                                    stateHolder.updateEntityMetadata(currentEntity.entityId, name, area)
                                    navController.popBackStack()
                                },
                                onResetFromServer = {
                                    stateHolder.reimportEntityMetadataFromServer(currentEntity.entityId)
                                },
                                onTogglePin = { shouldPin ->
                                    if (shouldPin) {
                                        stateHolder.pinEntity(currentEntity.entityId)
                                    } else {
                                        stateHolder.unpinEntity(currentEntity.entityId)
                                    }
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
                            pinnedEntityIds = stateHolder.pinnedEntityIds,
                            knownAreas = stateHolder.knownAreas,
                            isLoading = stateHolder.isLoadingDiscovered,
                            errorMessage = stateHolder.discoveredError,
                            onRefresh = { stateHolder.refreshDiscoveredEntities() },
                            onBackClick = { navController.popBackStack() },
                            onApplyPinned = { orderedPinnedIds ->
                                stateHolder.applyPinnedEntityIds(orderedPinnedIds)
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
                            allEntities = stateHolder.discoveredEntities,
                            onLoadFilterLists = { stateHolder.loadDiscoveryFilterLists() },
                            onRefreshEntities = { stateHolder.refreshDiscoveredEntities() },
                            onBackClick = { navController.popBackStack() },
                            onSaveRules = { whitelist, blacklist ->
                                stateHolder.saveDiscoveryRules(whitelist, blacklist)
                            },
                            onSaveSuccess = { navController.popBackStack() },
                            applySystemBarPadding = applySystemBarPadding,
                        )
                    }

                    composable<AppRoute.SavedServers>(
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
                        SavedServersScreen(
                            profiles = stateHolder.savedServerProfiles,
                            hasActiveServer = stateHolder.activeServer != null ||
                                stateHolder.connectionState is ConnectionState.Connected,
                            onBackClick = { navController.popBackStack() },
                            onPurgeServerProfile = { serverId -> stateHolder.purgeServerProfile(serverId) },
                            onClearAllData = { stateHolder.clearAllData() },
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

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .then(if (applySystemBarPadding) Modifier.navigationBarsPadding() else Modifier)
                .padding(bottom = if (currentTab != null) 84.dp else 16.dp, start = 16.dp, end = 16.dp),
        )
    }

    if (showHaLoginSheet) {
        HaLoginBottomSheet(
            initialServerUrl = stateHolder.activeServer?.baseUrl ?: stateHolder.serverSummary.serverUrl,
            discoveryState = stateHolder.discoveryState,
            autoStartDiscovery = stateHolder.activeServer == null ||
                stateHolder.connectionState is ConnectionState.Disconnected,
            onStartDiscovery = { stateHolder.startDiscovery() },
            onStopDiscovery = { stateHolder.stopDiscovery() },
            onStartOAuthSignIn = { url, mdnsUuid, initialName ->
                stateHolder.startOAuthSignIn(url, mdnsUuid, initialName)
            },
            onAwaitOAuthCompletion = { stateHolder.awaitOAuthCompletion() },
            onCompleteOAuthFromCallbackUri = { uri -> stateHolder.completeOAuthFromCallbackUri(uri) },
            onCancelOAuthSignIn = { stateHolder.cancelOAuthSignIn() },
            onDismiss = { showHaLoginSheet = false },
            onLoginSuccess = {
                showHaLoginSheet = false
                navController.navigateToTab(MainTab.Home)
            },
        )
    }
}

@Composable
private fun rememberSystemClockTexts(): Pair<String, String> {
    if (LocalInspectionMode.current) {
        return stringResource(R.string.top_bar_sample_time) to stringResource(R.string.top_bar_sample_date)
    }

    val context = LocalContext.current
    var now by remember { mutableStateOf(ZonedDateTime.now()) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                now = ZonedDateTime.now()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        now = ZonedDateTime.now()
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    return remember(now) {
        now.format(TOP_BAR_TIME_FORMATTER) to now.format(TOP_BAR_DATE_FORMATTER)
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

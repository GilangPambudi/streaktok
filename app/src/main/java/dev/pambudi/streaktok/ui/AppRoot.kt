package dev.pambudi.streaktok.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp
import dev.pambudi.streaktok.data.NavStyle
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import dev.pambudi.streaktok.data.MainTab
import kotlin.math.roundToInt
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.pambudi.streaktok.R
import dev.pambudi.streaktok.data.AppStore
import dev.pambudi.streaktok.ui.screens.ChatsScreen
import dev.pambudi.streaktok.ui.screens.HistoryScreen
import dev.pambudi.streaktok.ui.screens.HomeScreen
import dev.pambudi.streaktok.ui.screens.BrowserScreen
import dev.pambudi.streaktok.ui.screens.LogScreen
import dev.pambudi.streaktok.ui.screens.LoginScreen
import dev.pambudi.streaktok.ui.screens.OnboardingScreen
import dev.pambudi.streaktok.ui.screens.SettingsScreen

object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val CHATS = "chats"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val LOGIN = "login"
    const val LOG = "log"
    const val BROWSER = "browser"
}

@Composable
fun AppRoot() {
    val nav = rememberNavController()
    val settings by AppStore.settings.collectAsStateWithLifecycle()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val currentTab = MainTab.entries.firstOrNull { it.spec().route == route }
    val showBar = currentTab != null
    // Decided once: changing a NavHost's start destination later would rebuild the graph.
    val start = remember { if (settings.onboardingDone) Routes.HOME else Routes.ONBOARDING }

    val goTab: (String) -> Unit = { target ->
        nav.navigate(target) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // Hide while scrolling down, show again when scrolling up (Rivy's auto-hide).
    var navHidden by remember { mutableStateOf(false) }
    val autoHide by rememberUpdatedState(settings.navAutoHide)
    val hideOnScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (autoHide) {
                    if (available.y < -HIDE_SCROLL_THRESHOLD) navHidden = true
                    if (available.y > HIDE_SCROLL_THRESHOLD) navHidden = false
                }
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(route) { navHidden = false }
    val hide by animateFloatAsState(
        targetValue = if (!showBar || (settings.navAutoHide && navHidden)) 1f else 0f,
        label = "nav_hide",
    )
    var barHeight by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        CompositionLocalProvider(
            LocalNavBarSpace provides if (showBar && settings.navStyle != NavStyle.CLASSIC) with(density) { barHeight.toDp() } else 0.dp,
        ) {
        NavHost(
            navController = nav,
            startDestination = start,
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(hideOnScroll)
                // Classic bar: content stops above it. Pill: content runs behind it, as in Rivy.
                .padding(
                    bottom = if (settings.navStyle == NavStyle.CLASSIC) with(density) { (barHeight * (1f - hide)).toDp() } else 0.dp,
                ),
            enterTransition = { fadeIn() },
            exitTransition = { fadeOut() },
        ) {
            composable(Routes.ONBOARDING) {
                OnboardingScreen(
                    onLogin = { nav.navigate(Routes.LOGIN) },
                    onDone = {
                        nav.navigate(Routes.HOME) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
                    },
                )
            }
            composable(Routes.HOME) {
                HomeScreen(
                    onLogin = { nav.navigate(Routes.LOGIN) },
                    onOpenChats = { goTab(Routes.CHATS) },
                    onOpenSettings = { goTab(Routes.SETTINGS) },
                )
            }
            composable(Routes.CHATS) { ChatsScreen() }
            composable(Routes.HISTORY) { HistoryScreen() }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onLogin = { nav.navigate(Routes.LOGIN) },
                    onOpenLog = { nav.navigate(Routes.LOG) },
                )
            }
            composable(Routes.LOGIN) { LoginScreen(onClose = { nav.popBackStack() }) }
            composable(Routes.LOG) { LogScreen(onBack = { nav.popBackStack() }, onOpenBrowser = { nav.navigate(Routes.BROWSER) }) }
            composable(Routes.BROWSER) { BrowserScreen(onClose = { nav.popBackStack() }) }
        }
        }
        if (showBar) {
            MainNavBar(
                style = settings.navStyle,
                tabs = settings.tabOrder,
                current = currentTab,
                onSelect = { goTab(it.spec().route) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .onSizeChanged { barHeight = it.height }
                    .offset { IntOffset(0, (barHeight * hide).roundToInt()) },
            )
        }
    }
}

private const val HIDE_SCROLL_THRESHOLD = 6f

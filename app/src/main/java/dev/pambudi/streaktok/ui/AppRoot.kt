package dev.pambudi.streaktok.ui

import androidx.annotation.StringRes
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
}

private data class Tab(val route: String, @StringRes val label: Int, val selected: ImageVector, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, R.string.tab_home, Icons.Filled.LocalFireDepartment, Icons.Outlined.LocalFireDepartment),
    Tab(Routes.CHATS, R.string.tab_chats, Icons.Filled.Forum, Icons.Outlined.Forum),
    Tab(Routes.HISTORY, R.string.tab_history, Icons.Filled.History, Icons.Outlined.History),
    Tab(Routes.SETTINGS, R.string.tab_settings, Icons.Filled.Settings, Icons.Outlined.Settings),
)

@Composable
fun AppRoot() {
    val nav = rememberNavController()
    val settings by AppStore.settings.collectAsStateWithLifecycle()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val showBar = tabs.any { it.route == route }
    // Decided once: changing a NavHost's start destination later would rebuild the graph.
    val start = remember { if (settings.onboardingDone) Routes.HOME else Routes.ONBOARDING }

    val goTab: (String) -> Unit = { target ->
        nav.navigate(target) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (showBar) {
                NavigationBar {
                    tabs.forEach { tab ->
                        val selected = route == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { goTab(tab.route) },
                            icon = { Icon(if (selected) tab.selected else tab.icon, null) },
                            label = { Text(stringResource(tab.label)) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = start,
            modifier = Modifier.padding(bottom = padding.calculateBottomPadding()),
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
            composable(Routes.LOG) { LogScreen(onBack = { nav.popBackStack() }) }
        }
    }
}

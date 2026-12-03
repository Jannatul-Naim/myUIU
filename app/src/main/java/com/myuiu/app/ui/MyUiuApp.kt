package com.myuiu.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.myuiu.app.data.Portal
import com.myuiu.app.ui.home.HomeScreen
import com.myuiu.app.ui.portal.PortalScreen
import com.myuiu.app.ui.settings.SettingsScreen
import com.myuiu.app.ui.tools.CgpaCalculatorScreen
import com.myuiu.app.ui.tools.GradeScaleScreen
import com.myuiu.app.ui.tools.TargetCgpaScreen
import com.myuiu.app.ui.tools.ToolsScreen

object Routes {
    const val HOME = "home"
    const val TOOLS = "tools"
    const val SETTINGS = "settings"
    const val PORTAL = "portal/{id}"
    const val CGPA = "tools/cgpa"
    const val TARGET = "tools/target"
    const val GRADE_SCALE = "tools/grades"

    fun portal(portal: Portal) = "portal/${portal.id}"
}

private data class TopLevel(val route: String, val label: String, val icon: ImageVector)

private val topLevel = listOf(
    TopLevel(Routes.HOME, "Home", Icons.Filled.Home),
    TopLevel(Routes.TOOLS, "Tools", Icons.Filled.Calculate),
    TopLevel(Routes.SETTINGS, "Settings", Icons.Filled.Settings),
)

@Composable
fun MyUiuApp() {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBottomBar = topLevel.any { it.route == currentRoute }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    topLevel.forEach { item ->
                        NavigationBarItem(
                            selected = currentRoute == item.route,
                            onClick = { nav.switchTab(item.route) },
                            icon = { Icon(item.icon, contentDescription = null) },
                            label = { Text(item.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(bottom = padding.calculateBottomPadding()),
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    onOpenPortal = { nav.navigate(Routes.portal(it)) },
                    onOpenTool = { nav.navigate(it) },
                )
            }
            composable(Routes.TOOLS) { ToolsScreen(onOpenTool = { nav.navigate(it) }) }
            composable(Routes.SETTINGS) { SettingsScreen() }
            composable(Routes.PORTAL) { entry ->
                val portal = Portal.fromId(entry.arguments?.getString("id")) ?: Portal.UCAM
                PortalScreen(portal = portal, onBack = { nav.popBackStack() })
            }
            composable(Routes.CGPA) { CgpaCalculatorScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.TARGET) { TargetCgpaScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.GRADE_SCALE) { GradeScaleScreen(onBack = { nav.popBackStack() }) }
        }
    }
}

private fun NavHostController.switchTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

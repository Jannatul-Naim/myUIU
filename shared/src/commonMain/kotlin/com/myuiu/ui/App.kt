package com.myuiu.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.myuiu.AppGraph
import com.myuiu.ui.elms.ElmsCourseScreen
import com.myuiu.ui.elms.ElmsScreen
import com.myuiu.ui.home.HomeScreen
import com.myuiu.ui.portal.PortalScreen
import com.myuiu.ui.settings.SettingsScreen
import com.myuiu.ui.theme.MyUiuTheme
import com.myuiu.ui.tools.CgpaCalculatorScreen
import com.myuiu.ui.tools.GradeScaleScreen
import com.myuiu.ui.tools.TargetCgpaScreen
import com.myuiu.ui.tools.ToolsScreen

/** Simple back stack: the first entry is always a tab's top-level screen. */
class Navigator {
    val stack = mutableStateListOf<Screen>(Screen.Home)
    val current: Screen get() = stack.last()
    val tab: Tab get() = Tab.entries.first { it.screen == stack.first() }

    fun open(screen: Screen) {
        stack.add(screen)
    }

    fun back(): Boolean {
        if (stack.size <= 1) return false
        stack.removeAt(stack.lastIndex)
        return true
    }

    fun switchTab(tab: Tab) {
        stack.clear()
        stack.add(tab.screen)
    }
}

@Composable
fun App(graph: AppGraph) {
    MyUiuTheme {
        val nav = remember { Navigator() }
        // Portals handle Back themselves (browser history first).
        PlatformBackHandler(enabled = nav.stack.size > 1 && nav.current !is Screen.Portal) { nav.back() }

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 720.dp
            val newFiles = graph.elms.library.newCount()
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    NavigationRail {
                        Tab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = nav.tab == tab,
                                onClick = { nav.switchTab(tab) },
                                icon = { TabIcon(tab, newFiles) },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                    Box(Modifier.weight(1f)) { ScreenContent(nav, graph) }
                }
            } else {
                Scaffold(
                    bottomBar = {
                        if (nav.stack.size == 1) {
                            NavigationBar {
                                Tab.entries.forEach { tab ->
                                    NavigationBarItem(
                                        selected = nav.tab == tab,
                                        onClick = { nav.switchTab(tab) },
                                        icon = { TabIcon(tab, newFiles) },
                                        label = { Text(tab.label) },
                                    )
                                }
                            }
                        }
                    },
                ) { padding ->
                    Box(Modifier.padding(bottom = padding.calculateBottomPadding())) { ScreenContent(nav, graph) }
                }
            }
        }
    }
}

@Composable
private fun TabIcon(tab: Tab, newFiles: Int) {
    val icon: ImageVector = when (tab) {
        Tab.HOME -> Icons.Filled.Home
        Tab.ELMS -> Icons.AutoMirrored.Filled.MenuBook
        Tab.TOOLS -> Icons.Filled.Calculate
        Tab.SETTINGS -> Icons.Filled.Settings
    }
    if (tab == Tab.ELMS && newFiles > 0) {
        BadgedBox(badge = { Badge { Text(if (newFiles > 99) "99+" else newFiles.toString()) } }) {
            Icon(icon, contentDescription = null)
        }
    } else {
        Icon(icon, contentDescription = null)
    }
}

@Composable
private fun ScreenContent(nav: Navigator, graph: AppGraph) {
    when (val screen = nav.current) {
        Screen.Home -> HomeScreen(graph, onOpen = nav::open, onSwitchTab = nav::switchTab)
        Screen.Elms -> ElmsScreen(graph, onOpen = nav::open)
        Screen.Tools -> ToolsScreen(onOpen = nav::open)
        Screen.Settings -> SettingsScreen(graph)
        is Screen.Portal -> PortalScreen(graph, screen.request, onClose = { nav.back() })
        is Screen.ElmsCourse -> ElmsCourseScreen(graph, screen.courseId, onBack = { nav.back() })
        Screen.Cgpa -> CgpaCalculatorScreen(graph.cgpa, onBack = { nav.back() })
        Screen.TargetCgpa -> TargetCgpaScreen(onBack = { nav.back() })
        Screen.GradeScale -> GradeScaleScreen(onBack = { nav.back() })
    }
}

package com.myuiu.ui

import com.myuiu.domain.portal.PortalRequest

/** Every screen in the app. Top-level tabs are listed in [Tab]. */
sealed interface Screen {
    data object Home : Screen
    data object Elms : Screen
    data object Tools : Screen
    data object Settings : Screen
    data class Portal(val request: PortalRequest) : Screen
    data class ElmsCourse(val courseId: Long) : Screen
    data object Cgpa : Screen
    data object TargetCgpa : Screen
    data object GradeScale : Screen
}

enum class Tab(val screen: Screen, val label: String) {
    HOME(Screen.Home, "Home"),
    ELMS(Screen.Elms, "ELMS"),
    TOOLS(Screen.Tools, "Tools"),
    SETTINGS(Screen.Settings, "Settings"),
}

package com.attbot.ui.navigation

import androidx.compose.ui.graphics.vector.ImageVector
import com.attbot.core.designsystem.icons.AttBotIcons
import kotlinx.serialization.Serializable

/**
 * Type-safe Navigation Compose destinations (kotlinx.serialization, Navigation 2.8+).
 * Each tab is a top-level destination; deep links and nested graphs arrive with their phases.
 */
@Serializable
data object HomeRoute

@Serializable
data object CalendarRoute

@Serializable
data object HolidaysRoute

@Serializable
data object PlanRoute

@Serializable
data object SettingsRoute

/** The four bottom-bar tabs, in display order. */
enum class AttBotTab(
    val label: String,
    val icon: ImageVector,
    val route: Any,
) {
    HOME(label = "Home", icon = AttBotIcons.Home, route = HomeRoute),
    CALENDAR(label = "Calendar", icon = AttBotIcons.Calendar, route = CalendarRoute),
    PLAN(label = "Plan", icon = AttBotIcons.Flag, route = PlanRoute),
    SETTINGS(label = "Settings", icon = AttBotIcons.Settings, route = SettingsRoute),
}

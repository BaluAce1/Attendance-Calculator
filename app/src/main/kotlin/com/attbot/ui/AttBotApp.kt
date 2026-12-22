package com.attbot.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.attbot.core.designsystem.sketch.notebookPaper
import com.attbot.core.designsystem.sketch.sketchyBackground
import com.attbot.core.designsystem.theme.AttBotTheme
import com.attbot.core.designsystem.theme.AttBotType
import com.attbot.core.designsystem.theme.Motion
import com.attbot.ui.calendar.CalendarRoute as CalendarDestination
import com.attbot.ui.calendar.CalendarViewModel
import com.attbot.ui.home.HomeRoute
import com.attbot.ui.home.HomeViewModel
import com.attbot.ui.holidays.HolidaysRoute as HolidaysDestination
import com.attbot.ui.holidays.HolidaysViewModel
import com.attbot.ui.navigation.AttBotTab
import com.attbot.ui.navigation.CalendarRoute
import com.attbot.ui.navigation.HomeRoute as HomeDestination
import com.attbot.ui.navigation.HolidaysRoute
import com.attbot.ui.navigation.PlanRoute
import com.attbot.ui.navigation.SettingsRoute
import com.attbot.ui.onboarding.OnboardingRoute
import com.attbot.ui.onboarding.OnboardingViewModel
import com.attbot.ui.plan.PlanRoute as PlanDestination
import com.attbot.ui.plan.PlanViewModel
import com.attbot.ui.settings.SettingsRoute as SettingsDestination
import com.attbot.ui.settings.SettingsViewModel
import com.attbot.ui.start.AppStage
import com.attbot.ui.start.AppStartViewModel

/**
 * Root composable: notebook-paper canvas. Shows onboarding until a semester is saved, then the
 * main shell with its type-safe NavHost (four top-level tabs) and custom sticker-style bottom bar.
 *
 * ViewModels are parameters (defaulting to Hilt-provided instances) so UI tests can inject plain
 * ViewModels backed by an in-memory database without Hilt's test application.
 */
@Composable
fun AttBotApp(
    appStartViewModel: AppStartViewModel = hiltViewModel(),
    onboardingViewModel: OnboardingViewModel = hiltViewModel(),
    homeViewModel: HomeViewModel = hiltViewModel(),
    calendarViewModel: CalendarViewModel = hiltViewModel(),
    holidaysViewModel: HolidaysViewModel = hiltViewModel(),
    planViewModel: PlanViewModel = hiltViewModel(),
    settingsViewModel: SettingsViewModel = hiltViewModel(),
    /** True when a widget pencil tap asked to open today's edit dialog directly. */
    openTodayEditRequest: Boolean = false,
    onOpenTodayEditConsumed: () -> Unit = {},
) {
    val colors = AttBotTheme.colors
    val stage by appStartViewModel.stage.collectAsStateWithLifecycle()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .notebookPaper(colors),
    ) {
        when (stage) {
            AppStage.LOADING -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
            )
            AppStage.ONBOARDING -> OnboardingRoute(
                viewModel = onboardingViewModel,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
            )
            AppStage.HOME -> {
                LaunchedEffect(openTodayEditRequest) {
                    if (openTodayEditRequest) {
                        homeViewModel.openEditToday()
                        onOpenTodayEditConsumed()
                    }
                }
                MainShell(
                    homeViewModel = homeViewModel,
                    calendarViewModel = calendarViewModel,
                    holidaysViewModel = holidaysViewModel,
                    planViewModel = planViewModel,
                    settingsViewModel = settingsViewModel,
                )
            }
        }
    }
}

@Composable
private fun MainShell(
    homeViewModel: HomeViewModel,
    calendarViewModel: CalendarViewModel,
    holidaysViewModel: HolidaysViewModel,
    planViewModel: PlanViewModel,
    settingsViewModel: SettingsViewModel,
) {
    val colors = AttBotTheme.colors
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val inHolidays = currentDestination?.hierarchy?.any { it.hasRoute(HolidaysRoute::class) } == true
    val selectedTab = when {
        inHolidays -> AttBotTab.CALENDAR
        else -> AttBotTab.entries.firstOrNull { tab ->
            currentDestination?.hierarchy?.any { it.hasRoute(tab.route::class) } == true
        } ?: AttBotTab.HOME
    }
    // Bumped when the Home tab is tapped while already on Home so Home scrolls back to the top
    // instead of the tap looking dead. Held here because the bottom bar and NavHost are siblings.
    var homeScrollTopRequest by remember { mutableIntStateOf(0) }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .statusBarsPadding(),
        ) {
            NavHost(
                navController = navController,
                startDestination = HomeDestination,
                modifier = Modifier.fillMaxSize(),
                enterTransition = { fadeIn(animationSpec = tween(Motion.standardMillis)) },
                exitTransition = { fadeOut(animationSpec = tween(Motion.quickMillis)) },
                popEnterTransition = { fadeIn(animationSpec = tween(Motion.standardMillis)) },
                popExitTransition = { fadeOut(animationSpec = tween(Motion.quickMillis)) },
            ) {
                composable<HomeDestination> {
                    HomeRoute(
                        viewModel = homeViewModel,
                        scrollTopRequest = homeScrollTopRequest,
                        onOpenCalendar = {
                            navController.navigate(CalendarRoute) { launchSingleTop = true }
                        },
                    )
                }
                composable<CalendarRoute> {
                    CalendarDestination(
                        viewModel = calendarViewModel,
                        onOpenHolidays = {
                            navController.navigate(HolidaysRoute) { launchSingleTop = true }
                        },
                    )
                }
                composable<HolidaysRoute> {
                    HolidaysDestination(
                        viewModel = holidaysViewModel,
                        onBack = { navController.popBackStack() },
                    )
                }
                composable<PlanRoute> { PlanDestination(viewModel = planViewModel) }
                composable<SettingsRoute> { SettingsDestination(viewModel = settingsViewModel) }
            }
        }
        AttBotBottomBar(
            selectedTab = selectedTab,
            onTabSelected = { tab ->
                // Decide from the live destination at tap time, not the composed `selectedTab`:
                // that state lags one navigation behind during/after transitions (and defaults
                // to HOME while the entry is null), which made taps — Home especially — get
                // swallowed as already-selected no-ops when they should have navigated.
                val tapDestination = navController.currentBackStackEntry?.destination
                val tapInHolidays = tapDestination?.hierarchy?.any {
                    it.hasRoute(HolidaysRoute::class)
                } == true
                val tapOnTab = tapDestination?.hierarchy?.any {
                    it.hasRoute(tab.route::class)
                } == true
                when {
                    tapInHolidays && tab == AttBotTab.CALENDAR ->
                        navController.popBackStack()

                    // Already home: scroll back to the top so the tap visibly does something.
                    tapOnTab && tab == AttBotTab.HOME -> homeScrollTopRequest++

                    tapOnTab -> Unit

                    // Home is the start destination: pop straight back to it instead of
                    // navigate()ing to it with popUpTo(saveState) + restoreState. From a deep
                    // stack such as [Home, Calendar, Holidays] that combination can restore the
                    // branch it just saved in the same call, landing right back on Holidays and
                    // making the Home tab look dead on device (Robolectric's instant transitions
                    // mask it). A pop to the start destination has no restore step to race with.
                    tab == AttBotTab.HOME -> navController.popBackStack(
                        navController.graph.findStartDestination().id,
                        false,
                        true,
                    )

                    else -> navController.navigate(tab.route) {
                        // Keep one copy of each tab on the back stack, remember each tab's
                        // scroll position, and keep Home as the root of the back stack.
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            },
            modifier = Modifier.navigationBarsPadding(),
        )
    }
}

/**
 * Custom bottom navigation bar: paper strip with an ink top edge and four sticker tabs.
 * The selected tab sits on a sunny-yellow hand-drawn pill; each tab exposes
 * `Role.Tab` + selected state for accessibility and tests.
 */
@Composable
private fun AttBotBottomBar(
    selectedTab: AttBotTab,
    onTabSelected: (AttBotTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AttBotTheme.colors
    val type = AttBotType.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.paperRaised)
            .drawBehind {
                drawLine(
                    color = colors.ink,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 2.5.dp.toPx(),
                )
                // Second faint pencil line just below the ink border.
                drawLine(
                    color = colors.ink.copy(alpha = 0.28f),
                    start = Offset(0f, 4.dp.toPx()),
                    end = Offset(size.width, 4.dp.toPx()),
                    strokeWidth = 1.4.dp.toPx(),
                )
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AttBotTab.entries.forEach { tab ->
                val selected = tab == selectedTab
                val interactionSource = remember { MutableInteractionSource() }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected = selected,
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Tab,
                            onClick = { onTabSelected(tab) },
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    val pillModifier = if (selected) {
                        Modifier
                            .size(width = 48.dp, height = 30.dp)
                            .sketchyBackground(
                                fill = colors.yellow,
                                outline = colors.ink,
                                shadow = colors.shadow.copy(alpha = 0.9f),
                                cornerRadius = 15.dp,
                                outlineWidth = 1.8.dp,
                                shadowX = 2.dp,
                                shadowY = 2.dp,
                                jitter = 0.7.dp,
                                seed = 60 + tab.ordinal,
                                doubleStroke = false,
                            )
                    } else {
                        Modifier.size(width = 48.dp, height = 30.dp)
                    }
                    Box(modifier = pillModifier, contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            tint = if (selected) colors.onAccent else colors.inkMuted,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    Text(
                        text = tab.label,
                        style = if (selected) type.labelMedium else type.labelSmall,
                        color = if (selected) colors.ink else colors.inkMuted,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
            }
        }
    }
}

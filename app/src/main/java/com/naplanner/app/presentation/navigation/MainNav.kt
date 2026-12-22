package com.naplanner.app.presentation.navigation

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
import com.naplanner.app.R
import com.naplanner.app.di.AppContainer
import com.naplanner.app.domain.model.AppSettings
import com.naplanner.app.presentation.screens.achievements.AchievementsScreen
import com.naplanner.app.presentation.screens.analytics.AnalyticsScreen
import com.naplanner.app.presentation.screens.calendar.CalendarScreen
import com.naplanner.app.presentation.screens.dashboard.DashboardScreen
import com.naplanner.app.presentation.screens.export.ExportScreen
import com.naplanner.app.presentation.screens.focus.FocusAnalyticsScreen
import com.naplanner.app.presentation.screens.focus.FocusScreen
import com.naplanner.app.presentation.screens.focus.FocusSettingsScreen
import com.naplanner.app.presentation.screens.goals.GoalsScreen
import com.naplanner.app.presentation.screens.more.MoreScreen
import com.naplanner.app.presentation.screens.plan.PlanScreen
import com.naplanner.app.presentation.screens.report.MonthlyReportScreen
import com.naplanner.app.presentation.screens.review.DailyReviewScreen
import com.naplanner.app.presentation.screens.settings.SettingsScreen
import com.naplanner.app.presentation.screens.tasks.TaskEditorScreen
import com.naplanner.app.presentation.screens.tasks.TasksScreen
import com.naplanner.app.presentation.screens.templates.TemplatesScreen
import com.naplanner.app.presentation.screens.widgets.WidgetsGuideScreen
import com.naplanner.app.presentation.theme.NaMotion
import com.naplanner.app.presentation.theme.NaPlannerTheme

object Routes {
    const val DASHBOARD = "dashboard"
    const val PLAN = "plan"
    const val TASKS = "tasks"
    const val CALENDAR = "calendar"
    const val ANALYTICS = "analytics"
    const val MORE = "more"
    const val REVIEW = "review"
    const val GOALS = "goals"
    const val ACHIEVEMENTS = "achievements"
    const val SETTINGS = "settings"
    const val MONTHLY_REPORT = "monthly_report"
    const val EXPORT = "export"
    const val TEMPLATES = "templates"
    const val FOCUS = "focus"
    const val FOCUS_SETTINGS = "focus_settings"
    const val FOCUS_ANALYTICS = "focus_analytics"
    const val WIDGETS_GUIDE = "widgets_guide"
    const val EDITOR = "editor/{taskId}"
    fun editor(taskId: Long) = "editor/$taskId"
}

private data class NavItem(val route: String, val labelRes: Int, val icon: androidx.compose.ui.graphics.vector.ImageVector)

@Composable
fun NaPlannerRoot(container: AppContainer) {
    val settings by container.settings.flow.collectAsStateWithLifecycle(initialValue = AppSettings())
    NotificationPermissionRequest()
    NaPlannerTheme(themeMode = settings.themeMode) {
        MainNav(container)
    }
}

@Composable
private fun MainNav(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    // Five product sections: Home / Plan / Growth / Focus / Profile.
    val items = listOf(
        NavItem(Routes.DASHBOARD, R.string.nav_home, Icons.Rounded.Home),
        NavItem(Routes.PLAN, R.string.nav_plan, Icons.Rounded.CalendarMonth),
        NavItem(Routes.ANALYTICS, R.string.nav_growth, Icons.Rounded.TrendingUp),
        NavItem(Routes.FOCUS, R.string.nav_focus, Icons.Rounded.Bolt),
        NavItem(Routes.MORE, R.string.nav_profile, Icons.Rounded.Person)
    )

    // Focus mode is immersive — the timer takes the whole screen.
    val showBottomBar = currentRoute != Routes.FOCUS

    // Tablets and large screens get a side Navigation Rail instead of the
    // bottom bar, keeping list content wide and readable.
    val isExpanded = LocalConfiguration.current.screenWidthDp >= 600

    val navigateTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    if (isExpanded) {
        Row(Modifier.fillMaxSize()) {
            if (showBottomBar) {
                NavigationRail {
                    items.forEach { item ->
                        NavigationRailItem(
                            selected = currentRoute == item.route,
                            onClick = { navigateTab(item.route) },
                            icon = { Icon(item.icon, contentDescription = stringResource(item.labelRes)) },
                            label = { Text(stringResource(item.labelRes)) }
                        )
                    }
                }
            }
            AppNavHost(container, navController, Modifier.weight(1f).fillMaxSize())
        }
    } else {
        Scaffold(
            bottomBar = {
                if (showBottomBar) {
                    NavigationBar {
                        items.forEach { item ->
                            NavigationBarItem(
                                selected = currentRoute == item.route,
                                onClick = { navigateTab(item.route) },
                                icon = { Icon(item.icon, contentDescription = stringResource(item.labelRes)) },
                                label = { Text(stringResource(item.labelRes)) }
                            )
                        }
                    }
                }
            }
        ) { padding ->
            AppNavHost(container, navController, Modifier.padding(padding))
        }
    }
}

@Composable
private fun AppNavHost(
    container: AppContainer,
    navController: androidx.navigation.NavHostController,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = Routes.DASHBOARD,
        modifier = modifier,
        // Screen-level motion: content rises gently into place and fades
        // out quickly (vertical slides stay natural in RTL). Vertical
        // transitions also keep the bottom bar visually anchored.
        enterTransition = {
            fadeIn(tween(NaMotion.Normal)) +
                slideInVertically(tween(NaMotion.Normal)) { it / 12 }
        },
        exitTransition = { fadeOut(tween(NaMotion.Fast)) },
        popEnterTransition = { fadeIn(tween(NaMotion.Normal)) },
        popExitTransition = {
            fadeOut(tween(NaMotion.Fast)) +
                slideOutVertically(tween(NaMotion.Normal)) { it / 12 }
        }
    ) {
        composable(Routes.DASHBOARD) {
            DashboardScreen(
                container = container,
                onOpenEditor = { navController.navigate(Routes.editor(it)) },
                onOpenTasks = { navController.navigate(Routes.TASKS) },
                onOpenReview = { navController.navigate(Routes.REVIEW) },
                onOpenFocus = { navController.navigate(Routes.FOCUS) },
                onOpenTemplates = { navController.navigate(Routes.TEMPLATES) },
                onOpenReport = { navController.navigate(Routes.MONTHLY_REPORT) },
                onOpenPlan = { navController.navigate(Routes.PLAN) },
                onOpenProfile = { navigateTabSafe(navController, Routes.MORE) },
                onOpenGoals = { navController.navigate(Routes.GOALS) }
            )
        }
        composable(Routes.PLAN) {
            PlanScreen(
                container = container,
                onOpenEditor = { navController.navigate(Routes.editor(it)) }
            )
        }
        composable(Routes.TASKS) {
            TasksScreen(
                container = container,
                onOpenEditor = { navController.navigate(Routes.editor(it)) }
            )
        }
        composable(Routes.CALENDAR) {
            CalendarScreen(
                container = container,
                onOpenEditor = { navController.navigate(Routes.editor(it)) }
            )
        }
        composable(Routes.ANALYTICS) {
            AnalyticsScreen(container = container)
        }
        composable(Routes.MORE) {
            MoreScreen(container = container, onOpen = { navController.navigate(it) })
        }
        composable(
            Routes.REVIEW,
            deepLinks = listOf(navDeepLink { uriPattern = "naplanner://review" })
        ) {
            DailyReviewScreen(container = container)
        }
        composable(Routes.GOALS) { GoalsScreen(container = container) }
        composable(Routes.ACHIEVEMENTS) { AchievementsScreen(container = container) }
        composable(Routes.SETTINGS) { SettingsScreen(container = container) }
        composable(Routes.MONTHLY_REPORT) {
            MonthlyReportScreen(container = container, onBack = { navController.popBackStack() })
        }
        composable(Routes.EXPORT) {
            ExportScreen(container = container, onBack = { navController.popBackStack() })
        }
        composable(Routes.TEMPLATES) {
            TemplatesScreen(container = container, onBack = { navController.popBackStack() })
        }
        composable(
            Routes.FOCUS,
            deepLinks = listOf(navDeepLink { uriPattern = "naplanner://focus" })
        ) {
            FocusScreen(
                container = container,
                onOpenSettings = { navController.navigate(Routes.FOCUS_SETTINGS) },
                onOpenAnalytics = { navController.navigate(Routes.FOCUS_ANALYTICS) }
            )
        }
        composable(Routes.FOCUS_SETTINGS) {
            FocusSettingsScreen(container = container, onBack = { navController.popBackStack() })
        }
        composable(Routes.FOCUS_ANALYTICS) {
            FocusAnalyticsScreen(container = container, onBack = { navController.popBackStack() })
        }
        composable(Routes.WIDGETS_GUIDE) {
            WidgetsGuideScreen(onBack = { navController.popBackStack() })
        }
        composable(
            Routes.EDITOR,
            arguments = listOf(
                navArgument("taskId") {
                    type = NavType.LongType
                    defaultValue = -1L
                }
            )
        ) { entry ->
            val taskId = entry.arguments?.getLong("taskId") ?: -1L
            TaskEditorScreen(
                container = container,
                taskId = taskId,
                onDone = { navController.popBackStack() }
            )
        }
    }
}

/** Navigate to a top-level destination with tab semantics (state restored). */
private fun navigateTabSafe(
    navController: androidx.navigation.NavHostController,
    route: String
) {
    navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun NotificationPermissionRequest() {
    if (Build.VERSION.SDK_INT >= 33) {
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
        LaunchedEffect(Unit) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

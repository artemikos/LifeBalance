package com.lifebalance.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.lifebalance.domain.WorkoutType
import com.lifebalance.ui.activity.ActivityScreen
import com.lifebalance.ui.activity.DayDetailScreen
import com.lifebalance.ui.activity.GoalScreen
import com.lifebalance.ui.home.HomeScreen
import com.lifebalance.ui.permissions.PermissionsScreen
import com.lifebalance.ui.profile.ProfileScreen
import com.lifebalance.ui.routes.RouteDetailScreen
import com.lifebalance.ui.routes.RoutesScreen
import com.lifebalance.ui.screentime.ScreenTimeScreen
import com.lifebalance.ui.sleep.SleepScreen
import com.lifebalance.ui.screentime.UsageAccessScreen
import com.lifebalance.ui.theme.LbTheme
import com.lifebalance.ui.theme.LbType
import com.lifebalance.ui.workout.PrepareScreen
import com.lifebalance.ui.workout.RecordScreen
import com.lifebalance.ui.workout.SummaryScreen
import com.lifebalance.ui.workout.TypePickerScreen

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabItems = listOf(
    Tab(Routes.HOME, "Главная", Icons.Rounded.Home),
    Tab(Routes.ROUTES, "Маршруты", Icons.Rounded.Route),
    Tab(Routes.SCREEN, "Экран", Icons.Rounded.Smartphone),
    Tab(Routes.SLEEP, "Сон", Icons.Rounded.Bedtime),
    Tab(Routes.ACTIVITY, "Активность", Icons.Rounded.DirectionsWalk),
)

private typealias Scope = AnimatedContentTransitionScope<NavBackStackEntry>

@Composable
fun LifeBalanceNav(openRecordRequest: Boolean, onOpenRecordConsumed: () -> Unit) {
    val nav = rememberNavController()
    val c = LbTheme.colors
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route

    LaunchedEffect(openRecordRequest) {
        if (openRecordRequest) {
            nav.navigate(Routes.RECORD) { launchSingleTop = true }
            onOpenRecordConsumed()
        }
    }

    fun openTab(r: String) = nav.navigate(r) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    Scaffold(
        containerColor = c.background,
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (route in Routes.tabs) {
                NavigationBar(containerColor = c.background, tonalElevation = androidx.compose.ui.unit.Dp.Hairline) {
                    tabItems.forEach { t ->
                        NavigationBarItem(
                            selected = route == t.route,
                            onClick = { openTab(t.route) },
                            icon = { Icon(t.icon, t.label) },
                            label = { Text(t.label, style = LbType.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = c.text, selectedTextColor = c.text,
                                indicatorColor = c.elevated,
                                unselectedIconColor = c.muted, unselectedTextColor = c.muted,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        val enter: Scope.() -> EnterTransition = { fadeIn(tween(240)) + scaleIn(tween(260), initialScale = 0.98f) }
        val exit: Scope.() -> ExitTransition = { fadeOut(tween(160)) }
        NavHost(
            navController = nav,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(padding),
            enterTransition = enter, exitTransition = exit, popEnterTransition = enter, popExitTransition = exit,
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    onOpenProfile = { nav.navigate(Routes.PROFILE) },
                    onOpenGoal = { nav.navigate(Routes.GOAL) },
                    onOpenActivity = { openTab(Routes.ACTIVITY) },
                    onOpenScreen = { openTab(Routes.SCREEN) },
                    onStartWorkout = { nav.navigate(Routes.WORKOUT_TYPE) },
                    onResumeWorkout = { nav.navigate(Routes.RECORD) { launchSingleTop = true } },
                    onOpenPermissions = { nav.navigate(Routes.PERMISSIONS) },
                    onOpenUsageAccess = { nav.navigate(Routes.USAGE_ACCESS) },
                )
            }
            composable(Routes.ROUTES) {
                RoutesScreen(
                    onStartWorkout = { nav.navigate(Routes.WORKOUT_TYPE) },
                    onResumeWorkout = { nav.navigate(Routes.RECORD) { launchSingleTop = true } },
                    onOpenRoute = { nav.navigate(Routes.detail(it)) },
                )
            }
            composable(Routes.SCREEN) {
                ScreenTimeScreen(onOpenUsageAccess = { nav.navigate(Routes.USAGE_ACCESS) })
            }
            composable(Routes.SLEEP) {
                SleepScreen(onOpenUsageAccess = { nav.navigate(Routes.USAGE_ACCESS) })
            }
            composable(Routes.ACTIVITY) {
                ActivityScreen(
                    onOpenGoal = { nav.navigate(Routes.GOAL) },
                    onOpenDay = { nav.navigate(Routes.day(it)) },
                    onOpenPermissions = { nav.navigate(Routes.PERMISSIONS) },
                )
            }
            composable(Routes.PROFILE) {
                ProfileScreen(
                    onBack = { nav.popBackStack() },
                    onOpenGoal = { nav.navigate(Routes.GOAL) },
                    onOpenPermissions = { nav.navigate(Routes.PERMISSIONS) },
                )
            }
            composable(Routes.GOAL) { GoalScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.PERMISSIONS) {
                PermissionsScreen(onBack = { nav.popBackStack() }, onOpenUsageAccess = { nav.navigate(Routes.USAGE_ACCESS) })
            }
            composable(Routes.USAGE_ACCESS) { UsageAccessScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.DAY, listOf(navArgument("date") { type = NavType.StringType })) {
                DayDetailScreen(onBack = { nav.popBackStack() })
            }
            composable(Routes.WORKOUT_TYPE) {
                TypePickerScreen(
                    onBack = { nav.popBackStack() },
                    onPick = { nav.navigate(Routes.prepare(it.name)) },
                )
            }
            composable(Routes.PREPARE, listOf(navArgument("type") { type = NavType.StringType })) {
                PrepareScreen(
                    onBack = { nav.popBackStack() },
                    onStarted = {
                        nav.navigate(Routes.RECORD) {
                            popUpTo(Routes.WORKOUT_TYPE) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(Routes.RECORD) {
                RecordScreen(
                    onBack = { nav.popBackStack() },
                    onFinished = { id ->
                        if (id != null) {
                            nav.navigate(Routes.summary(id)) { popUpTo(Routes.RECORD) { inclusive = true } }
                        } else nav.popBackStack()
                    },
                )
            }
            composable(Routes.SUMMARY, listOf(navArgument("id") { type = NavType.LongType })) {
                SummaryScreen(
                    onDone = { nav.popBackStack(Routes.ROUTES, false).let { ok -> if (!ok) openTab(Routes.ROUTES) } },
                )
            }
            composable(Routes.DETAIL, listOf(navArgument("id") { type = NavType.LongType })) {
                RouteDetailScreen(onBack = { nav.popBackStack() })
            }
        }
    }
}

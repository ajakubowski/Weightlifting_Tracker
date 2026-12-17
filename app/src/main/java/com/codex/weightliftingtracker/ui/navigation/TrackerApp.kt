package com.codex.weightliftingtracker.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.sp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.codex.weightliftingtracker.di.AppContainer
import com.codex.weightliftingtracker.ui.screens.ActiveWorkoutScreen
import com.codex.weightliftingtracker.ui.screens.AnalyticsScreen
import com.codex.weightliftingtracker.ui.screens.ExerciseDetailScreen
import com.codex.weightliftingtracker.ui.screens.HistoryScreen
import com.codex.weightliftingtracker.ui.screens.LibraryScreen
import com.codex.weightliftingtracker.ui.screens.SessionDetailScreen
import com.codex.weightliftingtracker.ui.screens.SettingsScreen
import com.codex.weightliftingtracker.ui.screens.TemplateDetailScreen
import com.codex.weightliftingtracker.ui.screens.TemplateEditorScreen
import com.codex.weightliftingtracker.ui.screens.TodayPlanScreen

private data class BottomDestination(
    val route: String,
    val label: String,
    val icon: @Composable () -> Unit,
)

private val bottomDestinations = listOf(
    BottomDestination("today", "Today", { Icon(Icons.Rounded.FitnessCenter, contentDescription = null) }),
    BottomDestination("history", "History", { Icon(Icons.Rounded.History, contentDescription = null) }),
    BottomDestination("analytics", "Analytics", { Icon(Icons.Rounded.Analytics, contentDescription = null) }),
    BottomDestination("library", "Library", { Icon(Icons.AutoMirrored.Rounded.LibraryBooks, contentDescription = null) }),
    BottomDestination("settings", "Settings", { Icon(Icons.Rounded.Settings, contentDescription = null) }),
)

@Composable
fun TrackerApp(container: AppContainer) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val route = currentDestination?.route
    val narrow = LocalConfiguration.current.screenWidthDp < 360
    val section = when (route?.substringBefore('/')) {
        "template" -> "Day plan"
        "exercise" -> "Exercise history"
        "session" -> "Workout history"
        else -> null
    }
    Scaffold(
        topBar = {
            if (section != null) {
                Row(Modifier.fillMaxWidth().statusBarsPadding(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                    }
                    Text(section)
                }
            }
        },
        bottomBar = {
            if (bottomDestinations.any { it.route == route }) NavigationBar {
                bottomDestinations.forEach { destination ->
                    val selected = currentDestination?.hierarchy?.any { it.route == destination.route } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(destination.route) {
                                popUpTo(navController.graph.startDestinationId) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = destination.icon,
                        label = { Text(destination.label, fontSize = if (narrow) 11.sp else 12.sp) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = "today",
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            composable("today") {
                TodayPlanScreen(
                    container = container,
                    onOpenTemplate = { navController.navigate("template/$it") },
                    onResumeSession = { navController.navigate("workout/$it") { launchSingleTop = true } },
                    onStartTemplate = { navController.navigate("start-template/$it") { launchSingleTop = true } },
                    onCreateTemplate = { navController.navigate("template-new") },
                )
            }
            composable("history") {
                HistoryScreen(
                    container = container,
                    onOpenSession = { navController.navigate("session/$it") },
                )
            }
            composable("analytics") {
                AnalyticsScreen(
                    container = container,
                    onOpenExercise = { navController.navigate("exercise/$it") },
                )
            }
            composable("library") {
                LibraryScreen(container = container)
            }
            composable("settings") {
                SettingsScreen(container = container)
            }
            composable(
                route = "template/{templateId}",
                arguments = listOf(navArgument("templateId") { type = NavType.LongType }),
            ) { backStackEntry ->
                TemplateDetailScreen(
                    container = container,
                    templateId = backStackEntry.arguments?.getLong("templateId") ?: 0L,
                    onEdit = { navController.navigate("template-edit/$it") },
                    onOpenExercise = { navController.navigate("exercise/$it") },
                    onStart = { navController.navigate("start-template/$it") { launchSingleTop = true } },
                    onDone = { navController.popBackStack() },
                )
            }
            composable(
                route = "template-edit/{templateId}",
                arguments = listOf(navArgument("templateId") { type = NavType.LongType }),
            ) { backStackEntry ->
                TemplateEditorScreen(
                    container = container,
                    templateId = backStackEntry.arguments?.getLong("templateId"),
                    onDone = { navController.popBackStack() },
                )
            }
            composable("template-new") {
                TemplateEditorScreen(container = container, templateId = null, onDone = { navController.popBackStack() })
            }
            composable(
                route = "exercise/{exerciseId}",
                arguments = listOf(navArgument("exerciseId") { type = NavType.LongType }),
            ) { backStackEntry ->
                ExerciseDetailScreen(
                    container = container,
                    exerciseId = backStackEntry.arguments?.getLong("exerciseId") ?: 0L,
                )
            }
            composable(
                route = "session/{sessionId}",
                arguments = listOf(navArgument("sessionId") { type = NavType.LongType }),
            ) { backStackEntry ->
                val sessionId = backStackEntry.arguments?.getLong("sessionId") ?: 0L
                SessionDetailScreen(
                    container = container,
                    sessionId = sessionId,
                    onMakeTemplate = { navController.navigate("session-template/$sessionId") },
                )
            }
            composable(
                route = "session-template/{sessionId}",
                arguments = listOf(navArgument("sessionId") { type = NavType.LongType }),
            ) { entry ->
                TemplateEditorScreen(
                    container = container,
                    templateId = null,
                    sourceSessionId = entry.arguments?.getLong("sessionId"),
                    onDone = { id ->
                        if (id == null) navController.popBackStack()
                        else navController.navigate("template/$id") { popUpTo(entry.destination.id) { inclusive = true } }
                    },
                )
            }
            composable(
                route = "workout/{sessionId}",
                arguments = listOf(navArgument("sessionId") { type = NavType.LongType }),
            ) { backStackEntry ->
                ActiveWorkoutScreen(
                    container = container,
                    sessionId = backStackEntry.arguments?.getLong("sessionId") ?: 0L,
                    onOpenExercise = { navController.navigate("exercise/$it") },
                    onBack = { navController.popBackStack() },
                    onFinished = { navController.popBackStack("today", inclusive = false) },
                )
            }
            composable(
                route = "start-template/{templateId}",
                arguments = listOf(navArgument("templateId") { type = NavType.LongType }),
            ) { backStackEntry ->
                val templateId = backStackEntry.arguments?.getLong("templateId") ?: 0L
                var failed by remember { mutableStateOf(false) }
                if (failed) {
                    AlertDialog(
                        onDismissRequest = { navController.popBackStack() },
                        title = { Text("Could not start workout") },
                        text = { Text("Check that the plan still has exercises and your device has space, then try again.") },
                        confirmButton = { TextButton(onClick = { navController.popBackStack() }) { Text("Back") } },
                    )
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    LaunchedEffect(templateId) {
                        val id = try {
                            container.startWorkoutSessionUseCase(templateId)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (e: Exception) {
                            failed = true
                            return@LaunchedEffect
                        }
                        withContext(Dispatchers.Main.immediate) {
                            // The user may have already pressed Back while Room was starting the session.
                            if (navController.currentBackStackEntry === backStackEntry) {
                                navController.navigate("workout/$id") {
                                    popUpTo(backStackEntry.destination.id) { inclusive = true }
                                    launchSingleTop = true
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

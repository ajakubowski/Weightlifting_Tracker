package com.codex.weightliftingtracker.ui.navigation

import androidx.compose.foundation.layout.padding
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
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
import kotlinx.coroutines.launch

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

    Scaffold(
        bottomBar = {
            NavigationBar {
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
                        label = { Text(destination.label) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = "today",
            modifier = Modifier.padding(padding),
        ) {
            composable("today") {
                TodayPlanScreen(
                    container = container,
                    onOpenTemplate = { navController.navigate("template/$it") },
                    onResumeSession = { navController.navigate("workout/$it") },
                    onStartTemplate = { navController.navigate("start-template/$it") },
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
                    onStart = { navController.navigate("workout/$it") },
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
                    onDone = { templateId ->
                        navController.popBackStack()
                        if (templateId != null) {
                            navController.navigate("template/$templateId")
                        }
                    },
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
                SessionDetailScreen(
                    container = container,
                    sessionId = backStackEntry.arguments?.getLong("sessionId") ?: 0L,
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
                    onFinished = { navController.popBackStack() },
                )
            }
            composable(
                route = "start-template/{templateId}",
                arguments = listOf(navArgument("templateId") { type = NavType.LongType }),
            ) { backStackEntry ->
                val templateId = backStackEntry.arguments?.getLong("templateId") ?: 0L
                StartTemplateLauncher(
                    container = container,
                    templateId = templateId,
                    onStarted = { sessionId ->
                        navController.popBackStack()
                        navController.navigate("workout/$sessionId")
                    },
                )
            }
        }
    }
}

@Composable
private fun StartTemplateLauncher(
    container: AppContainer,
    templateId: Long,
    onStarted: (Long) -> Unit,
) {
    val vm: StartTemplateViewModel = appViewModel("start-template-$templateId") {
        StartTemplateViewModel(container, templateId)
    }
    vm.startedSessionId?.let(onStarted)
}

class StartTemplateViewModel(
    private val container: AppContainer,
    private val templateId: Long,
) : ViewModel() {
    var startedSessionId: Long? = null
        private set

    init {
        viewModelScope.launch {
            startedSessionId = container.startWorkoutSessionUseCase(templateId)
        }
    }
}

@Composable
inline fun <reified VM : ViewModel> appViewModel(
    key: String,
    crossinline creator: () -> VM,
): VM = viewModel(
    key = key,
    factory = viewModelFactory {
        initializer { creator() }
    },
)

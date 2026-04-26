package com.codex.weightliftingtracker.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.codex.weightliftingtracker.analytics.totalExternalWeightKg
import com.codex.weightliftingtracker.di.AppContainer
import com.codex.weightliftingtracker.domain.model.AnalyticsRange
import com.codex.weightliftingtracker.domain.model.ChartPoint
import com.codex.weightliftingtracker.domain.model.ExerciseItem
import com.codex.weightliftingtracker.ui.components.BarChartCard
import com.codex.weightliftingtracker.ui.components.EmptyState
import com.codex.weightliftingtracker.ui.components.LineChartCard
import com.codex.weightliftingtracker.ui.components.MetricCard
import com.codex.weightliftingtracker.ui.components.SectionHeader
import com.codex.weightliftingtracker.ui.components.formatWeight
import com.codex.weightliftingtracker.ui.components.toDisplayWeight
import com.codex.weightliftingtracker.ui.components.unitLabel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

@OptIn(ExperimentalCoroutinesApi::class)
class AnalyticsViewModel(container: AppContainer) : ViewModel() {
    val selectedRange = MutableStateFlow(AnalyticsRange.DAYS_90)
    val dashboard = selectedRange.flatMapLatest { container.analyticsRepository.observeDashboard(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val exercises = container.exerciseRepository.observeExercises(includeArchived = false)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

@Composable
fun AnalyticsScreen(
    container: AppContainer,
    onOpenExercise: (Long) -> Unit,
) {
    val vm: AnalyticsViewModel = viewModel(
        factory = viewModelFactory { initializer { AnalyticsViewModel(container) } },
    )
    val dashboard by vm.dashboard.collectAsState()
    val selectedRange by vm.selectedRange.collectAsState()
    val exercises by vm.exercises.collectAsState()
    val settings by container.settingsRepository.settings.collectAsState(initial = com.codex.weightliftingtracker.domain.model.SettingsState())

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            SectionHeader(
                title = "Analytics",
                subtitle = "Track frequency, total volume, best sets, and estimated 1RM trends.",
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AnalyticsRange.entries.forEach { range ->
                    Button(onClick = { vm.selectedRange.value = range }) {
                        Text(if (range == selectedRange) "[${range.name}]" else range.name)
                    }
                }
            }
        }
        dashboard?.let { snapshot ->
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MetricCard("Workouts", snapshot.workoutCount.toString(), modifier = Modifier.weight(1f))
                    MetricCard("Volume", formatWeight(snapshot.totalVolumeKg, settings.unitPreference), modifier = Modifier.weight(1f))
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MetricCard("Streak", "${snapshot.currentStreak} days", modifier = Modifier.weight(1f))
                    MetricCard("Top lift", snapshot.topLiftName ?: "N/A", modifier = Modifier.weight(1f))
                }
            }
            item { BarChartCard(title = "Workout count trend", data = snapshot.workoutCountTrend) }
            item {
                BarChartCard(
                    title = "Weekly volume (${unitLabel(settings.unitPreference)})",
                    data = convertChartWeights(snapshot.weeklyVolumeTrend, settings.unitPreference),
                )
            }
            item {
                LineChartCard(
                    title = "Best set trend (${unitLabel(settings.unitPreference)})",
                    data = convertChartWeights(snapshot.bestSetTrend, settings.unitPreference),
                )
            }
            item {
                LineChartCard(
                    title = "Estimated 1RM trend (${unitLabel(settings.unitPreference)})",
                    data = convertChartWeights(snapshot.estimatedOneRepMaxTrend, settings.unitPreference),
                )
            }
        } ?: item {
            EmptyState(
                title = "No analytics yet",
                body = "Complete a few workouts and the dashboard will start populating.",
            )
        }
        item {
            SectionHeader(
                title = "Exercise explorer",
                subtitle = "Open any lift to see its recent history and trend lines.",
            )
        }
        items(exercises, key = { it.id }) { exercise ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenExercise(exercise.id) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(exercise.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        listOfNotNull(exercise.equipmentName, exercise.category).joinToString(" • "),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

class ExerciseInsightViewModel(
    container: AppContainer,
    exerciseId: Long,
) : ViewModel() {
    val insight = container.analyticsRepository.observeExerciseInsight(exerciseId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
fun ExerciseDetailScreen(
    container: AppContainer,
    exerciseId: Long,
) {
    val vm: ExerciseInsightViewModel = viewModel(
        key = "exercise-$exerciseId",
        factory = viewModelFactory { initializer { ExerciseInsightViewModel(container, exerciseId) } },
    )
    val insight by vm.insight.collectAsState()
    val settings by container.settingsRepository.settings.collectAsState(initial = com.codex.weightliftingtracker.domain.model.SettingsState())

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val detail = insight
        if (detail == null) {
            item {
                EmptyState(
                    title = "Exercise not found",
                    body = "This lift may have been archived or not logged yet.",
                )
            }
        } else {
            item {
                SectionHeader(
                    title = detail.exercise.name,
                    subtitle = listOfNotNull(detail.exercise.equipmentName, detail.exercise.category).joinToString(" • "),
                )
            }
            item {
                MetricCard(
                    label = "Recent entries",
                    value = detail.history.size.toString(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                LineChartCard(
                    title = "Estimated 1RM (${unitLabel(settings.unitPreference)})",
                    data = detail.history.map {
                        ChartPoint(
                            label = java.time.Instant.ofEpochMilli(it.completedAt)
                                .atZone(java.time.ZoneId.systemDefault())
                                .toLocalDate()
                                .month.name.take(3),
                            value = (toDisplayWeight(it.estimatedOneRepMaxKg, settings.unitPreference) ?: 0.0).toFloat(),
                        )
                    },
                )
            }
            item {
                BarChartCard(
                    title = "Volume by session (${unitLabel(settings.unitPreference)})",
                    data = detail.history.map {
                        ChartPoint(
                            label = java.time.Instant.ofEpochMilli(it.completedAt)
                                .atZone(java.time.ZoneId.systemDefault())
                                .toLocalDate()
                                .dayOfMonth
                                .toString(),
                            value = (toDisplayWeight(it.volumeKg, settings.unitPreference) ?: 0.0).toFloat(),
                        )
                    },
                )
            }
            itemsIndexed(
                items = detail.history.takeLast(20),
                key = { index, entry -> "${entry.sessionId}-${entry.completedAt}-$index" },
            ) { _, entry ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    androidx.compose.foundation.layout.Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            java.time.Instant.ofEpochMilli(entry.completedAt)
                                .atZone(java.time.ZoneId.systemDefault())
                                .toLocalDate()
                                .toString(),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(
                            listOfNotNull(
                                entry.externalLoadKg?.let { "Load ${formatWeight(it, settings.unitPreference)}" },
                                entry.equipmentBaseWeightKg?.let { "Bar ${formatWeight(it, settings.unitPreference)}" },
                                entry.externalLoadKg?.let {
                                    "Total ${formatWeight(totalExternalWeightKg(it, entry.equipmentBaseWeightKg), settings.unitPreference)}"
                                },
                                entry.bodyweightKgSnapshot?.let { "BW ${formatWeight(it, settings.unitPreference)}" },
                                entry.actualReps?.let { "$it reps" },
                                entry.actualDurationSeconds?.let { "${it}s" },
                                "Volume ${formatWeight(entry.volumeKg, settings.unitPreference)}",
                                entry.estimatedOneRepMaxKg?.let { "1RM ${formatWeight(it, settings.unitPreference)}" },
                            ).joinToString(" • "),
                        )
                    }
                }
            }
        }
    }
}

private fun convertChartWeights(
    points: List<ChartPoint>,
    unitPreference: com.codex.weightliftingtracker.domain.model.UnitPreference,
): List<ChartPoint> = points.map { point ->
    point.copy(value = (toDisplayWeight(point.value.toDouble(), unitPreference) ?: 0.0).toFloat())
}

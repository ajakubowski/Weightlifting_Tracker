package com.codex.weightliftingtracker.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import com.codex.weightliftingtracker.domain.model.BestMetric
import com.codex.weightliftingtracker.domain.model.LiftProgress
import com.codex.weightliftingtracker.domain.model.UnitPreference
import com.codex.weightliftingtracker.ui.components.benchmark
import com.codex.weightliftingtracker.ui.components.changeFrom
import com.codex.weightliftingtracker.ui.components.display
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.codex.weightliftingtracker.analytics.trackedWeightKg
import com.codex.weightliftingtracker.di.AppContainer
import com.codex.weightliftingtracker.domain.model.AnalyticsRange
import com.codex.weightliftingtracker.domain.model.ChartPoint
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

private enum class ProgressFilter(val label: String) {
    LATEST("Latest"), RECORDS("New PRs"), BELOW_BEST("Below best")
}

@OptIn(ExperimentalLayoutApi::class)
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
    var showAll by rememberSaveable { mutableStateOf(false) }
    var progressFilter by rememberSaveable { mutableStateOf(ProgressFilter.LATEST) }
    val lifts = remember(dashboard, progressFilter) {
        val all = dashboard?.progress.orEmpty()
        when (progressFilter) {
            ProgressFilter.LATEST -> all
            ProgressFilter.RECORDS -> all.filter { it.latestIsRecord }
            ProgressFilter.BELOW_BEST -> all.filterNot { it.atBest }
        }
    }
    var query by rememberSaveable { mutableStateOf("") }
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
            RangeSelector(selectedRange) { vm.selectedRange.value = it }
        }
        dashboard?.takeIf { it.workoutCount > 0 }?.let { snapshot ->
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MetricCard("Workouts", snapshot.workoutCount.toString(), modifier = Modifier.weight(1f))
                    MetricCard("Volume", formatWeight(snapshot.totalVolumeKg, settings.unitPreference), modifier = Modifier.weight(1f))
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MetricCard("Streak", if (snapshot.currentStreak == 1) "1 day" else "${snapshot.currentStreak} days", modifier = Modifier.weight(1f))
                    MetricCard("Top lift", snapshot.topLiftName ?: "N/A", modifier = Modifier.weight(1f))
                }
            }
            if (snapshot.progress.isNotEmpty()) {
                item {
                    SectionHeader("Lift progress", "Latest best set vs. the previous session, even if it was before this range.")
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ProgressFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = progressFilter == filter,
                                onClick = {
                                    progressFilter = filter
                                    showAll = false
                                },
                                label = { Text(filter.label) },
                            )
                        }
                    }
                }
                if (lifts.isEmpty()) item {
                    Text(if (progressFilter == ProgressFilter.RECORDS) "No new records in the latest results."
                        else "None of your latest sets fell below your best.")
                }
                items(if (showAll) lifts else lifts.take(3), key = { "progress-${it.exerciseId}" }) { lift ->
                    ProgressCard(lift, settings.unitPreference) { onOpenExercise(lift.exerciseId) }
                }
                if (lifts.size > 3) item {
                    TextButton(onClick = { showAll = !showAll }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (showAll) "Show fewer lifts" else "Show all ${lifts.size} lifts")
                    }
                }
            }
            item { BarChartCard(title = "Workouts by training day", data = snapshot.workoutCountTrend) }
            item {
                BarChartCard(
                    title = "Weekly volume (${unitLabel(settings.unitPreference)})",
                    data = convertChartWeights(snapshot.weeklyVolumeTrend, settings.unitPreference),
                )
            }
            snapshot.topLift?.let { lift ->
                item { ProgressChart(lift, settings.unitPreference, "${lift.name} · ") }
                if (lift.estimates.isNotEmpty()) item {
                    LineChartCard(
                        title = "${lift.name} · Estimated 1RM (${unitLabel(settings.unitPreference)})",
                        data = convertChartWeights(lift.estimates, settings.unitPreference),
                    )
                }
            }
        } ?: item {
            EmptyState(
                title = "No workouts in this range",
                body = "Try a longer range or finish a workout to see your trends.",
            )
        }
        item {
            SectionHeader(
                title = "Exercise explorer",
                subtitle = "Open any lift to see its recent history and trend lines.",
            )
        }
        item {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                label = { Text("Search exercises") }, modifier = Modifier.fillMaxWidth(),
            )
        }
        items(exercises.filter { it.name.contains(query.trim(), ignoreCase = true) }, key = { it.id }) { exercise ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenExercise(exercise.id) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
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
            val unit = settings.unitPreference
            if (detail.history.isEmpty()) {
                item { EmptyState("No sets yet", "Complete a set and finish the workout to see progress here.") }
            } else {
                item {
                    Text("Workouts ${detail.volumes.size} · Completed sets ${detail.history.size}")
                }
                detail.progress?.let { progress ->
                    item { ProgressCard(progress, unit) }
                    item { ProgressChart(progress, unit) }
                    if (progress.estimates.isNotEmpty()) item {
                        LineChartCard("Estimated 1RM (${unitLabel(unit)})", convertChartWeights(progress.estimates, unit))
                    }
                }
                if (detail.volumes.any { it.value > 0 }) item {
                    BarChartCard("Volume by session (${unitLabel(unit)})", convertChartWeights(detail.volumes, unit))
                }
                item { Text("Recent sets", style = MaterialTheme.typography.titleMedium) }
            }
            items(detail.history.takeLast(20).asReversed(), key = { it.setId }) { entry ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (entry.setId in detail.progress?.recordSetIds.orEmpty()) RecordLabel()
                        Text(
                            Instant.ofEpochMilli(entry.completedAt)
                                .atZone(ZoneId.systemDefault())
                                .toLocalDate()
                                .toString(),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(
                            listOfNotNull(
                                entry.externalLoadKg?.let { "Load ${formatWeight(it, settings.unitPreference)}" },
                                entry.equipmentBaseWeightKg?.let { "Bar ${formatWeight(it, settings.unitPreference)}" },
                                trackedWeightKg(entry.trackingType, entry.externalLoadKg, entry.equipmentBaseWeightKg, entry.bodyweightKgSnapshot)
                                    ?.takeIf { entry.equipmentBaseWeightKg != null || entry.bodyweightKgSnapshot != null }
                                    ?.let { "Total ${formatWeight(it, unit)}" },
                                entry.bodyweightKgSnapshot?.let { "BW ${formatWeight(it, settings.unitPreference)}" },
                                entry.actualReps?.let { "$it reps" },
                                entry.actualDurationSeconds?.let { "${it}s" },
                                entry.volumeKg.takeIf { it > 0 }?.let { "Volume ${formatWeight(it, unit)}" },
                                entry.note?.takeIf { it.isNotBlank() },
                                entry.estimatedOneRepMaxKg?.let { "1RM ${formatWeight(it, settings.unitPreference)}" },
                            ).joinToString(" • "),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgressChart(lift: LiftProgress, unit: UnitPreference, prefix: String = "") {
    val label = unitLabel(unit)
    when (lift.latest.metric) {
        BestMetric.SECONDS -> LineChartCard("${prefix}Longest hold (s)", lift.trend)
        BestMetric.REPS -> LineChartCard("${prefix}Most reps", lift.trend)
        BestMetric.ADDED_KG -> LineChartCard("${prefix}Best added load ($label)", convertChartWeights(lift.trend, unit))
        BestMetric.TOTAL_KG -> LineChartCard("${prefix}Best load ($label)", convertChartWeights(lift.trend, unit))
    }
}

private val progressDate = DateTimeFormatter.ofPattern("MMM d, yyyy")

@Composable
private fun ProgressCard(lift: LiftProgress, unit: UnitPreference, onOpen: (() -> Unit)? = null) {
    val date = Instant.ofEpochMilli(lift.completedAt).atZone(ZoneId.systemDefault()).format(progressDate)
    Card(
        modifier = Modifier.fillMaxWidth().then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (onOpen != null) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(lift.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "View exercise history")
            }
            if (lift.latestIsRecord) RecordLabel()
            Text("Best set · $date", style = MaterialTheme.typography.labelMedium)
            Text(lift.latest.display(unit), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            val last = lift.previous
            Text(if (last == null) "First result · baseline set"
                else "${lift.latest.changeFrom(last, unit)} vs. last time (${last.display(unit)})",
                style = MaterialTheme.typography.bodyMedium)
            Text(lift.benchmark(unit), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun RecordLabel() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.EmojiEvents, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(6.dp))
        Text("Personal record", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
internal fun RangeSelector(selected: AnalyticsRange, select: (AnalyticsRange) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        AnalyticsRange.entries.forEach { range ->
            val label = when (range) {
                AnalyticsRange.DAYS_30 -> "30D"
                AnalyticsRange.DAYS_90 -> "90D"
                AnalyticsRange.MONTHS_6 -> "6M"
                AnalyticsRange.YEAR_1 -> "1Y"
                AnalyticsRange.ALL -> "All"
            }
            FilterChip(selected = selected == range, onClick = { select(range) }, label = { Text(label) })
        }
    }
}

private fun convertChartWeights(
    points: List<ChartPoint>,
    unitPreference: UnitPreference,
): List<ChartPoint> = points.map { point ->
    point.copy(value = (toDisplayWeight(point.value.toDouble(), unitPreference) ?: 0.0).toFloat())
}

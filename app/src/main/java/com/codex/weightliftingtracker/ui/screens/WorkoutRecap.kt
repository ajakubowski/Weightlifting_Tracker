package com.codex.weightliftingtracker.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.codex.weightliftingtracker.analytics.personalRecords
import com.codex.weightliftingtracker.data.repository.HistoryRepository
import com.codex.weightliftingtracker.domain.model.ActiveSession
import com.codex.weightliftingtracker.domain.model.SettingsState
import com.codex.weightliftingtracker.ui.components.display
import com.codex.weightliftingtracker.ui.components.formatWeight
import kotlin.math.abs

@Composable
internal fun TimerPrompt(
    session: ActiveSession, stale: Boolean, completed: Int, resume: () -> Unit,
    finish: () -> Unit, discard: () -> Unit, back: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = back,
        title = { Text(if (stale) "Continue this workout?" else "Workout paused") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${session.workoutName} · Started ${startDate(session.startedAt)}")
                Text("$completed sets complete · ${elapsedTime(session.activeMillis / 1000)} recorded")
                if (stale) Text("The timer has been idle for at least 6 hours. The unverified gap won't count as training. Your sets are saved.")
                if (completed > 0) OutlinedButton(onClick = finish, modifier = Modifier.fillMaxWidth()) { Text("Finish workout") }
                TextButton(onClick = discard) { Text("Discard workout", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { Button(onClick = resume) { Text(if (stale) "Continue" else "Resume timer") } },
        dismissButton = { TextButton(onClick = back) { Text("Back to plan") } },
    )
}

@Composable
internal fun FinishPrompt(
    session: ActiveSession, records: Int, cancel: () -> Unit, review: (Int) -> Unit, finish: () -> Unit,
) {
    val sets = session.exercises.flatMap { it.sets }
    AlertDialog(
        onDismissRequest = cancel,
        title = { Text("Finish workout?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${sets.count { it.completed }} of ${sets.size} sets complete. Only checked sets count toward totals. This session will become read-only.")
                if (records > 0) Text("Personal records: $records")
                val skipped = session.exercises.withIndex().filter { it.value.skipped }
                if (skipped.isNotEmpty()) Text("Skipped lifts", fontWeight = FontWeight.Bold)
                skipped.forEach { (index, exercise) ->
                    OutlinedButton(onClick = { review(index) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Return to ${exercise.exerciseName}")
                    }
                }
            }
        },
        confirmButton = { Button(onClick = finish) { Text("Finish") } },
        dismissButton = { TextButton(onClick = cancel) { Text("Cancel") } },
    )
}

@Composable
internal fun WorkoutRecap(
    session: ActiveSession, settings: SettingsState, history: HistoryRepository, done: () -> Unit,
) {
    val summaries by remember(history) { history.observeHistory() }.collectAsState(initial = emptyList())
    val current = summaries.firstOrNull { it.id == session.id }
    val previous = summaries.firstOrNull {
        it.id != session.id && it.templateId == session.templateId &&
            (session.templateId != null || (session.workoutName == "Quick workout" &&
                it.workoutName == session.workoutName && it.exerciseNames == current?.exerciseNames))
    }
    val records = session.personalRecords()
    val unit = settings.unitPreference
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Workout complete", style = MaterialTheme.typography.headlineMedium)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(listOf(session.workoutName, session.focusName).filter { it.isNotBlank() }.distinct().joinToString(" · "),
                style = MaterialTheme.typography.titleLarge)
            val trained = session.exercises.count { lift -> lift.sets.any { it.completed } }
            val complete = session.exercises.count { it.sets.isNotEmpty() && it.sets.all { row -> row.completed } }
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Training time  ${elapsedTime(session.durationSeconds ?: 0)}", style = MaterialTheme.typography.titleLarge)
                    Text("$complete of ${session.exercises.size} exercises complete · $trained trained")
                    if (current != null) {
                        Text("${current.totalSets} sets · ${formatWeight(current.totalVolumeKg, unit)} lifted")
                    }
                }
            }
            if (current != null && previous != null) {
                Text("Compared with ${startDate(previous.completedAt)}", fontWeight = FontWeight.Bold)
                val delta = current.totalVolumeKg - previous.totalVolumeKg
                val sets = current.totalSets - previous.totalSets
                val volume = (if (delta > 0) "+" else if (delta < 0) "-" else "") + formatWeight(abs(delta), unit)
                Text("$volume volume · ${if (sets > 0) "+" else ""}$sets sets")
            } else if (current != null) Text("No previous matching workout.")
            Text("Personal records: ${records.size}", style = MaterialTheme.typography.titleMedium)
            for (lift in session.exercises) {
                for (set in lift.sets) {
                    records[set.id]?.let { Text("${lift.exerciseName} · ${it.score.display(unit)}", color = MaterialTheme.colorScheme.primary) }
                }
            }
            HorizontalDivider()
            session.exercises.forEach { lift ->
                val count = lift.sets.count { it.completed }
                Text("${lift.exerciseName} · $count/${lift.sets.size}" + if (lift.skipped) " · Skipped" else "")
            }
        }
        Button(onClick = done, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Done") }
    }
}

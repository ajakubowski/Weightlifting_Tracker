package com.codex.weightliftingtracker.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import com.codex.weightliftingtracker.ui.components.ExercisePickerDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import kotlinx.coroutines.launch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.codex.weightliftingtracker.di.AppContainer
import com.codex.weightliftingtracker.domain.model.TemplateSummary
import com.codex.weightliftingtracker.ui.components.EmptyState
import com.codex.weightliftingtracker.ui.components.ConfirmAction
import com.codex.weightliftingtracker.ui.components.SectionHeader
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

data class TodayPlanUiState(
    val activeSessionId: Long? = null,
    val paused: Boolean = false,
    val activeSessionName: String? = null,
    val progress: String = "",
    val suggestedTemplate: TemplateSummary? = null,
    val templates: List<TemplateSummary> = emptyList(),
)

class TodayPlanViewModel(
    private val container: AppContainer,
) : ViewModel() {
    fun restore(id: Long) {
        viewModelScope.launch { container.templateRepository.archiveTemplate(id, false) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<TodayPlanUiState> = combine(
        container.templateRepository.observeTemplates(),
        container.resumeActiveSessionUseCase(),
    ) { templates, activeSession ->
        templates to activeSession
    }.mapLatest { (templates, activeSession) ->
        TodayPlanUiState(
            activeSessionId = activeSession?.id,
            paused = activeSession != null && activeSession.timerStartedAt == null,
            activeSessionName = activeSession?.let { listOf(it.workoutName, it.focusName).filter(String::isNotBlank).distinct().joinToString(" \u00b7 ") },
            progress = activeSession?.exercises?.flatMap { it.sets }?.let { sets ->
                "${sets.count { it.completed }} of ${sets.size} sets complete\nStarted ${startDate(activeSession.startedAt)}"
            }.orEmpty(),
            suggestedTemplate = container.getSuggestedNextTemplateUseCase(templates),
            templates = templates,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TodayPlanUiState(),
    )
}

@Composable
fun TodayPlanScreen(
    container: AppContainer,
    onOpenTemplate: (Long) -> Unit,
    onResumeSession: (Long) -> Unit,
    onStartTemplate: (Long) -> Unit,
    onCreateTemplate: () -> Unit = {},
) {
    val vm: TodayPlanViewModel = viewModel(
        factory = viewModelFactory { initializer { TodayPlanViewModel(container) } },
    )
    val state by vm.uiState.collectAsState()

    var archived by rememberSaveable { mutableStateOf(false) }
    val templates = state.templates.filter { it.isArchived == archived }
    val activeId = state.activeSessionId
    val next = state.suggestedTemplate
    var picking by rememberSaveable { mutableStateOf(false) }
    var starting by remember { mutableStateOf(false) }
    var startError by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var discard by rememberSaveable(activeId) { mutableStateOf(false) }
    if (discard && activeId != null) {
        ConfirmAction(
            "Discard ${state.activeSessionName}?",
            "${state.progress}\n\nThe session will no longer be available to resume and won't count in History. Your exercise library and plans will stay intact.",
            "Discard", { discard = false },
        ) {
            discard = false
            vm.viewModelScope.launch { container.sessionRepository.abandonSession(activeId) }
        }
    }
    if (picking) {
        ExercisePickerDialog(container, quick = true, onDismiss = { picking = false }) { picked ->
            picking = false
            starting = true
            startError = false
            scope.launch {
                try {
                    val id = container.sessionRepository.startQuickWorkout(picked.map { it.id })
                    withContext(Dispatchers.Main.immediate) { onResumeSession(id) }
                } catch (e: android.database.SQLException) {
                    startError = true
                } catch (e: IllegalArgumentException) {
                    startError = true
                } finally {
                    starting = false
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionHeader("Today", modifier = Modifier.weight(1f))
                TextButton(onClick = onCreateTemplate) { Text("New template") }
            }
        }
        if (activeId != null || next != null) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            when {
                                state.paused -> "Paused"
                                activeId != null -> "In progress"
                                else -> "Up next"
                            },
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold,
                        )
                        if (activeId != null) {
                            TextButton(onClick = { discard = true }) { Text("Discard", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                    Text(
                        state.activeSessionName ?: next?.displayName().orEmpty(),
                        style = MaterialTheme.typography.headlineLarge,
                    )
                    Text(if (activeId != null) state.progress else exerciseCountLabel(next?.exerciseCount ?: 0))
                    Button(
                        onClick = {
                            if (activeId != null) onResumeSession(activeId)
                            else next?.let { onStartTemplate(it.id) }
                        },
                        enabled = !starting,
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    ) {
                        Text(if (activeId != null) "Resume workout" else "Start workout")
                    }
                }
            }
        }
        if (activeId == null) {
            item {
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !starting,
                    onClick = { picking = true },
                ) { Text("Quick workout") }
                if (startError) Text("Could not start this workout. Check your library and storage.", color = MaterialTheme.colorScheme.error)
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (archived) "Archived" else "Rotation", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                if (archived || state.templates.any { it.isArchived }) {
                    TextButton(onClick = { archived = !archived }) {
                        Text(if (archived) "Show rotation" else "Archived")
                    }
                }
            }
        }
        if (templates.isEmpty()) {
            item {
                if (archived) Text("No archived days")
                else EmptyState("No templates", "Create a day or restore one from Settings.")
            }
        }
        items(templates, key = { it.id }) { template ->
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .clickable(enabled = !archived) { onOpenTemplate(template.id) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(template.displayName(), fontWeight = FontWeight.SemiBold)
                        val status = if (template.isActive) "" else " \u00b7 Paused"
                        Text("${exerciseCountLabel(template.exerciseCount)}$status", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (archived) {
                        IconButton(onClick = { vm.restore(template.id) }) {
                            Icon(Icons.Rounded.Unarchive, "Restore ${template.name}")
                        }
                    } else if (activeId == null && template.exerciseCount > 0) {
                        IconButton(onClick = { onStartTemplate(template.id) }) {
                            Icon(Icons.Rounded.PlayArrow, "Start ${template.name}", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                HorizontalDivider()
            }
        }
    }
}

private fun exerciseCountLabel(count: Int) = if (count == 1) "1 exercise" else "$count exercises"

private fun TemplateSummary.displayName() = listOf(name, dayCode, focusName)
    .filter { it.isNotBlank() }.distinct().joinToString(" \u00b7 ")

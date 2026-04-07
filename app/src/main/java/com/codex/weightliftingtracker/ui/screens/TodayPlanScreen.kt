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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.codex.weightliftingtracker.ui.components.Pill
import com.codex.weightliftingtracker.ui.components.SectionHeader
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

data class TodayPlanUiState(
    val activeSessionId: Long? = null,
    val activeSessionName: String? = null,
    val suggestedTemplate: TemplateSummary? = null,
    val templates: List<TemplateSummary> = emptyList(),
)

class TodayPlanViewModel(
    private val container: AppContainer,
) : ViewModel() {
    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<TodayPlanUiState> = combine(
        container.templateRepository.observeTemplates(),
        container.resumeActiveSessionUseCase(),
    ) { templates, activeSession ->
        templates to activeSession
    }.mapLatest { (templates, activeSession) ->
        TodayPlanUiState(
            activeSessionId = activeSession?.id,
            activeSessionName = activeSession?.workoutName,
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

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            SectionHeader(
                title = "Today / Plan",
                subtitle = "Resume an active session or jump into the next rotation day.",
            )
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onCreateTemplate) { Text("New Template") }
            }
        }
        if (state.activeSessionId != null) {
            item {
                val activeSessionId = state.activeSessionId ?: 0L
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Active workout", style = MaterialTheme.typography.labelLarge)
                        Text(
                            state.activeSessionName ?: "Resume session",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Button(onClick = { onResumeSession(activeSessionId) }) {
                            Text("Resume workout")
                        }
                    }
                }
            }
        }
        state.suggestedTemplate?.let { template ->
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Suggested next day", style = MaterialTheme.typography.labelLarge)
                        Text(template.dayCode, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(template.focusName, style = MaterialTheme.typography.bodyLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill("${template.exerciseCount} exercises")
                            if (template.isActive) Pill("Active")
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(onClick = { onStartTemplate(template.id) }) {
                                Text("Start workout")
                            }
                            TextButton(onClick = { onOpenTemplate(template.id) }) {
                                Text("View template")
                            }
                        }
                    }
                }
            }
        }
        if (state.templates.isEmpty()) {
            item {
                EmptyState(
                    title = "No templates yet",
                    body = "Create your first workout day template, then start logging sessions from it.",
                )
            }
        } else {
            items(state.templates, key = { it.id }) { template ->
                TemplateSummaryCard(
                    template = template,
                    onOpenTemplate = { onOpenTemplate(template.id) },
                    onStartTemplate = { onStartTemplate(template.id) },
                )
            }
        }
    }
}

@Composable
private fun TemplateSummaryCard(
    template: TemplateSummary,
    onOpenTemplate: () -> Unit,
    onStartTemplate: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenTemplate),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(template.dayCode, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(template.focusName, style = MaterialTheme.typography.bodyMedium)
                }
                Pill("${template.exerciseCount} lifts")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onStartTemplate) { Text("Start") }
                TextButton(onClick = onOpenTemplate) { Text("Open") }
            }
        }
    }
}

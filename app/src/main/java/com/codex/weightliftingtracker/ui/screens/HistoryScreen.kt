package com.codex.weightliftingtracker.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import com.codex.weightliftingtracker.domain.model.AnalyticsRange
import com.codex.weightliftingtracker.analytics.rangeStart
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.codex.weightliftingtracker.di.AppContainer
import com.codex.weightliftingtracker.ui.components.EmptyState
import com.codex.weightliftingtracker.ui.components.SectionHeader
import com.codex.weightliftingtracker.ui.components.formatWeight
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val historyFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy")

class HistoryViewModel(container: AppContainer) : ViewModel() {
    val history = container.historyRepository.observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

@Composable
fun HistoryScreen(
    container: AppContainer,
    onOpenSession: (Long) -> Unit,
) {
    val vm: HistoryViewModel = viewModel(
        factory = viewModelFactory { initializer { HistoryViewModel(container) } },
    )
    val history by vm.history.collectAsState()
    val settings by container.settingsRepository.settings.collectAsState(initial = com.codex.weightliftingtracker.domain.model.SettingsState())
    var query by rememberSaveable { mutableStateOf("") }
    var range by rememberSaveable { mutableStateOf(AnalyticsRange.ALL) }
    val start = rangeStart(range) ?: Long.MIN_VALUE

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            SectionHeader(
                title = "History",
                subtitle = "Search by date, workout, exercise or equipment.",
            )
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search history") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item { RangeSelector(range) { range = it } }
        val filtered = history.filter { session ->
            if (session.completedAt < start) return@filter false
            val date = Instant.ofEpochMilli(session.completedAt).atZone(ZoneId.systemDefault()).toLocalDate()
            val fields = listOf(session.workoutName, session.focusName, date.toString(), date.format(historyFormatter)) +
                session.exerciseNames + session.equipmentNames
            fields.any { it.contains(query.trim(), ignoreCase = true) }
        }
        if (filtered.isEmpty()) {
            item {
                EmptyState(
                    title = if (history.isEmpty()) "No history yet" else "No matches",
                    body = if (history.isEmpty()) "Finished workouts will show up here." else "Try another search or time range.",
                )
            }
        } else {
            items(filtered, key = { it.id }) { session ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenSession(session.id) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    androidx.compose.foundation.layout.Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            listOf(session.workoutName, session.focusName).filter(String::isNotBlank).distinct().joinToString(" · "),
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        )
                        Text(
                            Instant.ofEpochMilli(session.completedAt)
                                .atZone(ZoneId.systemDefault())
                                .toLocalDate()
                                .format(historyFormatter),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(session.exerciseNames.joinToString(" • "), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${session.totalSets} sets • ${formatWeight(session.totalVolumeKg, settings.unitPreference)} volume",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
    }
}

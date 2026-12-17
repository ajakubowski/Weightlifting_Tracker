package com.codex.weightliftingtracker.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.codex.weightliftingtracker.di.AppContainer
import com.codex.weightliftingtracker.domain.model.ExerciseDraft
import com.codex.weightliftingtracker.domain.model.ExerciseItem
import com.codex.weightliftingtracker.domain.model.SettingsState

@Composable
fun ExercisePickerDialog(
    container: AppContainer,
    quick: Boolean = false,
    onDismiss: () -> Unit,
    onPick: (List<ExerciseItem>) -> Unit,
) {
    val source = remember(container) { container.exerciseRepository.observeExercises() }
    val exercises by source.collectAsState(initial = emptyList())
    var selected by rememberSaveable { mutableStateOf(longArrayOf()) }
    var query by rememberSaveable { mutableStateOf("") }
    var creating by rememberSaveable { mutableStateOf(false) }
    val filtered = exercises.filter { exercise ->
        listOfNotNull(exercise.name, exercise.equipmentName, exercise.category).any { it.contains(query.trim(), true) }
    }
    val byId = exercises.associateBy { it.id }
    val picks = selected.toList().mapNotNull { byId[it] }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Close picker") }
                    if (picks.isEmpty()) {
                        Text(if (quick) "Quick workout" else "Add exercises", style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f))
                    } else {
                        Button(
                            enabled = picks.size == selected.size,
                            onClick = { onPick(picks) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            val count = picks.size
                            Text(when {
                                quick -> "Start workout ($count)"
                                count == 1 -> "Add 1 exercise"
                                else -> "Add $count exercises"
                            })
                        }
                    }
                    TextButton(onClick = { creating = true }) {
                        Icon(Icons.Rounded.Add, null)
                        Text("New")
                    }
                }
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), label = { Text("Exercise, equipment or category") },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, "Clear search") }
                    },
                )
                if (picks.isEmpty()) Text("Select exercises in order", style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(top = 6.dp))
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(vertical = 8.dp)) {
                    if (filtered.isEmpty()) item {
                        Text("No matches. Tap New to save a lift to your library.", Modifier.padding(vertical = 16.dp))
                    }
                    items(filtered, key = { it.id }) { exercise ->
                        val index = selected.indexOf(exercise.id)
                        val checked = index >= 0
                        Row(
                            Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox) {
                                selected = if (it) selected + exercise.id else selected.filterNot { id -> id == exercise.id }.toLongArray()
                            }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(exercise.name, style = MaterialTheme.typography.titleMedium)
                                Text(listOfNotNull(exercise.equipmentName, exercise.category ?: exercise.trackingType.label()).joinToString(" · "),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                            }
                            if (checked) {
                                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.primary) {
                                    Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { Text("${index + 1}") }
                                }
                            } else Icon(Icons.Rounded.Add, null, Modifier.size(32.dp).padding(4.dp))
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    if (creating) {
        val gear = remember(container) { container.equipmentRepository.observeEquipment() }
        val equipment by gear.collectAsState(initial = emptyList())
        val settings by container.settingsRepository.settings.collectAsState(initial = SettingsState())
        ExerciseEditorDialog(
            initial = ExerciseDraft(name = query.trim()),
            equipmentItems = equipment, settings = settings,
            onDismiss = { creating = false },
            saveEquipment = { container.saveEquipmentToLibraryUseCase(it) },
            onSave = {
                selected = selected + container.saveExerciseToLibraryUseCase(it)
                query = ""
                creating = false
            },
        )
    }
}

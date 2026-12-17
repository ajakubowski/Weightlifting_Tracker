package com.codex.weightliftingtracker.ui.screens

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
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import com.codex.weightliftingtracker.ui.components.ConfirmAction
import com.codex.weightliftingtracker.ui.components.label
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.codex.weightliftingtracker.domain.model.EquipmentDraft
import com.codex.weightliftingtracker.domain.model.EquipmentItem
import com.codex.weightliftingtracker.domain.model.ExerciseDraft
import com.codex.weightliftingtracker.domain.model.ExerciseItem
import com.codex.weightliftingtracker.ui.components.EquipmentEditorDialog
import com.codex.weightliftingtracker.ui.components.ExerciseEditorDialog
import com.codex.weightliftingtracker.ui.components.SectionHeader
import com.codex.weightliftingtracker.ui.components.formatWeight
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LibraryViewModel(
    private val container: AppContainer,
) : ViewModel() {
    val exercises = container.exerciseRepository.observeExercises(includeArchived = true)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val equipment = container.equipmentRepository.observeEquipment()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    suspend fun saveEquipment(draft: EquipmentDraft) = container.saveEquipmentToLibraryUseCase(draft)
    suspend fun saveExercise(draft: ExerciseDraft) = container.saveExerciseToLibraryUseCase(draft)
    suspend fun toggleExerciseArchive(item: ExerciseItem) =
        container.exerciseRepository.archiveExercise(item.id, !item.isArchived)

    suspend fun toggleEquipmentArchive(item: EquipmentItem) =
        container.equipmentRepository.archiveEquipment(item.id, !item.isArchived)

    suspend fun deleteExercise(item: ExerciseItem) = container.exerciseRepository.safeDeleteExercise(item.id)
    suspend fun deleteEquipment(item: EquipmentItem) = container.equipmentRepository.safeDeleteEquipment(item.id)
}

@Composable
fun LibraryScreen(container: AppContainer) {
    val vm: LibraryViewModel = viewModel(
        factory = viewModelFactory { initializer { LibraryViewModel(container) } },
    )
    val exercises by vm.exercises.collectAsState()
    val equipment by vm.equipment.collectAsState()
    val settings by container.settingsRepository.settings.collectAsState(initial = com.codex.weightliftingtracker.domain.model.SettingsState())
    var search by rememberSaveable { mutableStateOf("") }
    var archived by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf("exercises") }
    var editingExercise by remember { mutableStateOf<ExerciseDraft?>(null) }
    var editingEquipment by remember { mutableStateOf<EquipmentDraft?>(null) }

    val context = LocalContext.current
    var pendingDelete by remember { mutableStateOf<Pair<String, suspend () -> Boolean>?>(null) }
    pendingDelete?.let { (name, remove) ->
        ConfirmAction("Delete $name?", "Items used by plans or history will be archived instead. Other items will be permanently deleted.",
            "Delete", { pendingDelete = null }) {
            pendingDelete = null
            vm.viewModelScope.launch {
                val message = if (remove()) "Deleted" else "Still in use. Archived instead."
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }
    val shownExercises = exercises.filter {
        it.isArchived == archived && (it.name.contains(search.trim(), true) ||
            it.equipmentName?.contains(search.trim(), true) == true)
    }
    val shownEquipment = equipment.filter { it.isArchived == archived && it.name.contains(search.trim(), true) }
    editingExercise?.let { draft ->
        ExerciseEditorDialog(
            initial = draft,
            equipmentItems = equipment,
            onDismiss = { editingExercise = null },
            onSave = {
                vm.saveExercise(it)
                if (draft.id == null) { archived = false; search = "" }
                editingExercise = null
            },
            settings = settings,
            saveEquipment = vm::saveEquipment,
        )
    }

    editingEquipment?.let { draft ->
        EquipmentEditorDialog(
            initial = draft,
            settings = settings,
            onDismiss = { editingEquipment = null },
            onSave = {
                vm.saveEquipment(it)
                if (draft.id == null) { archived = false; search = "" }
                editingEquipment = null
            },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            SectionHeader(
                title = "Library",
                subtitle = "Create each exercise or equipment item once, then reuse it everywhere.",
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilterChip(tab == "exercises", { tab = "exercises"; search = "" }, { Text("Exercises") })
                FilterChip(tab == "equipment", { tab = "equipment"; search = "" }, { Text("Equipment") })
            }
        }
        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Search library") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = {
                    if (tab == "exercises") editingExercise = ExerciseDraft() else editingEquipment = EquipmentDraft()
                }) {
                    Text(if (tab == "exercises") "New exercise" else "New equipment")
                }
                FilterChip(archived, { archived = !archived }, { Text("Archived") })
            }
        }
        if (if (tab == "exercises") shownExercises.isEmpty() else shownEquipment.isEmpty()) {
            item { Text(if (archived) "No archived items match." else "No matching items.") }
        }
        if (tab == "exercises") {
            items(
                items = shownExercises,
                key = { "lift-${it.id}" },
            ) { exercise ->
                LibraryExerciseCard(
                    exercise = exercise,
                    unitPreference = settings.unitPreference,
                    onEdit = { editingExercise = exercise.toDraft() },
                    onArchive = {
                        vm.viewModelScope.launch { vm.toggleExerciseArchive(exercise) }
                    },
                    onDelete = {
                        pendingDelete = exercise.name to suspend { vm.deleteExercise(exercise) }
                    },
                )
            }
        } else {
            items(
                items = shownEquipment,
                key = { "equipment-${it.id}" },
            ) { item ->
                LibraryEquipmentCard(
                    equipment = item,
                    unitPreference = settings.unitPreference,
                    onEdit = { editingEquipment = item.toDraft() },
                    onArchive = {
                        vm.viewModelScope.launch { vm.toggleEquipmentArchive(item) }
                    },
                    onDelete = {
                        pendingDelete = item.name to suspend { vm.deleteEquipment(item) }
                    },
                )
            }
        }
    }
}

@Composable
private fun LibraryExerciseCard(
    exercise: ExerciseItem,
    unitPreference: com.codex.weightliftingtracker.domain.model.UnitPreference,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(exercise.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                listOfNotNull(
                    exercise.equipmentName,
                    exercise.equipmentBaseWeightKg?.let { "Base ${formatWeight(it, unitPreference)}" },
                    exercise.category,
                    exercise.trackingType.label(),
                    if (exercise.isArchived) "Archived" else null,
                ).joinToString(" • "),
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onEdit) { Text("Edit") }
                TextButton(onClick = onArchive) { Text(if (exercise.isArchived) "Restore" else "Archive") }
                TextButton(onClick = onDelete) { Text("Delete") }
            }
        }
    }
}

@Composable
private fun LibraryEquipmentCard(
    equipment: EquipmentItem,
    unitPreference: com.codex.weightliftingtracker.domain.model.UnitPreference,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(equipment.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                listOfNotNull(
                    equipment.baseWeightKg?.let { "Base ${formatWeight(it, unitPreference)}" },
                    if (equipment.isArchived) "Archived" else null,
                ).joinToString(" • "),
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onEdit) { Text("Edit") }
                TextButton(onClick = onArchive) { Text(if (equipment.isArchived) "Restore" else "Archive") }
                TextButton(onClick = onDelete) { Text("Delete") }
            }
        }
    }
}

private fun ExerciseItem.toDraft() = ExerciseDraft(
    id = id,
    name = name,
    equipmentId = equipmentId,
    category = category,
    isBodyweight = isBodyweight,
    isUnilateral = isUnilateral,
    trackingType = trackingType,
    limbMode = limbMode,
    isArchived = isArchived,
)

private fun EquipmentItem.toDraft() = EquipmentDraft(
    id = id,
    name = name,
    baseWeightKg = baseWeightKg,
    isArchived = isArchived,
)

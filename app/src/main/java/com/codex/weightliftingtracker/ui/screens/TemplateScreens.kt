package com.codex.weightliftingtracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import com.codex.weightliftingtracker.domain.model.TemplateDetail
import com.codex.weightliftingtracker.domain.model.TemplateDraft
import com.codex.weightliftingtracker.domain.model.TemplateExerciseDraft
import com.codex.weightliftingtracker.ui.components.EmptyState
import com.codex.weightliftingtracker.ui.components.EquipmentEditorDialog
import com.codex.weightliftingtracker.ui.components.ExerciseEditorDialog
import com.codex.weightliftingtracker.ui.components.ExercisePickerDialog
import com.codex.weightliftingtracker.ui.components.LabeledValueRow
import com.codex.weightliftingtracker.ui.components.SectionHeader
import com.codex.weightliftingtracker.ui.components.formatWeight
import com.codex.weightliftingtracker.ui.components.formatWeightInput
import com.codex.weightliftingtracker.ui.components.parseWeightInput
import com.codex.weightliftingtracker.ui.components.unitLabel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TemplateDetailViewModel(
    private val container: AppContainer,
    private val templateId: Long,
) : ViewModel() {
    val template = container.templateRepository.observeTemplateDetail(templateId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    suspend fun startWorkout(): Long = container.startWorkoutSessionUseCase(templateId)
    suspend fun duplicate() = container.templateRepository.duplicateTemplate(templateId)
    suspend fun archive(archived: Boolean) = container.templateRepository.archiveTemplate(templateId, archived)
    suspend fun delete() = container.templateRepository.deleteTemplate(templateId)
}

@Composable
fun TemplateDetailScreen(
    container: AppContainer,
    templateId: Long,
    onEdit: (Long) -> Unit,
    onOpenExercise: (Long) -> Unit,
    onStart: (Long) -> Unit,
    onDone: () -> Unit,
) {
    val vm: TemplateDetailViewModel = viewModel(
        key = "template-detail-$templateId",
        factory = viewModelFactory { initializer { TemplateDetailViewModel(container, templateId) } },
    )
    val template by vm.template.collectAsState()
    val settings by container.settingsRepository.settings.collectAsState(initial = com.codex.weightliftingtracker.domain.model.SettingsState())

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            SectionHeader(
                title = template?.name ?: "Template",
                subtitle = template?.focusName ?: "Loading...",
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    vm.viewModelScope.launch {
                        onStart(vm.startWorkout())
                    }
                }) { Text("Start workout") }
                TextButton(onClick = { onEdit(templateId) }) { Text("Edit") }
                TextButton(onClick = {
                    vm.viewModelScope.launch { vm.duplicate() }
                }) { Text("Duplicate") }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    vm.viewModelScope.launch {
                        vm.archive(true)
                        onDone()
                    }
                }) { Text("Archive") }
                TextButton(onClick = {
                    vm.viewModelScope.launch {
                        vm.delete()
                        onDone()
                    }
                }) { Text("Delete") }
            }
        }
        val detail = template
        if (detail == null) {
            item { EmptyState("Loading template", "Pulling the latest template details from storage.") }
        } else {
            itemsIndexed(detail.exercises, key = { _, item -> item.templateExerciseId }) { index, exercise ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(onClick = { onOpenExercise(exercise.exerciseId) }) {
                            Text("${index + 1}. ${exercise.exerciseName}")
                        }
                        LabeledValueRow("Prescription", "${exercise.prescribedSets} x ${exercise.prescribedRepText}")
                        exercise.equipmentName?.let {
                            val equipmentValue = listOfNotNull(
                                it,
                                exercise.equipmentBaseWeightKg?.let { base -> "bar ${formatWeight(base, settings.unitPreference)}" },
                            ).joinToString(" • ")
                            LabeledValueRow("Equipment", equipmentValue)
                        }
                        exercise.notes?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            }
        }
    }
}

class TemplateEditorViewModel(
    private val container: AppContainer,
    templateId: Long?,
) : ViewModel() {
    private val draftState = MutableStateFlow(TemplateDraft(id = templateId))

    val draft: StateFlow<TemplateDraft> = draftState
    val exerciseLibrary = container.exerciseRepository.observeExercises(includeArchived = false)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val equipmentLibrary = container.equipmentRepository.observeEquipment()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        if (templateId != null) {
            viewModelScope.launch {
                container.templateRepository.observeTemplateDetail(templateId).filterNotNull().first().let { detail ->
                    draftState.value = detail.toDraft()
                }
            }
        }
    }

    fun updateDraft(update: TemplateDraft.() -> TemplateDraft) {
        draftState.value = draftState.value.update()
    }

    fun addExercise(exercise: ExerciseItem) {
        draftState.value = draftState.value.copy(
            exercises = draftState.value.exercises + TemplateExerciseDraft(
                exerciseId = exercise.id,
                exerciseName = exercise.name,
                equipmentName = exercise.equipmentName,
                equipmentBaseWeightKg = exercise.equipmentBaseWeightKg,
                trackingType = exercise.trackingType,
                limbMode = exercise.limbMode,
                prescribedSets = 3,
                prescribedRepText = "8-10",
            ),
        )
    }

    fun updateExercise(index: Int, update: TemplateExerciseDraft.() -> TemplateExerciseDraft) {
        draftState.value = draftState.value.copy(
            exercises = draftState.value.exercises.mapIndexed { currentIndex, item ->
                if (currentIndex == index) item.update() else item
            },
        )
    }

    fun removeExercise(index: Int) {
        draftState.value = draftState.value.copy(
            exercises = draftState.value.exercises.filterIndexed { currentIndex, _ -> currentIndex != index },
        )
    }

    fun moveExercise(index: Int, direction: Int) {
        val target = index + direction
        if (target !in draftState.value.exercises.indices) return
        val mutable = draftState.value.exercises.toMutableList()
        val current = mutable[index]
        mutable[index] = mutable[target]
        mutable[target] = current
        draftState.value = draftState.value.copy(exercises = mutable)
    }

    suspend fun saveTemplate(): Long = container.templateRepository.saveTemplate(draftState.value)
    suspend fun saveExercise(draft: ExerciseDraft): Long = container.saveExerciseToLibraryUseCase(draft)
    suspend fun saveEquipment(draft: EquipmentDraft): Long = container.saveEquipmentToLibraryUseCase(draft)
}

@Composable
fun TemplateEditorScreen(
    container: AppContainer,
    templateId: Long?,
    onDone: (Long?) -> Unit,
) {
    val vm: TemplateEditorViewModel = viewModel(
        key = "template-editor-${templateId ?: "new"}",
        factory = viewModelFactory { initializer { TemplateEditorViewModel(container, templateId) } },
    )
    val draft by vm.draft.collectAsState()
    val exercises by vm.exerciseLibrary.collectAsState()
    val equipment by vm.equipmentLibrary.collectAsState()
    val settings by container.settingsRepository.settings.collectAsState(initial = com.codex.weightliftingtracker.domain.model.SettingsState())
    var showExercisePicker by remember { mutableStateOf(false) }
    var showExerciseDialog by remember { mutableStateOf(false) }
    var showEquipmentDialog by remember { mutableStateOf(false) }

    if (showExercisePicker) {
        ExercisePickerDialog(
            exercises = exercises,
            onDismiss = { showExercisePicker = false },
            onPick = {
                vm.addExercise(it)
                showExercisePicker = false
            },
            onCreateNew = {
                showExercisePicker = false
                showExerciseDialog = true
            },
        )
    }

    if (showExerciseDialog) {
        ExerciseEditorDialog(
            equipmentItems = equipment.filterNot { it.isArchived },
            onDismiss = { showExerciseDialog = false },
            onSave = { exerciseDraft ->
                vm.viewModelScope.launch {
                    val id = vm.saveExercise(exerciseDraft)
                    val selectedEquipment = equipment.firstOrNull { it.id == exerciseDraft.equipmentId }?.name
                    vm.addExercise(
                        ExerciseItem(
                            id = id,
                            name = exerciseDraft.name,
                            equipmentId = exerciseDraft.equipmentId,
                            equipmentName = selectedEquipment,
                            equipmentBaseWeightKg = equipment.firstOrNull { it.id == exerciseDraft.equipmentId }?.baseWeightKg,
                            category = exerciseDraft.category,
                            isBodyweight = exerciseDraft.isBodyweight,
                            isUnilateral = exerciseDraft.isUnilateral,
                            trackingType = exerciseDraft.trackingType,
                            limbMode = exerciseDraft.limbMode,
                            isArchived = false,
                        ),
                    )
                    showExerciseDialog = false
                }
            },
            onCreateEquipment = { showEquipmentDialog = true },
        )
    }

    if (showEquipmentDialog) {
        EquipmentEditorDialog(
            unitPreference = settings.unitPreference,
            onDismiss = { showEquipmentDialog = false },
            onSave = { equipmentDraft ->
                vm.viewModelScope.launch {
                    vm.saveEquipment(equipmentDraft)
                    showEquipmentDialog = false
                }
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
                title = if (templateId == null) "New template" else "Edit template",
                subtitle = "Build reusable day plans from your exercise library.",
            )
        }
        item {
            OutlinedTextField(
                value = draft.name,
                onValueChange = { vm.updateDraft { copy(name = it) } },
                label = { Text("Template name") },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            OutlinedTextField(
                value = draft.dayCode,
                onValueChange = { vm.updateDraft { copy(dayCode = it) } },
                label = { Text("Day code") },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            OutlinedTextField(
                value = draft.focusName,
                onValueChange = { vm.updateDraft { copy(focusName = it) } },
                label = { Text("Focus name") },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Active template")
                Switch(
                    checked = draft.isActive,
                    onCheckedChange = { vm.updateDraft { copy(isActive = it) } },
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { showExercisePicker = true }) { Text("Add exercise") }
                TextButton(onClick = {
                    vm.viewModelScope.launch {
                        onDone(vm.saveTemplate())
                    }
                }) { Text("Save template") }
            }
        }
        if (draft.exercises.isEmpty()) {
            item {
                EmptyState(
                    title = "No exercises yet",
                    body = "Pull from your exercise library or create a new exercise inline.",
                )
            }
        } else {
            itemsIndexed(draft.exercises) { index, exercise ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = exercise.exerciseName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        exercise.equipmentName?.let {
                            val equipmentText = listOfNotNull(
                                it,
                                exercise.equipmentBaseWeightKg?.let { base -> "bar ${formatWeight(base, settings.unitPreference)}" },
                            ).joinToString(" • ")
                            Text(text = equipmentText, style = MaterialTheme.typography.bodySmall)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = exercise.prescribedSets.toString(),
                                onValueChange = { value ->
                                    vm.updateExercise(index) {
                                        copy(prescribedSets = value.toIntOrNull() ?: prescribedSets)
                                    }
                                },
                                label = { Text("Sets") },
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = exercise.prescribedRepText,
                                onValueChange = { value ->
                                    vm.updateExercise(index) { copy(prescribedRepText = value) }
                                },
                                label = { Text("Rep target") },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        OutlinedTextField(
                            value = formatWeightInput(exercise.defaultWeightKg, settings.unitPreference),
                            onValueChange = { value ->
                                vm.updateExercise(index) { copy(defaultWeightKg = parseWeightInput(value, settings.unitPreference)) }
                            },
                            label = { Text("Default load (${unitLabel(settings.unitPreference)})") },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = exercise.notes.orEmpty(),
                            onValueChange = { value ->
                                vm.updateExercise(index) { copy(notes = value) }
                            },
                            label = { Text("Notes") },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { vm.moveExercise(index, -1) }) { Text("Move up") }
                            TextButton(onClick = { vm.moveExercise(index, 1) }) { Text("Move down") }
                            TextButton(onClick = { vm.removeExercise(index) }) { Text("Remove") }
                        }
                    }
                }
            }
        }
    }
}

private fun TemplateDetail.toDraft() = TemplateDraft(
    id = id,
    name = name,
    dayCode = dayCode,
    focusName = focusName,
    sortOrder = sortOrder,
    isActive = isActive,
    exercises = exercises.map {
        TemplateExerciseDraft(
            templateExerciseId = it.templateExerciseId,
            exerciseId = it.exerciseId,
            exerciseName = it.exerciseName,
            equipmentName = it.equipmentName,
            equipmentBaseWeightKg = it.equipmentBaseWeightKg,
            trackingType = it.trackingType,
            limbMode = it.limbMode,
            prescribedSets = it.prescribedSets,
            prescribedRepText = it.prescribedRepText,
            prescribedMinReps = it.prescribedMinReps,
            prescribedMaxReps = it.prescribedMaxReps,
            defaultWeightKg = it.defaultWeightKg,
            notes = it.notes,
        )
    },
)

package com.codex.weightliftingtracker.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.Alignment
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.rememberCoroutineScope
import com.codex.weightliftingtracker.domain.model.TrackingType
import com.codex.weightliftingtracker.ui.components.ConfirmAction
import com.codex.weightliftingtracker.ui.components.NumericField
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.codex.weightliftingtracker.domain.model.ExerciseItem
import com.codex.weightliftingtracker.domain.model.TemplateDetail
import com.codex.weightliftingtracker.domain.model.TemplateDraft
import com.codex.weightliftingtracker.domain.model.TemplateExerciseDraft
import com.codex.weightliftingtracker.ui.components.EmptyState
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
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class TemplateDetailViewModel(
    private val container: AppContainer,
    private val templateId: Long,
) : ViewModel() {
    val template = container.templateRepository.observeTemplateDetail(templateId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val active = container.database.sessionDao().observeActiveSession()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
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
    val active by vm.active.collectAsState()
    val scope = rememberCoroutineScope()
    var deleting by remember { mutableStateOf(false) }
    if (deleting) {
        ConfirmAction("Delete this template?", "Saved workouts will stay in History. Archive instead if you might use this plan again.",
            "Delete", { deleting = false }) {
            deleting = false
            scope.launch(Dispatchers.Main.immediate) {
                vm.delete()
                onDone()
            }
        }
    }
    val settings by container.settingsRepository.settings.collectAsState(initial = com.codex.weightliftingtracker.domain.model.SettingsState())

    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            SectionHeader(
                title = template?.name ?: "Template",
                subtitle = template?.focusName ?: "Loading...",
            )
        }
        val detail = template
        if (detail == null) {
            item { EmptyState("Loading template", "Pulling the latest template details from storage.") }
        } else {
            item {
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onStart(templateId) },
                    enabled = active != null || detail.exercises.isNotEmpty(),
                ) { Text(active?.let { "Resume ${it.workoutName}" } ?: "Start workout") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { onEdit(templateId) }) { Text("Edit plan") }
                    TextButton(onClick = { scope.launch(Dispatchers.Main.immediate) { onEdit(vm.duplicate()) } }) { Text("Duplicate") }
                }
                if (detail.exercises.isEmpty()) Text("Edit the plan to add an exercise before starting.")
            }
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
            item {
                Row {
                    TextButton(onClick = { scope.launch(Dispatchers.Main.immediate) { vm.archive(true); onDone() } }) { Text("Archive") }
                    TextButton(onClick = { deleting = true }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}

class TemplateEditorViewModel(
    private val container: AppContainer,
    templateId: Long?,
    sourceSessionId: Long?,
) : ViewModel() {
    private val draftState = MutableStateFlow(TemplateDraft(id = templateId))

    var original by mutableStateOf(if (templateId == null && sourceSessionId == null) draftState.value else null)
        private set
    val draft: StateFlow<TemplateDraft> = draftState

    init {
        if (sourceSessionId != null) {
            viewModelScope.launch {
                val source = container.sessionRepository.observeSession(sourceSessionId).first() ?: return@launch
                val library = container.exerciseRepository.observeExercises(includeArchived = true).first().associateBy { it.id }
                val exercises = source.exercises.mapNotNull { lift ->
                    val sets = lift.sets.count { it.completed }
                    if (sets == 0) return@mapNotNull null
                    val item = library[lift.exerciseId] ?: return@mapNotNull null
                    val target = when {
                        item.trackingType == lift.trackingType -> lift.prescribedRepText
                        item.trackingType == TrackingType.DURATION -> "30 sec"
                        else -> "8-10"
                    }
                    TemplateExerciseDraft(
                        exerciseId = item.id, exerciseName = item.name, equipmentName = item.equipmentName,
                        equipmentBaseWeightKg = item.equipmentBaseWeightKg, trackingType = item.trackingType,
                        limbMode = item.limbMode, prescribedSets = sets, prescribedRepText = target,
                    )
                }
                draftState.value = TemplateDraft(name = "${source.workoutName} copy", focusName = source.focusName, exercises = exercises)
                original = draftState.value
            }
        } else if (templateId != null) {
            viewModelScope.launch {
                container.templateRepository.observeTemplateDetail(templateId).filterNotNull().first().let { detail ->
                    draftState.value = detail.toDraft()
                    original = draftState.value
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
                prescribedRepText = if (exercise.trackingType == TrackingType.DURATION) "30 sec" else "8-10",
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
}

@Composable
fun TemplateEditorScreen(
    container: AppContainer,
    templateId: Long?,
    sourceSessionId: Long? = null,
    onDone: (Long?) -> Unit,
) {
    val vm: TemplateEditorViewModel = viewModel(
        key = "template-editor-${templateId ?: "new"}",
        factory = viewModelFactory { initializer { TemplateEditorViewModel(container, templateId, sourceSessionId) } },
    )
    val draft by vm.draft.collectAsState()
    val settings by container.settingsRepository.settings.collectAsState(initial = com.codex.weightliftingtracker.domain.model.SettingsState())
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    if (failed) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { failed = false },
            title = { Text("Could not save template") },
            text = { Text("Your draft is still open. Check storage and try again.") },
            confirmButton = { TextButton(onClick = { failed = false }) { Text("Keep editing") } },
        )
    }
    var confirmClose by remember { mutableStateOf(false) }
    val close = {
        if (!saving) {
            if (vm.original != null && draft != vm.original) confirmClose = true else onDone(null)
        }
    }
    BackHandler { close() }
    if (confirmClose) {
        ConfirmAction("Discard template edits?", "Unsaved changes to this plan will be lost. New library items are already saved.",
            "Discard", { confirmClose = false }) {
            confirmClose = false
            onDone(null)
        }
    }
    if (vm.original == null) {
        Text("Loading template...")
        return
    }
    val valid = draft.name.isNotBlank() && draft.exercises.isNotEmpty() &&
        draft.exercises.all { it.prescribedSets in 1..99 && it.prescribedRepText.isNotBlank() }
    val scope = rememberCoroutineScope()
    val save = {
        saving = true
        scope.launch(Dispatchers.Main.immediate) {
            val id = try {
                vm.saveTemplate()
            } catch (error: android.database.SQLException) {
                saving = false
                failed = true
                return@launch
            }
            onDone(id)
        }
        Unit
    }
    var showExercisePicker by rememberSaveable { mutableStateOf(false) }
    if (showExercisePicker) {
        ExercisePickerDialog(container, onDismiss = { showExercisePicker = false }) { picked ->
            picked.forEach(vm::addExercise)
            showExercisePicker = false
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = close) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                SectionHeader(title = if (templateId == null) "New template" else "Edit template")
            }
        }
        if (sourceSessionId != null) {
            item {
                Text("Uses completed set counts, original targets and today's library. Review the plan and give it a name. Workout notes and weights stay in History.")
            }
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
                TextButton(enabled = valid && !saving, onClick = save) { Text("Save template") }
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
                            NumericField(
                                value = exercise.prescribedSets.takeIf { it > 0 }?.toString().orEmpty(),
                                label = "Sets", modifier = Modifier.weight(1f),
                            ) { value ->
                                vm.updateExercise(index) { copy(prescribedSets = value.toIntOrNull() ?: 0) }
                            }
                            OutlinedTextField(
                                value = exercise.prescribedRepText,
                                onValueChange = { value ->
                                    vm.updateExercise(index) { copy(prescribedRepText = value, prescribedMinReps = null, prescribedMaxReps = null) }
                                },
                                label = { Text(if (exercise.trackingType == TrackingType.DURATION) "Time target" else "Rep target") },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (exercise.trackingType == TrackingType.WEIGHT_REPS || exercise.trackingType == TrackingType.BODYWEIGHT_LOAD) {
                            NumericField(
                                value = formatWeightInput(exercise.defaultWeightKg, settings.unitPreference),
                                label = "Default load (${unitLabel(settings.unitPreference)})",
                                modifier = Modifier.fillMaxWidth(), decimal = true,
                                signed = exercise.trackingType == TrackingType.BODYWEIGHT_LOAD,
                            ) { value ->
                                vm.updateExercise(index) { copy(defaultWeightKg = parseWeightInput(value, settings.unitPreference)) }
                            }
                        }
                        OutlinedTextField(
                            value = exercise.notes.orEmpty(),
                            onValueChange = { value ->
                                vm.updateExercise(index) { copy(notes = value) }
                            },
                            label = { Text("Notes") },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(enabled = index > 0, onClick = { vm.moveExercise(index, -1) }) { Text("Up") }
                            TextButton(enabled = index < draft.exercises.lastIndex, onClick = { vm.moveExercise(index, 1) }) { Text("Down") }
                            TextButton(onClick = { vm.removeExercise(index) }) { Text("Remove") }
                        }
                    }
                }
            }
            item {
                if (!valid) Text("Enter a name, 1 to 99 sets and a target for each exercise.")
                TextButton(onClick = { showExercisePicker = true }) { Text("Add exercise") }
                Button(modifier = Modifier.fillMaxWidth(), enabled = valid && !saving, onClick = save) { Text("Save template") }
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

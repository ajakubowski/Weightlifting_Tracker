package com.codex.weightliftingtracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.codex.weightliftingtracker.analytics.trackedWeightKg
import com.codex.weightliftingtracker.analytics.totalExternalWeightKg
import com.codex.weightliftingtracker.di.AppContainer
import com.codex.weightliftingtracker.domain.model.ActiveSession
import com.codex.weightliftingtracker.domain.model.ActiveSessionExercise
import com.codex.weightliftingtracker.domain.model.ActiveSessionSet
import com.codex.weightliftingtracker.domain.model.PreviousPerformance
import com.codex.weightliftingtracker.domain.model.TrackingType
import com.codex.weightliftingtracker.domain.model.UnitPreference
import com.codex.weightliftingtracker.ui.components.EquipmentEditorDialog
import com.codex.weightliftingtracker.ui.components.EmptyState
import com.codex.weightliftingtracker.ui.components.ExerciseEditorDialog
import com.codex.weightliftingtracker.ui.components.ExercisePickerDialog
import com.codex.weightliftingtracker.ui.components.LabeledValueRow
import com.codex.weightliftingtracker.ui.components.Pill
import com.codex.weightliftingtracker.ui.components.SectionHeader
import com.codex.weightliftingtracker.ui.components.formatWeight
import com.codex.weightliftingtracker.ui.components.formatWeightInput
import com.codex.weightliftingtracker.ui.components.parseWeightInput
import com.codex.weightliftingtracker.ui.components.unitLabel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class WorkoutViewModel(
    private val container: AppContainer,
    private val sessionId: Long,
) : ViewModel() {
    val session = container.sessionRepository.observeSession(sessionId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val exerciseLibrary = container.exerciseRepository.observeExercises(includeArchived = false)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val equipmentLibrary = container.equipmentRepository.observeEquipment()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun saveSet(set: ActiveSessionSet) {
        viewModelScope.launch { container.autosaveSessionEditUseCase.saveSet(set) }
    }

    suspend fun saveExercise(draft: com.codex.weightliftingtracker.domain.model.ExerciseDraft): Long =
        container.saveExerciseToLibraryUseCase(draft)

    suspend fun saveEquipment(draft: com.codex.weightliftingtracker.domain.model.EquipmentDraft): Long =
        container.saveEquipmentToLibraryUseCase(draft)

    fun addExercise(exerciseId: Long) {
        viewModelScope.launch { container.sessionRepository.addExercise(sessionId, exerciseId) }
    }

    fun saveSessionNotes(notes: String?) {
        viewModelScope.launch { container.autosaveSessionEditUseCase.saveSessionNotes(sessionId, notes) }
    }

    fun saveExerciseNotes(sessionExerciseId: Long, notes: String?) {
        viewModelScope.launch { container.autosaveSessionEditUseCase.saveExerciseNotes(sessionExerciseId, notes) }
    }

    fun addSet(sessionExerciseId: Long) {
        viewModelScope.launch { container.sessionRepository.addSet(sessionExerciseId) }
    }

    fun removeSet(setId: Long) {
        viewModelScope.launch { container.sessionRepository.removeSet(setId) }
    }

    fun copyLastSet(sessionExerciseId: Long) {
        viewModelScope.launch { container.sessionRepository.copyLastSet(sessionExerciseId) }
    }

    fun finish(onFinished: () -> Unit) {
        viewModelScope.launch {
            container.finishWorkoutSessionUseCase(sessionId)
            onFinished()
        }
    }
}

@Composable
fun ActiveWorkoutScreen(
    container: AppContainer,
    sessionId: Long,
    onOpenExercise: (Long) -> Unit,
    onFinished: () -> Unit,
) {
    val vm: WorkoutViewModel = viewModel(
        key = "workout-$sessionId",
        factory = viewModelFactory { initializer { WorkoutViewModel(container, sessionId) } },
    )
    val session by vm.session.collectAsState()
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
                vm.addExercise(it.id)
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
                    val exerciseId = vm.saveExercise(exerciseDraft)
                    vm.addExercise(exerciseId)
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

    session?.let { activeSession ->
        WorkoutContent(
            title = activeSession.workoutName,
            subtitle = "Elapsed ${formatElapsed(activeSession.startedAt)}",
            session = activeSession,
            unitPreference = settings.unitPreference,
            isReadOnly = false,
            onAddExercise = { showExercisePicker = true },
            onOpenExercise = onOpenExercise,
            onSetChanged = vm::saveSet,
            onAddSet = vm::addSet,
            onRemoveSet = vm::removeSet,
            onCopyLast = vm::copyLastSet,
            onSessionNotesChanged = vm::saveSessionNotes,
            onExerciseNotesChanged = vm::saveExerciseNotes,
            onFinish = { vm.finish(onFinished) },
        )
    } ?: EmptyState(
        title = "Workout not found",
        body = "This session may have been removed or not created yet.",
        modifier = Modifier.padding(20.dp),
    )
}

@Composable
fun SessionDetailScreen(
    container: AppContainer,
    sessionId: Long,
) {
    val vm: WorkoutViewModel = viewModel(
        key = "session-detail-$sessionId",
        factory = viewModelFactory { initializer { WorkoutViewModel(container, sessionId) } },
    )
    val session by vm.session.collectAsState()
    val settings by container.settingsRepository.settings.collectAsState(initial = com.codex.weightliftingtracker.domain.model.SettingsState())

    session?.let { activeSession ->
        WorkoutContent(
            title = activeSession.workoutName,
            subtitle = "Completed session snapshot",
            session = activeSession,
            unitPreference = settings.unitPreference,
            isReadOnly = true,
            onAddExercise = {},
            onOpenExercise = {},
            onSetChanged = {},
            onAddSet = {},
            onRemoveSet = {},
            onCopyLast = {},
            onSessionNotesChanged = {},
            onExerciseNotesChanged = { _, _ -> },
            onFinish = {},
        )
    } ?: EmptyState(
        title = "Session not found",
        body = "This history entry may have been removed.",
        modifier = Modifier.padding(20.dp),
    )
}

@Composable
private fun WorkoutContent(
    title: String,
    subtitle: String,
    session: ActiveSession,
    unitPreference: UnitPreference,
    isReadOnly: Boolean,
    onAddExercise: () -> Unit,
    onOpenExercise: (Long) -> Unit,
    onSetChanged: (ActiveSessionSet) -> Unit,
    onAddSet: (Long) -> Unit,
    onRemoveSet: (Long) -> Unit,
    onCopyLast: (Long) -> Unit,
    onSessionNotesChanged: (String?) -> Unit,
    onExerciseNotesChanged: (Long, String?) -> Unit,
    onFinish: () -> Unit,
) {
    var showEffortMetrics by rememberSaveable { mutableStateOf(false) }
    var planSummaryExpanded by rememberSaveable { mutableStateOf(true) }
    var sessionNotesText by rememberSaveable(session.id) { mutableStateOf(session.notes.orEmpty()) }
    var isSessionNotesFocused by remember { mutableStateOf(false) }
    val plannedExerciseCount = session.plannedExerciseCount.coerceIn(0, session.exercises.size)

    LaunchedEffect(session.notes) {
        val formatted = session.notes.orEmpty()
        if (!isSessionNotesFocused && formatted != sessionNotesText) {
            sessionNotesText = formatted
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            SectionHeader(title = title, subtitle = subtitle)
        }
        if (!isReadOnly) {
            item {
                WorkoutPlanSummaryCard(
                    session = session,
                    unitPreference = unitPreference,
                    expanded = planSummaryExpanded,
                    onToggleExpanded = { planSummaryExpanded = !planSummaryExpanded },
                )
            }
            item {
                WorkoutProgressCard(session = session)
            }
            item {
                EffortMetricSelector(
                    enabled = showEffortMetrics,
                    onEnabledChanged = { showEffortMetrics = it },
                )
            }
        }
        item {
            OutlinedTextField(
                value = sessionNotesText,
                onValueChange = {
                    sessionNotesText = it
                    onSessionNotesChanged(it)
                },
                label = { Text("Session notes") },
                enabled = !isReadOnly,
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { isSessionNotesFocused = it.isFocused },
            )
        }
        if (!isReadOnly) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = onAddExercise) { Text("Add exercise") }
                    Text(
                        "Adds to this workout only",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
        }
        items(session.exercises.withIndex().toList(), key = { it.value.id }) { indexedExercise ->
            val exercise = indexedExercise.value
            WorkoutExerciseCard(
                exercise = exercise,
                unitPreference = unitPreference,
                isReadOnly = isReadOnly,
                isAddedDuringWorkout = indexedExercise.index >= plannedExerciseCount,
                onOpenExercise = { onOpenExercise(exercise.exerciseId) },
                onSetChanged = onSetChanged,
                onAddSet = { onAddSet(exercise.id) },
                onRemoveSet = onRemoveSet,
                onCopyLast = { onCopyLast(exercise.id) },
                onExerciseNotesChanged = { onExerciseNotesChanged(exercise.id, it) },
                showEffortMetrics = isReadOnly || showEffortMetrics,
            )
        }
        if (!isReadOnly) {
            item {
                Button(
                    onClick = onFinish,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Finish workout")
                }
            }
        }
    }
}

@Composable
private fun WorkoutExerciseCard(
    exercise: ActiveSessionExercise,
    unitPreference: UnitPreference,
    isReadOnly: Boolean,
    isAddedDuringWorkout: Boolean,
    onOpenExercise: () -> Unit,
    onSetChanged: (ActiveSessionSet) -> Unit,
    onAddSet: () -> Unit,
    onRemoveSet: (Long) -> Unit,
    onCopyLast: () -> Unit,
    onExerciseNotesChanged: (String?) -> Unit,
    showEffortMetrics: Boolean,
) {
    var exerciseNotesText by rememberSaveable(exercise.id) { mutableStateOf(exercise.notes.orEmpty()) }
    var isExerciseNotesFocused by remember { mutableStateOf(false) }

    LaunchedEffect(exercise.notes) {
        val formatted = exercise.notes.orEmpty()
        if (!isExerciseNotesFocused && formatted != exerciseNotesText) {
            exerciseNotesText = formatted
        }
    }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onOpenExercise) {
                        Text(exercise.exerciseName)
                    }
                    if (isAddedDuringWorkout) {
                        Text(
                            "Added during this workout",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text("${exercise.prescribedSets} x ${exercise.prescribedRepText}")
                    val equipmentLine = listOfNotNull(
                        exercise.equipmentName,
                        exercise.equipmentBaseWeightKg?.let { "Bar ${formatWeight(it, unitPreference)}" },
                    ).joinToString(" • ")
                    if (equipmentLine.isNotBlank()) {
                        Text(equipmentLine, style = MaterialTheme.typography.bodySmall)
                    }
                    val lastWeightSummary = exercise.lastLoggedWeightKg?.let { formatWeight(it, unitPreference) } ?: "N/A"
                    val maxWeightSummary = exercise.maxLoggedWeightKg?.let { formatWeight(it, unitPreference) } ?: "N/A"
                    Text(
                        "Last $lastWeightSummary • Max $maxWeightSummary",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (exercise.equipmentBaseWeightKg != null &&
                        exercise.trackingType != TrackingType.REPS_ONLY &&
                        exercise.trackingType != TrackingType.DURATION
                    ) {
                        Text(
                            "Enter plate/load only. Total lifted includes the ${formatWeight(exercise.equipmentBaseWeightKg, unitPreference)} bar.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                exercise.previousPerformance?.let {
                    Pill("Last: ${formatPreviousPerformance(it, unitPreference)}")
                }
            }
            OutlinedTextField(
                value = exerciseNotesText,
                onValueChange = {
                    exerciseNotesText = it
                    onExerciseNotesChanged(it)
                },
                enabled = !isReadOnly,
                label = { Text("Exercise notes") },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { isExerciseNotesFocused = it.isFocused },
            )
            exercise.sets.forEach { set ->
                SetEditorRow(
                    trackingType = exercise.trackingType,
                    set = set,
                    unitPreference = unitPreference,
                    equipmentBaseWeightKg = exercise.equipmentBaseWeightKg,
                    isReadOnly = isReadOnly,
                    showEffortMetrics = showEffortMetrics,
                    onChanged = onSetChanged,
                    onRemove = { onRemoveSet(set.id) },
                )
            }
            if (!isReadOnly) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onCopyLast) { Text("Copy last set") }
                    TextButton(onClick = onAddSet) { Text("Add set") }
                }
            }
        }
    }
}

@Composable
private fun SetEditorRow(
    trackingType: TrackingType,
    set: ActiveSessionSet,
    unitPreference: UnitPreference,
    equipmentBaseWeightKg: Double?,
    isReadOnly: Boolean,
    showEffortMetrics: Boolean,
    onChanged: (ActiveSessionSet) -> Unit,
    onRemove: () -> Unit,
) {
    var loadText by rememberSaveable(set.id, unitPreference) { mutableStateOf(formatWeightInput(set.externalLoadKg, unitPreference)) }
    var bodyweightText by rememberSaveable(set.id, unitPreference) { mutableStateOf(formatWeightInput(set.bodyweightKgSnapshot, unitPreference)) }
    var repsText by rememberSaveable(set.id) { mutableStateOf(set.actualReps?.toString().orEmpty()) }
    var durationText by rememberSaveable(set.id) { mutableStateOf(set.actualDurationSeconds?.toString().orEmpty()) }
    var rpeText by rememberSaveable(set.id) { mutableStateOf(set.rpe?.toString().orEmpty()) }
    var rirText by rememberSaveable(set.id) { mutableStateOf(set.rir?.toString().orEmpty()) }
    var noteText by rememberSaveable(set.id) { mutableStateOf(set.note.orEmpty()) }
    var isLoadFocused by remember { mutableStateOf(false) }
    var isBodyweightFocused by remember { mutableStateOf(false) }
    var isRepsFocused by remember { mutableStateOf(false) }
    var isDurationFocused by remember { mutableStateOf(false) }
    var isRpeFocused by remember { mutableStateOf(false) }
    var isRirFocused by remember { mutableStateOf(false) }
    var isNoteFocused by remember { mutableStateOf(false) }

    LaunchedEffect(set.externalLoadKg, unitPreference) {
        val formatted = formatWeightInput(set.externalLoadKg, unitPreference)
        if (!isLoadFocused && formatted != loadText) loadText = formatted
    }
    LaunchedEffect(set.bodyweightKgSnapshot, unitPreference) {
        val formatted = formatWeightInput(set.bodyweightKgSnapshot, unitPreference)
        if (!isBodyweightFocused && formatted != bodyweightText) bodyweightText = formatted
    }
    LaunchedEffect(set.actualReps) {
        val formatted = set.actualReps?.toString().orEmpty()
        if (!isRepsFocused && formatted != repsText) repsText = formatted
    }
    LaunchedEffect(set.actualDurationSeconds) {
        val formatted = set.actualDurationSeconds?.toString().orEmpty()
        if (!isDurationFocused && formatted != durationText) durationText = formatted
    }
    LaunchedEffect(set.rpe) {
        val formatted = set.rpe?.toString().orEmpty()
        if (!isRpeFocused && formatted != rpeText) rpeText = formatted
    }
    LaunchedEffect(set.rir) {
        val formatted = set.rir?.toString().orEmpty()
        if (!isRirFocused && formatted != rirText) rirText = formatted
    }
    LaunchedEffect(set.note) {
        val formatted = set.note.orEmpty()
        if (!isNoteFocused && formatted != noteText) noteText = formatted
    }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LabeledValueRow("Set ${set.setIndex}", set.targetRepsText ?: "Target open")
            if (trackingType != TrackingType.REPS_ONLY && trackingType != TrackingType.DURATION && equipmentBaseWeightKg != null) {
                val totalWeight = totalExternalWeightKg(set.externalLoadKg, equipmentBaseWeightKg)
                Text(
                    text = "Load ${formatWeight(set.externalLoadKg, unitPreference)} + bar ${formatWeight(equipmentBaseWeightKg, unitPreference)} = total ${formatWeight(totalWeight, unitPreference)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (trackingType != TrackingType.DURATION) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (trackingType != TrackingType.REPS_ONLY) {
                        OutlinedTextField(
                            value = loadText,
                            onValueChange = {
                                loadText = it
                                onChanged(set.copy(externalLoadKg = parseWeightInput(it, unitPreference)))
                            },
                            enabled = !isReadOnly,
                            label = { Text(if (equipmentBaseWeightKg != null) "Plate/load ${unitLabel(unitPreference)}" else "Load ${unitLabel(unitPreference)}") },
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { isLoadFocused = it.isFocused },
                        )
                    }
                    if (trackingType == TrackingType.BODYWEIGHT_LOAD) {
                        OutlinedTextField(
                            value = bodyweightText,
                            onValueChange = {
                                bodyweightText = it
                                onChanged(set.copy(bodyweightKgSnapshot = parseWeightInput(it, unitPreference)))
                            },
                            enabled = !isReadOnly,
                            label = { Text("BW ${unitLabel(unitPreference)}") },
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { isBodyweightFocused = it.isFocused },
                        )
                    }
                    OutlinedTextField(
                        value = repsText,
                        onValueChange = {
                            repsText = it
                            onChanged(set.copy(actualReps = it.toIntOrNull()))
                        },
                        enabled = !isReadOnly,
                        label = { Text("Reps") },
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { isRepsFocused = it.isFocused },
                    )
                }
            } else {
                OutlinedTextField(
                    value = durationText,
                    onValueChange = {
                        durationText = it
                        onChanged(set.copy(actualDurationSeconds = it.toIntOrNull()))
                    },
                    enabled = !isReadOnly,
                    label = { Text("Duration sec") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isDurationFocused = it.isFocused },
                )
            }
            if (showEffortMetrics) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = rpeText,
                        onValueChange = {
                            rpeText = it
                            onChanged(set.copy(rpe = it.toDoubleOrNull()))
                        },
                        enabled = !isReadOnly,
                        label = { Text("RPE") },
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { isRpeFocused = it.isFocused },
                    )
                    OutlinedTextField(
                        value = rirText,
                        onValueChange = {
                            rirText = it
                            onChanged(set.copy(rir = it.toIntOrNull()))
                        },
                        enabled = !isReadOnly,
                        label = { Text("RIR") },
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { isRirFocused = it.isFocused },
                    )
                }
            }
            OutlinedTextField(
                value = noteText,
                onValueChange = {
                    noteText = it
                    onChanged(set.copy(note = it))
                },
                enabled = !isReadOnly,
                label = { Text("Set note") },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { isNoteFocused = it.isFocused },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Checkbox(
                    checked = set.completed,
                    onCheckedChange = { onChanged(set.copy(completed = it)) },
                    enabled = !isReadOnly,
                )
                Text("Completed", modifier = Modifier.padding(top = 12.dp))
                if (!isReadOnly) {
                    TextButton(onClick = onRemove) { Text("Remove") }
                }
            }
        }
    }
}

@Composable
private fun WorkoutPlanSummaryCard(
    session: ActiveSession,
    unitPreference: UnitPreference,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
) {
    val plannedCount = session.plannedExerciseCount.coerceIn(0, session.exercises.size)
    val addedCount = (session.exercises.size - plannedCount).coerceAtLeast(0)

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Plan summary", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        buildString {
                            append("$plannedCount exercises planned")
                            if (addedCount > 0) append(" • $addedCount added during workout")
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                TextButton(onClick = onToggleExpanded) {
                    Text(if (expanded) "Minimize" else "Expand")
                }
            }
            if (expanded) {
                session.exercises.forEachIndexed { index, exercise ->
                    val detail = buildString {
                        append("${exercise.prescribedSets} x ${exercise.prescribedRepText}")
                        exercise.equipmentBaseWeightKg?.let { append(" • bar ${formatWeight(it, unitPreference)}") }
                        if (index >= plannedCount) append(" • added during workout")
                    }
                    Text(
                        text = "${index + 1}. ${exercise.exerciseName} — $detail",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkoutProgressCard(session: ActiveSession) {
    val totalSets = session.exercises.sumOf { exercise -> exercise.sets.size.coerceAtLeast(exercise.prescribedSets) }
    val completedSets = session.exercises.sumOf { exercise -> exercise.sets.count { it.completed } }
    val overallProgress = if (totalSets == 0) 0f else completedSets.toFloat() / totalSets.toFloat()
    val scrollState = rememberScrollState()

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Workout progress", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "$completedSets of $totalSets sets complete",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LinearProgressIndicator(
                progress = { overallProgress },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                session.exercises.forEachIndexed { index, exercise ->
                    val exerciseTotalSets = exercise.sets.size.coerceAtLeast(exercise.prescribedSets).coerceAtLeast(1)
                    val exerciseCompletedSets = exercise.sets.count { it.completed }
                    val exerciseProgress = exerciseCompletedSets.toFloat() / exerciseTotalSets.toFloat()
                    ExerciseProgressNode(
                        label = (index + 1).toString(),
                        shortName = exercise.exerciseName.split(" ").take(2).joinToString(" ") { it.take(3) },
                        progress = exerciseProgress,
                    )
                    if (index < session.exercises.lastIndex) {
                        LinearProgressIndicator(
                            progress = { exerciseProgress },
                            modifier = Modifier
                                .width(28.dp)
                                .padding(horizontal = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExerciseProgressNode(
    label: String,
    shortName: String,
    progress: Float,
) {
    val activeColor = when {
        progress >= 1f -> MaterialTheme.colorScheme.primary
        progress > 0f -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.surface
    }
    val borderColor = if (progress > 0f) activeColor else MaterialTheme.colorScheme.outline

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(MaterialTheme.shapes.small)
                .background(activeColor.copy(alpha = if (progress > 0f) 0.18f + (0.5f * progress) else 1f))
                .border(1.dp, borderColor, MaterialTheme.shapes.small),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
        Spacer(
            modifier = Modifier
                .height(6.dp)
                .width(20.dp)
                .clip(MaterialTheme.shapes.small)
                .background(activeColor.copy(alpha = if (progress > 0f) 0.9f else 0.2f)),
        )
        Text(shortName, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun EffortMetricSelector(
    enabled: Boolean,
    onEnabledChanged: (Boolean) -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Effort metrics", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    if (enabled) "RPE and RIR fields are visible on each set."
                    else "Keep this off to save space if you are not tracking effort.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Switch(checked = enabled, onCheckedChange = onEnabledChanged)
        }
    }
}

private fun formatElapsed(startedAt: Long): String {
    val elapsed = System.currentTimeMillis() - startedAt
    val hours = TimeUnit.MILLISECONDS.toHours(elapsed)
    val minutes = TimeUnit.MILLISECONDS.toMinutes(elapsed) % 60
    return if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
}

private fun formatPreviousPerformance(
    previousPerformance: PreviousPerformance,
    unitPreference: UnitPreference,
): String = previousPerformance.sets.joinToString(" • ") { set ->
    buildString {
        val trackedWeight = trackedWeightKg(
            trackingType = if (set.bodyweightKgSnapshot != null) TrackingType.BODYWEIGHT_LOAD else TrackingType.WEIGHT_REPS,
            externalLoadKg = set.externalLoadKg,
            equipmentBaseWeightKg = set.equipmentBaseWeightKg,
            bodyweightKgSnapshot = set.bodyweightKgSnapshot,
        )
        if (trackedWeight != null) {
            append(formatWeight(trackedWeight, unitPreference))
        }
        set.reps?.let {
            if (isNotEmpty()) append(" x ")
            append(it)
        }
    }.ifBlank { "Completed" }
}

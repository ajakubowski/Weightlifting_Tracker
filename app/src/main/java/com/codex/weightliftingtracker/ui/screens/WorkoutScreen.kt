package com.codex.weightliftingtracker.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.draw.scale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import com.codex.weightliftingtracker.analytics.PersonalRecord
import com.codex.weightliftingtracker.analytics.personalRecords
import com.codex.weightliftingtracker.ui.components.changeFrom
import com.codex.weightliftingtracker.ui.components.display
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import com.codex.weightliftingtracker.domain.model.elapsedMillis
import com.codex.weightliftingtracker.domain.model.stale
import com.codex.weightliftingtracker.domain.model.nextUnfinished
import com.codex.weightliftingtracker.domain.model.unfinished
import com.codex.weightliftingtracker.domain.model.resumeIndex
import com.codex.weightliftingtracker.domain.model.canReceive
import com.codex.weightliftingtracker.domain.model.withPerformance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.produceState
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.codex.weightliftingtracker.analytics.trackedWeightKg
import com.codex.weightliftingtracker.di.AppContainer
import com.codex.weightliftingtracker.domain.model.ActiveSession
import com.codex.weightliftingtracker.domain.model.ActiveSessionExercise
import com.codex.weightliftingtracker.domain.model.ActiveSessionSet
import com.codex.weightliftingtracker.domain.model.PreviousPerformanceSet
import com.codex.weightliftingtracker.domain.model.previousSetSuggestions
import com.codex.weightliftingtracker.domain.model.RestPeriod
import com.codex.weightliftingtracker.domain.model.SettingsState
import com.codex.weightliftingtracker.domain.model.restIntervals
import com.codex.weightliftingtracker.domain.model.TrackingType
import com.codex.weightliftingtracker.domain.model.UnitPreference
import com.codex.weightliftingtracker.ui.components.ExercisePickerDialog
import com.codex.weightliftingtracker.ui.components.SectionHeader
import com.codex.weightliftingtracker.ui.components.formatWeight
import com.codex.weightliftingtracker.ui.components.formatWeightInput
import com.codex.weightliftingtracker.ui.components.parseWeightInput
import com.codex.weightliftingtracker.ui.components.unitLabel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.codex.weightliftingtracker.domain.model.WorkoutStatus
import com.codex.weightliftingtracker.domain.model.canComplete
import com.codex.weightliftingtracker.ui.components.ConfirmAction
import com.codex.weightliftingtracker.ui.components.NumericField

class WorkoutViewModel(
    private val container: AppContainer,
    private val sessionId: Long,
) : ViewModel() {
    private val repository = container.sessionRepository
    val history = container.historyRepository
    private val pendingWrites = Mutex()
    private val editedSets = mutableMapOf<Long, ActiveSessionSet>()
    private val exerciseNotes = mutableMapOf<Long, String?>()
    private var sessionNotes: String? = null
    var session by mutableStateOf<ActiveSession?>(null)
        private set
    var celebrating by mutableStateOf<PersonalRecord?>(null)
        private set

    fun clearCelebration() { celebrating = null }

    var leaving by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    init {
        viewModelScope.launch {
            repository.observeSession(sessionId).collect { saved ->
                session = saved?.copy(
                    notes = sessionNotes ?: saved.notes,
                    exercises = saved.exercises.map { exercise ->
                        exercise.copy(
                            notes = exerciseNotes.getOrDefault(exercise.id, exercise.notes),
                            sets = exercise.sets.map { set ->
                                editedSets[set.id]?.copy(setIndex = set.setIndex) ?: set
                            },
                        )
                    },
                )
                if (saved == null) error = "This session is no longer available."
            }
        }
    }

    // Keep edits in input order even when Room emits a previous version mid-keystroke.
    private fun write(block: suspend () -> Unit) {
        viewModelScope.launch {
            pendingWrites.withLock {
                try {
                    block()
                } catch (failure: android.database.SQLException) {
                    error = "Could not save. Check device storage and retry."
                    leaving = false
                }
            }
        }
    }

    val preferences = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsState())

    fun focusExercise(id: Long?) = write {
        preferenceFailed = false
        savePreference { container.settingsRepository.updateFocusedExercise(id) }
    }

    private suspend fun savePreference(action: suspend () -> Unit) {
        try {
            action()
        } catch (failure: java.io.IOException) {
            preferenceFailed = true
        }
    }

    var preferenceFailed by mutableStateOf(false)
        private set

    fun clock(running: Boolean) = write {
        repository.setClock(sessionId, running)
    }

    fun setEffort(show: Boolean) = write {
        savePreference { container.settingsRepository.updateEffort(show) }
    }

    fun skip(id: Long, skipped: Boolean) = write { repository.setSkipped(id, skipped) }

    fun selectRest(seconds: Int) = write {
        preferenceFailed = false
        savePreference { container.settingsRepository.updateRestSeconds(seconds) }
    }

    fun setRest(period: RestPeriod?) = write {
        preferenceFailed = false
        savePreference { container.settingsRepository.updateRest(period) }
    }

    fun usePrevious(exerciseId: Long) {
        val lift = session?.exercises?.firstOrNull { it.id == exerciseId } ?: return
        lift.previousSetSuggestions().forEach { (id, suggestion) -> editSet(id) { suggestion } }
    }

    fun editSet(id: Long, change: (ActiveSessionSet) -> ActiveSessionSet) {
        val current = session ?: return
        if (leaving || current.status != WorkoutStatus.ACTIVE) return
        var newlyChecked = false
        session = current.copy(exercises = current.exercises.map { exercise ->
            if (exercise.sets.none { it.id == id }) exercise
            else exercise.copy(sets = exercise.sets.map { set ->
                if (set.id != id) set else change(set).let { updated ->
                    if (updated.completed && !updated.canComplete(exercise.trackingType, exercise.equipmentBaseWeightKg)) {
                        updated.copy(completed = false)
                    } else updated
                }.also { updated ->
                    newlyChecked = !set.completed && updated.completed
                    editedSets[id] = updated
                    val duration = preferences.value.restSeconds
                    val end = System.currentTimeMillis() + duration * 1000L
                    write {
                        container.autosaveSessionEditUseCase.saveSet(updated)
                        if (updated.completed != set.completed) {
                            if (updated.completed) celebrating = session?.personalRecords()?.get(id)
                            else if (celebrating?.setId == id) clearCelebration()
                            if (updated.completed && duration > 0) {
                                savePreference { container.settingsRepository.updateRest(RestPeriod(sessionId, id, end)) }
                            } else if (preferences.value.rest?.setId == id) {
                                savePreference { container.settingsRepository.updateRest(null) }
                            }
                        }
                    }
                }
            })
        })
        if (newlyChecked) {
            val lifts = session!!.exercises
            val index = lifts.indexOfFirst { it.sets.any { row -> row.id == id } }
            val rows = lifts[index].sets
            val source = rows.first { it.id == id }
            val next = rows.getOrNull(rows.indexOf(source) + 1)
            val prefs = preferences.value
            if (prefs.prepareNext && !source.isWarmup && next?.canReceive(source) == true && next.externalLoadKg == null) {
                editSet(next.id) { it.withPerformance(source) }
            }
            if (prefs.oneExercise && prefs.autoAdvance && rows.all { it.completed }) {
                lifts.nextUnfinished(index)?.let { focusExercise(lifts[it].id) }
            }
        }
    }

    var addedId by mutableStateOf<Long?>(null)
        private set

    fun addedShown() { addedId = null }

    fun addExercises(ids: List<Long>) = write {
        addedId = repository.addExercises(sessionId, ids)
    }

    fun saveSessionNotes(notes: String) {
        sessionNotes = notes
        session = session?.copy(notes = notes)
        write { repository.updateSessionNotes(sessionId, notes) }
    }

    fun saveExerciseNotes(id: Long, notes: String) {
        exerciseNotes[id] = notes
        val current = session ?: return
        session = current.copy(exercises = current.exercises.map { if (it.id == id) it.copy(notes = notes) else it })
        write { repository.updateExerciseNotes(id, notes) }
    }

    fun addSet(id: Long) = write { repository.addSet(id) }

    fun removeSet(id: Long) = write {
        repository.removeSet(id)
        editedSets.remove(id)
    }

    fun copyLastSet(id: Long) = write {
        val before = editedSets.toMap()
        val target = repository.copyLastSet(id) ?: return@write
        if (editedSets[target] === before[target]) editedSets.remove(target)
    }

    fun retry() {
        val current = session ?: return
        val sets = editedSets.values.toList()
        val notes = exerciseNotes.toMap()
        write {
            repository.updateSessionNotes(sessionId, current.notes)
            notes.forEach { (id, note) -> repository.updateExerciseNotes(id, note) }
            sets.forEach { repository.updateSet(it) }
            error = null
        }
    }

    fun leave(action: Exit, navigate: () -> Unit) {
        if (leaving) return
        leaving = true
        write {
            if (error == null) {
                when (action) {
                    Exit.FINISH -> container.finishWorkoutSessionUseCase(sessionId)
                    Exit.DISCARD -> repository.abandonSession(sessionId)
                    Exit.BACK -> {
                        repository.setClock(sessionId, running = false)
                        val lifts = session?.exercises.orEmpty()
                        val selected = lifts.indexOfFirst { it.id == preferences.value.focusedExerciseId }
                        if (selected >= 0 && (!lifts[selected].unfinished || lifts[selected].skipped)) {
                            val first = lifts.firstOrNull { it.unfinished && !it.skipped }
                            if (first != null) savePreference { container.settingsRepository.updateFocusedExercise(first.id) }
                        }
                    }
                }
                if (action != Exit.FINISH) navigate()
            } else leaving = false
        }
    }
}

enum class Exit { FINISH, DISCARD, BACK }

@Composable
fun ActiveWorkoutScreen(
    container: AppContainer,
    sessionId: Long,
    onOpenExercise: (Long) -> Unit,
    onFinished: () -> Unit,
    onBack: () -> Unit,
) {
    val vm: WorkoutViewModel = viewModel(
        key = "workout-$sessionId",
        factory = viewModelFactory { initializer { WorkoutViewModel(container, sessionId) } },
    )
    val session = vm.session
    val settings by vm.preferences.collectAsState()
    var showExercisePicker by rememberSaveable { mutableStateOf(false) }
    if (showExercisePicker) {
        ExercisePickerDialog(container, onDismiss = { showExercisePicker = false }) { picked ->
            vm.addExercises(picked.map { it.id })
            showExercisePicker = false
        }
    }

    BackHandler {
        if (session?.status == WorkoutStatus.COMPLETED) onFinished()
        else vm.leave(Exit.BACK, onBack)
    }
    if (vm.error != null) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Workout unavailable") },
            text = { Text(vm.error.orEmpty()) },
            confirmButton = {
                if (session != null) Button(onClick = vm::retry) { Text("Retry save") }
                else TextButton(onClick = onBack) { Text("Back") }
            },
        )
    }
    if (session == null) {
        CircularProgressIndicator()
    } else if (session.status == WorkoutStatus.ACTIVE) {
        WorkoutContent(
            vm, session, settings,
            onAddExercise = { showExercisePicker = true },
            onOpenExercise = onOpenExercise,
            onLeave = { vm.leave(it, if (it == Exit.BACK) onBack else onFinished) },
        )
    } else if (session.status == WorkoutStatus.COMPLETED) {
        WorkoutRecap(session, settings, vm.history, onFinished)
    } else if (!vm.leaving) {
        LaunchedEffect(session.id) { onBack() }
    }
}

@Composable
fun SessionDetailScreen(
    container: AppContainer,
    sessionId: Long,
    onMakeTemplate: () -> Unit,
) {
    val vm: WorkoutViewModel = viewModel(
        key = "session-detail-$sessionId",
        factory = viewModelFactory { initializer { WorkoutViewModel(container, sessionId) } },
    )
    val session = vm.session
    val settings by vm.preferences.collectAsState()

    if (session == null) Text(vm.error ?: "Loading workout...")
    else WorkoutContent(vm, session, settings, readOnly = true, onMakeTemplate = onMakeTemplate)
}

@Composable
private fun WorkoutContent(
    vm: WorkoutViewModel,
    session: ActiveSession,
    settings: SettingsState,
    readOnly: Boolean = false,
    onAddExercise: () -> Unit = {},
    onMakeTemplate: () -> Unit = {},
    onOpenExercise: (Long) -> Unit = {},
    onLeave: (Exit) -> Unit = {},
) {
    val unit = settings.unitPreference
    val incrementKg = settings.plateIncrementKg
    val effort = settings.showEffort
    var showPlan by rememberSaveable { mutableStateOf(false) }
    var notes by rememberSaveable { mutableStateOf(session.notes != null) }
    var exit by remember { mutableStateOf<Exit?>(null) }
    var removeId by remember { mutableStateOf<Long?>(null) }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val exercises = session.exercises
    // Session-exercise IDs are unique across workouts, even for repeated lifts.
    val single = !readOnly && settings.oneExercise && exercises.isNotEmpty()
    val selected = remember(session.id, single, settings.focusedExerciseId, exercises.size) {
        if (single) exercises.resumeIndex(settings.focusedExerciseId) else -1
    }
    val sets = exercises.flatMap { it.sets }
    val completed = sets.count { it.completed }
    val records = remember(session) { session.personalRecords() }
    val celebrating = vm.celebrating
    LaunchedEffect(celebrating) {
        if (celebrating != null) {
            delay(3500)
            vm.clearCelebration()
        }
    }
    val next = if (single) exercises.nextUnfinished(selected) else null
    val ime = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val title = listOf(session.workoutName, session.focusName).filter(String::isNotBlank).distinct().joinToString(" · ")
    val jump: (Int) -> Unit = { index ->
        focus.clearFocus()
        if (single) {
            showPlan = false
            vm.focusExercise(exercises[index].id)
            list.requestScrollToItem(0)
        } else {
            scope.launch { list.scrollToItem(index + 1) }
        }
    }

    LaunchedEffect(vm.addedId, exercises.size) {
        val index = exercises.indexOfFirst { it.id == vm.addedId }
        if (index >= 0) {
            jump(index)
            vm.addedShown()
        }
    }
    val now by produceState(System.currentTimeMillis(), session.id) {
        while (!readOnly) {
            delay(1000)
            value = System.currentTimeMillis()
        }
    }
    val stale = !readOnly && session.stale(now)
    val paused = session.timerStartedAt == null
    if (!readOnly && (stale || paused) && exit == null && !vm.leaving) {
        TimerPrompt(session, stale, completed,
            resume = { vm.clock(true) },
            finish = { exit = Exit.FINISH },
            discard = { exit = Exit.DISCARD },
            back = { onLeave(Exit.BACK) })
    }
    exit?.let { choice ->
        if (choice == Exit.DISCARD) {
            ConfirmAction("Discard workout?", "This session will be removed from Today and excluded from history.",
                "Discard", { exit = null }) { onLeave(choice) }
        } else {
            FinishPrompt(session, records.size, cancel = { exit = null },
                review = { index ->
                    exit = null
                    if (stale || paused) vm.clock(true)
                    jump(index)
                },
                finish = { onLeave(choice) })
        }
    }
    removeId?.let { id ->
        ConfirmAction("Remove set?", "This removes the set and its notes from this session.", "Remove", { removeId = null }) {
            vm.removeSet(id)
            removeId = null
        }
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        if (!readOnly) {
            Row(
                Modifier.fillMaxWidth().padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { onLeave(Exit.BACK) }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to plan") }
                Column(Modifier.weight(1f)) {
                    Text(if (single) session.focusName.ifBlank { title } else title,
                        style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val elapsed = elapsedTime(elapsedMillis(session.activeMillis, session.timerStartedAt, now) / 1000)
                    Text("$elapsed · $completed/${sets.size} sets", style = MaterialTheme.typography.labelMedium)
                }
                IconButton(onClick = { focus.clearFocus(); vm.clock(false) }) {
                    Icon(Icons.Rounded.Pause, "Pause workout")
                }
                RestOptions(settings.restSeconds, vm::selectRest)
                TextButton(onClick = { exit = Exit.FINISH }, enabled = completed > 0 && !vm.leaving) { Text("Finish") }
            }
            if (exercises.isNotEmpty()) {
                WorkoutViewSwitch(
                    selected = selected, count = exercises.size, jump = jump,
                    switch = {
                        focus.clearFocus()
                        showPlan = false
                        if (single) {
                            vm.focusExercise(null)
                        } else {
                            val visible = list.mostVisibleExercise(exercises)
                            vm.focusExercise(visible.id)
                        }
                    },
                )
            }
            if (single && !ime) Box(Modifier.padding(horizontal = 12.dp)) {
                ProgressSteps(exercises, jump, selected)
            }
            if (vm.preferenceFailed) Text("Could not save workout preferences. Check storage.", color = MaterialTheme.colorScheme.error)
            settings.rest?.takeIf { rest ->
                settings.restSeconds > 0 && rest.sessionId == session.id && sets.any { it.id == rest.setId && it.completed }
            }?.let { RestBar(it, vm::setRest) }
            LinearProgressIndicator(
                progress = { if (sets.isEmpty()) 0f else completed.toFloat() / sets.size },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        // Reposition only on a view change, not on field edits or timer ticks.
        var previousSelection by remember { mutableIntStateOf(selected) }
        LaunchedEffect(selected) {
            if (selected != previousSelection) {
                if (single) list.scrollToItem(0)
                else if (previousSelection >= 0) list.scrollToItem(if (previousSelection == 0) 0 else previousSelection + 1)
                previousSelection = selected
            }
        }
        LazyColumn(
            state = list,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                if (readOnly) {
                    SectionHeader(title, "$completed of ${sets.size} sets complete")
                    Text("Started ${startDate(session.startedAt)}")
                    session.durationSeconds?.let { Text("Training time ${elapsedTime(it)}") }
                    session.notes?.let { Text(it) }
                    if (completed > 0) {
                        OutlinedButton(onClick = onMakeTemplate, modifier = Modifier.fillMaxWidth()) {
                            Text("Use as template")
                        }
                    }
                } else {
                    if (!single) ProgressSteps(exercises, jump)
                    if (showPlan) Text("Started ${startDate(session.startedAt)}")
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { showPlan = !showPlan }) {
                            Text(if (showPlan) "Hide plan" else "Plan")
                            Icon(if (showPlan) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
                        }
                        IconButton(onClick = { notes = !notes }) { Icon(Icons.Rounded.EditNote, "Session notes") }
                        Spacer(Modifier.weight(1f))
                        Row(
                            Modifier.toggleable(effort, role = Role.Switch, onValueChange = vm::setEffort),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("RPE / RIR", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 6.dp))
                            Switch(checked = effort, onCheckedChange = null)
                        }
                    }
                    if (showPlan) {
                        session.exercises.forEachIndexed { index, exercise ->
                            Text(
                                "${index + 1}. ${exercise.exerciseName} · ${exercise.prescribedSets} x ${exercise.prescribedRepText}" +
                                    if (exercise.skipped) " · Skipped" else " · ${exercise.sets.count { it.completed }}/${exercise.sets.size}",
                                modifier = Modifier.fillMaxWidth().clickable { jump(index) }.padding(vertical = 12.dp),
                            )
                        }
                    }
                    if (notes) NoteField("Session notes", session.notes, vm::saveSessionNotes)
                }
            }
            val shown = if (single) listOf(exercises[selected]) else exercises
            itemsIndexed(shown, key = { _, exercise -> exercise.id }) { position, exercise ->
                val index = if (single) selected else position
                WorkoutExerciseCard(
                    vm, exercise, index, unit, incrementKg, readOnly, effort, index >= session.plannedExerciseCount,
                    single = single, count = exercises.size, records = records,
                    toggleSkip = {
                        vm.skip(exercise.id, !exercise.skipped)
                        if (!exercise.skipped && single && next != null) jump(next)
                    },
                    onOpen = { onOpenExercise(exercise.exerciseId) },
                    onRemove = { removeId = it },
                )
            }
            if (!readOnly) {
                item {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        OutlinedButton(onClick = onAddExercise, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.Add, null)
                            Text("Add exercise")
                        }
                        if (!single) Button(
                            onClick = { exit = Exit.FINISH },
                            enabled = completed > 0 && !vm.leaving,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Finish workout") }
                        if (single && next != null) TextButton(onClick = { exit = Exit.FINISH }, enabled = completed > 0) {
                            Text("Finish workout early")
                        }
                        TextButton(onClick = { exit = Exit.DISCARD }) { Text("Discard workout", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
        if (single && !ime) {
            HorizontalDivider()
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { jump(selected - 1) }, enabled = selected > 0,
                    modifier = Modifier.heightIn(min = 52.dp), contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Text("Previous")
                }
                val nextLift = next?.let { exercises[it] }
                Button(
                    onClick = { if (next != null) jump(next) else exit = Exit.FINISH },
                    enabled = !vm.leaving && (next != null || completed > 0),
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(when {
                        nextLift == null -> "Finish workout"
                        nextLift.skipped || next < selected -> "Return: ${nextLift.exerciseName}"
                        else -> "Next: ${nextLift.exerciseName}"
                    }, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

private fun LazyListState.mostVisibleExercise(exercises: List<ActiveSessionExercise>): ActiveSessionExercise {
    val layout = layoutInfo
    val item = layout.visibleItemsInfo.filter { it.index in 1..exercises.size }.maxByOrNull {
        minOf(it.offset + it.size, layout.viewportEndOffset) - maxOf(it.offset, layout.viewportStartOffset)
    }
    return if (item != null) exercises[item.index - 1]
    else exercises.firstOrNull { lift -> lift.sets.any { !it.completed } } ?: exercises.first()
}

@Composable
private fun WorkoutViewSwitch(selected: Int, count: Int, jump: (Int) -> Unit, switch: () -> Unit) {
    val single = selected >= 0
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (single) IconButton(enabled = selected > 0, onClick = { jump(selected - 1) }) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous exercise")
        }
        Row(Modifier.weight(1f).selectableGroup().background(colors.surfaceVariant, MaterialTheme.shapes.medium)) {
            listOf("Full workout", "One exercise").forEachIndexed { i, label ->
                val active = single == (i == 1)
                Box(
                    Modifier.weight(1f).heightIn(min = 48.dp)
                        .selectable(active, role = Role.Tab) { if (!active) switch() }
                        .padding(4.dp)
                        .background(if (active) colors.primary else colors.surfaceVariant, MaterialTheme.shapes.small)
                        .padding(horizontal = 3.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, style = MaterialTheme.typography.labelLarge,
                        color = if (active) colors.onPrimary else colors.onSurfaceVariant)
                }
            }
        }
        if (single) IconButton(enabled = selected < count - 1, onClick = { jump(selected + 1) }) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next exercise")
        }
    }
}

@Composable
private fun RestOptions(seconds: Int, select: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(
                Icons.Rounded.Timer,
                if (seconds > 0) "Rest timer, ${seconds} seconds" else "Rest timer, off",
                tint = if (seconds > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Text("Rest after each set", Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.titleSmall)
            restIntervals.forEach { interval ->
                DropdownMenuItem(
                    text = { Text(if (interval == 0) "Off" else elapsedTime(interval.toLong())) },
                    trailingIcon = { if (seconds == interval) Icon(Icons.Rounded.Check, "Selected") },
                    onClick = { open = false; select(interval) },
                )
            }
        }
    }
}

@Composable
private fun RestBar(rest: RestPeriod, update: (RestPeriod?) -> Unit) {
    val left by produceState(rest.secondsLeft(System.currentTimeMillis()), rest) {
        do {
            value = rest.secondsLeft(System.currentTimeMillis())
            if (value > 0) delay(250)
        } while (value > 0)
    }
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (left == 0L) "Rest complete" else "Rest ${elapsedTime(left)}",
            modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onPrimaryContainer,
            style = MaterialTheme.typography.titleMedium,
        )
        TextButton(onClick = { update(rest.extend(System.currentTimeMillis())) }) { Text("+15 s") }
        TextButton(onClick = { update(null) }) { Text(if (left == 0L) "Dismiss" else "Skip") }
    }
}

@Composable
private fun ProgressSteps(exercises: List<ActiveSessionExercise>, jump: (Int) -> Unit, selected: Int = -1) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = ((maxWidth.value - exercises.size * 48) / (exercises.size - 1).coerceAtLeast(1)).coerceIn(0f, 10f)
        val scroll = rememberScrollState()
        val density = LocalDensity.current
        val width = maxWidth
        LaunchedEffect(selected, width, scroll.maxValue) {
            if (selected >= 0) scroll.scrollTo(with(density) {
                (((48f + gap) * selected + 24f).dp - width / 2).roundToPx().coerceAtLeast(0)
            })
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(scroll),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            exercises.forEachIndexed { index, exercise ->
                val done = exercise.sets.count { it.completed }
                val count = exercise.sets.size
                val fraction = if (count == 0) 0f else done.toFloat() / count
                if (index != 0) Spacer(Modifier.size(gap.dp, 2.dp).background(MaterialTheme.colorScheme.outlineVariant))
                IconButton(
                    onClick = { jump(index) },
                    colors = if (selected == index) IconButtonDefaults.filledTonalIconButtonColors()
                        else IconButtonDefaults.iconButtonColors(),
                    modifier = Modifier.semantics {
                        contentDescription = "${exercise.exerciseName}, $done of $count sets" +
                            if (exercise.skipped) ", skipped" else ""
                    },
                ) {
                    if (exercise.skipped) Icon(Icons.Rounded.SkipNext, null)
                    else if (fraction == 1f) Icon(Icons.Rounded.CheckCircle, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
                    else Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            progress = { fraction }, modifier = Modifier.size(32.dp), strokeWidth = 3.dp,
                            trackColor = MaterialTheme.colorScheme.outlineVariant,
                        )
                        Text((index + 1).toString(), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteField(label: String, value: String?, save: (String) -> Unit) {
    OutlinedTextField(value.orEmpty(), save, Modifier.fillMaxWidth(), label = { Text(label) })
}

@Composable
private fun WorkoutExerciseCard(
    vm: WorkoutViewModel,
    exercise: ActiveSessionExercise,
    index: Int,
    unit: UnitPreference,
    incrementKg: Double,
    readOnly: Boolean,
    effort: Boolean,
    added: Boolean,
    single: Boolean,
    count: Int,
    records: Map<Long, PersonalRecord>,
    toggleSkip: () -> Unit,
    onOpen: () -> Unit,
    onRemove: (Long) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(true) }
    var notes by rememberSaveable { mutableStateOf(!exercise.notes.isNullOrEmpty()) }
    val done = exercise.sets.count { it.completed }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.small,
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable(enabled = !single) { expanded = !expanded }) {
                    if (single) Text(
                        "Exercise ${index + 1} of $count · $done/${exercise.sets.size} sets",
                        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge,
                    )
                    Text("${index + 1}. ${exercise.exerciseName}",
                        style = if (single) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold)
                }
                if (!readOnly) {
                    IconButton(onClick = { notes = !notes }) { Icon(Icons.Rounded.EditNote, "Notes for ${exercise.exerciseName}") }
                    IconButton(onClick = onOpen) { Icon(Icons.AutoMirrored.Rounded.ShowChart, "History for ${exercise.exerciseName}") }
                }
                if (!single) IconButton(onClick = { expanded = !expanded }) {
                    Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, if (expanded) "Collapse" else "Expand")
                }
            }
            if (readOnly) exercise.notes?.let { Text(it) }
            else if (notes) NoteField("Exercise notes", exercise.notes) { vm.saveExerciseNotes(exercise.id, it) }
            val equipment = listOfNotNull(
                "${exercise.prescribedSets} x ${exercise.prescribedRepText}",
                exercise.equipmentName,
                exercise.equipmentBaseWeightKg?.let { "Bar ${formatWeight(it, unit)}" },
                if (added) "Added today" else null,
                if (exercise.skipped) "Skipped" else null,
            )
            Text(equipment.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
            if (!expanded && !single) {
                Text("$done of ${exercise.sets.size} sets complete")
                return@Column
            }
            if (!readOnly) {
                val previous = exercise.previousPerformance
                if (exercise.trackingType == TrackingType.WEIGHT_REPS || exercise.trackingType == TrackingType.BODYWEIGHT_LOAD) {
                    val last = exercise.lastLoggedWeightKg?.let { formatWeight(it, unit) } ?: "N/A"
                    val max = exercise.maxLoggedWeightKg?.let { formatWeight(it, unit) } ?: "N/A"
                    Text("Last $last   ·   Max $max", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                }
                if (previous != null) {
                    val suggestions = exercise.previousSetSuggestions()
                    if (suggestions.isNotEmpty()) {
                        FilledTonalButton(
                            onClick = { vm.usePrevious(exercise.id) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Use last workout · ${suggestions.size} " + if (suggestions.size == 1) "set" else "sets")
                        }
                    }
                }
            }
            val activeId = exercise.sets.firstOrNull { !it.completed }?.id
            val prior = exercise.previousPerformance?.sets?.groupBy { it.setIndex }.orEmpty()
            exercise.sets.forEach { set ->
                key(set.id) {
                    val active = set.id == activeId && !exercise.skipped
                    if (readOnly) {
                        HorizontalDivider()
                        ReadOnlySet(set, exercise, unit)
                    } else {
                        val shape = MaterialTheme.shapes.small
                        val fill = when {
                            set.completed -> Color(0xFF2DB67D).copy(alpha = 0.13f)
                            active -> MaterialTheme.colorScheme.primary.copy(alpha = 0.06f)
                            else -> Color.Transparent
                        }
                        Column(
                            Modifier.fillMaxWidth().background(fill, shape)
                                .then(if (active) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            val last = prior[set.setIndex]?.singleOrNull()
                            if (last != null || active) {
                                Text(listOfNotNull(
                                    if (active) "Next set" else null,
                                    last?.let { "Last: ${formatPreviousSet(it, unit)}" },
                                ).joinToString(" · "), style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary)
                            }
                            SetEditorRow(
                                exercise, set, unit, incrementKg, effort, active,
                                edit = { vm.editSet(set.id, it) },
                                remove = { onRemove(set.id) },
                            )
                        }
                    }
                    records[set.id]?.let { record ->
                        RecordBadge(record, unit, vm.celebrating == record)
                    }
                }
            }
            if (!readOnly) {
                val source = exercise.sets.lastOrNull { it.completed && !it.isWarmup }
                if (source != null) {
                    val target = exercise.sets.firstOrNull { it.canReceive(source) }
                    OutlinedButton(onClick = { vm.copyLastSet(exercise.id) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Repeat set ${source.setIndex} " +
                            if (target != null) "into set ${target.setIndex}" else "as new set ${exercise.sets.size + 1}")
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (exercise.unfinished || exercise.skipped) TextButton(onClick = toggleSkip) {
                        Text(if (exercise.skipped) "Unskip" else "Skip lift")
                    }
                    TextButton(onClick = { vm.addSet(exercise.id) }) { Text("Add set") }
                }
            }
        }
    }
}

@Composable
private fun RecordBadge(record: PersonalRecord, unit: UnitPreference, celebrate: Boolean) {
    val scale = remember { Animatable(1f) }
    LaunchedEffect(celebrate) {
        if (celebrate) {
            scale.snapTo(0.25f)
            scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
        } else scale.snapTo(1f)
    }
    Surface(
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.tertiaryContainer,
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.EmojiEvents, null, Modifier.scale(scale.value))
            Spacer(Modifier.width(10.dp))
            Column {
                Text("Personal record · ${record.score.changeFrom(record.previous, unit)}",
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                AnimatedVisibility(visible = celebrate) {
                    Text("Previous best: ${record.previous.display(unit)}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun SetEditorRow(
    exercise: ActiveSessionExercise,
    set: ActiveSessionSet,
    unit: UnitPreference,
    incrementKg: Double,
    effort: Boolean,
    active: Boolean,
    edit: ((ActiveSessionSet) -> ActiveSessionSet) -> Unit,
    remove: () -> Unit,
) {
    var showNote by rememberSaveable { mutableStateOf(!set.note.isNullOrBlank()) }
    var menu by remember { mutableStateOf(false) }
    val duration = exercise.trackingType == TrackingType.DURATION
    val body = exercise.trackingType == TrackingType.BODYWEIGHT_LOAD
    val bar = exercise.equipmentBaseWeightKg
    val valid = set.canComplete(exercise.trackingType, bar)
    val focus = LocalFocusManager.current
    val label = unitLabel(unit)
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(set.setIndex.toString(), fontWeight = FontWeight.Bold)
        if (exercise.trackingType == TrackingType.WEIGHT_REPS || body) {
            NumericField(
                formatWeightInput(set.externalLoadKg, unit),
                if (bar != null) "Plates" else "Load $label",
                Modifier.weight(1.13f), decimal = true, signed = body,
            ) { raw -> edit { it.copy(externalLoadKg = parseWeightInput(raw, unit)) } }
        }
        if (duration) {
            NumericField(set.actualDurationSeconds?.toString().orEmpty(), "Seconds", Modifier.weight(1f)) { raw ->
                edit { it.copy(actualDurationSeconds = raw.toIntOrNull()) }
            }
        } else {
            NumericField(set.actualReps?.toString().orEmpty(), "Reps", Modifier.weight(1f)) { raw ->
                edit { it.copy(actualReps = raw.toIntOrNull()) }
            }
        }
        Checkbox(
            checked = set.completed,
            onCheckedChange = { checked ->
                focus.clearFocus()
                edit { it.copy(completed = checked) }
            },
            enabled = valid || set.completed,
            modifier = Modifier.semantics { contentDescription = "Complete set ${set.setIndex} of ${exercise.exerciseName}" },
        )
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Set ${set.setIndex} options for ${exercise.exerciseName}") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                if (exercise.trackingType == TrackingType.WEIGHT_REPS && incrementKg > 0) {
                    val increment = formatWeight(incrementKg, unit)
                    DropdownMenuItem(text = { Text("Add $increment") }, onClick = {
                        edit { it.copy(externalLoadKg = (it.externalLoadKg ?: 0.0) + incrementKg) }
                        menu = false
                    })
                    DropdownMenuItem(text = { Text("Subtract $increment") }, enabled = (set.externalLoadKg ?: 0.0) > 0, onClick = {
                        edit { it.copy(externalLoadKg = ((it.externalLoadKg ?: 0.0) - incrementKg).coerceAtLeast(0.0)) }
                        menu = false
                    })
                }
                DropdownMenuItem(text = { Text(if (showNote) "Hide note" else "Set note") }, onClick = {
                    menu = false
                    showNote = !showNote
                })
                DropdownMenuItem(text = { Text("Remove set") }, onClick = {
                    menu = false
                    remove()
                })
            }
        }
    }
    if (body) {
        if (set.setIndex == 1) Text("Use negative load for assistance.", style = MaterialTheme.typography.bodySmall)
        NumericField(formatWeightInput(set.bodyweightKgSnapshot, unit), "Bodyweight $label", Modifier.fillMaxWidth(), decimal = true) { raw ->
            edit { it.copy(bodyweightKgSnapshot = parseWeightInput(raw, unit)) }
        }
    }
    val showStep = active && incrementKg > 0 && exercise.trackingType == TrackingType.WEIGHT_REPS
    val hasLoad = set.externalLoadKg != null || set.actualReps != null || set.bodyweightKgSnapshot != null
    val total = if (hasLoad && (bar != null || body && set.bodyweightKgSnapshot != null))
        trackedWeightKg(exercise.trackingType, set.externalLoadKg, bar, set.bodyweightKgSnapshot) else null
    if (total != null || showStep) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (total != null) Text("Total ${formatWeight(total, unit)}", Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            else Spacer(Modifier.weight(1f))
            if (showStep) {
                val step = formatWeightInput(incrementKg, unit)
                TextButton(onClick = {
                    edit { it.copy(externalLoadKg = ((it.externalLoadKg ?: 0.0) - incrementKg).coerceAtLeast(0.0)) }
                }, enabled = (set.externalLoadKg ?: 0.0) > 0) { Text("-$step") }
                TextButton(onClick = {
                    edit { it.copy(externalLoadKg = (it.externalLoadKg ?: 0.0) + incrementKg) }
                }) { Text("+$step") }
            }
        }
    }
    if (effort) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumericField(set.rpe?.let { com.codex.weightliftingtracker.ui.components.formatNumber(it) }.orEmpty(), "RPE", Modifier.weight(1f), decimal = true) { raw ->
                edit { it.copy(rpe = raw.toDoubleOrNull()) }
            }
            NumericField(set.rir?.toString().orEmpty(), "RIR", Modifier.weight(1f)) { raw ->
                edit { it.copy(rir = raw.toIntOrNull()) }
            }
        }
    }
    if (showNote) NoteField("Set note", set.note) { raw -> edit { it.copy(note = raw) } }
}

@Composable
private fun ReadOnlySet(set: ActiveSessionSet, exercise: ActiveSessionExercise, unit: UnitPreference) {
    val total = trackedWeightKg(exercise.trackingType, set.externalLoadKg, exercise.equipmentBaseWeightKg, set.bodyweightKgSnapshot)
    Text(listOfNotNull(
        "Set ${set.setIndex}", if (!set.completed) "Unchecked" else null,
        total?.let { formatWeight(it, unit) },
        set.actualReps?.let { "$it reps" }, set.actualDurationSeconds?.let { "$it s" },
        if (exercise.equipmentBaseWeightKg != null || set.bodyweightKgSnapshot != null)
            set.externalLoadKg?.let { "Load ${formatWeight(it, unit)}" } else null,
        set.bodyweightKgSnapshot?.let { "BW ${formatWeight(it, unit)}" },
        set.rpe?.let { "RPE $it" }, set.rir?.let { "RIR $it" }, set.note,
    ).joinToString(" · "), color = if (set.completed) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun formatPreviousSet(set: PreviousPerformanceSet, unit: UnitPreference): String {
    val weight = trackedWeightKg(set.trackingType, set.externalLoadKg, set.equipmentBaseWeightKg, set.bodyweightKgSnapshot)
    return listOfNotNull(
        weight?.let { formatWeight(it, unit) },
        set.reps?.let { if (weight == null) "$it reps" else "x $it" },
        set.seconds?.let { "$it s" },
    ).joinToString(" ").ifBlank { "Completed" }
}

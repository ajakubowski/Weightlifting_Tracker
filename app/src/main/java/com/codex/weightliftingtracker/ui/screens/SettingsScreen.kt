package com.codex.weightliftingtracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import android.content.ContentResolver
import android.net.Uri
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedButton
import com.codex.weightliftingtracker.export.LibraryPreview
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.FilterChip
import androidx.compose.ui.platform.LocalContext
import com.codex.weightliftingtracker.ui.components.ConfirmAction
import com.codex.weightliftingtracker.ui.components.NumericField
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.codex.weightliftingtracker.di.AppContainer
import com.codex.weightliftingtracker.domain.model.UnitPreference
import com.codex.weightliftingtracker.ui.components.SectionHeader
import com.codex.weightliftingtracker.ui.components.formatWeightInput
import com.codex.weightliftingtracker.ui.components.parseWeightInput
import com.codex.weightliftingtracker.ui.components.unitLabel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val container: AppContainer) : ViewModel() {
    val settings = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), com.codex.weightliftingtracker.domain.model.SettingsState())
    var message by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    var preview by mutableStateOf<LibraryPreview?>(null)
        private set

    fun inspect(resolver: ContentResolver, uri: Uri) = runAction {
        val result = try {
            requireNotNull(resolver.openInputStream(uri)).use { container.libraryBackup.preview(it) }
        } catch (e: org.json.JSONException) {
            return@runAction "Choose a valid tracker JSON backup. No changes made."
        } catch (e: IllegalArgumentException) {
            return@runAction "Invalid or unsupported library backup. No changes made."
        }
        withContext(Dispatchers.Main) { preview = result }
        null
    }

    fun closePreview() { preview = null }

    fun merge() {
        val plan = preview ?: return
        closePreview()
        runAction {
            container.libraryBackup.merge(plan)
            "Added ${plan.exerciseCount} exercises and ${plan.equipmentCount} equipment items."
        }
    }

    fun clearMessage() { message = null }

    fun setUnit(unitPreference: UnitPreference) {
        viewModelScope.launch { container.settingsRepository.updateUnitPreference(unitPreference) }
    }

    fun setBarWeight(value: Double) {
        viewModelScope.launch { container.settingsRepository.updateDefaultBarWeightKg(value) }
    }

    fun setPlateIncrement(value: Double) {
        viewModelScope.launch { container.settingsRepository.updatePlateIncrementKg(value) }
    }

    fun prepare(enabled: Boolean) = runAction {
        container.settingsRepository.updatePrepareNext(enabled)
        null
    }

    fun advance(enabled: Boolean) = runAction {
        container.settingsRepository.updateAutoAdvance(enabled)
        null
    }

    fun setIncludeBodyweight(include: Boolean) {
        viewModelScope.launch { container.settingsRepository.updateIncludeBodyweightInVolume(include) }
    }

    private fun runAction(block: suspend () -> String?) {
        busy = true
        message = null
        viewModelScope.launch {
            try {
                message = withContext(Dispatchers.IO) { block() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                message = "Could not complete this action. Check storage and try again."
            } finally {
                busy = false
            }
        }
    }

    fun export(resolver: ContentResolver, uri: Uri, format: ExportFormat) = runAction {
        val exports = container.exportWorkoutsUseCase
        val data = when (format) {
            ExportFormat.LIBRARY -> container.libraryBackup.export()
            ExportFormat.JSON -> exports.exportJson()
            ExportFormat.CSV -> exports.exportCsv()
        }
        val stream = requireNotNull(resolver.openOutputStream(uri, "wt"))
        stream.bufferedWriter().use { it.write(data) }
        if (format == ExportFormat.LIBRARY) "Library saved." else "${format.name} saved."
    }

    fun restoreStarterProgram() = runAction {
        container.seedStarterProgram(force = true)
        "Starter days available. Existing edits and history kept."
    }
}

enum class ExportFormat { LIBRARY, CSV, JSON }

@Composable
fun SettingsScreen(container: AppContainer) {
    val vm: SettingsViewModel = viewModel(
        factory = viewModelFactory { initializer { SettingsViewModel(container) } },
    )
    val settings by vm.settings.collectAsState()
    val resolver = LocalContext.current.contentResolver
    val json = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { vm.export(resolver, it, ExportFormat.JSON) }
    }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let { vm.export(resolver, it, ExportFormat.CSV) }
    }
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { vm.export(resolver, it, ExportFormat.LIBRARY) }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.inspect(resolver, it) }
    }
    vm.preview?.let { plan ->
        AlertDialog(
            onDismissRequest = vm::closePreview,
            title = { Text(if (plan.empty) "Library up to date" else "Add to your library?") },
            text = {
                Text(buildString {
                    append(plan.summary)
                    if (plan.renamed.isNotEmpty()) {
                        append("\n\nDifferent items with the same name will be added separately:\n")
                        append(plan.renamed.take(10).joinToString("\n"))
                        if (plan.renamed.size > 10) append("\nAnd ${plan.renamed.size - 10} more")
                    }
                    append("\n\nExisting entries, workouts, plans and settings stay unchanged.")
                }, Modifier.verticalScroll(rememberScrollState()))
            },
            confirmButton = {
                if (plan.empty) TextButton(onClick = vm::closePreview) { Text("Close") }
                else Button(enabled = !vm.busy, onClick = vm::merge) { Text("Add items") }
            },
            dismissButton = {
                if (!plan.empty) TextButton(onClick = vm::closePreview) { Text("Cancel") }
            },
        )
    }
    var restoring by remember { mutableStateOf(false) }
    if (restoring) {
        ConfirmAction("Restore starter days?", "Add missing starter days and library items and unarchive starter days. Existing plans and history are kept.",
            "Restore", { restoring = false }) {
            restoring = false
            vm.restoreStarterProgram()
        }
    }

    val notices = remember { SnackbarHostState() }
    LaunchedEffect(vm.message) {
        vm.message?.let {
            notices.showSnackbar(it)
            vm.clearMessage()
        }
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().imePadding(),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                SectionHeader(
                    title = "Settings",
                    subtitle = "Changing units converts displayed weights and keeps your history intact.",
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf(UnitPreference.LB, UnitPreference.KG).forEach { unit ->
                        FilterChip(settings.unitPreference == unit, { vm.setUnit(unit) },
                            { Text(if (unit == UnitPreference.LB) "Pounds" else "Kilograms") })
                    }
                }
            }
            item {
                DefaultField("Default bar", settings.defaultBarWeightKg, settings.unitPreference, vm::setBarWeight)
                Text("Available when editing equipment. Existing bars stay unchanged.")
            }
            item {
                DefaultField("Plate increment", settings.plateIncrementKg, settings.unitPreference, vm::setPlateIncrement)
                Text("The quick weight controls use this amount.")
            }
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Include bodyweight in volume", Modifier.weight(1f))
                    Switch(
                        checked = settings.includeBodyweightInVolume,
                        onCheckedChange = vm::setIncludeBodyweight,
                    )
                }
            }
            item {
                SectionHeader("Workout shortcuts", "Change the workout view and effort fields during training. Both choices are remembered.")
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Prepare next set", Modifier.weight(1f))
                    Switch(settings.prepareNext, { vm.prepare(it) }, enabled = !vm.busy)
                }
                Text("Copy the checked set into the next untouched row. Never checks it for you.")
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Advance after last set", Modifier.weight(1f))
                    Switch(settings.autoAdvance, { vm.advance(it) }, enabled = !vm.busy)
                }
                Text("In One exercise, move to the next unfinished lift. Skipped lifts come last.")
            }
            item {
                SectionHeader("Exercise library", "Save just your exercises and equipment, including archived items. Import from a library file or a full JSON export.")
            }
            item {
                Button(onClick = { backup.launch("exercise-library.json") }, enabled = !vm.busy, modifier = Modifier.fillMaxWidth()) {
                    Text("Back up library")
                }
            }
            item {
                OutlinedButton(onClick = { open.launch(arrayOf("application/json", "text/plain")) }, enabled = !vm.busy, modifier = Modifier.fillMaxWidth()) {
                    Text("Import library")
                }
            }
            item {
                SectionHeader("Export data", "JSON includes all sessions, plans, library and settings. CSV includes completed sets from finished workouts. Both use kg.")
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(enabled = !vm.busy, onClick = { json.launch("weightlifting.json") }) { Text("Export JSON") }
                    Button(enabled = !vm.busy, onClick = { csv.launch("workouts.csv") }) { Text("Export CSV") }
                }
            }
            item {
                Button(enabled = !vm.busy, onClick = { restoring = true }) { Text("Restore missing starter days") }
            }
        }
        SnackbarHost(notices, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun DefaultField(title: String, weight: Double, unit: UnitPreference, save: (Double) -> Unit) {
    var draft by remember(unit) { mutableStateOf<String?>(null) }
    NumericField(
        value = draft ?: formatWeightInput(weight, unit),
        label = "$title (${unitLabel(unit)})", modifier = Modifier.fillMaxWidth(), decimal = true,
    ) { raw ->
        draft = raw
        parseWeightInput(raw, unit)?.takeIf { it > 0 }?.let(save)
    }
    if (draft != null && (parseWeightInput(draft.orEmpty(), unit) ?: 0.0) <= 0) {
        Text("Enter a positive weight. The last valid value is still saved.")
    }
}

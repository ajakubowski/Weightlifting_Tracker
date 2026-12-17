package com.codex.weightliftingtracker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.codex.weightliftingtracker.domain.model.EquipmentDraft
import com.codex.weightliftingtracker.domain.model.EquipmentItem
import com.codex.weightliftingtracker.domain.model.ExerciseDraft
import com.codex.weightliftingtracker.domain.model.LimbMode
import com.codex.weightliftingtracker.domain.model.TrackingType
import com.codex.weightliftingtracker.domain.model.SettingsState

@Composable
private fun SaveAction(enabled: Boolean, onSave: suspend () -> Unit) {
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Column {
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(enabled = enabled && !saving, onClick = {
            saving = true
            scope.launch {
                try {
                    onSave()
                } catch (e: IllegalArgumentException) {
                    error = e.message
                } catch (e: android.database.SQLException) {
                    error = "Could not save. Check the name and try again."
                } finally {
                    saving = false
                }
            }
        }) { Text("Save") }
    }
}

@Composable
fun EquipmentEditorDialog(
    initial: EquipmentDraft = EquipmentDraft(),
    settings: SettingsState,
    onDismiss: () -> Unit,
    onSave: suspend (EquipmentDraft) -> Unit,
) {
    val unitPreference = settings.unitPreference
    var name by remember(initial) { mutableStateOf(initial.name) }
    var baseWeight by remember(initial, unitPreference) { mutableStateOf(formatWeightInput(initial.baseWeightKg, unitPreference)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == null) "New Equipment" else "Edit Equipment") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name, singleLine = true,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    modifier = Modifier.fillMaxWidth(),
                )
                NumericField(
                    value = baseWeight, label = "Base weight (${unitLabel(unitPreference)})",
                    modifier = Modifier.fillMaxWidth(), decimal = true,
                ) { baseWeight = it }
                Text("Leave blank if you log the full weight. A base is added to the load you enter.")
                TextButton(onClick = { baseWeight = formatWeightInput(settings.defaultBarWeightKg, unitPreference) }) {
                    Text("Use ${formatWeight(settings.defaultBarWeightKg, unitPreference)} bar")
                }
            }
        },
        confirmButton = {
            val kg = if (baseWeight == formatWeightInput(initial.baseWeightKg, unitPreference)) initial.baseWeightKg
                else parseWeightInput(baseWeight, unitPreference)
            SaveAction(name.isNotBlank() && (baseWeight.isBlank() || kg != null)) {
                onSave(initial.copy(name = name, baseWeightKg = kg?.takeIf { it > 0 }))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun ExerciseEditorDialog(
    initial: ExerciseDraft = ExerciseDraft(),
    equipmentItems: List<EquipmentItem>,
    onDismiss: () -> Unit,
    onSave: suspend (ExerciseDraft) -> Unit,
    settings: SettingsState,
    saveEquipment: suspend (EquipmentDraft) -> Long,
) {
    var name by remember(initial) { mutableStateOf(initial.name) }
    var category by remember(initial) { mutableStateOf(initial.category.orEmpty()) }
    var trackingType by remember(initial) { mutableStateOf(initial.trackingType) }
    var limbMode by remember(initial) { mutableStateOf(initial.limbMode) }
    var selectedEquipmentId by remember(initial) { mutableStateOf(initial.equipmentId) }
    var equipmentExpanded by remember { mutableStateOf(false) }
    var trackingExpanded by remember { mutableStateOf(false) }
    var addingEquipment by remember { mutableStateOf(false) }
    if (addingEquipment) {
        EquipmentEditorDialog(
            settings = settings,
            onDismiss = { addingEquipment = false },
            onSave = {
                selectedEquipmentId = saveEquipment(it)
                addingEquipment = false
            },
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == null) "New Exercise" else "Edit Exercise") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name, singleLine = true,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Category") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Equipment")
                Button(onClick = { equipmentExpanded = true }) {
                    Text(equipmentItems.firstOrNull { it.id == selectedEquipmentId }?.name ?: "No equipment")
                }
                DropdownMenu(expanded = equipmentExpanded, onDismissRequest = { equipmentExpanded = false }) {
                    DropdownMenuItem(text = { Text("No equipment") }, onClick = {
                        selectedEquipmentId = null
                        equipmentExpanded = false
                    })
                    equipmentItems.filter { !it.isArchived || it.id == selectedEquipmentId }.forEach { equipment ->
                        DropdownMenuItem(
                            text = { Text(equipment.name) },
                            onClick = {
                                selectedEquipmentId = equipment.id
                                equipmentExpanded = false
                            },
                        )
                    }
                }
                TextButton(onClick = { addingEquipment = true }) { Text("Create new equipment") }
                Text("Tracking type")
                Button(onClick = { trackingExpanded = true }) {
                    Text(trackingType.label())
                }
                DropdownMenu(expanded = trackingExpanded, onDismissRequest = { trackingExpanded = false }) {
                    TrackingType.entries.forEach { item ->
                        DropdownMenuItem(
                            text = { Text(item.label()) },
                            onClick = {
                                trackingType = item
                                trackingExpanded = false
                            },
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text("Log reps per side", Modifier.weight(1f))
                    Switch(checked = limbMode == LimbMode.PER_SIDE, onCheckedChange = {
                        limbMode = if (it) LimbMode.PER_SIDE else LimbMode.BILATERAL
                    })
                }
                if (limbMode == LimbMode.PER_SIDE) Text("Volume includes both sides.")
            }
        },
        confirmButton = {
            SaveAction(name.isNotBlank()) {
                onSave(initial.copy(
                    name = name,
                    equipmentId = selectedEquipmentId,
                    category = category.takeIf { it.isNotBlank() },
                    isBodyweight = trackingType == TrackingType.BODYWEIGHT_LOAD ||
                        (trackingType != TrackingType.WEIGHT_REPS && initial.isBodyweight),
                    isUnilateral = limbMode == LimbMode.PER_SIDE,
                    trackingType = trackingType,
                    limbMode = limbMode,
                ))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

internal fun TrackingType.label() = when (this) {
    TrackingType.WEIGHT_REPS -> "Weight and reps"
    TrackingType.REPS_ONLY -> "Reps only"
    TrackingType.DURATION -> "Time in seconds"
    TrackingType.BODYWEIGHT_LOAD -> "Bodyweight + load or assistance"
}

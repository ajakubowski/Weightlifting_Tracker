package com.codex.weightliftingtracker.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.codex.weightliftingtracker.domain.model.ExerciseItem
import com.codex.weightliftingtracker.domain.model.LimbMode
import com.codex.weightliftingtracker.domain.model.TrackingType
import com.codex.weightliftingtracker.domain.model.UnitPreference

@Composable
fun EquipmentEditorDialog(
    initial: EquipmentDraft = EquipmentDraft(),
    unitPreference: UnitPreference,
    onDismiss: () -> Unit,
    onSave: (EquipmentDraft) -> Unit,
) {
    var name by remember(initial) { mutableStateOf(initial.name) }
    var baseWeight by remember(initial, unitPreference) { mutableStateOf(formatWeightInput(initial.baseWeightKg, unitPreference)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == null) "New Equipment" else "Edit Equipment") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = baseWeight,
                    onValueChange = { baseWeight = it },
                    label = { Text("Base weight (${unitLabel(unitPreference)})") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            name = name,
                            baseWeightKg = parseWeightInput(baseWeight, unitPreference),
                        ),
                    )
                },
                enabled = name.isNotBlank(),
            ) {
                Text("Save")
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
    onSave: (ExerciseDraft) -> Unit,
    onCreateEquipment: () -> Unit,
) {
    var name by remember(initial) { mutableStateOf(initial.name) }
    var category by remember(initial) { mutableStateOf(initial.category.orEmpty()) }
    var isBodyweight by remember(initial) { mutableStateOf(initial.isBodyweight) }
    var isUnilateral by remember(initial) { mutableStateOf(initial.isUnilateral) }
    var trackingType by remember(initial) { mutableStateOf(initial.trackingType) }
    var limbMode by remember(initial) { mutableStateOf(initial.limbMode) }
    var selectedEquipmentId by remember(initial) { mutableStateOf(initial.equipmentId) }
    var equipmentExpanded by remember { mutableStateOf(false) }
    var trackingExpanded by remember { mutableStateOf(false) }
    var limbExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == null) "New Exercise" else "Edit Exercise") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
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
                    Text(equipmentItems.firstOrNull { it.id == selectedEquipmentId }?.name ?: "Select equipment")
                }
                DropdownMenu(expanded = equipmentExpanded, onDismissRequest = { equipmentExpanded = false }) {
                    equipmentItems.forEach { equipment ->
                        DropdownMenuItem(
                            text = { Text(equipment.name) },
                            onClick = {
                                selectedEquipmentId = equipment.id
                                equipmentExpanded = false
                            },
                        )
                    }
                }
                TextButton(onClick = onCreateEquipment) { Text("Create new equipment") }
                Text("Tracking type")
                Button(onClick = { trackingExpanded = true }) {
                    Text(trackingType.name.replace('_', ' '))
                }
                DropdownMenu(expanded = trackingExpanded, onDismissRequest = { trackingExpanded = false }) {
                    TrackingType.entries.forEach { item ->
                        DropdownMenuItem(
                            text = { Text(item.name.replace('_', ' ')) },
                            onClick = {
                                trackingType = item
                                trackingExpanded = false
                            },
                        )
                    }
                }
                Text("Limb mode")
                Button(onClick = { limbExpanded = true }) {
                    Text(limbMode.name.replace('_', ' '))
                }
                DropdownMenu(expanded = limbExpanded, onDismissRequest = { limbExpanded = false }) {
                    LimbMode.entries.forEach { item ->
                        DropdownMenuItem(
                            text = { Text(item.name.replace('_', ' ')) },
                            onClick = {
                                limbMode = item
                                limbExpanded = false
                            },
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Bodyweight movement")
                    Switch(checked = isBodyweight, onCheckedChange = { isBodyweight = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Unilateral")
                    Switch(checked = isUnilateral, onCheckedChange = { isUnilateral = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            name = name,
                            equipmentId = selectedEquipmentId,
                            category = category.takeIf { it.isNotBlank() },
                            isBodyweight = isBodyweight,
                            isUnilateral = isUnilateral,
                            trackingType = trackingType,
                            limbMode = limbMode,
                        ),
                    )
                },
                enabled = name.isNotBlank(),
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun ExercisePickerDialog(
    exercises: List<ExerciseItem>,
    onDismiss: () -> Unit,
    onPick: (ExerciseItem) -> Unit,
    onCreateNew: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, exercises) {
        if (query.isBlank()) exercises else exercises.filter { it.name.contains(query, ignoreCase = true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Exercise") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search library") },
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filtered, key = { it.id }) { exercise ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(exercise) }
                                .padding(vertical = 4.dp),
                        ) {
                            Text(text = exercise.name)
                            exercise.equipmentName?.let { Text(text = it) }
                        }
                    }
                }
                TextButton(onClick = onCreateNew) {
                    Text("Create new exercise")
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

package com.codex.weightliftingtracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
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
import com.codex.weightliftingtracker.domain.model.ExportResult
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
    var lastExport: ExportResult? = null
        private set

    fun setUnit(unitPreference: UnitPreference) {
        viewModelScope.launch { container.settingsRepository.updateUnitPreference(unitPreference) }
    }

    fun setBarWeight(value: Double) {
        viewModelScope.launch { container.settingsRepository.updateDefaultBarWeightKg(value) }
    }

    fun setPlateIncrement(value: Double) {
        viewModelScope.launch { container.settingsRepository.updatePlateIncrementKg(value) }
    }

    fun setIncludeBodyweight(include: Boolean) {
        viewModelScope.launch { container.settingsRepository.updateIncludeBodyweightInVolume(include) }
    }

    fun exportJson() {
        viewModelScope.launch { lastExport = container.exportWorkoutsUseCase.exportJson() }
    }

    fun exportCsv() {
        viewModelScope.launch { lastExport = container.exportWorkoutsUseCase.exportCsv() }
    }

    fun resetStarterProgram() {
        viewModelScope.launch { container.seedStarterProgram(force = true) }
    }
}

@Composable
fun SettingsScreen(container: AppContainer) {
    val vm: SettingsViewModel = viewModel(
        factory = viewModelFactory { initializer { SettingsViewModel(container) } },
    )
    val settings by vm.settings.collectAsState()
    var barWeightText by remember(settings.defaultBarWeightKg, settings.unitPreference) {
        mutableStateOf(formatWeightInput(settings.defaultBarWeightKg, settings.unitPreference))
    }
    var incrementText by remember(settings.plateIncrementKg, settings.unitPreference) {
        mutableStateOf(formatWeightInput(settings.plateIncrementKg, settings.unitPreference))
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            SectionHeader(
                title = "Settings",
                subtitle = "Adjust units, defaults, exports, and starter-program reset behavior.",
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { vm.setUnit(UnitPreference.KG) }) { Text(if (settings.unitPreference == UnitPreference.KG) "[KG]" else "KG") }
                Button(onClick = { vm.setUnit(UnitPreference.LB) }) { Text(if (settings.unitPreference == UnitPreference.LB) "[LB]" else "LB") }
            }
        }
        item {
            OutlinedTextField(
                value = barWeightText,
                onValueChange = {
                    barWeightText = it
                    parseWeightInput(it, settings.unitPreference)?.let(vm::setBarWeight)
                },
                label = { Text("Default bar weight (${unitLabel(settings.unitPreference)})") },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            OutlinedTextField(
                value = incrementText,
                onValueChange = {
                    incrementText = it
                    parseWeightInput(it, settings.unitPreference)?.let(vm::setPlateIncrement)
                },
                label = { Text("Plate increment (${unitLabel(settings.unitPreference)})") },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Include bodyweight in volume")
                Switch(
                    checked = settings.includeBodyweightInVolume,
                    onCheckedChange = vm::setIncludeBodyweight,
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = vm::exportJson) { Text("Export JSON") }
                Button(onClick = vm::exportCsv) { Text("Export CSV") }
            }
        }
        vm.lastExport?.let { export ->
            item {
                Text("Last export: ${export.format} saved to ${export.path}")
            }
        }
        item {
            Button(onClick = vm::resetStarterProgram) { Text("Reset starter program") }
        }
    }
}

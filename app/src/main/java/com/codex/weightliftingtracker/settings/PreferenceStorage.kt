package com.codex.weightliftingtracker.settings

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.codex.weightliftingtracker.data.repository.SettingsRepository
import com.codex.weightliftingtracker.domain.model.SettingsState
import com.codex.weightliftingtracker.domain.model.UnitPreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private object PreferenceKeys {
    val unit = stringPreferencesKey("unit_preference")
    val barWeight = floatPreferencesKey("default_bar_weight_kg")
    val plateIncrement = floatPreferencesKey("plate_increment_kg")
    val includeBodyweight = booleanPreferencesKey("include_bodyweight_in_volume")
}

class PreferenceStorage(context: Context) : SettingsRepository {
    private val store = PreferenceDataStoreFactory.create(
        produceFile = { context.preferencesDataStoreFile("settings.preferences_pb") },
    )

    override val settings: Flow<SettingsState> = store.data.map { preferences ->
        SettingsState(
            unitPreference = preferences[PreferenceKeys.unit]?.let(UnitPreference::valueOf) ?: UnitPreference.LB,
            defaultBarWeightKg = preferences[PreferenceKeys.barWeight]?.toDouble() ?: 20.41165665,
            plateIncrementKg = preferences[PreferenceKeys.plateIncrement]?.toDouble() ?: 2.26796185,
            includeBodyweightInVolume = preferences[PreferenceKeys.includeBodyweight] ?: true,
        )
    }

    override suspend fun updateUnitPreference(unitPreference: UnitPreference) {
        store.edit { it[PreferenceKeys.unit] = unitPreference.name }
    }

    override suspend fun updateDefaultBarWeightKg(value: Double) {
        store.edit { it[PreferenceKeys.barWeight] = value.toFloat() }
    }

    override suspend fun updatePlateIncrementKg(value: Double) {
        store.edit { it[PreferenceKeys.plateIncrement] = value.toFloat() }
    }

    override suspend fun updateIncludeBodyweightInVolume(include: Boolean) {
        store.edit { it[PreferenceKeys.includeBodyweight] = include }
    }
}

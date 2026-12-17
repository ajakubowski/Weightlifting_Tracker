package com.codex.weightliftingtracker.settings

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import com.codex.weightliftingtracker.domain.model.RestPeriod
import com.codex.weightliftingtracker.domain.model.restIntervals
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.codex.weightliftingtracker.data.repository.SettingsRepository
import com.codex.weightliftingtracker.domain.model.SettingsState
import com.codex.weightliftingtracker.domain.model.UnitPreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private object PreferenceKeys {
    val oneExercise = booleanPreferencesKey("one_exercise")
    val effort = booleanPreferencesKey("show_effort")
    val prepare = booleanPreferencesKey("prepare_next")
    val advance = booleanPreferencesKey("auto_advance")
    val focusedExercise = longPreferencesKey("focused_session_exercise")
    val restSeconds = intPreferencesKey("rest_seconds")
    val restSession = longPreferencesKey("rest_session")
    val restSet = longPreferencesKey("rest_set")
    val restEnd = longPreferencesKey("rest_end")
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
        val session = preferences[PreferenceKeys.restSession]
        val set = preferences[PreferenceKeys.restSet]
        val end = preferences[PreferenceKeys.restEnd]
        SettingsState(
            oneExercise = preferences[PreferenceKeys.oneExercise] ?: true,
            showEffort = preferences[PreferenceKeys.effort] ?: false,
            prepareNext = preferences[PreferenceKeys.prepare] ?: false,
            autoAdvance = preferences[PreferenceKeys.advance] ?: false,
            focusedExerciseId = preferences[PreferenceKeys.focusedExercise],
            restSeconds = preferences[PreferenceKeys.restSeconds] ?: 0,
            rest = if (session != null && set != null && end != null) RestPeriod(session, set, end) else null,
            unitPreference = preferences[PreferenceKeys.unit]?.let(UnitPreference::valueOf) ?: UnitPreference.LB,
            defaultBarWeightKg = preferences[PreferenceKeys.barWeight]?.toDouble() ?: 20.41165665,
            plateIncrementKg = preferences[PreferenceKeys.plateIncrement]?.toDouble() ?: 2.26796185,
            includeBodyweightInVolume = preferences[PreferenceKeys.includeBodyweight] ?: true,
        )
    }

    override suspend fun updateFocusedExercise(id: Long?) {
        store.edit {
            it[PreferenceKeys.oneExercise] = id != null
            if (id == null) it.remove(PreferenceKeys.focusedExercise)
            else it[PreferenceKeys.focusedExercise] = id
        }
    }

    override suspend fun updateEffort(show: Boolean) {
        store.edit { it[PreferenceKeys.effort] = show }
    }

    override suspend fun updatePrepareNext(enabled: Boolean) {
        store.edit { it[PreferenceKeys.prepare] = enabled }
    }

    override suspend fun updateAutoAdvance(enabled: Boolean) {
        store.edit { it[PreferenceKeys.advance] = enabled }
    }

    override suspend fun updateRestSeconds(seconds: Int) {
        require(seconds in restIntervals)
        store.edit {
            it[PreferenceKeys.restSeconds] = seconds
            if (seconds == 0) it.remove(PreferenceKeys.restEnd)
        }
    }

    override suspend fun updateRest(period: RestPeriod?) {
        store.edit {
            if (period == null) {
                it.remove(PreferenceKeys.restSession)
                it.remove(PreferenceKeys.restSet)
                it.remove(PreferenceKeys.restEnd)
            } else {
                it[PreferenceKeys.restSession] = period.sessionId
                it[PreferenceKeys.restSet] = period.setId
                it[PreferenceKeys.restEnd] = period.endsAt
            }
        }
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

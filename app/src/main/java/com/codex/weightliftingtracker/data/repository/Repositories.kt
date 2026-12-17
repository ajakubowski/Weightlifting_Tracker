package com.codex.weightliftingtracker.data.repository

import com.codex.weightliftingtracker.domain.model.ActiveSession
import com.codex.weightliftingtracker.domain.model.AnalyticsRange
import com.codex.weightliftingtracker.domain.model.AnalyticsSnapshot
import com.codex.weightliftingtracker.domain.model.ActiveSessionSet
import com.codex.weightliftingtracker.domain.model.EquipmentDraft
import com.codex.weightliftingtracker.domain.model.EquipmentItem
import com.codex.weightliftingtracker.domain.model.ExerciseDraft
import com.codex.weightliftingtracker.domain.model.ExerciseInsight
import com.codex.weightliftingtracker.domain.model.ExerciseItem
import com.codex.weightliftingtracker.domain.model.HistorySession
import com.codex.weightliftingtracker.domain.model.SettingsState
import com.codex.weightliftingtracker.domain.model.RestPeriod
import com.codex.weightliftingtracker.domain.model.TemplateDetail
import com.codex.weightliftingtracker.domain.model.TemplateDraft
import com.codex.weightliftingtracker.domain.model.TemplateSummary
import com.codex.weightliftingtracker.domain.model.UnitPreference
import kotlinx.coroutines.flow.Flow

interface TemplateRepository {
    fun observeTemplates(): Flow<List<TemplateSummary>>
    fun observeTemplateDetail(templateId: Long): Flow<TemplateDetail?>
    suspend fun getTemplateDetail(templateId: Long): TemplateDetail?
    suspend fun saveTemplate(draft: TemplateDraft): Long
    suspend fun duplicateTemplate(templateId: Long): Long
    suspend fun archiveTemplate(templateId: Long, archived: Boolean)
    suspend fun deleteTemplate(templateId: Long)
    suspend fun templateCount(): Int
}

interface EquipmentRepository {
    fun observeEquipment(): Flow<List<EquipmentItem>>
    suspend fun saveEquipment(draft: EquipmentDraft): Long
    suspend fun archiveEquipment(equipmentId: Long, archived: Boolean)
    suspend fun safeDeleteEquipment(equipmentId: Long): Boolean
}

interface ExerciseRepository {
    fun observeExercises(includeArchived: Boolean = false): Flow<List<ExerciseItem>>
    suspend fun getExercise(exerciseId: Long): ExerciseItem?
    suspend fun saveExercise(draft: ExerciseDraft): Long
    suspend fun archiveExercise(exerciseId: Long, archived: Boolean)
    suspend fun safeDeleteExercise(exerciseId: Long): Boolean
}

interface SessionRepository {
    fun observeActiveSession(): Flow<ActiveSession?>
    fun observeSession(sessionId: Long): Flow<ActiveSession?>
    suspend fun startSessionFromTemplate(templateId: Long): Long
    suspend fun startQuickWorkout(exerciseIds: List<Long>): Long
    suspend fun addExercises(sessionId: Long, exerciseIds: List<Long>): Long?
    suspend fun setSkipped(id: Long, skipped: Boolean)
    suspend fun setClock(sessionId: Long, running: Boolean, now: Long = System.currentTimeMillis())
    suspend fun updateSessionNotes(sessionId: Long, notes: String?)
    suspend fun updateExerciseNotes(sessionExerciseId: Long, notes: String?)
    suspend fun updateSet(set: ActiveSessionSet)
    suspend fun addSet(sessionExerciseId: Long)
    suspend fun removeSet(setId: Long)
    suspend fun copyLastSet(sessionExerciseId: Long): Long?
    suspend fun finishSession(sessionId: Long)
    suspend fun abandonSession(sessionId: Long)
}

interface HistoryRepository {
    fun observeHistory(): Flow<List<HistorySession>>
}

interface AnalyticsRepository {
    fun observeDashboard(range: AnalyticsRange): Flow<AnalyticsSnapshot>
    fun observeExerciseInsight(exerciseId: Long): Flow<ExerciseInsight?>
}

interface SettingsRepository {
    val settings: Flow<SettingsState>
    suspend fun updateUnitPreference(unitPreference: UnitPreference)
    suspend fun updateDefaultBarWeightKg(value: Double)
    suspend fun updatePlateIncrementKg(value: Double)
    suspend fun updateIncludeBodyweightInVolume(include: Boolean)
    suspend fun updateFocusedExercise(id: Long?)
    suspend fun updateEffort(show: Boolean)
    suspend fun updatePrepareNext(enabled: Boolean)
    suspend fun updateAutoAdvance(enabled: Boolean)
    suspend fun updateRestSeconds(seconds: Int)
    suspend fun updateRest(period: RestPeriod?)
}

interface ExportRepository {
    suspend fun exportJson(): String
    suspend fun exportCsv(): String
}

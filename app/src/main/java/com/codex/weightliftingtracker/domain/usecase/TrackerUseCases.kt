package com.codex.weightliftingtracker.domain.usecase

import android.content.Context
import androidx.room.withTransaction
import com.codex.weightliftingtracker.analytics.normalizeName
import com.codex.weightliftingtracker.data.local.dao.SessionDao
import com.codex.weightliftingtracker.data.local.database.TrackerDatabase
import com.codex.weightliftingtracker.data.repository.EquipmentRepository
import com.codex.weightliftingtracker.data.repository.ExerciseRepository
import com.codex.weightliftingtracker.data.repository.ExportRepository
import com.codex.weightliftingtracker.data.repository.SessionRepository
import com.codex.weightliftingtracker.data.repository.TemplateRepository
import com.codex.weightliftingtracker.domain.model.ActiveSessionSet
import com.codex.weightliftingtracker.domain.model.EquipmentDraft
import com.codex.weightliftingtracker.domain.model.ExerciseDraft
import com.codex.weightliftingtracker.domain.model.LimbMode
import com.codex.weightliftingtracker.domain.model.TemplateDraft
import com.codex.weightliftingtracker.domain.model.TemplateExerciseDraft
import com.codex.weightliftingtracker.domain.model.TemplateSummary
import com.codex.weightliftingtracker.domain.model.TrackingType
import kotlinx.coroutines.flow.first
import org.json.JSONObject

class SeedStarterProgramUseCase(
    private val context: Context,
    private val database: TrackerDatabase,
    private val templateRepository: TemplateRepository,
    private val exerciseRepository: ExerciseRepository,
    private val equipmentRepository: EquipmentRepository,
) {
    suspend operator fun invoke(force: Boolean = false) = database.withTransaction {
        val existingTemplates = database.templateDao().getAllTemplates()
        if (!force && (existingTemplates.isNotEmpty() || database.libraryDao().getEquipment().isNotEmpty() ||
                database.libraryDao().getExerciseRows(true).isNotEmpty())) return@withTransaction
        val existingEquipment = database.libraryDao().getEquipment().associateBy { it.normalizedName }
        val existingExercises = database.libraryDao().getExerciseRows(true).associateBy { normalizeName(it.name) }

        val seedJson = context.assets.open("starter_program.json").bufferedReader().use { it.readText() }
        val root = JSONObject(seedJson)
        require(root.getInt("version") == 1) { "Unsupported starter program version" }

        val equipmentIds = mutableMapOf<String, Long>()
        root.getJSONArray("equipment").let { equipment ->
            repeat(equipment.length()) { index ->
                val item = equipment.getJSONObject(index)
                val id = existingEquipment[normalizeName(item.getString("name"))]?.id ?: equipmentRepository.saveEquipment(
                    EquipmentDraft(
                        name = item.getString("name"),
                        baseWeightKg = item.optDouble("baseWeightKg").takeIf { !it.isNaN() },
                    ),
                )
                equipmentIds[item.getString("name")] = id
            }
        }

        val exerciseIds = mutableMapOf<String, Long>()
        root.getJSONArray("exercises").let { exercises ->
            repeat(exercises.length()) { index ->
                val item = exercises.getJSONObject(index)
                val id = existingExercises[normalizeName(item.getString("name"))]?.id ?: exerciseRepository.saveExercise(
                    ExerciseDraft(
                        name = item.getString("name"),
                        equipmentId = equipmentIds[item.optString("equipment").takeIf { it.isNotBlank() }],
                        category = item.optString("category").takeIf { it.isNotBlank() },
                        isBodyweight = item.optBoolean("isBodyweight", false),
                        isUnilateral = item.optBoolean("isUnilateral", false),
                        trackingType = TrackingType.valueOf(item.optString("trackingType", TrackingType.WEIGHT_REPS.name)),
                        limbMode = LimbMode.valueOf(item.optString("limbMode", LimbMode.BILATERAL.name)),
                    ),
                )
                exerciseIds[item.getString("name")] = id
            }
        }

        root.getJSONArray("templates").let { templates ->
            repeat(templates.length()) { index ->
                val item = templates.getJSONObject(index)
                val match = existingTemplates.firstOrNull {
                    it.dayCode == item.getString("dayCode") && it.focusName == item.getString("focusName")
                }
                if (match != null) {
                    if (match.isArchived) templateRepository.archiveTemplate(match.id, false)
                    return@repeat
                }
                val exercises = item.getJSONArray("exercises")
                templateRepository.saveTemplate(
                    TemplateDraft(
                        name = item.getString("name"),
                        dayCode = item.getString("dayCode"),
                        focusName = item.getString("focusName"),
                        sortOrder = 0,
                        exercises = buildList {
                            repeat(exercises.length()) { exerciseIndex ->
                                val exercise = exercises.getJSONObject(exerciseIndex)
                                val exerciseId = exerciseIds.getValue(exercise.getString("exercise"))
                                add(
                                    TemplateExerciseDraft(
                                        exerciseId = exerciseId,
                                        exerciseName = exercise.getString("exercise"),
                                        equipmentName = exercise.optString("equipment").takeIf { it.isNotBlank() },
                                        trackingType = TrackingType.valueOf(
                                            exercise.optString("trackingType", TrackingType.WEIGHT_REPS.name),
                                        ),
                                        limbMode = LimbMode.valueOf(
                                            exercise.optString("limbMode", LimbMode.BILATERAL.name),
                                        ),
                                        prescribedSets = exercise.getInt("prescribedSets"),
                                        prescribedRepText = exercise.getString("prescribedRepText"),
                                        prescribedMinReps = exercise.optInt("prescribedMinReps").takeIf { it > 0 },
                                        prescribedMaxReps = exercise.optInt("prescribedMaxReps").takeIf { it > 0 },
                                        defaultWeightKg = exercise.optDouble("defaultWeightKg").takeIf { !it.isNaN() },
                                        notes = exercise.optString("notes").takeIf { it.isNotBlank() },
                                    ),
                                )
                            }
                        },
                    ),
                )
            }
        }
    }
}

class GetSuggestedNextTemplateUseCase(
    private val sessionDao: SessionDao,
) {
    suspend operator fun invoke(templates: List<TemplateSummary>): TemplateSummary? {
        val active = templates.filter { it.isActive && !it.isArchived && it.exerciseCount > 0 }.sortedBy { it.sortOrder }
        if (active.isEmpty()) return null
        val lastCompleted = sessionDao.getMostRecentCompletedTemplateSession() ?: return active.first()
        val next = active.firstOrNull { it.sortOrder > (lastCompleted.templateSortOrder ?: Int.MIN_VALUE) }
        return next ?: active.first()
    }
}

class StartWorkoutSessionUseCase(
    private val sessionRepository: SessionRepository,
) {
    suspend operator fun invoke(templateId: Long): Long = sessionRepository.startSessionFromTemplate(templateId)
}

class ResumeActiveSessionUseCase(
    private val sessionRepository: SessionRepository,
) {
    operator fun invoke() = sessionRepository.observeActiveSession()
}

class AutosaveSessionEditUseCase(
    private val sessionRepository: SessionRepository,
) {
    suspend fun saveSet(set: ActiveSessionSet) = sessionRepository.updateSet(set)
    suspend fun saveSessionNotes(sessionId: Long, notes: String?) = sessionRepository.updateSessionNotes(sessionId, notes)
    suspend fun saveExerciseNotes(sessionExerciseId: Long, notes: String?) =
        sessionRepository.updateExerciseNotes(sessionExerciseId, notes)
}

class FinishWorkoutSessionUseCase(
    private val sessionRepository: SessionRepository,
) {
    suspend operator fun invoke(sessionId: Long) = sessionRepository.finishSession(sessionId)
}

class SaveExerciseToLibraryUseCase(
    private val exerciseRepository: ExerciseRepository,
) {
    suspend operator fun invoke(draft: ExerciseDraft): Long = exerciseRepository.saveExercise(draft)
}

class SaveEquipmentToLibraryUseCase(
    private val equipmentRepository: EquipmentRepository,
) {
    suspend operator fun invoke(draft: EquipmentDraft): Long = equipmentRepository.saveEquipment(draft)
}

class ExportWorkoutsUseCase(
    private val exportRepository: ExportRepository,
) {
    suspend fun exportJson() = exportRepository.exportJson()
    suspend fun exportCsv() = exportRepository.exportCsv()
}

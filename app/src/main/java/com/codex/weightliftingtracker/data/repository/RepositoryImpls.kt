package com.codex.weightliftingtracker.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.codex.weightliftingtracker.analytics.bestSetTrendForExercise
import com.codex.weightliftingtracker.analytics.calculateVolumeKg
import com.codex.weightliftingtracker.analytics.currentTrainingStreak
import com.codex.weightliftingtracker.analytics.estimatedOneRepMaxKg
import com.codex.weightliftingtracker.analytics.estimatedOneRepTrendForExercise
import com.codex.weightliftingtracker.analytics.normalizeName
import com.codex.weightliftingtracker.analytics.rangeStart
import com.codex.weightliftingtracker.analytics.trackedWeightKg
import com.codex.weightliftingtracker.analytics.totalExternalWeightKg
import com.codex.weightliftingtracker.analytics.weeklyVolumeTrend
import com.codex.weightliftingtracker.analytics.workoutCountTrend
import com.codex.weightliftingtracker.data.local.dao.LibraryDao
import com.codex.weightliftingtracker.data.local.dao.SessionDao
import com.codex.weightliftingtracker.data.local.dao.TemplateDao
import com.codex.weightliftingtracker.data.local.database.TrackerDatabase
import com.codex.weightliftingtracker.data.local.entity.EquipmentEntity
import com.codex.weightliftingtracker.data.local.entity.ExerciseEntity
import com.codex.weightliftingtracker.data.local.entity.SessionExerciseEntity
import com.codex.weightliftingtracker.data.local.entity.SessionSetEntity
import com.codex.weightliftingtracker.data.local.entity.TemplateExerciseEntity
import com.codex.weightliftingtracker.data.local.entity.WorkoutSessionEntity
import com.codex.weightliftingtracker.data.local.entity.WorkoutTemplateEntity
import com.codex.weightliftingtracker.domain.model.ActiveSession
import com.codex.weightliftingtracker.domain.model.ActiveSessionExercise
import com.codex.weightliftingtracker.domain.model.ActiveSessionSet
import com.codex.weightliftingtracker.domain.model.AnalyticsRange
import com.codex.weightliftingtracker.domain.model.AnalyticsSnapshot
import com.codex.weightliftingtracker.domain.model.ChartPoint
import com.codex.weightliftingtracker.domain.model.EquipmentDraft
import com.codex.weightliftingtracker.domain.model.EquipmentItem
import com.codex.weightliftingtracker.domain.model.ExerciseDraft
import com.codex.weightliftingtracker.domain.model.ExerciseHistoryEntry
import com.codex.weightliftingtracker.domain.model.ExerciseInsight
import com.codex.weightliftingtracker.domain.model.ExerciseItem
import com.codex.weightliftingtracker.domain.model.ExportResult
import com.codex.weightliftingtracker.domain.model.HistorySession
import com.codex.weightliftingtracker.domain.model.PreviousPerformance
import com.codex.weightliftingtracker.domain.model.PreviousPerformanceSet
import com.codex.weightliftingtracker.domain.model.SettingsState
import com.codex.weightliftingtracker.domain.model.TemplateDetail
import com.codex.weightliftingtracker.domain.model.TemplateDraft
import com.codex.weightliftingtracker.domain.model.TemplateExerciseDraft
import com.codex.weightliftingtracker.domain.model.TemplateExerciseItem
import com.codex.weightliftingtracker.domain.model.TemplateSummary
import com.codex.weightliftingtracker.domain.model.WorkoutStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val exportFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
private val exportZone: ZoneId = ZoneId.systemDefault()

class TemplateRepositoryImpl(
    private val templateDao: TemplateDao,
) : TemplateRepository {
    override fun observeTemplates(): Flow<List<TemplateSummary>> =
        templateDao.observeTemplateSummaries().map { rows ->
            rows.map {
                TemplateSummary(
                    id = it.id,
                    name = it.name,
                    dayCode = it.dayCode,
                    focusName = it.focusName,
                    sortOrder = it.sortOrder,
                    isActive = it.isActive,
                    exerciseCount = it.exerciseCount,
                )
            }
        }

    override fun observeTemplateDetail(templateId: Long): Flow<TemplateDetail?> =
        combine(
            templateDao.observeTemplate(templateId),
            templateDao.observeTemplateExercises(templateId),
        ) { template, exercises ->
            template?.toDomain(exercises.map { it.toDomain() })
        }

    override suspend fun getTemplateDetail(templateId: Long): TemplateDetail? {
        val template = templateDao.getTemplate(templateId) ?: return null
        return template.toDomain(templateDao.getTemplateExercises(templateId).map { it.toDomain() })
    }

    override suspend fun saveTemplate(draft: TemplateDraft): Long {
        val now = System.currentTimeMillis()
        val sortOrder = when {
            draft.id == null && draft.sortOrder <= 0 -> templateDao.getMaxSortOrder() + 1
            else -> draft.sortOrder
        }
        val templateId = if (draft.id == null) {
            templateDao.insertTemplate(
                WorkoutTemplateEntity(
                    name = draft.name.trim(),
                    dayCode = draft.dayCode.trim(),
                    focusName = draft.focusName.trim(),
                    sortOrder = sortOrder,
                    isActive = draft.isActive,
                    isArchived = false,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        } else {
            val existing = templateDao.getTemplate(draft.id)
                ?: error("Template ${draft.id} no longer exists")
            templateDao.updateTemplate(
                existing.copy(
                    name = draft.name.trim(),
                    dayCode = draft.dayCode.trim(),
                    focusName = draft.focusName.trim(),
                    sortOrder = sortOrder,
                    isActive = draft.isActive,
                    updatedAt = now,
                ),
            )
            draft.id
        }

        templateDao.deleteExercisesForTemplate(templateId)
        templateDao.insertTemplateExercises(
            draft.exercises.mapIndexed { index, exercise ->
                TemplateExerciseEntity(
                    workoutTemplateId = templateId,
                    exerciseId = exercise.exerciseId,
                    sortOrder = index,
                    prescribedSets = exercise.prescribedSets,
                    prescribedRepText = exercise.prescribedRepText.trim(),
                    prescribedMinReps = exercise.prescribedMinReps,
                    prescribedMaxReps = exercise.prescribedMaxReps,
                    defaultWeightKg = exercise.defaultWeightKg,
                    notes = exercise.notes?.trim()?.takeIf { it.isNotBlank() },
                )
            },
        )
        return templateId
    }

    override suspend fun duplicateTemplate(templateId: Long): Long {
        val detail = getTemplateDetail(templateId) ?: error("Template $templateId missing")
        return saveTemplate(
            TemplateDraft(
                name = "${detail.name} Copy",
                dayCode = detail.dayCode,
                focusName = detail.focusName,
                sortOrder = templateDao.getMaxSortOrder() + 1,
                isActive = detail.isActive,
                exercises = detail.exercises.map {
                    TemplateExerciseDraft(
                        exerciseId = it.exerciseId,
                        exerciseName = it.exerciseName,
                        equipmentName = it.equipmentName,
                        equipmentBaseWeightKg = it.equipmentBaseWeightKg,
                        trackingType = it.trackingType,
                        limbMode = it.limbMode,
                        prescribedSets = it.prescribedSets,
                        prescribedRepText = it.prescribedRepText,
                        prescribedMinReps = it.prescribedMinReps,
                        prescribedMaxReps = it.prescribedMaxReps,
                        defaultWeightKg = it.defaultWeightKg,
                        notes = it.notes,
                    )
                },
            ),
        )
    }

    override suspend fun archiveTemplate(templateId: Long, archived: Boolean) {
        templateDao.setTemplateArchived(
            templateId = templateId,
            isArchived = archived,
            updatedAt = System.currentTimeMillis(),
        )
    }

    override suspend fun deleteTemplate(templateId: Long) {
        templateDao.deleteTemplate(templateId)
    }

    override suspend fun templateCount(): Int = templateDao.countTemplates()
}

class EquipmentRepositoryImpl(
    private val libraryDao: LibraryDao,
) : EquipmentRepository {
    override fun observeEquipment(): Flow<List<EquipmentItem>> =
        libraryDao.observeEquipment().map { equipment ->
            equipment.map {
                EquipmentItem(
                    id = it.id,
                    name = it.name,
                    baseWeightKg = it.baseWeightKg,
                    isArchived = it.isArchived,
                )
            }
        }

    override suspend fun saveEquipment(draft: EquipmentDraft): Long {
        val now = System.currentTimeMillis()
        val normalized = normalizeName(draft.name)
        if (libraryDao.countEquipmentByNormalizedName(normalized, draft.id ?: 0) > 0) {
            throw IllegalArgumentException("Equipment '${draft.name}' already exists")
        }
        return if (draft.id == null) {
            libraryDao.insertEquipment(
                EquipmentEntity(
                    name = draft.name.trim(),
                    normalizedName = normalized,
                    baseWeightKg = draft.baseWeightKg,
                    isArchived = draft.isArchived,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        } else {
            val existing = libraryDao.getEquipmentById(draft.id)
                ?: error("Equipment ${draft.id} no longer exists")
            libraryDao.updateEquipment(
                existing.copy(
                    name = draft.name.trim(),
                    normalizedName = normalized,
                    baseWeightKg = draft.baseWeightKg,
                    isArchived = draft.isArchived,
                    updatedAt = now,
                ),
            )
            draft.id
        }
    }

    override suspend fun archiveEquipment(equipmentId: Long, archived: Boolean) {
        val existing = libraryDao.getEquipmentById(equipmentId) ?: return
        libraryDao.updateEquipment(
            existing.copy(
                isArchived = archived,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    override suspend fun safeDeleteEquipment(equipmentId: Long): Boolean {
        return if (libraryDao.countEquipmentExerciseReferences(equipmentId) == 0) {
            libraryDao.deleteEquipment(equipmentId)
            true
        } else {
            archiveEquipment(equipmentId, true)
            false
        }
    }
}

class ExerciseRepositoryImpl(
    private val libraryDao: LibraryDao,
) : ExerciseRepository {
    override fun observeExercises(includeArchived: Boolean): Flow<List<ExerciseItem>> =
        libraryDao.observeExercises(includeArchived).map { rows -> rows.map { it.toDomain() } }

    override suspend fun getExercise(exerciseId: Long): ExerciseItem? =
        libraryDao.getExerciseRowById(exerciseId)?.toDomain()

    override suspend fun saveExercise(draft: ExerciseDraft): Long {
        val now = System.currentTimeMillis()
        val normalized = normalizeName(draft.name)
        if (libraryDao.countExerciseByNormalizedName(normalized, draft.id ?: 0) > 0) {
            throw IllegalArgumentException("Exercise '${draft.name}' already exists")
        }
        return if (draft.id == null) {
            libraryDao.insertExercise(
                ExerciseEntity(
                    name = draft.name.trim(),
                    normalizedName = normalized,
                    equipmentId = draft.equipmentId,
                    category = draft.category?.trim()?.takeIf { it.isNotBlank() },
                    isBodyweight = draft.isBodyweight,
                    isUnilateral = draft.isUnilateral,
                    trackingType = draft.trackingType,
                    limbMode = draft.limbMode,
                    isArchived = draft.isArchived,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        } else {
            val existing = libraryDao.getExerciseById(draft.id)
                ?: error("Exercise ${draft.id} no longer exists")
            libraryDao.updateExercise(
                existing.copy(
                    name = draft.name.trim(),
                    normalizedName = normalized,
                    equipmentId = draft.equipmentId,
                    category = draft.category?.trim()?.takeIf { it.isNotBlank() },
                    isBodyweight = draft.isBodyweight,
                    isUnilateral = draft.isUnilateral,
                    trackingType = draft.trackingType,
                    limbMode = draft.limbMode,
                    isArchived = draft.isArchived,
                    updatedAt = now,
                ),
            )
            draft.id
        }
    }

    override suspend fun archiveExercise(exerciseId: Long, archived: Boolean) {
        val existing = libraryDao.getExerciseById(exerciseId) ?: return
        libraryDao.updateExercise(
            existing.copy(
                isArchived = archived,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    override suspend fun safeDeleteExercise(exerciseId: Long): Boolean {
        val templateRefs = libraryDao.countTemplateExerciseReferences(exerciseId)
        val sessionRefs = libraryDao.countSessionExerciseReferences(exerciseId)
        return if (templateRefs == 0 && sessionRefs == 0) {
            libraryDao.deleteExercise(exerciseId)
            true
        } else {
            archiveExercise(exerciseId, true)
            false
        }
    }
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SessionRepositoryImpl(
    private val database: TrackerDatabase,
    private val libraryDao: LibraryDao,
    private val templateDao: TemplateDao,
    private val sessionDao: SessionDao,
) : SessionRepository {
    override fun observeActiveSession(): Flow<ActiveSession?> =
        sessionDao.observeActiveSession().flatMapLatest { header ->
            if (header == null) {
                flowOf(null)
            } else {
                sessionDao.observeSessionFlatRows(header.id).map { rows -> buildSession(header, rows) }
            }
        }

    override fun observeSession(sessionId: Long): Flow<ActiveSession?> =
        sessionDao.observeSession(sessionId).flatMapLatest { header ->
            if (header == null) {
                flowOf(null)
            } else {
                sessionDao.observeSessionFlatRows(sessionId).map { rows -> buildSession(header, rows) }
            }
        }

    override suspend fun startSessionFromTemplate(templateId: Long): Long {
        val template = templateDao.getTemplate(templateId) ?: error("Template $templateId not found")
        val exercises = templateDao.getTemplateExercises(templateId)
        val now = System.currentTimeMillis()
        val latestBodyweight = sessionDao.getLatestBodyMetric()?.bodyweightKg
        return database.withTransaction {
            val sessionId = sessionDao.insertSession(
                WorkoutSessionEntity(
                    workoutTemplateId = template.id,
                    workoutName = template.name,
                    focusName = template.focusName,
                    templateSortOrder = template.sortOrder,
                    status = WorkoutStatus.ACTIVE,
                    startedAt = now,
                    completedAt = null,
                    notes = null,
                    durationSeconds = null,
                ),
            )
            val sessionExerciseIds = sessionDao.insertSessionExercises(
                exercises.map {
                    SessionExerciseEntity(
                        workoutSessionId = sessionId,
                        exerciseId = it.exerciseId,
                        exerciseName = it.exerciseName,
                        equipmentName = it.equipmentName,
                        equipmentBaseWeightKg = it.equipmentBaseWeightKg,
                        trackingType = it.trackingType,
                        limbMode = it.limbMode,
                        sortOrder = it.sortOrder,
                        prescribedSets = it.prescribedSets,
                        prescribedRepText = it.prescribedRepText,
                        notes = it.notes,
                    )
                },
            )
            val sessionSets = exercises.zip(sessionExerciseIds).flatMap { (exercise, sessionExerciseId) ->
                (1..exercise.prescribedSets).map { setNumber ->
                    SessionSetEntity(
                        sessionExerciseId = sessionExerciseId,
                        setIndex = setNumber,
                        targetRepsText = exercise.prescribedRepText,
                        externalLoadKg = exercise.defaultWeightKg,
                        bodyweightKgSnapshot = if (exercise.trackingType == com.codex.weightliftingtracker.domain.model.TrackingType.BODYWEIGHT_LOAD) latestBodyweight else null,
                        actualReps = null,
                        actualDurationSeconds = null,
                        rpe = null,
                        rir = null,
                        completed = false,
                        isWarmup = false,
                        performedSideCount = if (exercise.limbMode == com.codex.weightliftingtracker.domain.model.LimbMode.PER_SIDE) 2 else 1,
                        note = null,
                    )
                }
            }
            sessionDao.insertSessionSets(sessionSets)
            sessionId
        }
    }

    override suspend fun addExercise(sessionId: Long, exerciseId: Long) {
        val session = sessionDao.getSession(sessionId) ?: return
        if (session.status != WorkoutStatus.ACTIVE) return

        val exercise = libraryDao.getExerciseRowById(exerciseId) ?: return
        val defaultRepText = when (exercise.trackingType) {
            com.codex.weightliftingtracker.domain.model.TrackingType.DURATION -> "30 sec"
            else -> "8-10"
        }
        val prescribedSets = 3
        val latestBodyweight = if (exercise.trackingType == com.codex.weightliftingtracker.domain.model.TrackingType.BODYWEIGHT_LOAD) {
            sessionDao.getLatestBodyMetric()?.bodyweightKg
        } else {
            null
        }

        database.withTransaction {
            val sessionExerciseId = sessionDao.insertSessionExercises(
                listOf(
                    SessionExerciseEntity(
                        workoutSessionId = sessionId,
                        exerciseId = exercise.id,
                        exerciseName = exercise.name,
                        equipmentName = exercise.equipmentName,
                        equipmentBaseWeightKg = exercise.equipmentBaseWeightKg,
                        trackingType = exercise.trackingType,
                        limbMode = exercise.limbMode,
                        sortOrder = sessionDao.getMaxExerciseSortOrder(sessionId) + 1,
                        prescribedSets = prescribedSets,
                        prescribedRepText = defaultRepText,
                        notes = null,
                    ),
                ),
            ).first()
            sessionDao.insertSessionSets(
                (1..prescribedSets).map { setNumber ->
                    SessionSetEntity(
                        sessionExerciseId = sessionExerciseId,
                        setIndex = setNumber,
                        targetRepsText = defaultRepText,
                        externalLoadKg = null,
                        bodyweightKgSnapshot = latestBodyweight,
                        actualReps = null,
                        actualDurationSeconds = null,
                        rpe = null,
                        rir = null,
                        completed = false,
                        isWarmup = false,
                        performedSideCount = if (exercise.limbMode == com.codex.weightliftingtracker.domain.model.LimbMode.PER_SIDE) 2 else 1,
                        note = null,
                    )
                },
            )
        }
    }

    override suspend fun updateSessionNotes(sessionId: Long, notes: String?) {
        val existing = sessionDao.getSession(sessionId) ?: return
        sessionDao.updateSession(existing.copy(notes = notes?.takeIf { it.isNotBlank() }))
    }

    override suspend fun updateExerciseNotes(sessionExerciseId: Long, notes: String?) {
        val existing = sessionDao.getSessionExercise(sessionExerciseId) ?: return
        sessionDao.updateSessionExercise(existing.copy(notes = notes?.takeIf { it.isNotBlank() }))
    }

    override suspend fun updateSet(set: ActiveSessionSet) {
        val existing = sessionDao.getSessionSet(set.id) ?: return
        sessionDao.updateSessionSet(
            existing.copy(
                setIndex = set.setIndex,
                targetRepsText = set.targetRepsText,
                externalLoadKg = set.externalLoadKg,
                bodyweightKgSnapshot = set.bodyweightKgSnapshot,
                actualReps = set.actualReps,
                actualDurationSeconds = set.actualDurationSeconds,
                rpe = set.rpe,
                rir = set.rir,
                completed = set.completed,
                isWarmup = set.isWarmup,
                performedSideCount = set.performedSideCount,
                note = set.note,
            ),
        )
    }

    override suspend fun addSet(sessionExerciseId: Long) {
        val exercise = sessionDao.getSessionExercise(sessionExerciseId) ?: return
        val nextIndex = sessionDao.getMaxSetIndex(sessionExerciseId) + 1
        sessionDao.insertSessionSets(
            listOf(
                SessionSetEntity(
                    sessionExerciseId = sessionExerciseId,
                    setIndex = nextIndex,
                    targetRepsText = exercise.prescribedRepText,
                    externalLoadKg = null,
                    bodyweightKgSnapshot = null,
                    actualReps = null,
                    actualDurationSeconds = null,
                    rpe = null,
                    rir = null,
                    completed = false,
                    isWarmup = false,
                    performedSideCount = if (exercise.limbMode == com.codex.weightliftingtracker.domain.model.LimbMode.PER_SIDE) 2 else 1,
                    note = null,
                ),
            ),
        )
    }

    override suspend fun removeSet(setId: Long) {
        val existing = sessionDao.getSessionSet(setId) ?: return
        sessionDao.deleteSessionSet(setId)
        val remaining = sessionDao.getSetsForExercise(existing.sessionExerciseId)
        remaining.forEachIndexed { index, set ->
            if (set.setIndex != index + 1) {
                sessionDao.updateSessionSet(set.copy(setIndex = index + 1))
            }
        }
    }

    override suspend fun copyLastSet(sessionExerciseId: Long) {
        val sets = sessionDao.getSetsForExercise(sessionExerciseId)
        val last = sets.lastOrNull()
        if (last == null) {
            addSet(sessionExerciseId)
            return
        }
        sessionDao.insertSessionSets(
            listOf(
                last.copy(
                    id = 0,
                    setIndex = last.setIndex + 1,
                    completed = false,
                ),
            ),
        )
    }

    override suspend fun finishSession(sessionId: Long) {
        val session = sessionDao.getSession(sessionId) ?: return
        val completedAt = System.currentTimeMillis()
        val durationSeconds = (completedAt - session.startedAt) / 1000L
        sessionDao.finishSession(
            sessionId = sessionId,
            status = WorkoutStatus.COMPLETED,
            completedAt = completedAt,
            durationSeconds = durationSeconds,
        )
    }

    private suspend fun buildSession(
        header: WorkoutSessionEntity,
        rows: List<com.codex.weightliftingtracker.data.local.model.SessionExerciseFlatRow>,
    ): ActiveSession {
        val grouped = rows.groupBy { it.sessionExerciseId }
        val exercises = grouped.values
            .sortedBy { it.first().sortOrder }
            .map { group ->
                val first = group.first()
                val previous = sessionDao.findMostRecentCompletedExercise(first.exerciseId)?.let { previousRow ->
                    val previousSets = sessionDao.getPreviousSessionSets(previousRow.sessionExerciseId)
                        .map {
                            PreviousPerformanceSet(
                                externalLoadKg = it.externalLoadKg,
                                equipmentBaseWeightKg = previousRow.equipmentBaseWeightKg,
                                bodyweightKgSnapshot = it.bodyweightKgSnapshot,
                                reps = it.actualReps,
                            )
                        }
                    PreviousPerformance(
                        completedAt = previousRow.completedAt,
                        sets = previousSets,
                    )
                }
                val historicalMetrics = sessionDao.getExerciseMetrics(first.exerciseId)
                val lastLoggedWeightKg = previous?.sets
                    ?.mapNotNull {
                        trackedWeightKg(
                            trackingType = first.trackingType,
                            externalLoadKg = it.externalLoadKg,
                            equipmentBaseWeightKg = it.equipmentBaseWeightKg,
                            bodyweightKgSnapshot = it.bodyweightKgSnapshot,
                        )
                    }
                    ?.lastOrNull()
                val maxLoggedWeightKg = historicalMetrics
                    .mapNotNull {
                        trackedWeightKg(
                            trackingType = it.trackingType,
                            externalLoadKg = it.externalLoadKg,
                            equipmentBaseWeightKg = it.equipmentBaseWeightKg,
                            bodyweightKgSnapshot = it.bodyweightKgSnapshot,
                        )
                    }
                    .maxOrNull()
                ActiveSessionExercise(
                    id = first.sessionExerciseId,
                    exerciseId = first.exerciseId,
                    exerciseName = first.exerciseName,
                    equipmentName = first.equipmentName,
                    equipmentBaseWeightKg = first.equipmentBaseWeightKg,
                    trackingType = first.trackingType,
                    limbMode = first.limbMode,
                    sortOrder = first.sortOrder,
                    prescribedSets = first.prescribedSets,
                    prescribedRepText = first.prescribedRepText,
                    notes = first.sessionExerciseNotes,
                    previousPerformance = previous,
                    lastLoggedWeightKg = lastLoggedWeightKg,
                    maxLoggedWeightKg = maxLoggedWeightKg,
                    sets = group.filter { it.sessionSetId != null }.map { row ->
                        ActiveSessionSet(
                            id = row.sessionSetId ?: 0,
                            setIndex = row.setIndex ?: 0,
                            targetRepsText = row.targetRepsText,
                            externalLoadKg = row.externalLoadKg,
                            bodyweightKgSnapshot = row.bodyweightKgSnapshot,
                            actualReps = row.actualReps,
                            actualDurationSeconds = row.actualDurationSeconds,
                            rpe = row.rpe,
                            rir = row.rir,
                            completed = row.completed ?: false,
                            isWarmup = row.isWarmup ?: false,
                            performedSideCount = row.performedSideCount ?: 1,
                            note = row.setNote,
                        )
                    },
                )
            }
        return ActiveSession(
            id = header.id,
            workoutName = header.workoutName,
            focusName = header.focusName,
            startedAt = header.startedAt,
            notes = header.notes,
            plannedExerciseCount = if (header.status == WorkoutStatus.ACTIVE && header.workoutTemplateId != null) {
                templateDao.getTemplateExercises(header.workoutTemplateId).size
            } else {
                exercises.size
            },
            exercises = exercises,
        )
    }
}

class HistoryRepositoryImpl(
    private val sessionDao: SessionDao,
    private val settingsRepository: SettingsRepository,
) : HistoryRepository {
    override fun observeHistory(): Flow<List<HistorySession>> =
        combine(
            sessionDao.observeCompletedHistorySessions(),
            sessionDao.observeCompletedHistoryExerciseNames(),
            sessionDao.observeSessionMetrics(null),
            settingsRepository.settings,
        ) { sessions, exerciseNames, metrics, settings ->
            val namesBySession = exerciseNames.groupBy { it.sessionId }
            val metricsBySession = metrics.groupBy { it.sessionId }
            sessions.map { session ->
                val sessionMetrics = metricsBySession[session.id].orEmpty()
                HistorySession(
                    id = session.id,
                    templateId = session.workoutTemplateId,
                    workoutName = session.workoutName,
                    focusName = session.focusName,
                    completedAt = session.completedAt,
                    durationSeconds = session.durationSeconds,
                    exerciseNames = namesBySession[session.id].orEmpty().map { it.exerciseName }.distinct(),
                    totalSets = sessionMetrics.size,
                    totalVolumeKg = sessionMetrics.sumOf {
                        calculateVolumeKg(
                            trackingType = it.trackingType,
                            externalLoadKg = it.externalLoadKg,
                            equipmentBaseWeightKg = it.equipmentBaseWeightKg,
                            bodyweightKgSnapshot = it.bodyweightKgSnapshot,
                            reps = it.actualReps,
                            performedSideCount = it.performedSideCount,
                            includeBodyweight = settings.includeBodyweightInVolume,
                        )
                    },
                )
            }
        }
}

class AnalyticsRepositoryImpl(
    private val sessionDao: SessionDao,
    private val libraryDao: LibraryDao,
    private val settingsRepository: SettingsRepository,
) : AnalyticsRepository {
    override fun observeDashboard(range: AnalyticsRange): Flow<AnalyticsSnapshot> {
        val start = rangeStart(range)
        return combine(
            sessionDao.observeSessionMetrics(start),
            settingsRepository.settings,
        ) { metrics, settings ->
            val groupedBySession = metrics.groupBy { it.sessionId }
            val totalVolume = metrics.sumOf {
                calculateVolumeKg(
                    trackingType = it.trackingType,
                    externalLoadKg = it.externalLoadKg,
                    equipmentBaseWeightKg = it.equipmentBaseWeightKg,
                    bodyweightKgSnapshot = it.bodyweightKgSnapshot,
                    reps = it.actualReps,
                    performedSideCount = it.performedSideCount,
                    includeBodyweight = settings.includeBodyweightInVolume,
                )
            }
            val topLift = metrics
                .groupBy { it.exerciseId to it.exerciseName }
                .maxByOrNull { (_, rows) ->
                    rows.sumOf { row ->
                        calculateVolumeKg(
                            trackingType = row.trackingType,
                            externalLoadKg = row.externalLoadKg,
                            equipmentBaseWeightKg = row.equipmentBaseWeightKg,
                            bodyweightKgSnapshot = row.bodyweightKgSnapshot,
                            reps = row.actualReps,
                            performedSideCount = row.performedSideCount,
                            includeBodyweight = settings.includeBodyweightInVolume,
                        )
                    }
                }
            val topLiftId = topLift?.key?.first
            AnalyticsSnapshot(
                workoutCount = groupedBySession.keys.size,
                totalVolumeKg = totalVolume,
                currentStreak = currentTrainingStreak(metrics.map { it.completedAt }),
                topLiftName = topLift?.key?.second,
                workoutCountTrend = workoutCountTrend(metrics),
                weeklyVolumeTrend = weeklyVolumeTrend(metrics, settings.includeBodyweightInVolume),
                estimatedOneRepMaxTrend = topLiftId?.let { estimatedOneRepTrendForExercise(metrics, it) }.orEmpty(),
                bestSetTrend = topLiftId?.let { bestSetTrendForExercise(metrics, it) }.orEmpty(),
            )
        }
    }

    override fun observeExerciseInsight(exerciseId: Long): Flow<ExerciseInsight?> =
        combine(
            flow { emit(libraryDao.getExerciseRowById(exerciseId)?.toDomain()) },
            sessionDao.observeExerciseMetrics(exerciseId),
            settingsRepository.settings,
        ) { exercise, metrics, settings ->
            exercise ?: return@combine null
            val history = metrics.map { row ->
                ExerciseHistoryEntry(
                    sessionId = row.sessionId,
                    completedAt = row.completedAt,
                    exerciseName = row.exerciseName,
                    externalLoadKg = row.externalLoadKg,
                    equipmentBaseWeightKg = row.equipmentBaseWeightKg,
                    bodyweightKgSnapshot = row.bodyweightKgSnapshot,
                    actualReps = row.actualReps,
                    actualDurationSeconds = null,
                    performedSideCount = row.performedSideCount,
                    volumeKg = calculateVolumeKg(
                        trackingType = row.trackingType,
                        externalLoadKg = row.externalLoadKg,
                        equipmentBaseWeightKg = row.equipmentBaseWeightKg,
                        bodyweightKgSnapshot = row.bodyweightKgSnapshot,
                        reps = row.actualReps,
                        performedSideCount = row.performedSideCount,
                        includeBodyweight = settings.includeBodyweightInVolume,
                    ),
                    estimatedOneRepMaxKg = estimatedOneRepMaxKg(
                        trackingType = row.trackingType,
                        externalLoadKg = row.externalLoadKg,
                        equipmentBaseWeightKg = row.equipmentBaseWeightKg,
                        bodyweightKgSnapshot = row.bodyweightKgSnapshot,
                        reps = row.actualReps,
                    ),
                    note = null,
                )
            }
            ExerciseInsight(
                exercise = exercise,
                history = history,
            )
        }
}

class ExportRepositoryImpl(
    private val context: Context,
    private val templateDao: TemplateDao,
    private val libraryDao: LibraryDao,
    private val sessionDao: SessionDao,
    private val settingsRepository: SettingsRepository,
) : ExportRepository {
    override suspend fun exportJson(): ExportResult {
        val json = JSONObject().apply {
            put(
                "settings",
                JSONObject().apply {
                    val settings = settingsRepository.settings.first()
                    put("unitPreference", settings.unitPreference.name)
                    put("defaultBarWeightKg", settings.defaultBarWeightKg)
                    put("plateIncrementKg", settings.plateIncrementKg)
                    put("includeBodyweightInVolume", settings.includeBodyweightInVolume)
                },
            )
            put("equipment", JSONArray().apply {
                libraryDao.getEquipment().forEach { equipment ->
                    put(
                        JSONObject().apply {
                            put("id", equipment.id)
                            put("name", equipment.name)
                            put("normalizedName", equipment.normalizedName)
                            put("baseWeightKg", equipment.baseWeightKg)
                            put("isArchived", equipment.isArchived)
                        },
                    )
                }
            })
            put("exercises", JSONArray().apply {
                libraryDao.getExerciseRows(includeArchived = true).forEach { exercise ->
                    put(
                        JSONObject().apply {
                            put("id", exercise.id)
                            put("name", exercise.name)
                            put("equipmentId", exercise.equipmentId)
                            put("equipmentName", exercise.equipmentName)
                            put("equipmentBaseWeightKg", exercise.equipmentBaseWeightKg)
                            put("category", exercise.category)
                            put("isBodyweight", exercise.isBodyweight)
                            put("isUnilateral", exercise.isUnilateral)
                            put("trackingType", exercise.trackingType.name)
                            put("limbMode", exercise.limbMode.name)
                            put("isArchived", exercise.isArchived)
                        },
                    )
                }
            })
            put("templates", JSONArray().apply {
                templateDao.getAllTemplates().forEach { template ->
                    put(
                        JSONObject().apply {
                            put("id", template.id)
                            put("name", template.name)
                            put("dayCode", template.dayCode)
                            put("focusName", template.focusName)
                            put("sortOrder", template.sortOrder)
                            put("isActive", template.isActive)
                            put("isArchived", template.isArchived)
                        },
                    )
                }
            })
            put("templateExercises", JSONArray().apply {
                templateDao.getAllTemplateExercises().forEach { exercise ->
                    put(
                        JSONObject().apply {
                            put("id", exercise.id)
                            put("workoutTemplateId", exercise.workoutTemplateId)
                            put("exerciseId", exercise.exerciseId)
                            put("sortOrder", exercise.sortOrder)
                            put("prescribedSets", exercise.prescribedSets)
                            put("prescribedRepText", exercise.prescribedRepText)
                            put("defaultWeightKg", exercise.defaultWeightKg)
                            put("notes", exercise.notes)
                        },
                    )
                }
            })
            put("sessions", JSONArray().apply {
                sessionDao.getAllSessions().forEach { session ->
                    put(
                        JSONObject().apply {
                            put("id", session.id)
                            put("workoutTemplateId", session.workoutTemplateId)
                            put("workoutName", session.workoutName)
                            put("focusName", session.focusName)
                            put("status", session.status.name)
                            put("startedAt", session.startedAt)
                            put("completedAt", session.completedAt)
                            put("durationSeconds", session.durationSeconds)
                            put("notes", session.notes)
                        },
                    )
                }
            })
            put("sessionExercises", JSONArray().apply {
                sessionDao.getAllSessionExercises().forEach { exercise ->
                    put(
                        JSONObject().apply {
                            put("id", exercise.id)
                            put("workoutSessionId", exercise.workoutSessionId)
                            put("exerciseId", exercise.exerciseId)
                            put("exerciseName", exercise.exerciseName)
                            put("equipmentName", exercise.equipmentName)
                            put("equipmentBaseWeightKg", exercise.equipmentBaseWeightKg)
                            put("trackingType", exercise.trackingType.name)
                            put("limbMode", exercise.limbMode.name)
                            put("sortOrder", exercise.sortOrder)
                            put("prescribedSets", exercise.prescribedSets)
                            put("prescribedRepText", exercise.prescribedRepText)
                            put("notes", exercise.notes)
                        },
                    )
                }
            })
            put("sessionSets", JSONArray().apply {
                sessionDao.getAllSessionSets().forEach { set ->
                    put(
                        JSONObject().apply {
                            put("id", set.id)
                            put("sessionExerciseId", set.sessionExerciseId)
                            put("setIndex", set.setIndex)
                            put("targetRepsText", set.targetRepsText)
                            put("externalLoadKg", set.externalLoadKg)
                            put("bodyweightKgSnapshot", set.bodyweightKgSnapshot)
                            put("actualReps", set.actualReps)
                            put("actualDurationSeconds", set.actualDurationSeconds)
                            put("rpe", set.rpe)
                            put("rir", set.rir)
                            put("completed", set.completed)
                            put("isWarmup", set.isWarmup)
                            put("performedSideCount", set.performedSideCount)
                            put("note", set.note)
                        },
                    )
                }
            })
        }
        val file = exportFile("json")
        file.writeText(json.toString(2))
        return ExportResult(format = "JSON", path = file.absolutePath)
    }

    override suspend fun exportCsv(): ExportResult {
        val header = "session_id,completed_at,workout_name,focus_name,exercise_name,set_index,external_load_kg,bodyweight_kg,reps,duration_seconds,rpe,rir,completed\n"
        val builder = StringBuilder(header)
        sessionDao.getAllSessionSets().forEachIndexed { index, set ->
            val sessionExercise = sessionDao.getSessionExercise(set.sessionExerciseId)
            val session = sessionExercise?.let { sessionDao.getSession(it.workoutSessionId) }
            if (index > 0) builder.append('\n')
            builder.append(
                listOf(
                    session?.id.orEmptyCsv(),
                    session?.completedAt.orEmptyCsv(),
                    session?.workoutName.orEmptyCsv(),
                    session?.focusName.orEmptyCsv(),
                    sessionExercise?.exerciseName.orEmptyCsv(),
                    set.setIndex.toString(),
                    set.externalLoadKg.orEmptyCsv(),
                    set.bodyweightKgSnapshot.orEmptyCsv(),
                    set.actualReps.orEmptyCsv(),
                    set.actualDurationSeconds.orEmptyCsv(),
                    set.rpe.orEmptyCsv(),
                    set.rir.orEmptyCsv(),
                    set.completed.toString(),
                ).joinToString(","),
            )
        }
        val file = exportFile("csv")
        file.writeText(builder.toString())
        return ExportResult(format = "CSV", path = file.absolutePath)
    }

    private fun exportFile(extension: String): File {
        val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
        val timestamp = exportFormatter.format(Instant.now().atZone(exportZone))
        return File(exportDir, "weightlifting_tracker_$timestamp.$extension")
    }
}

private fun WorkoutTemplateEntity.toDomain(exercises: List<TemplateExerciseItem>) = TemplateDetail(
    id = id,
    name = name,
    dayCode = dayCode,
    focusName = focusName,
    sortOrder = sortOrder,
    isActive = isActive,
    exercises = exercises,
)

private fun com.codex.weightliftingtracker.data.local.model.TemplateExerciseRow.toDomain() = TemplateExerciseItem(
    templateExerciseId = templateExerciseId,
    exerciseId = exerciseId,
    exerciseName = exerciseName,
    equipmentName = equipmentName,
    equipmentBaseWeightKg = equipmentBaseWeightKg,
    trackingType = trackingType,
    limbMode = limbMode,
    sortOrder = sortOrder,
    prescribedSets = prescribedSets,
    prescribedRepText = prescribedRepText,
    prescribedMinReps = prescribedMinReps,
    prescribedMaxReps = prescribedMaxReps,
    defaultWeightKg = defaultWeightKg,
    notes = notes,
)

private fun com.codex.weightliftingtracker.data.local.model.ExerciseRow.toDomain() = ExerciseItem(
    id = id,
    name = name,
    equipmentId = equipmentId,
    equipmentName = equipmentName,
    equipmentBaseWeightKg = equipmentBaseWeightKg,
    category = category,
    isBodyweight = isBodyweight,
    isUnilateral = isUnilateral,
    trackingType = trackingType,
    limbMode = limbMode,
    isArchived = isArchived,
)

private fun Any?.orEmptyCsv(): String = when (this) {
    null -> ""
    is String -> "\"${replace("\"", "\"\"")}\""
    else -> toString()
}

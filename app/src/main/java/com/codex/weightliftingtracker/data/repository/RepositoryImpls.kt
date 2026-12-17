package com.codex.weightliftingtracker.data.repository

import androidx.room.withTransaction
import com.codex.weightliftingtracker.domain.model.LiftProgress
import com.codex.weightliftingtracker.domain.model.elapsedMillis
import com.codex.weightliftingtracker.domain.model.canReceive
import com.codex.weightliftingtracker.analytics.calculateVolumeKg
import com.codex.weightliftingtracker.analytics.currentTrainingStreak
import com.codex.weightliftingtracker.analytics.estimatedOneRepMaxKg
import com.codex.weightliftingtracker.analytics.normalizeName
import com.codex.weightliftingtracker.analytics.pastBests
import com.codex.weightliftingtracker.analytics.liftProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import com.codex.weightliftingtracker.analytics.sessionTrend
import com.codex.weightliftingtracker.analytics.rangeStart
import com.codex.weightliftingtracker.analytics.trackedWeightKg
import com.codex.weightliftingtracker.analytics.totalExternalWeightKg
import com.codex.weightliftingtracker.analytics.weeklyVolumeTrend
import com.codex.weightliftingtracker.analytics.workoutCountTrend
import com.codex.weightliftingtracker.data.local.dao.LibraryDao
import com.codex.weightliftingtracker.data.local.dao.SessionDao
import com.codex.weightliftingtracker.data.local.dao.TemplateDao
import com.codex.weightliftingtracker.data.local.model.SessionMetricRow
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
import com.codex.weightliftingtracker.export.putLibrary
import org.json.JSONArray
import org.json.JSONObject

class TemplateRepositoryImpl(
    private val database: TrackerDatabase,
) : TemplateRepository {
    private val templateDao = database.templateDao()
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
                    isArchived = it.isArchived,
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

    override suspend fun saveTemplate(draft: TemplateDraft): Long = database.withTransaction {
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
        templateId
    }

    override suspend fun duplicateTemplate(templateId: Long): Long {
        val detail = getTemplateDetail(templateId) ?: error("Template $templateId missing")
        return saveTemplate(
            TemplateDraft(
                name = "${detail.name} Copy",
                dayCode = detail.dayCode,
                focusName = detail.focusName,
                sortOrder = 0,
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

    override suspend fun deleteTemplate(templateId: Long) = database.withTransaction {
        templateDao.unlinkSessions(templateId)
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
private fun SessionSetEntity.toActiveSet() = ActiveSessionSet(
    id, setIndex, targetRepsText, externalLoadKg, bodyweightKgSnapshot, actualReps, actualDurationSeconds,
    rpe, rir, completed, isWarmup, performedSideCount, note,
)

class SessionRepositoryImpl(
    private val database: TrackerDatabase,
    private val libraryDao: LibraryDao,
    private val templateDao: TemplateDao,
    private val sessionDao: SessionDao,
) : SessionRepository {
    override fun observeActiveSession(): Flow<ActiveSession?> =
        sessionDao.observeActiveSession().flatMapLatest { header ->
            if (header == null) flowOf(null) else observeSession(header.id)
        }

    override fun observeSession(sessionId: Long): Flow<ActiveSession?> = flow {
        // Past workouts are immutable. Only fetch history for newly added lifts during logging.
        val history = mutableMapOf<Long, List<SessionMetricRow>>()
        combine(sessionDao.observeSession(sessionId), sessionDao.observeSessionFlatRows(sessionId)) { header, rows ->
            header ?: return@combine null
            if (header.status != WorkoutStatus.ABANDONED) {
                val missing = rows.map { it.exerciseId }.distinct().filterNot { it in history }
                if (missing.isNotEmpty()) {
                    val metrics = sessionDao.getExerciseMetrics(missing, header.completedAt, header.id).groupBy { it.exerciseId }
                    missing.forEach { history[it] = metrics[it].orEmpty() }
                }
            }
            buildSession(header, rows, history)
        }.collect { emit(it) }
    }

    override suspend fun startSessionFromTemplate(templateId: Long): Long =
        database.withTransaction {
            sessionDao.getActiveSession()?.let { return@withTransaction it.id }
            val template = templateDao.getTemplate(templateId) ?: error("Template no longer available")
            val exercises = templateDao.getTemplateExercises(templateId)
            require(exercises.isNotEmpty()) { "Add an exercise before starting a workout." }
            val now = System.currentTimeMillis()
            val latestBodyweight = sessionDao.getLatestBodyMetric()?.bodyweightKg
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
                    plannedExerciseCount = exercises.size,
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

    override suspend fun startQuickWorkout(exerciseIds: List<Long>): Long = database.withTransaction {
        sessionDao.getActiveSession()?.let { return@withTransaction it.id }
        require(exerciseIds.isNotEmpty())
        val id = sessionDao.insertSession(
            WorkoutSessionEntity(
                workoutTemplateId = null, workoutName = "Quick workout", focusName = "",
                templateSortOrder = null, status = WorkoutStatus.ACTIVE, startedAt = System.currentTimeMillis(),
                completedAt = null, notes = null, durationSeconds = null, plannedExerciseCount = exerciseIds.size,
            ),
        )
        addExercises(id, exerciseIds)
        id
    }

    override suspend fun addExercises(sessionId: Long, exerciseIds: List<Long>): Long? = database.withTransaction {
        if (sessionDao.getSession(sessionId)?.status != WorkoutStatus.ACTIVE) return@withTransaction null
        val first = sessionDao.getMaxExerciseSortOrder(sessionId) + 1
        exerciseIds.mapIndexed { offset, exerciseId -> appendExercise(sessionId, exerciseId, first + offset) }.firstOrNull()
    }

    private suspend fun appendExercise(sessionId: Long, exerciseId: Long, position: Int): Long {
        val exercise = requireNotNull(libraryDao.getExerciseRowById(exerciseId))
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
                    sortOrder = position,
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
        return sessionExerciseId
    }

    override suspend fun setSkipped(id: Long, skipped: Boolean) = database.withTransaction {
        val exercise = sessionDao.getActiveExercise(id) ?: return@withTransaction
        sessionDao.updateSessionExercise(exercise.copy(skipped = skipped))
    }

    override suspend fun setClock(sessionId: Long, running: Boolean, now: Long) = database.withTransaction {
        val current = sessionDao.getSession(sessionId) ?: return@withTransaction
        val elapsed = elapsedMillis(current.activeMillis, current.timerStartedAt, now)
        sessionDao.setClock(sessionId, elapsed, now.takeIf { running })
    }

    override suspend fun updateSessionNotes(sessionId: Long, notes: String?) {
        sessionDao.setNotes(sessionId, notes?.takeIf { it.isNotBlank() })
    }

    override suspend fun updateExerciseNotes(sessionExerciseId: Long, notes: String?) = database.withTransaction {
        val existing = sessionDao.getActiveExercise(sessionExerciseId) ?: return@withTransaction
        sessionDao.updateSessionExercise(existing.copy(notes = notes?.takeIf { it.isNotBlank() }))
    }

    override suspend fun updateSet(set: ActiveSessionSet) = database.withTransaction {
        val existing = sessionDao.getActiveSet(set.id) ?: return@withTransaction
        if (!existing.completed && set.completed) {
            val lift = sessionDao.getActiveExercise(existing.sessionExerciseId) ?: return@withTransaction
            if (lift.skipped) sessionDao.updateSessionExercise(lift.copy(skipped = false))
            val header = sessionDao.getSession(lift.workoutSessionId)
            if (header?.timerStartedAt != null) setClock(header.id, running = true)
        }
        sessionDao.updateSessionSet(
            existing.copy(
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

    override suspend fun addSet(sessionExerciseId: Long): Unit = database.withTransaction {
        val exercise = sessionDao.getActiveExercise(sessionExerciseId) ?: return@withTransaction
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

    override suspend fun removeSet(setId: Long) = database.withTransaction {
        val existing = sessionDao.getActiveSet(setId) ?: return@withTransaction
        sessionDao.deleteSessionSet(setId)
        val remaining = sessionDao.getSetsForExercise(existing.sessionExerciseId)
        remaining.forEachIndexed { index, set ->
            if (set.setIndex != index + 1) {
                sessionDao.updateSessionSet(set.copy(setIndex = index + 1))
            }
        }
    }

    override suspend fun copyLastSet(sessionExerciseId: Long): Long? = database.withTransaction {
        sessionDao.getActiveExercise(sessionExerciseId) ?: return@withTransaction null
        val sets = sessionDao.getSetsForExercise(sessionExerciseId)
        val source = sets.lastOrNull { it.completed && !it.isWarmup } ?: return@withTransaction null
        val performance = source.toActiveSet()
        val target = sets.firstOrNull { it.toActiveSet().canReceive(performance) }
        val copy = source.copy(
            targetRepsText = target?.targetRepsText ?: source.targetRepsText,
            id = target?.id ?: 0,
            setIndex = target?.setIndex ?: (sets.last().setIndex + 1),
            completed = false, rpe = null, rir = null, note = null,
        )
        if (target == null) sessionDao.insertSessionSets(listOf(copy)).single()
        else {
            sessionDao.updateSessionSet(copy)
            target.id
        }
    }

    override suspend fun abandonSession(sessionId: Long) = sessionDao.abandonSession(sessionId)

    override suspend fun finishSession(sessionId: Long) = database.withTransaction {
        val session = sessionDao.getSession(sessionId) ?: return@withTransaction
        val completedAt = System.currentTimeMillis()
        val elapsed = elapsedMillis(session.activeMillis, session.timerStartedAt, completedAt)
        sessionDao.setClock(sessionId, elapsed, null)
        val durationSeconds = elapsed / 1000L
        sessionDao.finishSession(
            sessionId = sessionId,
            status = WorkoutStatus.COMPLETED,
            completedAt = completedAt,
            durationSeconds = durationSeconds,
        )
    }

    private fun buildSession(
        header: WorkoutSessionEntity,
        rows: List<com.codex.weightliftingtracker.data.local.model.SessionExerciseFlatRow>,
        history: Map<Long, List<SessionMetricRow>>,
    ): ActiveSession {
        val grouped = rows.groupBy { it.sessionExerciseId }
        val exercises = grouped.values
            .sortedBy { it.first().sortOrder }
            .map { group ->
                val first = group.first()
                val metrics = history[first.exerciseId].orEmpty().filter {
                    it.trackingType == first.trackingType && it.limbMode == first.limbMode
                }
                val previous = metrics.lastOrNull()?.let { last ->
                    PreviousPerformance(
                        completedAt = last.completedAt,
                        sets = metrics.filter { it.sessionId == last.sessionId }.map {
                            PreviousPerformanceSet(
                                it.setIndex, it.equipmentName, it.limbMode,
                                it.externalLoadKg, it.equipmentBaseWeightKg, it.bodyweightKgSnapshot,
                                it.actualReps, it.actualDurationSeconds, it.trackingType,
                            )
                        },
                    )
                }
                val weights = metrics.mapNotNull {
                    trackedWeightKg(it.trackingType, it.externalLoadKg, it.equipmentBaseWeightKg, it.bodyweightKgSnapshot)
                }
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
                    lastLoggedWeightKg = weights.lastOrNull(),
                    maxLoggedWeightKg = weights.maxOrNull(),
                    pastBests = pastBests(metrics),
                    skipped = first.skipped,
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
            templateId = header.workoutTemplateId,
            timerStartedAt = header.timerStartedAt,
            activeMillis = header.activeMillis,
            durationSeconds = header.durationSeconds,
            notes = header.notes,
            // Pre-v3 sessions have no reliable record of which exercises were added later.
            plannedExerciseCount = header.plannedExerciseCount ?: exercises.size,
            status = header.status,
            completedAt = header.completedAt,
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
            sessionDao.observeSessionMetrics(null),
            settingsRepository.settings,
        ) { sessions, metrics, settings ->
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
                    exerciseNames = sessionMetrics.map { it.exerciseName }.distinct(),
                    equipmentNames = sessionMetrics.mapNotNull { it.equipmentName }.distinct(),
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
            sessionDao.observeSessionMetrics(null),
            settingsRepository.settings,
        ) { history, settings ->
            val metrics = if (start == null) history else history.filter { it.completedAt >= start }
            val progress = history.groupBy { it.exerciseId }.values
                .mapNotNull { liftProgress(it, start) }
                .sortedWith(compareByDescending<LiftProgress> { it.completedAt }
                    .thenByDescending { it.latestIsRecord })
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
                .groupBy { it.exerciseId }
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
            val topLiftId = topLift?.key
            AnalyticsSnapshot(
                progress = progress,
                workoutCount = groupedBySession.keys.size,
                totalVolumeKg = totalVolume,
                currentStreak = currentTrainingStreak(metrics.map { it.completedAt }),
                topLiftName = topLift?.value?.last()?.exerciseName,
                workoutCountTrend = workoutCountTrend(metrics),
                weeklyVolumeTrend = weeklyVolumeTrend(metrics, settings.includeBodyweightInVolume),
                topLift = progress.firstOrNull { it.exerciseId == topLiftId },
            )
        }.flowOn(Dispatchers.Default)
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
                    setId = row.setId,
                    trackingType = row.trackingType,
                    sessionId = row.sessionId,
                    completedAt = row.completedAt,
                    exerciseName = row.exerciseName,
                    externalLoadKg = row.externalLoadKg,
                    equipmentBaseWeightKg = row.equipmentBaseWeightKg,
                    bodyweightKgSnapshot = row.bodyweightKgSnapshot,
                    actualReps = row.actualReps,
                    actualDurationSeconds = row.actualDurationSeconds,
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
                    estimatedOneRepMaxKg = if (row.isWarmup) null else estimatedOneRepMaxKg(
                        trackingType = row.trackingType,
                        externalLoadKg = row.externalLoadKg,
                        equipmentBaseWeightKg = row.equipmentBaseWeightKg,
                        bodyweightKgSnapshot = row.bodyweightKgSnapshot,
                        reps = row.actualReps,
                    ),
                    note = row.note,
                )
            }
            val volumes = history.associate { it.setId to it.volumeKg }
            ExerciseInsight(
                progress = liftProgress(metrics),
                exercise = exercise,
                history = history,
                volumes = sessionTrend(metrics) { rows -> rows.sumOf { volumes.getValue(it.setId) } },
            )
        }.flowOn(Dispatchers.Default)
}

class ExportRepositoryImpl(
    private val templateDao: TemplateDao,
    private val libraryDao: LibraryDao,
    private val sessionDao: SessionDao,
    private val settingsRepository: SettingsRepository,
) : ExportRepository {
    override suspend fun exportJson(): String {
        val json = JSONObject().apply {
            put("formatVersion", 1)
            put("bodyMetrics", JSONArray().apply {
                sessionDao.getAllBodyMetrics().forEach { metric ->
                    put(JSONObject().apply {
                        put("id", metric.id)
                        put("recordedAt", metric.recordedAt)
                        put("bodyweightKg", metric.bodyweightKg)
                        put("note", metric.note)
                    })
                }
            })
            put(
                "settings",
                JSONObject().apply {
                    val settings = settingsRepository.settings.first()
                    put("unitPreference", settings.unitPreference.name)
                    put("defaultBarWeightKg", settings.defaultBarWeightKg)
                    put("plateIncrementKg", settings.plateIncrementKg)
                    put("includeBodyweightInVolume", settings.includeBodyweightInVolume)
                    put("restSeconds", settings.restSeconds)
                    put("oneExercise", settings.oneExercise)
                    put("showEffort", settings.showEffort)
                    put("prepareNext", settings.prepareNext)
                    put("autoAdvance", settings.autoAdvance)
                },
            )
            putLibrary(libraryDao)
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
                            put("prescribedMinReps", exercise.prescribedMinReps)
                            put("prescribedMaxReps", exercise.prescribedMaxReps)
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
                            put("plannedExerciseCount", session.plannedExerciseCount)
                            put("templateSortOrder", session.templateSortOrder)
                            put("startedAt", session.startedAt)
                            put("completedAt", session.completedAt)
                            put("durationSeconds", session.durationSeconds)
                            put("activeMillis", session.activeMillis)
                            put("timerStartedAt", session.timerStartedAt)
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
                            put("skipped", exercise.skipped)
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
        return json.toString(2)
    }

    override suspend fun exportCsv(): String {
        val sessions = sessionDao.getAllSessions().filter { it.status == WorkoutStatus.COMPLETED }.associateBy { it.id }
        val lifts = sessionDao.getAllSessionExercises().associateBy { it.id }
        return buildString {
            appendLine("session_id,completed_at,workout_name,focus_name,exercise_name,set_index,external_load_kg,bodyweight_kg,reps,duration_seconds,rpe,rir,completed,equipment,base_kg,total_kg,sides,set_note,exercise_notes,workout_notes")
            sessionDao.getAllSessionSets().forEach { set ->
                if (!set.completed) return@forEach
                val lift = lifts[set.sessionExerciseId] ?: return@forEach
                val session = sessions[lift.workoutSessionId] ?: return@forEach
                val total = trackedWeightKg(lift.trackingType, set.externalLoadKg, lift.equipmentBaseWeightKg, set.bodyweightKgSnapshot)
                appendLine(listOf(
                    session.id, session.completedAt, session.workoutName, session.focusName,
                    lift.exerciseName, set.setIndex, set.externalLoadKg, set.bodyweightKgSnapshot,
                    set.actualReps, set.actualDurationSeconds, set.rpe, set.rir, set.completed,
                    lift.equipmentName, lift.equipmentBaseWeightKg, total, set.performedSideCount,
                    set.note, lift.notes, session.notes,
                ).joinToString(",") { it.orEmptyCsv() })
            }
        }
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

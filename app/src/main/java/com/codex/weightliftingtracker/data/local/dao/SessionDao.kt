package com.codex.weightliftingtracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.codex.weightliftingtracker.data.local.entity.BodyMetricEntity
import com.codex.weightliftingtracker.data.local.entity.SessionExerciseEntity
import com.codex.weightliftingtracker.data.local.entity.SessionSetEntity
import com.codex.weightliftingtracker.data.local.entity.WorkoutSessionEntity
import com.codex.weightliftingtracker.data.local.model.HistorySessionRow
import com.codex.weightliftingtracker.data.local.model.SessionExerciseFlatRow
import com.codex.weightliftingtracker.data.local.model.SessionMetricRow
import com.codex.weightliftingtracker.domain.model.WorkoutStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Query("SELECT * FROM workout_sessions WHERE status = 'ACTIVE' ORDER BY startedAt DESC, id DESC LIMIT 1")
    fun observeActiveSession(): Flow<WorkoutSessionEntity?>

    @Query("SELECT * FROM workout_sessions WHERE status = 'ACTIVE' ORDER BY startedAt DESC, id DESC LIMIT 1")
    suspend fun getActiveSession(): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSession(sessionId: Long): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_sessions WHERE id = :sessionId LIMIT 1")
    fun observeSession(sessionId: Long): Flow<WorkoutSessionEntity?>

    @Query(
        """
        SELECT
            ws.id AS sessionId,
            ws.workoutName,
            ws.focusName,
            ws.startedAt,
            ws.notes,
            se.id AS sessionExerciseId,
            se.exerciseId,
            se.exerciseName,
            se.equipmentName,
            se.equipmentBaseWeightKg,
            se.trackingType,
            se.limbMode,
            se.sortOrder,
            se.prescribedSets,
            se.prescribedRepText,
            se.notes AS sessionExerciseNotes,
            se.skipped,
            ss.id AS sessionSetId,
            ss.setIndex,
            ss.targetRepsText,
            ss.externalLoadKg,
            ss.bodyweightKgSnapshot,
            ss.actualReps,
            ss.actualDurationSeconds,
            ss.rpe,
            ss.rir,
            ss.completed,
            ss.isWarmup,
            ss.performedSideCount,
            ss.note AS setNote
        FROM workout_sessions ws
        INNER JOIN session_exercises se ON ws.id = se.workoutSessionId
        LEFT JOIN session_sets ss ON se.id = ss.sessionExerciseId
        WHERE ws.id = :sessionId
        ORDER BY se.sortOrder, ss.setIndex
        """,
    )
    fun observeSessionFlatRows(sessionId: Long): Flow<List<SessionExerciseFlatRow>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSession(session: WorkoutSessionEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSessionExercises(exercises: List<SessionExerciseEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSessionSets(sets: List<SessionSetEntity>): List<Long>

    @Update
    suspend fun updateSessionExercise(exercise: SessionExerciseEntity)

    @Update
    suspend fun updateSessionSet(set: SessionSetEntity)

    @Query("DELETE FROM session_sets WHERE id = :setId")
    suspend fun deleteSessionSet(setId: Long)

    @Query("""
        SELECT se.* FROM session_exercises se JOIN workout_sessions ws ON se.workoutSessionId = ws.id
        WHERE se.id = :id AND ws.status = 'ACTIVE'
    """)
    suspend fun getActiveExercise(id: Long): SessionExerciseEntity?

    @Query("""
        SELECT ss.* FROM session_sets ss JOIN session_exercises se ON ss.sessionExerciseId = se.id
        JOIN workout_sessions ws ON se.workoutSessionId = ws.id
        WHERE ss.id = :id AND ws.status = 'ACTIVE'
    """)
    suspend fun getActiveSet(id: Long): SessionSetEntity?

    @Query("SELECT * FROM session_sets WHERE sessionExerciseId = :sessionExerciseId ORDER BY setIndex")
    suspend fun getSetsForExercise(sessionExerciseId: Long): List<SessionSetEntity>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM session_exercises WHERE workoutSessionId = :sessionId")
    suspend fun getMaxExerciseSortOrder(sessionId: Long): Int

    @Query("SELECT COALESCE(MAX(setIndex), 0) FROM session_sets WHERE sessionExerciseId = :sessionExerciseId")
    suspend fun getMaxSetIndex(sessionExerciseId: Long): Int

    @Query(
        """
        SELECT *
        FROM workout_sessions
        WHERE status = 'COMPLETED' AND workoutTemplateId IS NOT NULL
        ORDER BY completedAt DESC, id DESC
        LIMIT 1
        """,
    )
    suspend fun getMostRecentCompletedTemplateSession(): WorkoutSessionEntity?

    @Query(
        """
        SELECT id, workoutTemplateId, workoutName, focusName, completedAt, durationSeconds
        FROM workout_sessions
        WHERE status = 'COMPLETED'
        ORDER BY completedAt DESC, id DESC
        """,
    )
    fun observeCompletedHistorySessions(): Flow<List<HistorySessionRow>>

    @Query(
        """
        SELECT
            ws.id AS sessionId,
            ws.completedAt,
            ws.focusName,
            ws.workoutName,
            se.exerciseId,
            se.exerciseName,
            se.equipmentName,
            se.trackingType,
            ss.externalLoadKg,
            se.equipmentBaseWeightKg,
            ss.bodyweightKgSnapshot,
            ss.actualReps,
            ss.id AS setId,
            ss.setIndex,
            ss.isWarmup,
            se.limbMode,
            ss.actualDurationSeconds,
            ss.note,
            ss.performedSideCount
        FROM workout_sessions ws
        INNER JOIN session_exercises se ON ws.id = se.workoutSessionId
        INNER JOIN session_sets ss ON se.id = ss.sessionExerciseId
        WHERE ws.status = 'COMPLETED'
            AND (:rangeStart IS NULL OR ws.completedAt >= :rangeStart)
            AND ss.completed = 1
        ORDER BY ws.completedAt, ws.id, se.sortOrder, ss.setIndex, ss.id
        """,
    )
    fun observeSessionMetrics(rangeStart: Long?): Flow<List<SessionMetricRow>>

    @Query(
        """
        SELECT
            ws.id AS sessionId,
            ws.completedAt,
            ws.focusName,
            ws.workoutName,
            se.exerciseId,
            se.exerciseName,
            se.equipmentName,
            se.trackingType,
            ss.externalLoadKg,
            se.equipmentBaseWeightKg,
            ss.bodyweightKgSnapshot,
            ss.actualReps,
            ss.id AS setId,
            ss.setIndex,
            ss.isWarmup,
            se.limbMode,
            ss.actualDurationSeconds,
            ss.note,
            ss.performedSideCount
        FROM workout_sessions ws
        INNER JOIN session_exercises se ON ws.id = se.workoutSessionId
        INNER JOIN session_sets ss ON se.id = ss.sessionExerciseId
        WHERE ws.status = 'COMPLETED'
            AND se.exerciseId = :exerciseId
            AND ss.completed = 1
        ORDER BY ws.completedAt, ws.id, se.sortOrder, ss.setIndex, ss.id
        """,
    )
    fun observeExerciseMetrics(exerciseId: Long): Flow<List<SessionMetricRow>>

    @Query(
        """
        SELECT
            ws.id AS sessionId,
            ws.completedAt,
            ws.focusName,
            ws.workoutName,
            se.exerciseId,
            se.exerciseName,
            se.equipmentName,
            se.trackingType,
            ss.externalLoadKg,
            se.equipmentBaseWeightKg,
            ss.bodyweightKgSnapshot,
            ss.actualReps,
            ss.id AS setId,
            ss.setIndex,
            ss.isWarmup,
            se.limbMode,
            ss.actualDurationSeconds,
            ss.note,
            ss.performedSideCount
        FROM workout_sessions ws
        INNER JOIN session_exercises se ON ws.id = se.workoutSessionId
        INNER JOIN session_sets ss ON se.id = ss.sessionExerciseId
        WHERE ws.status = 'COMPLETED'
            AND se.exerciseId IN (:exerciseIds)
            AND (:before IS NULL OR ws.completedAt < :before OR (ws.completedAt = :before AND ws.id < :sessionId))
            AND ss.completed = 1
        ORDER BY ws.completedAt, ws.id, se.sortOrder, ss.setIndex, ss.id
        """,
    )
    suspend fun getExerciseMetrics(
        exerciseIds: List<Long>,
        before: Long?,
        sessionId: Long,
    ): List<SessionMetricRow>

    @Query(
        """
        UPDATE workout_sessions
        SET status = :status, completedAt = :completedAt, durationSeconds = :durationSeconds
        WHERE id = :sessionId AND status = 'ACTIVE'
        """,
    )
    suspend fun finishSession(
        sessionId: Long,
        status: WorkoutStatus,
        completedAt: Long,
        durationSeconds: Long,
    )

    @Query("UPDATE workout_sessions SET activeMillis = :elapsed, timerStartedAt = :start WHERE id = :id AND status = 'ACTIVE'")
    suspend fun setClock(id: Long, elapsed: Long, start: Long?)

    @Query("UPDATE workout_sessions SET status = 'ABANDONED' WHERE id = :sessionId AND status = 'ACTIVE'")
    suspend fun abandonSession(sessionId: Long)

    @Query("UPDATE workout_sessions SET notes = :notes WHERE id = :sessionId AND status = 'ACTIVE'")
    suspend fun setNotes(sessionId: Long, notes: String?)

    @Query("SELECT * FROM workout_sessions ORDER BY startedAt")
    suspend fun getAllSessions(): List<WorkoutSessionEntity>

    @Query("SELECT * FROM session_exercises ORDER BY workoutSessionId, sortOrder")
    suspend fun getAllSessionExercises(): List<SessionExerciseEntity>

    @Query("SELECT * FROM session_sets ORDER BY sessionExerciseId, setIndex")
    suspend fun getAllSessionSets(): List<SessionSetEntity>

    @Query("SELECT * FROM body_metrics ORDER BY recordedAt")
    suspend fun getAllBodyMetrics(): List<BodyMetricEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBodyMetric(metric: BodyMetricEntity): Long

    @Query("SELECT * FROM body_metrics ORDER BY recordedAt DESC LIMIT 1")
    suspend fun getLatestBodyMetric(): BodyMetricEntity?
}

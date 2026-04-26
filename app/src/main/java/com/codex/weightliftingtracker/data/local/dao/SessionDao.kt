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
import com.codex.weightliftingtracker.data.local.model.HistoryExerciseNameRow
import com.codex.weightliftingtracker.data.local.model.HistorySessionRow
import com.codex.weightliftingtracker.data.local.model.PreviousSessionExerciseRow
import com.codex.weightliftingtracker.data.local.model.SessionExerciseFlatRow
import com.codex.weightliftingtracker.data.local.model.SessionMetricRow
import com.codex.weightliftingtracker.domain.model.WorkoutStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Query("SELECT * FROM workout_sessions WHERE status = 'ACTIVE' ORDER BY startedAt DESC LIMIT 1")
    fun observeActiveSession(): Flow<WorkoutSessionEntity?>

    @Query("SELECT * FROM workout_sessions WHERE status = 'ACTIVE' ORDER BY startedAt DESC LIMIT 1")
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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: WorkoutSessionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSessionExercises(exercises: List<SessionExerciseEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSessionSets(sets: List<SessionSetEntity>): List<Long>

    @Update
    suspend fun updateSession(session: WorkoutSessionEntity)

    @Update
    suspend fun updateSessionExercise(exercise: SessionExerciseEntity)

    @Update
    suspend fun updateSessionSet(set: SessionSetEntity)

    @Query("DELETE FROM session_sets WHERE id = :setId")
    suspend fun deleteSessionSet(setId: Long)

    @Query("SELECT * FROM session_sets WHERE id = :setId LIMIT 1")
    suspend fun getSessionSet(setId: Long): SessionSetEntity?

    @Query("SELECT * FROM session_sets WHERE sessionExerciseId = :sessionExerciseId ORDER BY setIndex")
    suspend fun getSetsForExercise(sessionExerciseId: Long): List<SessionSetEntity>

    @Query("SELECT * FROM session_exercises WHERE id = :sessionExerciseId LIMIT 1")
    suspend fun getSessionExercise(sessionExerciseId: Long): SessionExerciseEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM session_exercises WHERE workoutSessionId = :sessionId")
    suspend fun getMaxExerciseSortOrder(sessionId: Long): Int

    @Query("SELECT COALESCE(MAX(setIndex), 0) FROM session_sets WHERE sessionExerciseId = :sessionExerciseId")
    suspend fun getMaxSetIndex(sessionExerciseId: Long): Int

    @Query(
        """
        SELECT se.id AS sessionExerciseId, ws.completedAt, se.equipmentBaseWeightKg
        FROM session_exercises se
        INNER JOIN workout_sessions ws ON se.workoutSessionId = ws.id
        WHERE se.exerciseId = :exerciseId
            AND ws.status = 'COMPLETED'
        ORDER BY ws.completedAt DESC
        LIMIT 1
        """,
    )
    suspend fun findMostRecentCompletedExercise(exerciseId: Long): PreviousSessionExerciseRow?

    @Query("SELECT * FROM session_sets WHERE sessionExerciseId = :sessionExerciseId ORDER BY setIndex")
    suspend fun getPreviousSessionSets(sessionExerciseId: Long): List<SessionSetEntity>

    @Query(
        """
        SELECT *
        FROM workout_sessions
        WHERE status = 'COMPLETED' AND workoutTemplateId IS NOT NULL
        ORDER BY completedAt DESC
        LIMIT 1
        """,
    )
    suspend fun getMostRecentCompletedTemplateSession(): WorkoutSessionEntity?

    @Query(
        """
        SELECT id, workoutTemplateId, workoutName, focusName, completedAt, durationSeconds
        FROM workout_sessions
        WHERE status = 'COMPLETED'
        ORDER BY completedAt DESC
        """,
    )
    fun observeCompletedHistorySessions(): Flow<List<HistorySessionRow>>

    @Query(
        """
        SELECT se.workoutSessionId AS sessionId, se.exerciseName
        FROM session_exercises se
        INNER JOIN workout_sessions ws ON se.workoutSessionId = ws.id
        WHERE ws.status = 'COMPLETED'
        ORDER BY ws.completedAt DESC, se.sortOrder
        """,
    )
    fun observeCompletedHistoryExerciseNames(): Flow<List<HistoryExerciseNameRow>>

    @Query(
        """
        SELECT
            ws.id AS sessionId,
            ws.completedAt,
            ws.focusName,
            ws.workoutName,
            se.exerciseId,
            se.exerciseName,
            se.trackingType,
            ss.externalLoadKg,
            se.equipmentBaseWeightKg,
            ss.bodyweightKgSnapshot,
            ss.actualReps,
            ss.performedSideCount
        FROM workout_sessions ws
        INNER JOIN session_exercises se ON ws.id = se.workoutSessionId
        INNER JOIN session_sets ss ON se.id = ss.sessionExerciseId
        WHERE ws.status = 'COMPLETED'
            AND (:rangeStart IS NULL OR ws.completedAt >= :rangeStart)
            AND ss.completed = 1
        ORDER BY ws.completedAt ASC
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
            se.trackingType,
            ss.externalLoadKg,
            se.equipmentBaseWeightKg,
            ss.bodyweightKgSnapshot,
            ss.actualReps,
            ss.performedSideCount
        FROM workout_sessions ws
        INNER JOIN session_exercises se ON ws.id = se.workoutSessionId
        INNER JOIN session_sets ss ON se.id = ss.sessionExerciseId
        WHERE ws.status = 'COMPLETED'
            AND se.exerciseId = :exerciseId
            AND ss.completed = 1
        ORDER BY ws.completedAt ASC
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
            se.trackingType,
            ss.externalLoadKg,
            se.equipmentBaseWeightKg,
            ss.bodyweightKgSnapshot,
            ss.actualReps,
            ss.performedSideCount
        FROM workout_sessions ws
        INNER JOIN session_exercises se ON ws.id = se.workoutSessionId
        INNER JOIN session_sets ss ON se.id = ss.sessionExerciseId
        WHERE ws.status = 'COMPLETED'
            AND se.exerciseId = :exerciseId
            AND ss.completed = 1
        ORDER BY ws.completedAt ASC
        """,
    )
    suspend fun getExerciseMetrics(exerciseId: Long): List<SessionMetricRow>

    @Query(
        """
        UPDATE workout_sessions
        SET status = :status, completedAt = :completedAt, durationSeconds = :durationSeconds
        WHERE id = :sessionId
        """,
    )
    suspend fun finishSession(
        sessionId: Long,
        status: WorkoutStatus,
        completedAt: Long,
        durationSeconds: Long,
    )

    @Query("DELETE FROM workout_sessions")
    suspend fun clearSessions()

    @Query("SELECT * FROM workout_sessions ORDER BY startedAt")
    suspend fun getAllSessions(): List<WorkoutSessionEntity>

    @Query("SELECT * FROM session_exercises ORDER BY workoutSessionId, sortOrder")
    suspend fun getAllSessionExercises(): List<SessionExerciseEntity>

    @Query("SELECT * FROM session_sets ORDER BY sessionExerciseId, setIndex")
    suspend fun getAllSessionSets(): List<SessionSetEntity>

    @Query("SELECT * FROM body_metrics ORDER BY recordedAt")
    suspend fun getAllBodyMetrics(): List<BodyMetricEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBodyMetric(metric: BodyMetricEntity): Long

    @Query("SELECT * FROM body_metrics ORDER BY recordedAt DESC LIMIT 1")
    suspend fun getLatestBodyMetric(): BodyMetricEntity?
}

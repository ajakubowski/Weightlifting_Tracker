package com.codex.weightliftingtracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.codex.weightliftingtracker.data.local.entity.TemplateExerciseEntity
import com.codex.weightliftingtracker.data.local.entity.WorkoutTemplateEntity
import com.codex.weightliftingtracker.data.local.model.TemplateExerciseRow
import com.codex.weightliftingtracker.data.local.model.TemplateSummaryRow
import kotlinx.coroutines.flow.Flow

@Dao
interface TemplateDao {
    @Query(
        """
        SELECT wt.id, wt.name, wt.dayCode, wt.focusName, wt.sortOrder, wt.isActive, wt.isArchived,
            COUNT(te.id) AS exerciseCount
        FROM workout_templates wt
        LEFT JOIN template_exercises te ON wt.id = te.workoutTemplateId
        GROUP BY wt.id
        ORDER BY wt.sortOrder
        """,
    )
    fun observeTemplateSummaries(): Flow<List<TemplateSummaryRow>>

    @Query("SELECT * FROM workout_templates WHERE id = :templateId LIMIT 1")
    fun observeTemplate(templateId: Long): Flow<WorkoutTemplateEntity?>

    @Query("SELECT * FROM workout_templates WHERE id = :templateId LIMIT 1")
    suspend fun getTemplate(templateId: Long): WorkoutTemplateEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM workout_templates")
    suspend fun getMaxSortOrder(): Int

    @Query("SELECT COUNT(*) FROM workout_templates")
    suspend fun countTemplates(): Int

    @Query("SELECT * FROM workout_templates ORDER BY sortOrder")
    suspend fun getAllTemplates(): List<WorkoutTemplateEntity>

    @Query(
        """
        SELECT
            te.id AS templateExerciseId,
            te.workoutTemplateId,
            te.exerciseId,
            te.sortOrder,
            te.prescribedSets,
            te.prescribedRepText,
            te.prescribedMinReps,
            te.prescribedMaxReps,
            te.defaultWeightKg,
            te.notes,
            e.name AS exerciseName,
            eq.name AS equipmentName,
            eq.baseWeightKg AS equipmentBaseWeightKg,
            e.trackingType AS trackingType,
            e.limbMode AS limbMode
        FROM template_exercises te
        INNER JOIN exercises e ON te.exerciseId = e.id
        LEFT JOIN equipment eq ON e.equipmentId = eq.id
        WHERE te.workoutTemplateId = :templateId
        ORDER BY te.sortOrder
        """,
    )
    fun observeTemplateExercises(templateId: Long): Flow<List<TemplateExerciseRow>>

    @Query(
        """
        SELECT
            te.id AS templateExerciseId,
            te.workoutTemplateId,
            te.exerciseId,
            te.sortOrder,
            te.prescribedSets,
            te.prescribedRepText,
            te.prescribedMinReps,
            te.prescribedMaxReps,
            te.defaultWeightKg,
            te.notes,
            e.name AS exerciseName,
            eq.name AS equipmentName,
            eq.baseWeightKg AS equipmentBaseWeightKg,
            e.trackingType AS trackingType,
            e.limbMode AS limbMode
        FROM template_exercises te
        INNER JOIN exercises e ON te.exerciseId = e.id
        LEFT JOIN equipment eq ON e.equipmentId = eq.id
        WHERE te.workoutTemplateId = :templateId
        ORDER BY te.sortOrder
        """,
    )
    suspend fun getTemplateExercises(templateId: Long): List<TemplateExerciseRow>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTemplate(template: WorkoutTemplateEntity): Long

    @Update
    suspend fun updateTemplate(template: WorkoutTemplateEntity)

    @Query("UPDATE workout_templates SET isArchived = :isArchived, updatedAt = :updatedAt WHERE id = :templateId")
    suspend fun setTemplateArchived(templateId: Long, isArchived: Boolean, updatedAt: Long)

    @Query("UPDATE workout_sessions SET workoutTemplateId = NULL WHERE workoutTemplateId = :templateId")
    suspend fun unlinkSessions(templateId: Long)

    @Query("DELETE FROM workout_templates WHERE id = :templateId")
    suspend fun deleteTemplate(templateId: Long)

    @Query("DELETE FROM template_exercises WHERE workoutTemplateId = :templateId")
    suspend fun deleteExercisesForTemplate(templateId: Long)

    @Query("SELECT * FROM template_exercises ORDER BY workoutTemplateId, sortOrder")
    suspend fun getAllTemplateExercises(): List<TemplateExerciseEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTemplateExercises(exercises: List<TemplateExerciseEntity>)
}

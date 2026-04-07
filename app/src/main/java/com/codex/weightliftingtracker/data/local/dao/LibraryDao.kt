package com.codex.weightliftingtracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.codex.weightliftingtracker.data.local.entity.EquipmentEntity
import com.codex.weightliftingtracker.data.local.entity.ExerciseEntity
import com.codex.weightliftingtracker.data.local.model.ExerciseRow
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {
    @Query("SELECT * FROM equipment ORDER BY isArchived, name")
    fun observeEquipment(): Flow<List<EquipmentEntity>>

    @Query("SELECT * FROM equipment ORDER BY isArchived, name")
    suspend fun getEquipment(): List<EquipmentEntity>

    @Query("SELECT * FROM equipment WHERE id = :equipmentId LIMIT 1")
    suspend fun getEquipmentById(equipmentId: Long): EquipmentEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEquipment(equipment: EquipmentEntity): Long

    @Update
    suspend fun updateEquipment(equipment: EquipmentEntity)

    @Query("SELECT COUNT(*) FROM exercises WHERE equipmentId = :equipmentId")
    suspend fun countEquipmentExerciseReferences(equipmentId: Long): Int

    @Query("DELETE FROM equipment WHERE id = :equipmentId")
    suspend fun deleteEquipment(equipmentId: Long)

    @Query(
        """
        SELECT
            e.id,
            e.name,
            e.equipmentId,
            eq.name AS equipmentName,
            eq.baseWeightKg AS equipmentBaseWeightKg,
            e.category,
            e.isBodyweight,
            e.isUnilateral,
            e.trackingType,
            e.limbMode,
            e.isArchived
        FROM exercises e
        LEFT JOIN equipment eq ON e.equipmentId = eq.id
        WHERE (:includeArchived = 1 OR e.isArchived = 0)
        ORDER BY e.isArchived, e.name
        """,
    )
    fun observeExercises(includeArchived: Boolean): Flow<List<ExerciseRow>>

    @Query(
        """
        SELECT
            e.id,
            e.name,
            e.equipmentId,
            eq.name AS equipmentName,
            eq.baseWeightKg AS equipmentBaseWeightKg,
            e.category,
            e.isBodyweight,
            e.isUnilateral,
            e.trackingType,
            e.limbMode,
            e.isArchived
        FROM exercises e
        LEFT JOIN equipment eq ON e.equipmentId = eq.id
        WHERE e.id = :exerciseId
        LIMIT 1
        """,
    )
    suspend fun getExerciseRowById(exerciseId: Long): ExerciseRow?

    @Query(
        """
        SELECT
            e.id,
            e.name,
            e.equipmentId,
            eq.name AS equipmentName,
            eq.baseWeightKg AS equipmentBaseWeightKg,
            e.category,
            e.isBodyweight,
            e.isUnilateral,
            e.trackingType,
            e.limbMode,
            e.isArchived
        FROM exercises e
        LEFT JOIN equipment eq ON e.equipmentId = eq.id
        WHERE (:includeArchived = 1 OR e.isArchived = 0)
        ORDER BY e.isArchived, e.name
        """,
    )
    suspend fun getExerciseRows(includeArchived: Boolean): List<ExerciseRow>

    @Query("SELECT * FROM exercises WHERE id = :exerciseId LIMIT 1")
    suspend fun getExerciseById(exerciseId: Long): ExerciseEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertExercise(exercise: ExerciseEntity): Long

    @Update
    suspend fun updateExercise(exercise: ExerciseEntity)

    @Query("SELECT COUNT(*) FROM exercises WHERE normalizedName = :normalizedName AND id != :excludeId")
    suspend fun countExerciseByNormalizedName(normalizedName: String, excludeId: Long): Int

    @Query("SELECT COUNT(*) FROM equipment WHERE normalizedName = :normalizedName AND id != :excludeId")
    suspend fun countEquipmentByNormalizedName(normalizedName: String, excludeId: Long): Int

    @Query("SELECT COUNT(*) FROM template_exercises WHERE exerciseId = :exerciseId")
    suspend fun countTemplateExerciseReferences(exerciseId: Long): Int

    @Query("SELECT COUNT(*) FROM session_exercises WHERE exerciseId = :exerciseId")
    suspend fun countSessionExerciseReferences(exerciseId: Long): Int

    @Query("DELETE FROM exercises WHERE id = :exerciseId")
    suspend fun deleteExercise(exerciseId: Long)
}

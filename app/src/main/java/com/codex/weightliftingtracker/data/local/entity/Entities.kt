package com.codex.weightliftingtracker.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.codex.weightliftingtracker.domain.model.LimbMode
import com.codex.weightliftingtracker.domain.model.TrackingType
import com.codex.weightliftingtracker.domain.model.WorkoutStatus

@Entity(
    tableName = "equipment",
    indices = [
        Index(value = ["normalizedName"], unique = true),
    ],
)
data class EquipmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val normalizedName: String,
    val baseWeightKg: Double?,
    val isArchived: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "exercises",
    foreignKeys = [
        ForeignKey(
            entity = EquipmentEntity::class,
            parentColumns = ["id"],
            childColumns = ["equipmentId"],
            onDelete = ForeignKey.NO_ACTION,
        ),
    ],
    indices = [
        Index(value = ["normalizedName"], unique = true),
        Index(value = ["equipmentId"]),
    ],
)
data class ExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val normalizedName: String,
    val equipmentId: Long?,
    val category: String?,
    val isBodyweight: Boolean,
    val isUnilateral: Boolean,
    val trackingType: TrackingType,
    val limbMode: LimbMode,
    val isArchived: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "workout_templates",
    indices = [
        Index(value = ["sortOrder"], unique = true),
    ],
)
data class WorkoutTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val dayCode: String,
    val focusName: String,
    val sortOrder: Int,
    val isActive: Boolean = true,
    val isArchived: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "template_exercises",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutTemplateEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutTemplateId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.NO_ACTION,
        ),
    ],
    indices = [
        Index(value = ["workoutTemplateId"]),
        Index(value = ["exerciseId"]),
    ],
)
data class TemplateExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutTemplateId: Long,
    val exerciseId: Long,
    val sortOrder: Int,
    val prescribedSets: Int,
    val prescribedRepText: String,
    val prescribedMinReps: Int?,
    val prescribedMaxReps: Int?,
    val defaultWeightKg: Double?,
    val notes: String?,
)

@Entity(
    tableName = "workout_sessions",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutTemplateEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutTemplateId"],
            onDelete = ForeignKey.NO_ACTION,
        ),
    ],
    indices = [
        Index(value = ["workoutTemplateId"]),
        Index(value = ["status"]),
        Index(value = ["completedAt"]),
    ],
)
data class WorkoutSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutTemplateId: Long?,
    val workoutName: String,
    val focusName: String,
    val templateSortOrder: Int?,
    val status: WorkoutStatus,
    val startedAt: Long,
    val completedAt: Long?,
    val notes: String?,
    val durationSeconds: Long?,
    val plannedExerciseCount: Int? = null,
    val timerStartedAt: Long? = startedAt,
    @ColumnInfo(defaultValue = "0") val activeMillis: Long = 0,
)

@Entity(
    tableName = "session_exercises",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutSessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.NO_ACTION,
        ),
    ],
    indices = [
        Index(value = ["workoutSessionId"]),
        Index(value = ["exerciseId"]),
    ],
)
data class SessionExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutSessionId: Long,
    val exerciseId: Long,
    val exerciseName: String,
    val equipmentName: String?,
    val equipmentBaseWeightKg: Double?,
    val trackingType: TrackingType,
    val limbMode: LimbMode,
    val sortOrder: Int,
    val prescribedSets: Int,
    val prescribedRepText: String,
    val notes: String?,
    @ColumnInfo(defaultValue = "0") val skipped: Boolean = false,
)

@Entity(
    tableName = "session_sets",
    foreignKeys = [
        ForeignKey(
            entity = SessionExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionExerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["sessionExerciseId"]),
    ],
)
data class SessionSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionExerciseId: Long,
    val setIndex: Int,
    val targetRepsText: String?,
    val externalLoadKg: Double?,
    val bodyweightKgSnapshot: Double?,
    val actualReps: Int?,
    val actualDurationSeconds: Int?,
    val rpe: Double?,
    val rir: Int?,
    val completed: Boolean,
    val isWarmup: Boolean,
    val performedSideCount: Int,
    val note: String?,
)

@Entity(tableName = "body_metrics")
data class BodyMetricEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recordedAt: Long,
    val bodyweightKg: Double,
    val note: String?,
)

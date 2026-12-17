package com.codex.weightliftingtracker.data.local.model

import com.codex.weightliftingtracker.domain.model.LimbMode
import com.codex.weightliftingtracker.domain.model.TrackingType

data class TemplateSummaryRow(
    val id: Long,
    val name: String,
    val dayCode: String,
    val focusName: String,
    val sortOrder: Int,
    val isActive: Boolean,
    val exerciseCount: Int,
    val isArchived: Boolean,
)

data class TemplateExerciseRow(
    val templateExerciseId: Long,
    val workoutTemplateId: Long,
    val exerciseId: Long,
    val sortOrder: Int,
    val prescribedSets: Int,
    val prescribedRepText: String,
    val prescribedMinReps: Int?,
    val prescribedMaxReps: Int?,
    val defaultWeightKg: Double?,
    val notes: String?,
    val exerciseName: String,
    val equipmentName: String?,
    val equipmentBaseWeightKg: Double?,
    val trackingType: TrackingType,
    val limbMode: LimbMode,
)

data class ExerciseRow(
    val id: Long,
    val name: String,
    val equipmentId: Long?,
    val equipmentName: String?,
    val equipmentBaseWeightKg: Double?,
    val category: String?,
    val isBodyweight: Boolean,
    val isUnilateral: Boolean,
    val trackingType: TrackingType,
    val limbMode: LimbMode,
    val isArchived: Boolean,
)

data class SessionExerciseFlatRow(
    val sessionId: Long,
    val workoutName: String,
    val focusName: String,
    val startedAt: Long,
    val notes: String?,
    val sessionExerciseId: Long,
    val exerciseId: Long,
    val exerciseName: String,
    val equipmentName: String?,
    val equipmentBaseWeightKg: Double?,
    val trackingType: TrackingType,
    val limbMode: LimbMode,
    val sortOrder: Int,
    val prescribedSets: Int,
    val prescribedRepText: String,
    val sessionExerciseNotes: String?,
    val skipped: Boolean,
    val sessionSetId: Long?,
    val setIndex: Int?,
    val targetRepsText: String?,
    val externalLoadKg: Double?,
    val bodyweightKgSnapshot: Double?,
    val actualReps: Int?,
    val actualDurationSeconds: Int?,
    val rpe: Double?,
    val rir: Int?,
    val completed: Boolean?,
    val isWarmup: Boolean?,
    val performedSideCount: Int?,
    val setNote: String?,
)

data class HistorySessionRow(
    val id: Long,
    val workoutTemplateId: Long?,
    val workoutName: String,
    val focusName: String,
    val completedAt: Long,
    val durationSeconds: Long?,
)

data class SessionMetricRow(
    val isWarmup: Boolean,
    val setIndex: Int,
    val limbMode: LimbMode,
    val equipmentName: String?,
    val setId: Long,
    val actualDurationSeconds: Int?,
    val note: String?,
    val sessionId: Long,
    val completedAt: Long,
    val focusName: String,
    val workoutName: String,
    val exerciseId: Long,
    val exerciseName: String,
    val trackingType: TrackingType,
    val externalLoadKg: Double?,
    val equipmentBaseWeightKg: Double?,
    val bodyweightKgSnapshot: Double?,
    val actualReps: Int?,
    val performedSideCount: Int,
)

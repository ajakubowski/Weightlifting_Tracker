package com.codex.weightliftingtracker.domain.model

enum class TrackingType {
    WEIGHT_REPS,
    REPS_ONLY,
    DURATION,
    BODYWEIGHT_LOAD,
}

enum class LimbMode {
    BILATERAL,
    PER_SIDE,
}

enum class WorkoutStatus {
    ACTIVE,
    COMPLETED,
    ABANDONED,
}

enum class UnitPreference {
    KG,
    LB,
}

enum class AnalyticsRange {
    DAYS_30,
    DAYS_90,
    MONTHS_6,
    YEAR_1,
    ALL,
}

data class TemplateSummary(
    val id: Long,
    val name: String,
    val dayCode: String,
    val focusName: String,
    val sortOrder: Int,
    val isActive: Boolean,
    val exerciseCount: Int,
)

data class EquipmentItem(
    val id: Long,
    val name: String,
    val baseWeightKg: Double?,
    val isArchived: Boolean,
)

data class EquipmentDraft(
    val id: Long? = null,
    val name: String = "",
    val baseWeightKg: Double? = null,
    val isArchived: Boolean = false,
)

data class ExerciseItem(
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

data class ExerciseDraft(
    val id: Long? = null,
    val name: String = "",
    val equipmentId: Long? = null,
    val category: String? = null,
    val isBodyweight: Boolean = false,
    val isUnilateral: Boolean = false,
    val trackingType: TrackingType = TrackingType.WEIGHT_REPS,
    val limbMode: LimbMode = LimbMode.BILATERAL,
    val isArchived: Boolean = false,
)

data class TemplateExerciseItem(
    val templateExerciseId: Long,
    val exerciseId: Long,
    val exerciseName: String,
    val equipmentName: String?,
    val equipmentBaseWeightKg: Double?,
    val trackingType: TrackingType,
    val limbMode: LimbMode,
    val sortOrder: Int,
    val prescribedSets: Int,
    val prescribedRepText: String,
    val prescribedMinReps: Int?,
    val prescribedMaxReps: Int?,
    val defaultWeightKg: Double?,
    val notes: String?,
)

data class TemplateDetail(
    val id: Long,
    val name: String,
    val dayCode: String,
    val focusName: String,
    val sortOrder: Int,
    val isActive: Boolean,
    val exercises: List<TemplateExerciseItem>,
)

data class TemplateExerciseDraft(
    val templateExerciseId: Long? = null,
    val exerciseId: Long,
    val exerciseName: String,
    val equipmentName: String?,
    val equipmentBaseWeightKg: Double? = null,
    val trackingType: TrackingType,
    val limbMode: LimbMode,
    val prescribedSets: Int,
    val prescribedRepText: String,
    val prescribedMinReps: Int? = null,
    val prescribedMaxReps: Int? = null,
    val defaultWeightKg: Double? = null,
    val notes: String? = null,
)

data class TemplateDraft(
    val id: Long? = null,
    val name: String = "",
    val dayCode: String = "",
    val focusName: String = "",
    val sortOrder: Int = 0,
    val isActive: Boolean = true,
    val exercises: List<TemplateExerciseDraft> = emptyList(),
)

data class PreviousPerformance(
    val completedAt: Long,
    val sets: List<PreviousPerformanceSet>,
)

data class PreviousPerformanceSet(
    val externalLoadKg: Double?,
    val equipmentBaseWeightKg: Double?,
    val bodyweightKgSnapshot: Double?,
    val reps: Int?,
)

data class ActiveSessionSet(
    val id: Long,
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

data class ActiveSessionExercise(
    val id: Long,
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
    val previousPerformance: PreviousPerformance?,
    val lastLoggedWeightKg: Double?,
    val maxLoggedWeightKg: Double?,
    val sets: List<ActiveSessionSet>,
)

data class ActiveSession(
    val id: Long,
    val workoutName: String,
    val focusName: String,
    val startedAt: Long,
    val notes: String?,
    val plannedExerciseCount: Int,
    val exercises: List<ActiveSessionExercise>,
)

data class HistorySession(
    val id: Long,
    val templateId: Long?,
    val workoutName: String,
    val focusName: String,
    val completedAt: Long,
    val durationSeconds: Long?,
    val exerciseNames: List<String>,
    val totalSets: Int,
    val totalVolumeKg: Double,
)

data class ExerciseHistoryEntry(
    val sessionId: Long,
    val completedAt: Long,
    val exerciseName: String,
    val externalLoadKg: Double?,
    val equipmentBaseWeightKg: Double?,
    val bodyweightKgSnapshot: Double?,
    val actualReps: Int?,
    val actualDurationSeconds: Int?,
    val performedSideCount: Int,
    val volumeKg: Double,
    val estimatedOneRepMaxKg: Double?,
    val note: String?,
)

data class ExerciseInsight(
    val exercise: ExerciseItem,
    val history: List<ExerciseHistoryEntry>,
)

data class ChartPoint(
    val label: String,
    val value: Float,
)

data class AnalyticsSnapshot(
    val workoutCount: Int,
    val totalVolumeKg: Double,
    val currentStreak: Int,
    val topLiftName: String?,
    val workoutCountTrend: List<ChartPoint>,
    val weeklyVolumeTrend: List<ChartPoint>,
    val estimatedOneRepMaxTrend: List<ChartPoint>,
    val bestSetTrend: List<ChartPoint>,
)

data class SettingsState(
    val unitPreference: UnitPreference = UnitPreference.LB,
    val defaultBarWeightKg: Double = 20.41165665,
    val plateIncrementKg: Double = 2.26796185,
    val includeBodyweightInVolume: Boolean = true,
)

data class ExportResult(
    val format: String,
    val path: String,
)

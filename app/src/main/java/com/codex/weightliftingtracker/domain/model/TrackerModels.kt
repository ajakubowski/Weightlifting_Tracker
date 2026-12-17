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
    val isArchived: Boolean,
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
    val setIndex: Int,
    val equipmentName: String?,
    val limbMode: LimbMode,
    val externalLoadKg: Double?,
    val equipmentBaseWeightKg: Double?,
    val bodyweightKgSnapshot: Double?,
    val reps: Int?,
    val seconds: Int?,
    val trackingType: TrackingType,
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

fun ActiveSessionSet.canComplete(type: TrackingType, barKg: Double?): Boolean = when (type) {
    TrackingType.DURATION -> (actualDurationSeconds ?: 0) > 0
    TrackingType.WEIGHT_REPS -> (actualReps ?: 0) > 0 && (externalLoadKg != null || barKg != null)
    TrackingType.REPS_ONLY, TrackingType.BODYWEIGHT_LOAD -> (actualReps ?: 0) > 0
}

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
    val pastBests: Map<BestMetric, BestSet> = emptyMap(),
    val skipped: Boolean = false,
)

data class ActiveSession(
    val id: Long,
    val workoutName: String,
    val focusName: String,
    val startedAt: Long,
    val notes: String?,
    val plannedExerciseCount: Int,
    val status: WorkoutStatus,
    val completedAt: Long?,
    val exercises: List<ActiveSessionExercise>,
    val templateId: Long? = null,
    val timerStartedAt: Long? = startedAt,
    val activeMillis: Long = 0,
    val durationSeconds: Long? = null,
)

data class HistorySession(
    val id: Long,
    val templateId: Long?,
    val workoutName: String,
    val focusName: String,
    val completedAt: Long,
    val durationSeconds: Long?,
    val exerciseNames: List<String>,
    val equipmentNames: List<String>,
    val totalSets: Int,
    val totalVolumeKg: Double,
)

data class ExerciseHistoryEntry(
    val setId: Long,
    val trackingType: TrackingType,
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

enum class BestMetric { TOTAL_KG, ADDED_KG, REPS, SECONDS }

data class BestSet(val metric: BestMetric, val value: Double, val reps: Int? = null)

data class LiftProgress(
    val exerciseId: Long,
    val name: String,
    val completedAt: Long,
    val latest: BestSet,
    val previous: BestSet?,
    val best: BestSet,
    val latestIsRecord: Boolean,
    val atBest: Boolean,
    val recordSetIds: Set<Long>,
    val trend: List<ChartPoint>,
    val estimates: List<ChartPoint>,
)

data class ExerciseInsight(
    val progress: LiftProgress?,
    val exercise: ExerciseItem,
    val history: List<ExerciseHistoryEntry>,
    val volumes: List<ChartPoint>,
)

data class ChartPoint(
    val label: String,
    val value: Float,
)

data class AnalyticsSnapshot(
    val progress: List<LiftProgress>,
    val workoutCount: Int,
    val totalVolumeKg: Double,
    val currentStreak: Int,
    val topLiftName: String?,
    val workoutCountTrend: List<ChartPoint>,
    val weeklyVolumeTrend: List<ChartPoint>,
    val topLift: LiftProgress?,
)

data class SettingsState(
    val unitPreference: UnitPreference = UnitPreference.LB,
    val defaultBarWeightKg: Double = 20.41165665,
    val plateIncrementKg: Double = 2.26796185,
    val includeBodyweightInVolume: Boolean = true,
    val focusedExerciseId: Long? = null,
    val oneExercise: Boolean = true,
    val showEffort: Boolean = false,
    val prepareNext: Boolean = false,
    val autoAdvance: Boolean = false,
    val restSeconds: Int = 0,
    val rest: RestPeriod? = null,
)

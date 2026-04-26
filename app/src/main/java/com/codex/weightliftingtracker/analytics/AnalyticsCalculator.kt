package com.codex.weightliftingtracker.analytics

import com.codex.weightliftingtracker.data.local.model.SessionMetricRow
import com.codex.weightliftingtracker.domain.model.AnalyticsRange
import com.codex.weightliftingtracker.domain.model.ChartPoint
import com.codex.weightliftingtracker.domain.model.TrackingType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

private val zoneId: ZoneId = ZoneId.systemDefault()
private val dayFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d")
private val weekFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d")

fun normalizeName(value: String): String = value.trim().lowercase().replace(Regex("\\s+"), " ")

fun rangeStart(range: AnalyticsRange, nowMillis: Long = System.currentTimeMillis()): Long? {
    val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
    val startDate = when (range) {
        AnalyticsRange.DAYS_30 -> today.minusDays(29)
        AnalyticsRange.DAYS_90 -> today.minusDays(89)
        AnalyticsRange.MONTHS_6 -> today.minusMonths(6)
        AnalyticsRange.YEAR_1 -> today.minusYears(1)
        AnalyticsRange.ALL -> return null
    }
    return startDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
}

fun calculateVolumeKg(
    trackingType: TrackingType,
    externalLoadKg: Double?,
    equipmentBaseWeightKg: Double?,
    bodyweightKgSnapshot: Double?,
    reps: Int?,
    performedSideCount: Int,
    includeBodyweight: Boolean = true,
): Double {
    val repCount = reps ?: return 0.0
    if (repCount <= 0) return 0.0
    val load = when (trackingType) {
        TrackingType.WEIGHT_REPS -> totalExternalWeightKg(externalLoadKg, equipmentBaseWeightKg)
        TrackingType.BODYWEIGHT_LOAD -> {
            val bw = if (includeBodyweight) bodyweightKgSnapshot ?: 0.0 else 0.0
            bw + totalExternalWeightKg(externalLoadKg, equipmentBaseWeightKg)
        }
        TrackingType.REPS_ONLY,
        TrackingType.DURATION,
        -> 0.0
    }
    return load * repCount * performedSideCount.coerceAtLeast(1)
}

fun estimatedOneRepMaxKg(
    trackingType: TrackingType,
    externalLoadKg: Double?,
    equipmentBaseWeightKg: Double?,
    bodyweightKgSnapshot: Double?,
    reps: Int?,
): Double? {
    val repCount = reps ?: return null
    if (repCount !in 1..12) return null
    val workingWeight = when (trackingType) {
        TrackingType.WEIGHT_REPS -> totalExternalWeightKg(externalLoadKg, equipmentBaseWeightKg).takeIf { it > 0.0 } ?: return null
        TrackingType.BODYWEIGHT_LOAD -> (bodyweightKgSnapshot ?: 0.0) + totalExternalWeightKg(externalLoadKg, equipmentBaseWeightKg)
        TrackingType.REPS_ONLY,
        TrackingType.DURATION,
        -> return null
    }
    return workingWeight * (1.0 + repCount / 30.0)
}

fun currentTrainingStreak(completedAtMillis: List<Long>): Int {
    if (completedAtMillis.isEmpty()) return 0
    val days = completedAtMillis
        .map { Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate() }
        .distinct()
        .sortedDescending()
    var streak = 0
    var cursor = LocalDate.now(zoneId)
    if (days.first() < cursor.minusDays(1)) return 0
    if (days.first() == cursor.minusDays(1)) cursor = cursor.minusDays(1)
    for (day in days) {
        if (day == cursor) {
            streak += 1
            cursor = cursor.minusDays(1)
        } else if (day < cursor) {
            break
        }
    }
    return streak
}

fun workoutCountTrend(metrics: List<SessionMetricRow>): List<ChartPoint> =
    metrics
        .groupBy { Instant.ofEpochMilli(it.completedAt).atZone(zoneId).toLocalDate() }
        .toSortedMap()
        .map { (day, rows) ->
            ChartPoint(day.format(dayFormatter), rows.map { it.sessionId }.distinct().size.toFloat())
        }

fun weeklyVolumeTrend(metrics: List<SessionMetricRow>, includeBodyweight: Boolean = true): List<ChartPoint> =
    metrics
        .groupBy {
            Instant.ofEpochMilli(it.completedAt)
                .atZone(zoneId)
                .toLocalDate()
                .with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
        }
        .toSortedMap()
        .map { (weekStart, rows) ->
            val total = rows.sumOf {
                calculateVolumeKg(
                    trackingType = it.trackingType,
                    externalLoadKg = it.externalLoadKg,
                    equipmentBaseWeightKg = it.equipmentBaseWeightKg,
                    bodyweightKgSnapshot = it.bodyweightKgSnapshot,
                    reps = it.actualReps,
                    performedSideCount = it.performedSideCount,
                    includeBodyweight = includeBodyweight,
                )
            }
            ChartPoint(weekStart.format(weekFormatter), total.toFloat())
        }

fun bestSetTrendForExercise(
    metrics: List<SessionMetricRow>,
    exerciseId: Long,
): List<ChartPoint> =
    metrics
        .filter { it.exerciseId == exerciseId }
        .groupBy { it.completedAt }
        .toSortedMap()
        .map { (completedAt, rows) ->
            val best = rows.maxOfOrNull { row ->
                totalExternalWeightKg(
                    externalLoadKg = row.externalLoadKg,
                    equipmentBaseWeightKg = row.equipmentBaseWeightKg,
                ).toFloat()
            } ?: 0f
            val label = Instant.ofEpochMilli(completedAt).atZone(zoneId).toLocalDate().format(dayFormatter)
            ChartPoint(label, best)
        }

fun estimatedOneRepTrendForExercise(
    metrics: List<SessionMetricRow>,
    exerciseId: Long,
): List<ChartPoint> =
    metrics
        .filter { it.exerciseId == exerciseId }
        .groupBy { it.completedAt }
        .toSortedMap()
        .mapNotNull { (completedAt, rows) ->
            val best = rows.maxOfOrNull {
                estimatedOneRepMaxKg(
                    trackingType = it.trackingType,
                    externalLoadKg = it.externalLoadKg,
                    equipmentBaseWeightKg = it.equipmentBaseWeightKg,
                    bodyweightKgSnapshot = it.bodyweightKgSnapshot,
                    reps = it.actualReps,
                ) ?: 0.0
            } ?: 0.0
            if (best <= 0.0) return@mapNotNull null
            val label = Instant.ofEpochMilli(completedAt).atZone(zoneId).toLocalDate().format(dayFormatter)
            ChartPoint(label, best.roundToInt().toFloat())
        }

fun formatSetSummary(
    sets: List<Triple<Double?, Double?, Int?>>,
): String = sets.joinToString("  •  ") { (load, equipmentBaseWeightKg, reps) ->
    val totalWeight = load?.let { totalExternalWeightKg(it, equipmentBaseWeightKg) }
    val totalText = totalWeight?.let {
        if (it % 1.0 == 0.0) it.toInt().toString() else String.format("%.1f", it)
    } ?: "-"
    val repsText = reps?.toString() ?: "-"
    "$totalText x $repsText"
}

fun totalExternalWeightKg(
    externalLoadKg: Double?,
    equipmentBaseWeightKg: Double?,
): Double = (externalLoadKg ?: 0.0) + (equipmentBaseWeightKg ?: 0.0)

fun trackedWeightKg(
    trackingType: TrackingType,
    externalLoadKg: Double?,
    equipmentBaseWeightKg: Double?,
    bodyweightKgSnapshot: Double?,
): Double? = when (trackingType) {
    TrackingType.WEIGHT_REPS -> {
        if (externalLoadKg == null && equipmentBaseWeightKg == null) null
        else totalExternalWeightKg(externalLoadKg, equipmentBaseWeightKg)
    }
    TrackingType.BODYWEIGHT_LOAD -> {
        val total = (bodyweightKgSnapshot ?: 0.0) + totalExternalWeightKg(externalLoadKg, equipmentBaseWeightKg)
        total.takeIf { it > 0.0 }
    }
    TrackingType.REPS_ONLY,
    TrackingType.DURATION,
    -> null
}

package com.codex.weightliftingtracker.analytics

import com.codex.weightliftingtracker.data.local.model.SessionMetricRow
import com.codex.weightliftingtracker.domain.model.ActiveSession
import com.codex.weightliftingtracker.domain.model.BestMetric
import com.codex.weightliftingtracker.domain.model.BestSet
import com.codex.weightliftingtracker.domain.model.LiftProgress
import com.codex.weightliftingtracker.domain.model.LimbMode
import com.codex.weightliftingtracker.domain.model.TrackingType
import kotlin.math.round

// Compare totals at gram precision so conversion noise can't break a tie.
private val order = compareBy<BestSet> { round(it.value * 1000) }.thenBy { it.reps }

private fun score(
    type: TrackingType, load: Double?, bar: Double?, body: Double?, reps: Int?, seconds: Int?,
): BestSet? {
    if (type == TrackingType.DURATION) {
        return seconds?.takeIf { it > 0 }?.let { BestSet(BestMetric.SECONDS, it.toDouble()) }
    }
    if (reps == null || reps <= 0) return null
    if (type == TrackingType.REPS_ONLY) return BestSet(BestMetric.REPS, reps.toDouble())
    if (type == TrackingType.BODYWEIGHT_LOAD && (body ?: 0.0) <= 0.0) {
        val added = totalExternalWeightKg(load, bar)
        // Without a bodyweight, assistance isn't a known lifted weight.
        return when {
            added > 0 -> BestSet(BestMetric.ADDED_KG, added, reps)
            added == 0.0 -> BestSet(BestMetric.REPS, reps.toDouble())
            else -> null
        }
    }
    return trackedWeightKg(type, load, bar, body)?.takeIf { it > 0 }
        ?.let { BestSet(BestMetric.TOTAL_KG, it, reps) }
}

private fun SessionMetricRow.score(): BestSet? = if (isWarmup) null else score(
    trackingType, externalLoadKg, equipmentBaseWeightKg, bodyweightKgSnapshot, actualReps, actualDurationSeconds,
)

fun pastBests(rows: List<SessionMetricRow>): Map<BestMetric, BestSet> =
    rows.mapNotNull { it.score() }.groupBy { it.metric }.mapValues { it.value.maxWith(order) }

private data class RecordKey(val exerciseId: Long, val type: TrackingType, val limb: LimbMode, val metric: BestMetric)

data class PersonalRecord(val setId: Long, val score: BestSet, val previous: BestSet)

// Recompute from checked sets, including repeated exercises. Undoing a set restores the next best.
fun ActiveSession.personalRecords(): Map<Long, PersonalRecord> {
    val winners = mutableMapOf<RecordKey, PersonalRecord>()
    for (exercise in exercises) {
        if (exercise.pastBests.isEmpty()) continue
        for (set in exercise.sets) {
            if (!set.completed || set.isWarmup) continue
            val result = score(
                exercise.trackingType, set.externalLoadKg, exercise.equipmentBaseWeightKg,
                set.bodyweightKgSnapshot, set.actualReps, set.actualDurationSeconds,
            ) ?: continue
            val previous = exercise.pastBests[result.metric] ?: continue
            val key = RecordKey(exercise.exerciseId, exercise.trackingType, exercise.limbMode, result.metric)
            if (order.compare(result, winners[key]?.score ?: previous) > 0) {
                winners[key] = PersonalRecord(set.id, result, previous)
            }
        }
    }
    return winners.values.associateBy { it.setId }
}

// DAO rows are chronological. Keep one best per session per comparable tracking mode.
// Earlier sessions remain eligible as benchmarks even outside the dashboard date range.
fun liftProgress(rows: List<SessionMetricRow>, trendStart: Long? = null): LiftProgress? {
    val sessions = mutableMapOf<RecordKey, MutableMap<Long, Pair<SessionMetricRow, BestSet>>>()
    var latestKey: RecordKey? = null
    for (row in rows) {
        val result = row.score() ?: continue
        val key = RecordKey(row.exerciseId, row.trackingType, row.limbMode, result.metric)
        latestKey = key
        val group = sessions.getOrPut(key) { linkedMapOf() }
        val prior = group[row.sessionId]
        if (prior == null || order.compare(result, prior.second) > 0) group[row.sessionId] = row to result
    }
    val key = latestKey ?: return null
    val recent = sessions.getValue(key).values.toList()
    val records = mutableSetOf<Long>()
    for (group in sessions.values) {
        var best: BestSet? = null
        for ((row, result) in group.values) {
            if (best == null || order.compare(result, best) > 0) {
                if (best != null) records += row.setId
                best = result
            }
        }
    }
    val (row, latest) = recent.last()
    val best = recent.map { it.second }.maxWith(order)
    val visible = recent.filter { trendStart == null || it.first.completedAt >= trendStart }
    if (visible.isEmpty()) return null
    val scores = visible.associate { it.first.setId to it.second.value }
    // The best estimated 1RM can come from a lighter, higher-rep set.
    val estimates = if (key.metric == BestMetric.TOTAL_KG) {
        val comparable = rows.filter {
            (trendStart == null || it.completedAt >= trendStart) && it.trackingType == key.type &&
                it.limbMode == key.limb && it.score()?.metric == key.metric
        }
        sessionTrend(comparable) { session ->
            session.mapNotNull {
                estimatedOneRepMaxKg(it.trackingType, it.externalLoadKg, it.equipmentBaseWeightKg, it.bodyweightKgSnapshot, it.actualReps)
            }.maxOrNull()
        }
    } else emptyList()
    return LiftProgress(
        exerciseId = row.exerciseId, name = row.exerciseName, completedAt = row.completedAt,
        latest = latest, previous = recent.getOrNull(recent.lastIndex - 1)?.second,
        best = best, latestIsRecord = row.setId in records, atBest = order.compare(latest, best) == 0,
        recordSetIds = records,
        estimates = estimates,
        trend = sessionTrend(visible.map { it.first }) { scores.getValue(it.single().setId) },
    )
}

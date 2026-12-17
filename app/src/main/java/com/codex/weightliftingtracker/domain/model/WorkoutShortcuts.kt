package com.codex.weightliftingtracker.domain.model

// Reuse actual performance, never the prior effort, notes or completion state.
fun ActiveSessionExercise.previousSetSuggestions(): Map<Long, ActiveSessionSet> {
    val prior = previousPerformance?.sets?.groupBy { it.setIndex } ?: return emptyMap()
    return buildMap {
        for (row in sets) {
            if (row.completed || row.isWarmup || row.actualReps != null || row.actualDurationSeconds != null ||
                row.externalLoadKg != null || row.rpe != null || row.rir != null || !row.note.isNullOrBlank()) continue
            val previous = prior[row.setIndex]?.singleOrNull() ?: continue
            if (previous.trackingType != trackingType || previous.limbMode != limbMode ||
                previous.equipmentBaseWeightKg != equipmentBaseWeightKg || previous.equipmentName != equipmentName) continue
            val proposed = when (trackingType) {
                TrackingType.WEIGHT_REPS, TrackingType.BODYWEIGHT_LOAD ->
                    row.copy(externalLoadKg = previous.externalLoadKg, actualReps = previous.reps)
                TrackingType.DURATION -> row.copy(actualDurationSeconds = previous.seconds)
                TrackingType.REPS_ONLY -> row.copy(actualReps = previous.reps)
            }
            if (proposed.canComplete(trackingType, equipmentBaseWeightKg)) put(row.id, proposed)
        }
    }
}

// Don't turn an overnight interruption into hours of training. A checkmark
// checkpoints the elapsed time; an unverified gap needs explicit resumption.
const val STALE_INTERVAL = 6L * 60 * 60 * 1000

fun elapsedMillis(accumulated: Long, started: Long?, now: Long): Long =
    accumulated + (started?.let { (now - it).takeIf { gap -> gap in 0 until STALE_INTERVAL } } ?: 0L)

fun ActiveSession.stale(now: Long) = timerStartedAt?.let { now - it >= STALE_INTERVAL } == true

val ActiveSessionExercise.unfinished: Boolean get() = sets.any { !it.completed }

fun List<ActiveSessionExercise>.nextUnfinished(after: Int): Int? {
    val order = (1 until size).map { (after + it) % size }
    return order.firstOrNull { !this[it].skipped && this[it].unfinished }
        ?: order.firstOrNull { this[it].unfinished }
}

fun List<ActiveSessionExercise>.resumeIndex(savedId: Long?): Int {
    val saved = indexOfFirst { it.id == savedId }
    return if (saved >= 0) saved else indexOfFirst { it.unfinished && !it.skipped }.takeIf { it >= 0 }
        ?: indexOfFirst { it.unfinished }.coerceAtLeast(0)
}

fun ActiveSessionSet.canReceive(source: ActiveSessionSet): Boolean =
    setIndex > source.setIndex && !completed && !isWarmup && actualReps == null &&
        actualDurationSeconds == null && note.isNullOrBlank() && rpe == null && rir == null &&
        (externalLoadKg == null || externalLoadKg == source.externalLoadKg) &&
        (bodyweightKgSnapshot == null || bodyweightKgSnapshot == source.bodyweightKgSnapshot)

fun ActiveSessionSet.withPerformance(source: ActiveSessionSet) = copy(
    externalLoadKg = source.externalLoadKg,
    actualReps = source.actualReps,
    actualDurationSeconds = source.actualDurationSeconds,
    bodyweightKgSnapshot = source.bodyweightKgSnapshot,
    performedSideCount = source.performedSideCount,
)

val restIntervals = listOf(0, 30, 60, 90, 120, 180, 300)

data class RestPeriod(
    val sessionId: Long,
    val setId: Long,
    val endsAt: Long,
) {
    fun secondsLeft(now: Long): Long = ((endsAt - now).coerceAtLeast(0) + 999) / 1000

    fun extend(now: Long) = copy(endsAt = maxOf(endsAt, now) + 15_000)
}

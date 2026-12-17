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

val restIntervals = listOf(0, 30, 60, 90, 120, 180, 300)

data class RestPeriod(
    val sessionId: Long,
    val setId: Long,
    val endsAt: Long,
) {
    fun secondsLeft(now: Long): Long = ((endsAt - now).coerceAtLeast(0) + 999) / 1000

    fun extend(now: Long) = copy(endsAt = maxOf(endsAt, now) + 15_000)
}

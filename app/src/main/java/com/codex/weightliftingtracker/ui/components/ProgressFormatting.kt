package com.codex.weightliftingtracker.ui.components

import com.codex.weightliftingtracker.domain.model.BestMetric
import com.codex.weightliftingtracker.domain.model.BestSet
import com.codex.weightliftingtracker.domain.model.LiftProgress
import com.codex.weightliftingtracker.domain.model.UnitPreference
import kotlin.math.abs

private fun reps(count: Int) = if (count == 1) "1 rep" else "$count reps"

fun BestSet.display(unit: UnitPreference): String = when (metric) {
    BestMetric.TOTAL_KG -> "${formatWeight(value, unit)} × $reps"
    BestMetric.ADDED_KG -> "+${formatWeight(value, unit)} × $reps"
    BestMetric.REPS -> reps(value.toInt())
    BestMetric.SECONDS -> "${value.toInt()} s"
}

fun BestSet.changeFrom(previous: BestSet, unit: UnitPreference): String {
    val difference = value - previous.value
    val repChange = (reps ?: 0) - (previous.reps ?: 0)
    if (abs(difference) < 0.001) {
        if (repChange == 0) return "Matched"
        return (if (repChange > 0) "+" else "-") + reps(abs(repChange))
    }
    val amount = when (metric) {
        BestMetric.TOTAL_KG, BestMetric.ADDED_KG -> formatWeight(abs(difference), unit)
        BestMetric.REPS -> reps(abs(difference.toInt()))
        BestMetric.SECONDS -> "${abs(difference.toInt())} s"
    }
    return (if (difference > 0) "+" else "-") + amount
}

fun LiftProgress.benchmark(unit: UnitPreference): String {
    if (!atBest) {
        return "Match your best: ${best.display(unit)}"
    }
    val next = best.reps?.let { best.copy(reps = it + 1) } ?: best.copy(value = best.value + 1)
    return "Next record: ${next.display(unit)}"
}

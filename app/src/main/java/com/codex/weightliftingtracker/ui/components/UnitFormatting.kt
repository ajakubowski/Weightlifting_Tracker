package com.codex.weightliftingtracker.ui.components

import com.codex.weightliftingtracker.domain.model.UnitPreference
import java.math.BigDecimal
import java.math.RoundingMode

private const val POUNDS_PER_KILOGRAM = 2.2046226218

fun unitLabel(unitPreference: UnitPreference): String = when (unitPreference) {
    UnitPreference.KG -> "kg"
    UnitPreference.LB -> "lb"
}

fun toDisplayWeight(valueKg: Double?, unitPreference: UnitPreference): Double? = valueKg?.let {
    when (unitPreference) {
        UnitPreference.KG -> it
        UnitPreference.LB -> it * POUNDS_PER_KILOGRAM
    }
}

fun toStoredWeight(value: Double, unitPreference: UnitPreference): Double = when (unitPreference) {
    UnitPreference.KG -> value
    UnitPreference.LB -> value / POUNDS_PER_KILOGRAM
}

fun parseWeightInput(input: String, unitPreference: UnitPreference): Double? =
    input.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }?.let { toStoredWeight(it, unitPreference) }

fun formatWeightInput(valueKg: Double?, unitPreference: UnitPreference): String =
    toDisplayWeight(valueKg, unitPreference)?.let { formatNumber(it) }.orEmpty()

fun formatWeight(valueKg: Double?, unitPreference: UnitPreference): String =
    "${formatNumber(toDisplayWeight(valueKg, unitPreference) ?: 0.0)} ${unitLabel(unitPreference)}"

fun formatNumber(value: Double): String =
    BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

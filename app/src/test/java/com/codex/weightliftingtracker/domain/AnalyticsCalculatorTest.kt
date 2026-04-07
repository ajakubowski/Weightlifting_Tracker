package com.codex.weightliftingtracker.domain

import com.codex.weightliftingtracker.analytics.calculateVolumeKg
import com.codex.weightliftingtracker.analytics.currentTrainingStreak
import com.codex.weightliftingtracker.analytics.estimatedOneRepMaxKg
import com.codex.weightliftingtracker.analytics.normalizeName
import com.codex.weightliftingtracker.domain.model.TrackingType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalyticsCalculatorTest {
    @Test
    fun `bodyweight load volume includes bodyweight and side count`() {
        val volume = calculateVolumeKg(
            trackingType = TrackingType.BODYWEIGHT_LOAD,
            externalLoadKg = 10.0,
            equipmentBaseWeightKg = null,
            bodyweightKgSnapshot = 80.0,
            reps = 5,
            performedSideCount = 2,
        )

        assertEquals(900.0, volume, 0.001)
    }

    @Test
    fun `estimated one rep max uses epley style formula`() {
        val estimated = estimatedOneRepMaxKg(
            trackingType = TrackingType.WEIGHT_REPS,
            externalLoadKg = 100.0,
            equipmentBaseWeightKg = null,
            bodyweightKgSnapshot = null,
            reps = 5,
        )

        assertEquals(116.666, estimated ?: 0.0, 0.01)
    }

    @Test
    fun `name normalization trims collapses spaces and lowercases`() {
        assertEquals("barbell bench press", normalizeName("  Barbell   Bench   Press "))
    }

    @Test
    fun `weight reps estimated max includes equipment base weight`() {
        val estimated = estimatedOneRepMaxKg(
            trackingType = TrackingType.WEIGHT_REPS,
            externalLoadKg = 60.0,
            equipmentBaseWeightKg = 20.0,
            bodyweightKgSnapshot = null,
            reps = 5,
        )

        assertEquals(93.333, estimated ?: 0.0, 0.01)
    }

    @Test
    fun `streak counts consecutive recent training days`() {
        val now = System.currentTimeMillis()
        val day = 24 * 60 * 60 * 1000L
        val streak = currentTrainingStreak(
            listOf(
                now,
                now - day,
                now - (2 * day),
                now - (4 * day),
            ),
        )

        assertTrue(streak >= 3)
    }
}

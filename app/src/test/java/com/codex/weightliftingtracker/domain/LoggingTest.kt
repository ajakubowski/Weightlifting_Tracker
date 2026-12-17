package com.codex.weightliftingtracker.domain

import com.codex.weightliftingtracker.analytics.calculateVolumeKg
import com.codex.weightliftingtracker.analytics.estimatedOneRepMaxKg
import com.codex.weightliftingtracker.domain.model.ActiveSessionSet
import com.codex.weightliftingtracker.domain.model.ActiveSessionExercise
import com.codex.weightliftingtracker.domain.model.PreviousPerformance
import com.codex.weightliftingtracker.domain.model.PreviousPerformanceSet
import com.codex.weightliftingtracker.domain.model.LimbMode
import com.codex.weightliftingtracker.domain.model.RestPeriod
import com.codex.weightliftingtracker.domain.model.previousSetSuggestions
import com.codex.weightliftingtracker.domain.model.TrackingType
import com.codex.weightliftingtracker.domain.model.UnitPreference
import com.codex.weightliftingtracker.domain.model.canComplete
import com.codex.weightliftingtracker.ui.components.formatWeightInput
import com.codex.weightliftingtracker.ui.components.parseWeightInput
import org.junit.Assert.*
import org.junit.Test
import com.codex.weightliftingtracker.domain.model.nextUnfinished
import com.codex.weightliftingtracker.domain.model.resumeIndex
import com.codex.weightliftingtracker.analytics.personalRecords
import com.codex.weightliftingtracker.domain.model.ActiveSession
import com.codex.weightliftingtracker.domain.model.BestMetric
import com.codex.weightliftingtracker.domain.model.BestSet
import com.codex.weightliftingtracker.domain.model.WorkoutStatus
import com.codex.weightliftingtracker.ui.components.changeFrom

class LoggingTest {
    private val empty = ActiveSessionSet(1, 1, "8", null, null, null, null, null, null, false, false, 1, null)

    private val prior = PreviousPerformanceSet(
        setIndex = 2, equipmentName = "Bar", limbMode = LimbMode.BILATERAL, externalLoadKg = 30.0,
        equipmentBaseWeightKg = 20.0, bodyweightKgSnapshot = null, reps = 8, seconds = null,
        trackingType = TrackingType.WEIGHT_REPS,
    )
    private val lift = ActiveSessionExercise(
        id = 1L, exerciseId = 1L, exerciseName = "Press", equipmentName = "Bar", equipmentBaseWeightKg = 20.0,
        trackingType = TrackingType.WEIGHT_REPS, limbMode = LimbMode.BILATERAL, sortOrder = 0,
        prescribedSets = 2, prescribedRepText = "8", notes = null, previousPerformance = PreviousPerformance(100, listOf(prior)),
        lastLoggedWeightKg = 50.0, maxLoggedWeightKg = 50.0, sets = listOf(empty, empty.copy(id = 2, setIndex = 2)),
    )

    private fun records(vararg lifts: ActiveSessionExercise) = ActiveSession(
        1, "Test", "Test", 0, null, lifts.size, WorkoutStatus.ACTIVE, null, lifts.toList(),
    ).personalRecords()

    @Test fun recordsRespectTiesWarmupsUndoAndRepeatedLifts() {
        val priorBest = BestSet(BestMetric.TOTAL_KG, 50.0, 8)
        val tie = empty.copy(externalLoadKg = 30.0000001, actualReps = 8, completed = true)
        val better = tie.copy(id = 2L, actualReps = 9)
        val heavier = tie.copy(id = 3L, externalLoadKg = 31.0, actualReps = 2)
        assertTrue(records(lift.copy(sets = listOf(better))).isEmpty())
        val baseline = lift.copy(pastBests = mapOf(priorBest.metric to priorBest),
            sets = listOf(tie, better.copy(isWarmup = true), heavier.copy(completed = false)))
        assertTrue(records(baseline).isEmpty())
        val first = baseline.copy(sets = listOf(tie, better))
        val second = baseline.copy(id = 2L, sets = listOf(heavier))
        assertEquals(setOf(3L), records(first, second).keys)
        val restored = records(first, second.copy(sets = listOf(heavier.copy(completed = false))))
        assertEquals("+1 rep", restored.getValue(2L).score.changeFrom(priorBest, UnitPreference.LB))
    }

    @Test fun recordsCompareBodyweightWithAssistanceRepsAndHoldsSeparately() {
        val done = empty.copy(completed = true, actualReps = 10, externalLoadKg = -10.0, bodyweightKgSnapshot = 80.0)
        val body = lift.copy(equipmentBaseWeightKg = null, trackingType = TrackingType.BODYWEIGHT_LOAD,
            sets = listOf(done), pastBests = mapOf(BestMetric.TOTAL_KG to BestSet(BestMetric.TOTAL_KG, 65.0, 10)))
        assertEquals(70.0, records(body).getValue(1L).score.value, 0.001)
        assertTrue(records(body.copy(sets = listOf(done.copy(bodyweightKgSnapshot = null)))).isEmpty())
        val reps = body.copy(pastBests = mapOf(BestMetric.REPS to BestSet(BestMetric.REPS, 8.0)),
            sets = listOf(empty.copy(completed = true, actualReps = 10)))
        assertEquals(BestMetric.REPS, records(reps).getValue(1L).score.metric)
        assertEquals(BestMetric.REPS, records(reps.copy(trackingType = TrackingType.REPS_ONLY)).getValue(1L).score.metric)
        val hold = lift.copy(trackingType = TrackingType.DURATION,
            sets = listOf(empty.copy(completed = true, actualDurationSeconds = 22)),
            pastBests = mapOf(BestMetric.SECONDS to BestSet(BestMetric.SECONDS, 18.0)))
        val record = records(hold).getValue(1L)
        assertEquals("+4 s", record.score.changeFrom(record.previous, UnitPreference.KG))
    }

    @Test fun unfinishedLiftsComeBeforeSkippedAndCompletedLifts() {
        val completed = lift.copy(sets = listOf(empty.copy(completed = true)))
        val order = listOf(completed, lift.copy(id = 2, skipped = true), lift.copy(id = 3))
        assertEquals(2, order.resumeIndex(null))
        assertEquals(1, order.resumeIndex(2))
        assertEquals(2, order.nextUnfinished(0))
        assertEquals(1, order.nextUnfinished(2))
        assertNull(listOf(completed, lift).nextUnfinished(1))
    }

    @Test fun previousEntriesOnlyFillCompatibleEmptyRowsAtTheSameIndex() {
        val suggestions = lift.previousSetSuggestions()
        assertEquals(setOf(2L), suggestions.keys)
        assertEquals(8, suggestions.getValue(2).actualReps)
        assertEquals(30.0, suggestions.getValue(2).externalLoadKg!!, 0.001)
        assertFalse(suggestions.getValue(2).completed)
        assertTrue(lift.copy(equipmentBaseWeightKg = 10.0).previousSetSuggestions().isEmpty())
        assertTrue(lift.copy(limbMode = LimbMode.PER_SIDE).previousSetSuggestions().isEmpty())
        assertTrue(lift.copy(trackingType = TrackingType.REPS_ONLY).previousSetSuggestions().isEmpty())
        val second = lift.sets.last()
        for (edited in listOf(second.copy(externalLoadKg = 2.0), second.copy(note = "Light"), second.copy(completed = true))) {
            assertTrue(lift.copy(sets = listOf(edited)).previousSetSuggestions().isEmpty())
        }
    }

    @Test fun assistanceUsesTodaysBodyweightAndTimedSetsCopySecondsOnly() {
        val pull = prior.copy(trackingType = TrackingType.BODYWEIGHT_LOAD, externalLoadKg = -10.0, bodyweightKgSnapshot = 65.0)
        val body = lift.copy(trackingType = pull.trackingType, previousPerformance = PreviousPerformance(100, listOf(pull)),
            sets = listOf(lift.sets.last().copy(bodyweightKgSnapshot = 70.0)))
        val copied = body.previousSetSuggestions().getValue(2)
        assertEquals(70.0, copied.bodyweightKgSnapshot!!, 0.001)
        assertEquals(-10.0, copied.externalLoadKg!!, 0.001)
        val hold = prior.copy(trackingType = TrackingType.DURATION, seconds = 20)
        val timed = lift.copy(trackingType = hold.trackingType, previousPerformance = PreviousPerformance(100, listOf(hold)))
            .previousSetSuggestions().getValue(2)
        assertEquals(20, timed.actualDurationSeconds)
        assertNull(timed.actualReps)
        assertNull(timed.externalLoadKg)
    }

    @Test fun restUsesDeadlineAcrossBackgroundTimeAndAllowsExtension() {
        val rest = RestPeriod(1, 2, 90_000)
        assertEquals(90L, rest.secondsLeft(100))
        assertEquals(1L, rest.secondsLeft(89_999))
        assertEquals(0L, rest.secondsLeft(200_000))
        assertEquals(45L, rest.extend(60_000).secondsLeft(60_000))
        assertEquals(15L, rest.extend(200_000).secondsLeft(200_000))
    }

    @Test fun partialInputsCannotCountUntilTheRequiredFieldsArePresent() {
        assertFalse(empty.canComplete(TrackingType.WEIGHT_REPS, 20.0))
        val reps = empty.copy(actualReps = 8)
        assertFalse(reps.canComplete(TrackingType.WEIGHT_REPS, null))
        assertTrue(reps.canComplete(TrackingType.WEIGHT_REPS, 20.0))
        assertTrue(reps.canComplete(TrackingType.REPS_ONLY, null))
        assertTrue(reps.canComplete(TrackingType.BODYWEIGHT_LOAD, null))
        assertFalse(reps.canComplete(TrackingType.DURATION, null))
        assertTrue(empty.copy(actualDurationSeconds = 20).canComplete(TrackingType.DURATION, null))
    }

    @Test fun imperialInputsRoundTripWithCommaOrDecimal() {
        val kg = parseWeightInput("95,25", UnitPreference.LB)
        assertEquals("95.25", formatWeightInput(kg, UnitPreference.LB))
        assertEquals("43.2", formatWeightInput(kg, UnitPreference.KG))
        assertNull(parseWeightInput(".", UnitPreference.LB))
        assertNull(parseWeightInput("NaN", UnitPreference.KG))
    }

    @Test fun assistanceReducesVolumeWithoutGoingNegativeOrCreatingFalseMaxima() {
        val type = TrackingType.BODYWEIGHT_LOAD
        assertEquals(210.0, calculateVolumeKg(type, -10.0, null, 80.0, 3, 1), 0.001)
        assertEquals(0.0, calculateVolumeKg(type, -10.0, null, 80.0, 3, 1, false), 0.001)
        assertNull(estimatedOneRepMaxKg(type, -10.0, null, null, 3))
        assertNull(estimatedOneRepMaxKg(type, 10.0, null, null, 3))
        assertNull(estimatedOneRepMaxKg(type, 25.0, null, 80.0, 13))
    }
}

package com.codex.weightliftingtracker

import androidx.room.Room
import com.codex.weightliftingtracker.analytics.personalRecords
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.codex.weightliftingtracker.data.local.database.TrackerDatabase
import com.codex.weightliftingtracker.data.repository.AnalyticsRepositoryImpl
import com.codex.weightliftingtracker.data.repository.EquipmentRepositoryImpl
import com.codex.weightliftingtracker.data.repository.ExerciseRepositoryImpl
import com.codex.weightliftingtracker.data.repository.ExportRepositoryImpl
import com.codex.weightliftingtracker.data.repository.HistoryRepositoryImpl
import com.codex.weightliftingtracker.data.repository.SessionRepositoryImpl
import com.codex.weightliftingtracker.data.repository.TemplateRepositoryImpl
import com.codex.weightliftingtracker.domain.model.AnalyticsRange
import com.codex.weightliftingtracker.export.LibraryBackup
import com.codex.weightliftingtracker.domain.model.EquipmentDraft
import com.codex.weightliftingtracker.domain.model.ExerciseDraft
import com.codex.weightliftingtracker.domain.model.WorkoutStatus
import com.codex.weightliftingtracker.domain.usecase.GetSuggestedNextTemplateUseCase
import com.codex.weightliftingtracker.domain.usecase.SeedStarterProgramUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkoutFlowTest {
    private val app = ApplicationProvider.getApplicationContext<TrackerApplication>()
    private val db = Room.inMemoryDatabaseBuilder(app, TrackerDatabase::class.java).build()
    private val plans = TemplateRepositoryImpl(db)
    private val library = ExerciseRepositoryImpl(db.libraryDao())
    private val equipment = EquipmentRepositoryImpl(db.libraryDao())
    private val seed = SeedStarterProgramUseCase(app, db, plans, library, equipment)
    private val settings = app.container.settingsRepository
    private val sessions = SessionRepositoryImpl(db, db.libraryDao(), db.templateDao(), db.sessionDao())
    private val history = HistoryRepositoryImpl(db.sessionDao(), settings)
    private val analytics = AnalyticsRepositoryImpl(db.sessionDao(), db.libraryDao(), settings)
    private val exports = ExportRepositoryImpl(db.templateDao(), db.libraryDao(), db.sessionDao(), settings)

    @Before fun start() = runBlocking { seed() }
    @After fun close() = db.close()

    @Test fun starterIsIdempotentAndRestoresWithoutErasingCustomData() = runBlocking {
        val days = plans.observeTemplates().first()
        assertEquals(4, days.size)
        assertTrue(days.all { it.exerciseCount == 6 })
        val first = days.first().id
        val copy = plans.duplicateTemplate(first)
        plans.archiveTemplate(first, true)
        seed()
        assertTrue(plans.observeTemplates().first().first { it.id == first }.isArchived)
        plans.deleteTemplate(days.last().id)
        seed(force = true)
        seed(force = true)
        assertEquals(5, plans.observeTemplates().first().size)
        assertNotNull(plans.getTemplateDetail(copy))
        assertFalse(plans.observeTemplates().first().any { it.isArchived })
        assertEquals(24, library.observeExercises().first().size)
        assertTrue(runCatching { equipment.saveEquipment(EquipmentDraft(name = "  BARBELL ")) }.exceptionOrNull() is IllegalArgumentException)
    }

    @Test fun restoreRemapsEquipmentAndKeepsBothConflictingBars() = runBlocking {
        val backup = LibraryBackup(db, equipment, library)
        val bar = equipment.saveEquipment(EquipmentDraft(name = "Curl bar", baseWeightKg = 9.07))
        val curl = library.saveExercise(ExerciseDraft(name = "Preacher curl", equipmentId = bar, category = "Arms"))
        library.archiveExercise(curl, true)
        val json = backup.export()
        assertFalse(JSONObject(json).has("sessions"))
        val legacy = JSONObject(exports.exportJson()).apply { remove("formatVersion") }
        assertTrue(backup.preview(legacy.toString().byteInputStream()).empty)

        val destination = Room.inMemoryDatabaseBuilder(app, TrackerDatabase::class.java).build()
        try {
            val localGear = EquipmentRepositoryImpl(destination.libraryDao())
            val localLifts = ExerciseRepositoryImpl(destination.libraryDao())
            val local = LibraryBackup(destination, localGear, localLifts)
            val heavy = localGear.saveEquipment(EquipmentDraft(name = "Curl bar", baseWeightKg = 14.0))
            localLifts.saveExercise(ExerciseDraft(name = "Preacher curl", equipmentId = heavy))
            val plan = local.preview(json.byteInputStream())
            assertEquals(2, plan.renamed.size)
            assertEquals(1, localLifts.observeExercises().first().size)
            local.merge(plan)
            val all = localLifts.observeExercises(true).first()
            val imported = all.single { it.name.startsWith("Preacher curl (import") }
            assertEquals(9.07, imported.equipmentBaseWeightKg!!, 0.001)
            assertTrue(imported.isArchived)
            assertEquals("Arms", imported.category)
            assertEquals(14.0, all.single { it.name == "Preacher curl" }.equipmentBaseWeightKg!!, 0.001)
            assertTrue(local.preview(json.byteInputStream()).empty)
            assertEquals(0, destination.templateDao().countTemplates())
            val broken = JSONObject(json)
            broken.getJSONArray("exercises").getJSONObject(0).put("equipmentId", -1)
            assertTrue(runCatching { local.preview(broken.toString().byteInputStream()) }.isFailure)
            assertEquals(all, localLifts.observeExercises(true).first())
        } finally {
            destination.close()
        }
    }

    @Test fun quickWorkoutCountsInHistoryWithoutChangingRotationOrSavingATemplate() = runBlocking {
        val days = plans.observeTemplates().first()
        val next = GetSuggestedNextTemplateUseCase(db.sessionDao())
        val planned = next(days)
        val lifts = library.observeExercises().first()
        val ids = listOf(lifts[3].id, lifts[0].id)
        assertTrue(runCatching { sessions.startQuickWorkout(ids + -1L) }.isFailure)
        assertNull(sessions.observeActiveSession().first())
        val sessionId = sessions.startQuickWorkout(ids)
        assertEquals(sessionId, sessions.startQuickWorkout(ids))
        val session = sessions.observeActiveSession().first()!!
        assertEquals(ids, session.exercises.map { it.exerciseId })
        assertEquals(2, session.plannedExerciseCount)
        sessions.addExercises(sessionId, listOf(lifts[1].id, lifts[2].id))
        assertEquals(4, sessions.observeActiveSession().first()!!.exercises.size)
        sessions.updateSet(session.exercises[0].sets.first().copy(externalLoadKg = 25.0, actualReps = 6, completed = true))
        sessions.finishSession(sessionId)
        assertEquals("Quick workout", history.observeHistory().first().single().workoutName)
        assertEquals(1, analytics.observeDashboard(AnalyticsRange.ALL).first().workoutCount)
        assertEquals(days, plans.observeTemplates().first())
        assertEquals(planned, next(days))
    }

    @Test fun resumeCopyRemoveAndAbandon() = runBlocking {
        val days = plans.observeTemplates().first()
        val id = sessions.startSessionFromTemplate(days.first().id)
        assertEquals(id, sessions.startSessionFromTemplate(days.last().id))
        val exercise = sessions.observeActiveSession().first()!!.exercises.first()
        sessions.updateSessionNotes(id, "Quick session")
        sessions.updateExerciseNotes(exercise.id, "Long pause")
        sessions.updateSet(exercise.sets.first().copy(
            actualReps = 8, externalLoadKg = 20.0, completed = true, rpe = 7.5, rir = 2, note = "Warm",
        ))
        assertEquals(exercise.sets[1].id, sessions.copyLastSet(exercise.id))
        val resumed = sessions.observeActiveSession().first()!!
        assertEquals("Quick session", resumed.notes)
        assertEquals("Long pause", resumed.exercises.first().notes)
        val copied = resumed.exercises.first().sets[1]
        assertEquals(8, copied.actualReps)
        assertEquals(20.0, copied.externalLoadKg!!, 0.001)
        assertNull(copied.note)
        assertNull(copied.rpe)
        assertNull(copied.rir)
        assertFalse(copied.completed)
        sessions.removeSet(copied.id)
        sessions.addSet(exercise.id)
        assertEquals(listOf(1, 2, 3, 4), db.sessionDao().getSetsForExercise(exercise.id).map { it.setIndex })
        sessions.abandonSession(id)
        assertNull(sessions.observeActiveSession().first())
        assertTrue(history.observeHistory().first().isEmpty())
        assertEquals(1, exports.exportCsv().trim().lines().size)
    }

    @Test fun repeatIgnoresUncheckedDraftsAndTimerExcludesLongGaps() = runBlocking {
        val id = sessions.startSessionFromTemplate(plans.observeTemplates().first().first().id)
        val original = sessions.observeSession(id).first()!!
        val lift = original.exercises.first()
        val rows = lift.sets
        sessions.updateSet(rows[0].copy(actualReps = 8, externalLoadKg = 50.0, completed = true))
        sessions.updateSet(rows[1].copy(actualReps = 3, externalLoadKg = 30.0))
        assertEquals(rows[2].id, sessions.copyLastSet(lift.id))
        val copied = db.sessionDao().getSetsForExercise(lift.id)
        assertEquals(3, copied[1].actualReps)
        assertEquals(8, copied[2].actualReps)
        assertFalse(copied[2].completed)
        sessions.setSkipped(lift.id, true)
        assertTrue(sessions.observeSession(id).first()!!.exercises.first().skipped)
        db.sessionDao().setClock(id, 5000L, 1000L)
        sessions.setClock(id, false, 11000L)
        sessions.setClock(id, true, 50000L)
        sessions.setClock(id, false, 100000000L)
        sessions.finishSession(id)
        assertEquals(15L, db.sessionDao().getSession(id)!!.durationSeconds)
    }

    @Test fun comparisonsKeepOlderBenchmarksOutsideTheDateFilter() = runBlocking {
        val plan = plans.observeTemplates().first().first().id
        suspend fun log(kg: Double, reps: Int, old: Boolean = false): Long {
            val id = sessions.startSessionFromTemplate(plan)
            val lift = sessions.observeSession(id).first()!!.exercises.first()
            val set = lift.sets.first()
            sessions.updateSet(set.copy(externalLoadKg = kg, actualReps = reps, completed = true))
            sessions.updateSet(lift.sets[1].copy(externalLoadKg = 99.0, actualReps = 2, isWarmup = true, completed = true))
            if (old) db.sessionDao().finishSession(id, WorkoutStatus.COMPLETED, 1000L, 60)
            else sessions.finishSession(id)
            return set.id
        }
        log(40.0, 5, old = true)
        log(35.0, 6)
        val recent = analytics.observeDashboard(AnalyticsRange.DAYS_30).first()
        assertEquals(1, recent.workoutCount)
        val lower = recent.progress.single()
        assertFalse(lower.latestIsRecord)
        assertEquals(lower.previous, lower.best)
        assertEquals(5.0, lower.best.value - lower.latest.value, 0.001)
        val winner = log(40.0, 6)
        val improved = analytics.observeDashboard(AnalyticsRange.DAYS_30).first().progress.single()
        assertTrue(improved.latestIsRecord)
        assertEquals(lower.latest, improved.previous)
        assertEquals(setOf(winner), improved.recordSetIds)
        assertEquals(2, improved.trend.size)
        assertEquals(improved.latest.value, improved.trend.last().value.toDouble(), 0.001)
        val full = analytics.observeExerciseInsight(improved.exerciseId).first()!!
        assertEquals(3, full.progress!!.trend.size)
        assertEquals(improved.latest, full.progress!!.latest)
        val winningSession = full.history.first { it.setId == winner }.sessionId
        log(40.0, 6)
        val tie = analytics.observeDashboard(AnalyticsRange.ALL).first().progress.single()
        assertFalse(tie.latestIsRecord)
        assertEquals(setOf(winner), tie.recordSetIds)
        val replay = sessions.observeSession(winningSession).first()!!
        assertEquals(setOf(winner), replay.personalRecords().keys)
    }

    @Test fun partialWorkoutTrendsAndSnapshotsSurviveRenamesAndDeletion() = runBlocking {
        val days = plans.observeTemplates().first()
        val next = GetSuggestedNextTemplateUseCase(db.sessionDao())
        val plan = next(days)!!
        val id = sessions.startSessionFromTemplate(plan.id)
        val lift = sessions.observeSession(id).first()!!.exercises.first()
        val bar = lift.equipmentBaseWeightKg!!
        sessions.updateSet(lift.sets[0].copy(externalLoadKg = 20.0, actualReps = 5, completed = true, note = "Set, one"))
        sessions.updateSet(lift.sets[1].copy(externalLoadKg = 10.0, actualReps = 15, completed = true))
        sessions.updateSet(lift.sets[2].copy(externalLoadKg = 99.0, actualReps = 1))
        sessions.finishSession(id)
        sessions.updateSet(lift.sets.first().copy(completed = false))
        sessions.removeSet(lift.sets.first().id)
        sessions.addSet(lift.id)
        assertNull(sessions.copyLastSet(lift.id))
        assertEquals(4, sessions.observeSession(id).first()!!.exercises.first().sets.size)
        assertEquals(days[1].id, next(days)!!.id)
        val volume = (bar + 20) * 5 + (bar + 10) * 15
        val logged = history.observeHistory().first().single()
        assertEquals(listOf(lift.exerciseName), logged.exerciseNames)
        assertEquals(listOf("Barbell"), logged.equipmentNames)
        assertEquals(2, logged.totalSets)
        assertEquals(volume, logged.totalVolumeKg, 0.001)
        assertEquals(volume, analytics.observeDashboard(AnalyticsRange.ALL).first().totalVolumeKg, 0.001)
        val insight = analytics.observeExerciseInsight(lift.exerciseId).first()!!
        assertEquals(volume, insight.volumes.single().value.toDouble(), 0.001)
        assertEquals(1, insight.progress!!.estimates.size)
        assertEquals(3, exports.exportCsv().trim().lines().size)
        assertTrue(exports.exportCsv().contains("\"Set, one\""))
        assertEquals(6, JSONObject(exports.exportJson()).getJSONArray("sessions").getJSONObject(0).getInt("plannedExerciseCount"))

        val barId = insight.exercise.equipmentId!!
        equipment.saveEquipment(EquipmentDraft(id = barId, name = "New bar", baseWeightKg = 10.0))
        library.saveExercise(ExerciseDraft(id = lift.exerciseId, name = "New name", equipmentId = barId))
        sessions.startSessionFromTemplate(plan.id)
        val updated = sessions.observeActiveSession().first()!!.exercises.first()
        assertEquals("New name", updated.exerciseName)
        assertEquals(bar + 10, updated.lastLoggedWeightKg!!, 0.001)
        assertEquals(bar + 20, updated.maxLoggedWeightKg!!, 0.001)
        assertFalse(library.safeDeleteExercise(lift.exerciseId))
        assertTrue(library.getExercise(lift.exerciseId)!!.isArchived)
        plans.deleteTemplate(plan.id)
        val original = sessions.observeSession(id).first()!!
        assertEquals(WorkoutStatus.COMPLETED, original.status)
        assertEquals(lift.exerciseName, original.exercises.first().exerciseName)
        assertEquals(bar, original.exercises.first().equipmentBaseWeightKg!!, 0.001)
        assertEquals(6, original.plannedExerciseCount)
        assertNull(history.observeHistory().first().single().templateId)
    }
}

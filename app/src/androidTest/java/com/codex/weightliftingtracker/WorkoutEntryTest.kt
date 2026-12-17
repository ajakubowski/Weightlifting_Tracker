package com.codex.weightliftingtracker

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.codex.weightliftingtracker.data.local.database.TrackerDatabase
import com.codex.weightliftingtracker.data.repository.SettingsRepository
import com.codex.weightliftingtracker.di.AppContainer
import com.codex.weightliftingtracker.domain.model.SettingsState
import com.codex.weightliftingtracker.ui.navigation.TrackerApp
import com.codex.weightliftingtracker.ui.theme.WeightliftingTrackerTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import com.codex.weightliftingtracker.domain.model.RestPeriod
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.After
import org.junit.Test

class WorkoutEntryTest {
    @get:Rule val ui = createComposeRule()

    private lateinit var database: TrackerDatabase

    @After fun close() {
        ui.runOnIdle { if (::database.isInitialized) database.close() }
    }

    private fun waitFor(label: String) = ui.waitUntil(5_000) {
        ui.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
    }

    private fun launch(seedPrior: Boolean = false, shortcuts: Boolean = false) {
        val app = ApplicationProvider.getApplicationContext<TrackerApplication>()
        database = Room.inMemoryDatabaseBuilder(app, TrackerDatabase::class.java).build()
        val preferences = object : SettingsRepository by app.container.settingsRepository {
            override val settings = MutableStateFlow(SettingsState(prepareNext = shortcuts, autoAdvance = shortcuts))
            override suspend fun updateEffort(show: Boolean) {
                settings.value = settings.value.copy(showEffort = show)
            }
            override suspend fun updateFocusedExercise(id: Long?) {
                settings.value = settings.value.copy(focusedExerciseId = id, oneExercise = id != null)
            }
            override suspend fun updateRestSeconds(seconds: Int) {
                settings.value = settings.value.copy(restSeconds = seconds)
            }
            override suspend fun updateRest(period: RestPeriod?) {
                settings.value = settings.value.copy(rest = period)
            }
        }
        val container = AppContainer(app, database, preferences)
        runBlocking {
            container.seedStarterProgram()
            if (seedPrior) {
                val id = container.templateRepository.observeTemplates().first().first().id
                val sessions = container.sessionRepository
                val prior = sessions.startSessionFromTemplate(id)
                val row = sessions.observeSession(prior).first()!!.exercises.first().sets.first()
                sessions.updateSet(row.copy(externalLoadKg = 20.41165665, actualReps = 6, completed = true, rpe = 6.0))
                sessions.finishSession(prior)
                sessions.startSessionFromTemplate(id)
            }
        }
        ui.setContent { WeightliftingTrackerTheme { TrackerApp(container) } }
        waitFor(if (seedPrior) "Resume workout" else "Start workout")
    }

    @Test fun discardRequiresConfirmationAndDoesNotDeleteLibrary() {
        launch(seedPrior = true)
        ui.onNodeWithText("Discard").performClick()
        ui.onNodeWithText("Cancel").performClick()
        ui.onNodeWithText("Resume workout").assertExists()
        ui.onNodeWithText("Discard").performClick()
        ui.onAllNodesWithText("Discard").filterToOne(hasAnyAncestor(isDialog())).performClick()
        waitFor("Quick workout")
        runBlocking {
            check(database.libraryDao().getExerciseRows(true).size == 24)
            check(database.sessionDao().getActiveSession() == null)
        }
    }

    @Test fun quickWorkoutRetainsSelectionsAcrossSearchAndPreservesOrder() {
        launch()
        ui.onNodeWithText("Quick workout").performClick()
        waitFor("Select exercises in order")
        ui.onNodeWithText("Barbell Bench Press").performClick()
        ui.onNodeWithText("Exercise, equipment or category").performTextInput("squat")
        ui.onNodeWithText("Barbell Back Squat").performClick()
        ui.onNodeWithText("Start workout (2)").assertIsDisplayed().performClick()
        waitFor("1. Barbell Bench Press")
        ui.onNodeWithContentDescription("Barbell Back Squat, 0 of 3 sets").performClick()
        waitFor("2. Barbell Back Squat")
    }

    @Test fun reusePreviousWithoutCompletionAndManageRest() {
        launch(seedPrior = true)
        ui.onNodeWithText("Resume workout").performClick()
        waitFor("Use last workout · 1 set")
        ui.onNodeWithText("Use last workout · 1 set").performClick()
        ui.onAllNodesWithText("Plates")[0].assertTextContains("45")
        ui.onAllNodesWithText("Reps")[0].assertTextContains("6")
        val done = ui.onNodeWithContentDescription("Complete set 1 of Barbell Bench Press")
        done.assertIsOff()
        ui.onNodeWithContentDescription("Rest timer, off").performClick()
        ui.onAllNodesWithText("1:30").filterToOne(hasAnyAncestor(isPopup())).performClick()
        ui.onNodeWithContentDescription("Rest timer, 90 seconds").assertExists()
        done.performScrollTo().performClick()
        waitFor("+15 s")
        ui.onNodeWithText("+15 s").performClick()
        done.performScrollTo().performClick()
        ui.waitUntil(5_000) { ui.onAllNodesWithText("Skip").fetchSemanticsNodes().isEmpty() }
        done.performScrollTo().performClick()
        waitFor("Skip")
        ui.onNodeWithContentDescription("Back to plan").performClick()
        waitFor("Resume workout")
        ui.onNodeWithText("Resume workout").performClick()
        waitFor("Resume timer")
        ui.onNodeWithText("Resume timer").performClick()
        waitFor("Skip")
        ui.onNodeWithText("Skip").performClick()
        ui.waitUntil(5_000) { ui.onAllNodesWithText("Skip").fetchSemanticsNodes().isEmpty() }
        done.assertIsOn()
    }

    @Test fun switchViewsKeepTheLiftAndResumeWithoutLosingEntries() {
        launch()
        ui.onNodeWithText("Start workout").performClick()
        waitFor("Plates")
        ui.onNodeWithText("One exercise").assertIsSelected()
        ui.onAllNodesWithText("Plates")[0].performTextInput("52.5")
        waitFor("Exercise 1 of 6 · 0/4 sets")
        ui.onNodeWithContentDescription("Previous exercise").assertIsNotEnabled()
        ui.onNodeWithContentDescription("Next exercise").performClick()
        waitFor("2. Landmine Shoulder Press")
        ui.onNodeWithText("1. Barbell Bench Press").assertDoesNotExist()
        ui.onNodeWithText("Full workout").performClick()
        ui.waitUntil(5000) { ui.onAllNodesWithContentDescription("Next exercise").fetchSemanticsNodes().isEmpty() }
        ui.onNodeWithText("2. Landmine Shoulder Press").assertIsDisplayed()
        ui.onNodeWithText("One exercise").performClick()
        waitFor("Exercise 2 of 6 · 0/3 sets")
        ui.onNodeWithContentDescription("Back to plan").performClick()
        waitFor("Resume workout")
        ui.onNodeWithText("Resume workout").performClick()
        waitFor("Resume timer")
        ui.onNodeWithText("Resume timer").performClick()
        waitFor("Exercise 2 of 6 · 0/3 sets")
        ui.onNodeWithContentDescription("Previous exercise").performClick()
        waitFor("Exercise 1 of 6 · 0/4 sets")
        ui.onAllNodesWithText("Plates")[0].assertTextContains("52.5")
        ui.onNodeWithText("Plan").performClick()
        ui.onNodeWithText("6. Overhead", substring = true).performScrollTo().performClick()
        waitFor("Exercise 6 of 6 · 0/3 sets")
        ui.onNodeWithContentDescription("Next exercise").assertIsNotEnabled()
    }

    @Test fun checkUndoAndFinishRecordThenInspectAnalytics() {
        launch(seedPrior = true)
        ui.onNodeWithText("Resume workout").performClick()
        waitFor("Plates")
        ui.onNodeWithText("One exercise").performClick()
        waitFor("Exercise 1 of 6 · 0/4 sets")
        ui.onAllNodesWithText("Plates")[0].performTextInput("55")
        ui.onAllNodesWithText("Reps")[0].performTextInput("6")
        val done = ui.onNodeWithContentDescription("Complete set 1 of Barbell Bench Press")
        done.performScrollTo().performClick()
        waitFor("Personal record · +10 lb")
        waitFor("Previous best: 90 lb × 6")
        done.performScrollTo().performClick()
        ui.onNodeWithText("Personal record · +10 lb").assertDoesNotExist()
        done.performScrollTo().performClick()
        ui.onNodeWithText("Full workout").performClick()
        waitFor("Personal record · +10 lb")
        ui.onNodeWithText("Finish").performClick()
        ui.onNodeWithText("Personal records: 1", substring = true).assertExists()
        ui.onAllNodesWithText("Finish").filterToOne(hasAnyAncestor(isDialog())).performClick()
        waitFor("Workout complete")
        ui.onNodeWithText("Done").performClick()
        waitFor("Start workout")
        ui.onNodeWithText("Analytics").performClick()
        val list = ui.onNode(hasScrollToIndexAction())
        waitFor("Workouts")
        list.performScrollToNode(hasText("Lift progress"))
        list.performScrollToNode(hasText("Below best"))
        ui.onNodeWithText("Below best").performScrollTo().performClick().assertIsSelected()
        val empty = "None of your latest sets fell below your best."
        list.performScrollToNode(hasText(empty))
        ui.onNodeWithText(empty).assertIsDisplayed()
        ui.onNodeWithText("New PRs").performScrollTo().performClick().assertIsSelected()
        list.performScrollToNode(hasText("Next record: 100 lb × 7"))
        ui.onNodeWithText("+10 lb vs. last time (90 lb × 6)").performClick()
        waitFor("Workouts 2 · Completed sets 2")
        ui.onNodeWithText("Personal record").assertExists()
    }

    @Test fun addFromPickerOpensNewLiftSkipAndReturn() {
        launch()
        ui.onNodeWithText("Start workout").performClick()
        waitFor("Plates")
        val list = ui.onNode(hasScrollToIndexAction())
        list.performScrollToNode(hasText("Add exercise"))
        ui.onNodeWithText("Add exercise").performScrollTo().performClick()
        waitFor("Select exercises in order")
        ui.onNodeWithText("Exercise, equipment or category").performTextInput("chin")
        ui.onNodeWithText("Chin-Ups").performClick()
        ui.onNodeWithText("Add 1 exercise").assertIsDisplayed().performClick()
        waitFor("7. Chin-Ups")
        ui.onNodeWithText("Skip lift").performScrollTo().performClick()
        waitFor("1. Barbell Bench Press")
        ui.onAllNodesWithText("Reps")[0].performTextInput("8")
        ui.onNodeWithContentDescription("Complete set 1 of Barbell Bench Press").performScrollTo().performClick()
        ui.onNodeWithText("Finish").performClick()
        waitFor("Return to Chin-Ups")
        ui.onNodeWithText("Return to Chin-Ups").performClick()
        waitFor("7. Chin-Ups")
        ui.onNodeWithText("Unskip").performScrollTo().performClick()
        waitFor("Skip lift")
    }

    @Test fun prepareAdvancePauseAndRememberEffort() {
        launch(shortcuts = true)
        ui.onNodeWithText("Start workout").performClick()
        waitFor("Plates")
        ui.onNodeWithText("+5").performScrollTo().performClick()
        ui.onAllNodesWithText("Plates")[0].assertTextContains("5")
        ui.onAllNodesWithText("Reps")[0].performTextInput("8")
        for (index in 1..4) {
            ui.onAllNodesWithText("Reps")[index - 1].assertTextContains("8")
            ui.onNodeWithContentDescription("Complete set $index of Barbell Bench Press")
                .assertIsOff().performScrollTo().performClick()
        }
        waitFor("2. Landmine Shoulder Press")
        ui.onNodeWithContentDescription("Pause workout").performClick()
        waitFor("Workout paused")
        ui.onNodeWithText("Resume timer").performClick()
        waitFor("RPE / RIR")
        ui.onNodeWithText("RPE / RIR").performClick()
        waitFor("RPE")
        ui.onNodeWithContentDescription("Back to plan").performClick()
        waitFor("Resume workout")
        ui.onNodeWithText("Resume workout").performClick()
        waitFor("Resume timer")
        ui.onNodeWithText("Resume timer").performClick()
        waitFor("RPE")
    }

    @Test fun enteredValuesSurviveEmissionsEffortSwitchAndResume() {
        launch()
        ui.onNodeWithText("Start workout").performClick()
        waitFor("Plates")
        val plates = ui.onAllNodesWithText("Plates")[0]
        plates.performTextInput("95")
        plates.performTextInput(".")
        plates.performTextInput("25")
        ui.onAllNodesWithText("Reps")[0].performTextInput("12")
        ui.onNodeWithContentDescription("Complete set 1 of Barbell Bench Press").performClick()
        ui.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        ui.onNodeWithText("RPE / RIR").performClick()
        ui.onAllNodesWithText("RPE")[0].performTextInput("8")
        ui.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        ui.onNodeWithText("RPE / RIR").performClick()
        ui.onAllNodesWithText("RPE").assertCountEquals(0)
        ui.onNodeWithContentDescription("Set 1 options for Barbell Bench Press").performScrollTo().performClick()
        ui.onNodeWithText("Set note").performClick()
        ui.onNodeWithText("Set note").performTextInput("Fast reps")
        ui.onNodeWithContentDescription("Notes for Barbell Bench Press").performScrollTo().performClick()
        ui.onAllNodesWithText("Exercise notes")[0].performScrollTo().performTextInput("Good setup")
        ui.onNodeWithContentDescription("Back to plan").performClick()
        waitFor("Resume workout")
        ui.onNodeWithText("Resume workout").performClick()
        waitFor("Resume timer")
        ui.onNodeWithText("Resume timer").performClick()
        waitFor("Plates")
        ui.onAllNodesWithText("Plates")[0].assertTextContains("95.25")
        ui.onAllNodesWithText("Reps")[0].assertTextContains("12")
        ui.onNodeWithContentDescription("Complete set 1 of Barbell Bench Press").assertIsOn()
        ui.onNodeWithText("RPE / RIR").performClick()
        ui.onAllNodesWithText("RPE")[0].assertTextContains("8")
        ui.onAllNodesWithText("Exercise notes")[0].assertTextContains("Good setup")
        ui.onNodeWithText("Set note").assertTextContains("Fast reps")
        ui.onNodeWithText("Finish").performClick()
        waitFor("Finish workout?")
        ui.onAllNodesWithText("Finish").filterToOne(hasAnyAncestor(isDialog())).performClick()
        waitFor("Workout complete")
        ui.onNodeWithText("Done").performClick()
        waitFor("Start workout")
        ui.onNodeWithText("History").performClick()
        waitFor("Barbell Bench Press")
        ui.onNodeWithText("Barbell Bench Press").performClick()
        waitFor("Good setup")
        ui.onNodeWithText("Fast reps", substring = true).assertExists()
        ui.onNodeWithText("Use as template").performClick()
        waitFor("Template name")
        ui.onAllNodesWithText("Save template")[0].performScrollTo().performClick()
        waitFor("Edit plan")
        val copy = runBlocking { database.templateDao().getAllTemplates().last() }
        check(copy.name == "Day 1 copy")
        val row = runBlocking { database.templateDao().getTemplateExercises(copy.id).single() }
        check(row.prescribedSets == 1 && row.defaultWeightKg == null && row.notes == null)
    }
}

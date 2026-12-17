package com.codex.weightliftingtracker.di

import android.content.Context
import androidx.room.Room
import com.codex.weightliftingtracker.data.local.database.TrackerDatabase
import com.codex.weightliftingtracker.data.repository.AnalyticsRepository
import com.codex.weightliftingtracker.data.repository.AnalyticsRepositoryImpl
import com.codex.weightliftingtracker.data.repository.EquipmentRepository
import com.codex.weightliftingtracker.data.repository.EquipmentRepositoryImpl
import com.codex.weightliftingtracker.data.repository.ExerciseRepository
import com.codex.weightliftingtracker.data.repository.ExerciseRepositoryImpl
import com.codex.weightliftingtracker.data.repository.ExportRepository
import com.codex.weightliftingtracker.data.repository.ExportRepositoryImpl
import com.codex.weightliftingtracker.data.repository.HistoryRepository
import com.codex.weightliftingtracker.data.repository.HistoryRepositoryImpl
import com.codex.weightliftingtracker.data.repository.SessionRepository
import com.codex.weightliftingtracker.data.repository.SessionRepositoryImpl
import com.codex.weightliftingtracker.data.repository.SettingsRepository
import com.codex.weightliftingtracker.data.repository.TemplateRepository
import com.codex.weightliftingtracker.data.repository.TemplateRepositoryImpl
import com.codex.weightliftingtracker.domain.usecase.AutosaveSessionEditUseCase
import com.codex.weightliftingtracker.domain.usecase.ExportWorkoutsUseCase
import com.codex.weightliftingtracker.domain.usecase.FinishWorkoutSessionUseCase
import com.codex.weightliftingtracker.domain.usecase.GetSuggestedNextTemplateUseCase
import com.codex.weightliftingtracker.domain.usecase.ResumeActiveSessionUseCase
import com.codex.weightliftingtracker.domain.usecase.SaveEquipmentToLibraryUseCase
import com.codex.weightliftingtracker.domain.usecase.SaveExerciseToLibraryUseCase
import com.codex.weightliftingtracker.domain.usecase.SeedStarterProgramUseCase
import com.codex.weightliftingtracker.domain.usecase.StartWorkoutSessionUseCase
import com.codex.weightliftingtracker.settings.PreferenceStorage
import com.codex.weightliftingtracker.export.LibraryBackup

class AppContainer(
    context: Context,
    val database: TrackerDatabase = Room.databaseBuilder(
        context.applicationContext,
        TrackerDatabase::class.java,
        "weightlifting-tracker.db",
    ).addMigrations(TrackerDatabase.from1, TrackerDatabase.from2, TrackerDatabase.from3).build(),
    val settingsRepository: SettingsRepository = PreferenceStorage(context.applicationContext),
) {
    private val appContext = context.applicationContext

    val templateRepository: TemplateRepository = TemplateRepositoryImpl(database)
    val equipmentRepository: EquipmentRepository = EquipmentRepositoryImpl(database.libraryDao())
    val exerciseRepository: ExerciseRepository = ExerciseRepositoryImpl(database.libraryDao())
    val libraryBackup = LibraryBackup(database, equipmentRepository, exerciseRepository)
    val sessionRepository: SessionRepository = SessionRepositoryImpl(
        database = database,
        libraryDao = database.libraryDao(),
        templateDao = database.templateDao(),
        sessionDao = database.sessionDao(),
    )
    val historyRepository: HistoryRepository = HistoryRepositoryImpl(
        sessionDao = database.sessionDao(),
        settingsRepository = settingsRepository,
    )
    val analyticsRepository: AnalyticsRepository = AnalyticsRepositoryImpl(
        sessionDao = database.sessionDao(),
        libraryDao = database.libraryDao(),
        settingsRepository = settingsRepository,
    )
    val exportRepository: ExportRepository = ExportRepositoryImpl(
        templateDao = database.templateDao(),
        libraryDao = database.libraryDao(),
        sessionDao = database.sessionDao(),
        settingsRepository = settingsRepository,
    )

    val seedStarterProgramUseCase = SeedStarterProgramUseCase(
        context = appContext,
        database = database,
        templateRepository = templateRepository,
        exerciseRepository = exerciseRepository,
        equipmentRepository = equipmentRepository,
    )
    val getSuggestedNextTemplateUseCase = GetSuggestedNextTemplateUseCase(database.sessionDao())
    val startWorkoutSessionUseCase = StartWorkoutSessionUseCase(sessionRepository)
    val resumeActiveSessionUseCase = ResumeActiveSessionUseCase(sessionRepository)
    val autosaveSessionEditUseCase = AutosaveSessionEditUseCase(sessionRepository)
    val finishWorkoutSessionUseCase = FinishWorkoutSessionUseCase(sessionRepository)
    val saveExerciseToLibraryUseCase = SaveExerciseToLibraryUseCase(exerciseRepository)
    val saveEquipmentToLibraryUseCase = SaveEquipmentToLibraryUseCase(equipmentRepository)
    val exportWorkoutsUseCase = ExportWorkoutsUseCase(exportRepository)

    suspend fun seedStarterProgram(force: Boolean = false) {
        seedStarterProgramUseCase(force)
    }
}

package com.codex.weightliftingtracker.data.local.database

import androidx.room.Database
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.codex.weightliftingtracker.data.local.dao.LibraryDao
import com.codex.weightliftingtracker.data.local.dao.SessionDao
import com.codex.weightliftingtracker.data.local.dao.TemplateDao
import com.codex.weightliftingtracker.data.local.entity.BodyMetricEntity
import com.codex.weightliftingtracker.data.local.entity.EquipmentEntity
import com.codex.weightliftingtracker.data.local.entity.ExerciseEntity
import com.codex.weightliftingtracker.data.local.entity.SessionExerciseEntity
import com.codex.weightliftingtracker.data.local.entity.SessionSetEntity
import com.codex.weightliftingtracker.data.local.entity.TemplateExerciseEntity
import com.codex.weightliftingtracker.data.local.entity.WorkoutSessionEntity
import com.codex.weightliftingtracker.data.local.entity.WorkoutTemplateEntity

@Database(
    entities = [
        EquipmentEntity::class,
        ExerciseEntity::class,
        WorkoutTemplateEntity::class,
        TemplateExerciseEntity::class,
        WorkoutSessionEntity::class,
        SessionExerciseEntity::class,
        SessionSetEntity::class,
        BodyMetricEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class TrackerDatabase : RoomDatabase() {
    companion object {
        val from1 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE session_exercises ADD COLUMN equipmentBaseWeightKg REAL")
            }
        }
        val from2 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE workout_sessions ADD COLUMN plannedExerciseCount INTEGER")
            }
        }
    }

    abstract fun templateDao(): TemplateDao
    abstract fun libraryDao(): LibraryDao
    abstract fun sessionDao(): SessionDao
}

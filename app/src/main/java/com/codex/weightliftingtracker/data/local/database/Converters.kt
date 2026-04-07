package com.codex.weightliftingtracker.data.local.database

import androidx.room.TypeConverter
import com.codex.weightliftingtracker.domain.model.LimbMode
import com.codex.weightliftingtracker.domain.model.TrackingType
import com.codex.weightliftingtracker.domain.model.WorkoutStatus

class Converters {
    @TypeConverter
    fun toTrackingType(value: String): TrackingType = TrackingType.valueOf(value)

    @TypeConverter
    fun fromTrackingType(value: TrackingType): String = value.name

    @TypeConverter
    fun toLimbMode(value: String): LimbMode = LimbMode.valueOf(value)

    @TypeConverter
    fun fromLimbMode(value: LimbMode): String = value.name

    @TypeConverter
    fun toWorkoutStatus(value: String): WorkoutStatus = WorkoutStatus.valueOf(value)

    @TypeConverter
    fun fromWorkoutStatus(value: WorkoutStatus): String = value.name
}

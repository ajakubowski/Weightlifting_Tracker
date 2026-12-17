package com.codex.weightliftingtracker.export

import androidx.room.withTransaction
import com.codex.weightliftingtracker.analytics.normalizeName
import com.codex.weightliftingtracker.data.local.dao.LibraryDao
import com.codex.weightliftingtracker.data.local.database.TrackerDatabase
import com.codex.weightliftingtracker.data.repository.EquipmentRepository
import com.codex.weightliftingtracker.data.repository.ExerciseRepository
import com.codex.weightliftingtracker.domain.model.EquipmentDraft
import com.codex.weightliftingtracker.domain.model.ExerciseDraft
import com.codex.weightliftingtracker.domain.model.LimbMode
import com.codex.weightliftingtracker.domain.model.TrackingType
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import kotlin.math.abs

internal suspend fun JSONObject.putLibrary(libraryDao: LibraryDao) {
    put("equipment", JSONArray().apply {
        libraryDao.getEquipment().forEach { equipment ->
            put(
                JSONObject().apply {
                    put("id", equipment.id)
                    put("name", equipment.name)
                    put("normalizedName", equipment.normalizedName)
                    put("baseWeightKg", equipment.baseWeightKg)
                    put("isArchived", equipment.isArchived)
                },
            )
        }
    })
    put("exercises", JSONArray().apply {
        libraryDao.getExerciseRows(includeArchived = true).forEach { exercise ->
            put(
                JSONObject().apply {
                    put("id", exercise.id)
                    put("name", exercise.name)
                    put("equipmentId", exercise.equipmentId)
                    put("equipmentName", exercise.equipmentName)
                    put("equipmentBaseWeightKg", exercise.equipmentBaseWeightKg)
                    put("category", exercise.category)
                    put("isBodyweight", exercise.isBodyweight)
                    put("isUnilateral", exercise.isUnilateral)
                    put("trackingType", exercise.trackingType.name)
                    put("limbMode", exercise.limbMode.name)
                    put("isArchived", exercise.isArchived)
                },
            )
        }
    })
}

class LibraryPreview internal constructor(
    internal val equipment: List<EquipmentDraft>,
    internal val exercises: List<Pair<ExerciseDraft, String?>>,
    val renamed: List<String>,
    val matched: Int,
) {
    val exerciseCount get() = exercises.size
    val equipmentCount get() = equipment.size
    val empty get() = exerciseCount == 0 && equipmentCount == 0
    val summary get() = "Exercises to add: $exerciseCount\nEquipment to add: $equipmentCount\nAlready in your library: $matched"
}

class LibraryBackup(
    private val db: TrackerDatabase,
    private val equipment: EquipmentRepository,
    private val exercises: ExerciseRepository,
) {
    suspend fun export(): String = db.withTransaction {
        JSONObject().apply {
            put("formatVersion", 1)
            putLibrary(db.libraryDao())
        }.toString(2)
    }

    // Accept both standalone libraries and the library section of older full exports.
    suspend fun preview(stream: InputStream): LibraryPreview {
        val text = StringBuilder()
        val reader = stream.bufferedReader()
        val buffer = CharArray(8192)
        while (true) {
            val count = reader.read(buffer)
            if (count == -1) break
            require(text.length + count <= 16 * 1024 * 1024) { "File too large. Choose a library-only backup." }
            text.append(buffer, 0, count)
        }
        val json = JSONObject(text.toString())
        require(!json.has("formatVersion") || json.get("formatVersion") == 1) { "Unsupported backup version." }
        val gear = json.records("equipment")
        val lifts = json.records("exercises")
        val existingGear = db.libraryDao().getEquipment().associateBy { it.normalizedName }
        val existingLifts = db.libraryDao().getExerciseRows(true).associateBy { normalizeName(it.name) }
        val gearNames = mutableMapOf<Long, String>()
        val newGear = mutableListOf<EquipmentDraft>()
        val newLifts = mutableListOf<Pair<ExerciseDraft, String?>>()
        val renamed = mutableListOf<String>()
        val reservedGear = gear.mapTo(mutableSetOf()) { normalizeName(it.name()) }
        val reservedLifts = lifts.mapTo(mutableSetOf()) { normalizeName(it.name()) }

        for (record in gear) {
            val weight = if (record.isNull("baseWeightKg")) null else
                (record.get("baseWeightKg") as? Number)?.toDouble()?.takeIf { it.isFinite() && it in 0.0..999999.0 }
                    ?: throw IllegalArgumentException("Invalid equipment weight.")
            val name = resolve(record.name(), reservedGear, existingGear, renamed) {
                abs((it.baseWeightKg ?: 0.0) - (weight ?: 0.0)) < 0.000001
            }
            gearNames[record.id()] = name
            if (normalizeName(name) !in existingGear) {
                newGear += EquipmentDraft(name = name, baseWeightKg = weight, isArchived = record.flag("isArchived"))
            }
        }
        for (record in lifts) {
            val reference = if (record.isNull("equipmentId")) null else requireNotNull(gearNames[record.id("equipmentId")]) {
                "An exercise refers to missing equipment."
            }
            val mode = TrackingType.valueOf(record.getString("trackingType"))
            val side = LimbMode.valueOf(record.getString("limbMode"))
            val category = if (record.isNull("category")) null else requireNotNull(record.get("category") as? String)
            val body = record.flag("isBodyweight")
            val unilateral = record.flag("isUnilateral")
            val name = resolve(record.name(), reservedLifts, existingLifts, renamed) {
                it.trackingType == mode && it.limbMode == side && it.isBodyweight == body &&
                    it.isUnilateral == unilateral && it.category == category &&
                    it.equipmentName?.let(::normalizeName) == reference?.let(::normalizeName)
            }
            if (normalizeName(name) !in existingLifts) {
                newLifts += ExerciseDraft(
                    name = name, category = category, trackingType = mode, limbMode = side,
                    isBodyweight = body, isUnilateral = unilateral, isArchived = record.flag("isArchived"),
                ) to reference
            }
        }
        return LibraryPreview(newGear, newLifts, renamed, gear.size + lifts.size - newGear.size - newLifts.size)
    }

    suspend fun merge(preview: LibraryPreview) = db.withTransaction {
        val ids = db.libraryDao().getEquipment().associate { it.normalizedName to it.id }.toMutableMap()
        preview.equipment.forEach { ids[normalizeName(it.name)] = equipment.saveEquipment(it) }
        preview.exercises.forEach { (draft, reference) ->
            val localId = reference?.let { ids.getValue(normalizeName(it)) }
            exercises.saveExercise(draft.copy(equipmentId = localId))
        }
    }

    // Re-importing a file should also reuse previously renamed conflicts.
    private fun <T : Any> resolve(
        original: String,
        reserved: MutableSet<String>,
        existing: Map<String, T>,
        renamed: MutableList<String>,
        matches: (T) -> Boolean,
    ): String {
        var candidate = original
        var suffix = 1
        while (true) {
            val key = normalizeName(candidate)
            val local = existing[key]
            if (local != null && matches(local)) return candidate
            if (local == null && (suffix == 1 || reserved.add(key))) {
                if (suffix != 1) renamed += candidate
                return candidate
            }
            candidate = "$original (import ${suffix++})"
        }
    }
}

private fun JSONObject.name(): String = requireNotNull((get("name") as? String)?.trim()?.takeIf { it.isNotBlank() })
private fun JSONObject.id(field: String = "id"): Long =
    requireNotNull(get(field).let { if (it is Int || it is Long) it.toString().toLongOrNull() else null }?.takeIf { it > 0 })
private fun JSONObject.flag(field: String) = requireNotNull(get(field) as? Boolean)

private fun JSONObject.records(key: String): List<JSONObject> {
    val rows = getJSONArray(key)
    val names = mutableSetOf<String>()
    val ids = mutableSetOf<Long>()
    return List(rows.length()) { index ->
        val row = rows.getJSONObject(index)
        require(ids.add(row.id()) && names.add(normalizeName(row.name()))) { "Duplicate library records." }
        row
    }
}

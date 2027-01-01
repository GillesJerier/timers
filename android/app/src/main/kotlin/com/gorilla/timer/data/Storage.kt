package com.gorilla.timer.data

import android.content.Context
import com.gorilla.timer.core.CueOptions
import com.gorilla.timer.core.LastSetups
import com.gorilla.timer.core.Limits
import com.gorilla.timer.core.LoggedSet
import com.gorilla.timer.core.ProgramWeeks
import com.gorilla.timer.core.RoundTime
import com.gorilla.timer.core.Workout
import com.gorilla.timer.core.WorkoutType
import com.gorilla.timer.core.problem
import com.gorilla.timer.core.sessionProblem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.Locale
import java.util.UUID

@Serializable
data class Settings(
    val sound: Boolean = true,
    /** Which set of beeps to play: see SoundPack ("classic", "gym", "bell", "soft", "whistle"). */
    val soundPack: String = "classic",
    val voice: Boolean = true,
    /** "en" or "fr". */
    val voiceLanguage: String = if (Locale.getDefault().language == "fr") "fr" else "en",
    /** Chosen text-to-speech voice name, by language ("en"/"fr"); absent = the engine's default. */
    val voiceNames: Map<String, String> = emptyMap(),
    /** 1.0 = normal; lower is deeper. */
    val voicePitch: Float = 1.0f,
    /** 1.0 = normal speed. */
    val voiceRate: Float = 1.0f,
    /** No longer used: the countdown is always beeps. Kept so older backups still load. */
    val voiceCountdown: Boolean = false,
    val vibrate: Boolean = true,
    val keepScreenOn: Boolean = true,
    val prepSeconds: Int = 10,
    val countdownSeconds: Int = 3,
    val halfway: Boolean = true,
    val oneMinuteLeft: Boolean = true,
    /** "Ten seconds left" in the rests. */
    val tenSecondsLeft: Boolean = true,
    val minuteMarks: Boolean = true,
    /** Send each finished session to Health Connect. */
    val healthConnect: Boolean = false,
    /** Which of the two values of the program is shared for conditioning: "15/12 cal" is men/women. */
    val womenValues: Boolean = false,
) {
    fun cueOptions() = CueOptions(
        countdownSeconds = countdownSeconds,
        halfway = halfway,
        oneMinuteLeft = oneMinuteLeft,
        tenSecondsLeft = tenSecondsLeft,
        minuteMarks = minuteMarks,
    )
}

/** The same settings, each value brought back within what the settings screen offers. */
fun Settings.withinBounds() = copy(
    voicePitch = voicePitch.takeIf { it.isFinite() }?.coerceIn(0.5f, 1.5f) ?: 1.0f,
    voiceRate = voiceRate.takeIf { it.isFinite() }?.coerceIn(0.7f, 1.5f) ?: 1.0f,
    prepSeconds = prepSeconds.coerceIn(0, 60),
    countdownSeconds = countdownSeconds.coerceIn(0, 10),
)

@Serializable
data class Preset(val id: String = UUID.randomUUID().toString(), val workout: Workout)

@Serializable
data class HistoryEntry(
    val id: String = UUID.randomUUID().toString(),
    val startedAtEpochMs: Long,
    val workout: Workout,
    /** Time spent in the workout itself, without the get-ready countdown. */
    val workMs: Long,
    /** Rounds counted with the "+1 round" button, by block index; absent when not counted. */
    val rounds: Map<Int, Int> = emptyMap(),
    val completed: Boolean,
)

/** Everything the app stores, in one file the user can keep and restore. */
@Serializable
data class Backup(
    val app: String = BACKUP_APP_ID,
    val format: Int = BACKUP_FORMAT,
    val exportedAtEpochMs: Long,
    val settings: Settings,
    val presets: List<Preset>,
    val history: List<HistoryEntry>,
    /** Since format 2; null in an older backup, which then leaves the training log alone. */
    val weeks: ProgramWeeks? = null,
    val sets: List<LoggedSet>? = null,
    val roundTimes: List<RoundTime>? = null,
)

private const val BACKUP_FORMAT = 2

const val BACKUP_APP_ID = "gorilla-timer"

/** Settings, presets and history, kept as JSON in SharedPreferences and exposed as flows. */
class Storage(context: Context) {
    private val prefs = context.getSharedPreferences("gorilla_timer", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val prettyJson = Json(json) { prettyPrint = true }

    private val _settings = MutableStateFlow(read("settings", Settings.serializer()) ?: Settings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    private val _presets = MutableStateFlow(read("presets", ListSerializer(Preset.serializer())) ?: emptyList())
    val presets: StateFlow<List<Preset>> = _presets.asStateFlow()

    private val _history = MutableStateFlow(read("history", ListSerializer(HistoryEntry.serializer())) ?: emptyList())
    val history: StateFlow<List<HistoryEntry>> = _history.asStateFlow()

    private var lastSetups = read("last_setups", LastSetups.serializer()) ?: LastSetups()

    /** The mode with the last values entered in its setup screen. */
    fun lastSetup(type: WorkoutType): Workout = lastSetups.workoutFor(type, _settings.value.prepSeconds)

    fun rememberSetup(workout: Workout, presetId: String?) {
        val next = lastSetups.remember(workout, presetId)
        if (next == lastSetups) return
        lastSetups = next
        write("last_setups", LastSetups.serializer(), next)
    }

    fun updateSettings(change: (Settings) -> Settings) {
        val s = change(_settings.value)
        _settings.value = s
        write("settings", Settings.serializer(), s)
    }

    /** Adds the preset, or replaces the one with the same id. */
    fun savePreset(preset: Preset) {
        val list = _presets.value.toMutableList()
        val i = list.indexOfFirst { it.id == preset.id }
        if (i >= 0) list[i] = preset else list.add(0, preset)
        setPresets(list)
    }

    fun deletePreset(id: String) = setPresets(_presets.value.filterNot { it.id == id })

    private fun setPresets(list: List<Preset>) {
        _presets.value = list
        write("presets", ListSerializer(Preset.serializer()), list)
    }

    fun addHistory(entry: HistoryEntry) = setHistory(listOf(entry) + _history.value)

    fun deleteHistory(id: String) = setHistory(_history.value.filterNot { it.id == id })

    fun clearHistory() = setHistory(emptyList())

    private fun setHistory(list: List<HistoryEntry>) {
        _history.value = list
        write("history", ListSerializer(HistoryEntry.serializer()), list)
    }

    /** The whole state as a readable JSON backup. */
    fun exportBackup(weeks: ProgramWeeks, sets: List<LoggedSet>, roundTimes: List<RoundTime>): String = prettyJson.encodeToString(
        Backup.serializer(),
        Backup(
            exportedAtEpochMs = System.currentTimeMillis(),
            settings = _settings.value,
            presets = _presets.value,
            history = _history.value,
            weeks = weeks,
            sets = sets,
            roundTimes = roundTimes,
        ),
    )

    /**
     * Reads a backup without applying it; fails with a readable message if it isn't one, or if
     * anything in it would stop the app. Nothing is written until the whole file has been checked.
     */
    fun parseBackup(text: String): Result<Backup> = runCatching {
        require(text.length <= Limits.MAX_FILE_BYTES) { "This file is too large to be a Gorilla Training backup." }
        try {
            json.decodeFromString(Backup.serializer(), text)
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("This file isn't a Gorilla Training backup.", e)
        }
    }.mapCatching { b ->
        require(b.app == BACKUP_APP_ID) { "This file isn't a Gorilla Training backup." }
        require(b.format <= BACKUP_FORMAT) { "This backup comes from a newer version of the app. Update the app first." }
        val problem = b.presets.firstNotNullOfOrNull { it.workout.problem() }
            ?: b.history.firstNotNullOfOrNull { sessionProblem(it.workout, it.workMs, it.rounds) }
            ?: b.weeks?.problem()
            ?: b.sets?.firstNotNullOfOrNull { it.problem() }
            ?: b.roundTimes?.firstNotNullOfOrNull { it.problem() }
        require(problem == null) { "This backup is damaged ($problem). Nothing was changed." }
        b.copy(settings = b.settings.withinBounds())
    }

    /** Replaces settings, presets and history with the backup's; see [Backups] for the rest. */
    fun restore(backup: Backup) {
        _settings.value = backup.settings
        write("settings", Settings.serializer(), backup.settings)
        setPresets(backup.presets)
        setHistory(backup.history)
    }

    private fun <T> read(key: String, serializer: KSerializer<T>): T? =
        prefs.getString(key, null)?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }

    private fun <T> write(key: String, serializer: KSerializer<T>, value: T) {
        prefs.edit().putString(key, json.encodeToString(serializer, value)).apply()
    }
}

package com.gorilla.timer.data

import android.content.Context
import android.util.AtomicFile
import com.gorilla.timer.core.ProgramWeek
import com.gorilla.timer.core.ProgramWeeks
import com.gorilla.timer.core.valid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

/** The imported training weeks, in one JSON file private to the app. */
class WeekStore(context: Context) {
    private val file = AtomicFile(File(context.filesDir, "weeks.json"))
    private val json = Json { ignoreUnknownKeys = true }

    private val _weeks = MutableStateFlow(load())
    val weeks: StateFlow<ProgramWeeks> = _weeks.asStateFlow()

    /** Replaces every week, from a backup. */
    fun replaceAll(weeks: ProgramWeeks): Boolean = save(weeks).also { if (it) _weeks.value = weeks }

    /** False when the phone couldn't write the file; the week is then not kept. */
    fun add(week: ProgramWeek): Boolean {
        val next = _weeks.value.with(week)
        if (!save(next)) return false
        _weeks.value = next
        return true
    }

    /** Leaves out any week that would stop the home screen: a bad date, no days. */
    private fun load(): ProgramWeeks = runCatching {
        json.decodeFromString(ProgramWeeks.serializer(), file.readFully().decodeToString()).valid()
    }.getOrDefault(ProgramWeeks())

    private fun save(weeks: ProgramWeeks): Boolean {
        val out = try { file.startWrite() } catch (e: IOException) { return false }
        return try {
            out.write(json.encodeToString(ProgramWeeks.serializer(), weeks).toByteArray())
            file.finishWrite(out)
            true
        } catch (e: IOException) {
            file.failWrite(out)
            false
        }
    }
}

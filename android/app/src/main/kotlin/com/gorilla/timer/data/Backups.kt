package com.gorilla.timer.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.AtomicFile
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.time.LocalDate

/** Belongs to this phone, so it isn't part of the backup itself. */
@Serializable
data class AutoBackup(
    /** The folder chosen by the user; null = off. */
    val folder: String? = null,
    val lastAtEpochMs: Long? = null,
    val failed: Boolean = false,
    /** Files written, by day, oldest first. */
    val files: Map<String, String> = emptyMap(),
)

/** The whole app in one file: by hand, or by itself after each block of a session. */
class Backups(
    private val context: Context,
    private val storage: Storage,
    private val weeks: WeekStore,
    private val log: TrainingLog,
) {
    private val prefs = context.getSharedPreferences("auto_backup", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    private val _auto = MutableStateFlow(
        prefs.getString("state", null)?.let { runCatching { json.decodeFromString(AutoBackup.serializer(), it) }.getOrNull() } ?: AutoBackup(),
    )
    val auto: StateFlow<AutoBackup> = _auto.asStateFlow()

    suspend fun export(): String = storage.exportBackup(weeks.weeks.value, log.allSets(), log.allTimes())

    /** [NO_COPY]: the current state couldn't be kept, so nothing was changed. */
    enum class Restored { ALL, PARTLY, NOTHING, NO_COPY }

    /**
     * Keeps a copy of the current state in [BEFORE_RESTORE] first: if it can't be written, nothing
     * is changed. Then the training log: if the database refuses it, nothing else has changed.
     */
    suspend fun restore(backup: Backup): Restored = withContext(Dispatchers.IO) {
        try {
            val copy = AtomicFile(File(context.filesDir, BEFORE_RESTORE))
            val out = copy.startWrite()
            try {
                out.write(export().toByteArray())
                copy.finishWrite(out)
            } catch (e: IOException) {
                copy.failWrite(out)
                throw e
            }
        } catch (e: Exception) {
            Log.e("Backups", "Current state not kept, restore cancelled", e)
            return@withContext Restored.NO_COPY
        }
        try {
            val sets = backup.sets
            if (sets != null) log.replaceAll(sets, backup.roundTimes.orEmpty())
        } catch (e: Exception) {
            Log.e("Backups", "Training log not restored", e)
            return@withContext Restored.NOTHING
        }
        val weeksRestored = backup.weeks?.let { weeks.replaceAll(it) } ?: true
        storage.restore(backup)
        if (weeksRestored) Restored.ALL else Restored.PARTLY
    }

    /** Turns automatic backups on in this folder and writes the first one; null turns them off. */
    suspend fun setFolder(uri: Uri?) {
        val access = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        _auto.value.folder?.takeIf { it != uri?.toString() }?.let { old ->
            runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(old), access) }
        }
        if (uri != null) runCatching { context.contentResolver.takePersistableUriPermission(uri, access) }
        update(AutoBackup(folder = uri?.toString()))
        auto()
    }

    /** One file a day, rewritten after each block; the last [KEPT_DAYS] are kept. */
    suspend fun auto() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val state = _auto.value
            val folder = state.folder?.let(Uri::parse) ?: return@withLock
            try {
                val text = export()
                val day = LocalDate.now().toString()
                val file = write(folder, state.files[day]?.let(Uri::parse), "gorilla-training-$day.json", text)
                val files = (state.files + (day to file.toString())).toSortedMap()
                files.keys.toList().dropLast(KEPT_DAYS).forEach { d ->
                    val old = files.remove(d) ?: return@forEach
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver, Uri.parse(old)) }
                }
                update(state.copy(lastAtEpochMs = System.currentTimeMillis(), failed = false, files = files))
            } catch (e: Exception) {
                Log.e("Backups", "Automatic backup failed", e)
                update(state.copy(failed = true))
            }
        }
    }

    /** Rewrites today's file, or makes a new one when there is none or it was moved. */
    private fun write(folder: Uri, existing: Uri?, name: String, text: String): Uri {
        if (existing != null && runCatching { put(existing, text) }.isSuccess) return existing
        val parent = DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        val file = DocumentsContract.createDocument(context.contentResolver, parent, "application/json", name) ?: throw IOException("No file created")
        put(file, text)
        return file
    }

    private fun put(file: Uri, text: String) =
        (context.contentResolver.openOutputStream(file, "wt") ?: throw IOException("No output")).use { it.write(text.toByteArray()) }

    private fun update(state: AutoBackup) {
        _auto.value = state
        prefs.edit().putString("state", json.encodeToString(AutoBackup.serializer(), state)).apply()
    }

    private companion object {
        const val KEPT_DAYS = 7

        /** The state just before the last restore, in the app's private files. */
        const val BEFORE_RESTORE = "before-restore.json"
    }
}

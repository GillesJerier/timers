package com.gorilla.timer.data

import android.content.Context
import android.util.Log
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import com.gorilla.timer.core.AmountUnit
import com.gorilla.timer.core.LoggedSet
import com.gorilla.timer.core.RoundTime
import com.gorilla.timer.core.SectionRef
import com.gorilla.timer.core.SetEntry
import com.gorilla.timer.core.SetKey
import com.gorilla.timer.core.isBlockLoad
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Entity(tableName = "logged_set", primaryKeys = ["date", "track", "letter", "round", "step", "move"])
data class LoggedSetRow(
    val date: String,
    val track: String,
    val letter: String,
    val round: Int,
    val step: Int,
    val move: Int,
    val exercise: String,
    val loadKg: Int?,
    val amount: Int?,
    val unit: String,
    val rpe: Int?,
    val loggedAt: Long,
)

@Entity(tableName = "round_time", primaryKeys = ["date", "track", "letter", "block", "round"])
data class RoundTimeRow(val date: String, val track: String, val letter: String, val block: Int, val round: Int, val ms: Long)

@Dao
interface TrainingDao {
    @Query("SELECT * FROM logged_set ORDER BY date, letter, round, step, move")
    fun sets(): Flow<List<LoggedSetRow>>

    @Query("SELECT * FROM round_time ORDER BY date, letter, block, round")
    fun times(): Flow<List<RoundTimeRow>>

    @Upsert
    suspend fun save(sets: List<LoggedSetRow>)

    @Upsert
    suspend fun saveTimes(times: List<RoundTimeRow>)

    @Query("DELETE FROM logged_set WHERE date = :date AND track = :track AND letter = :letter AND round = :round AND step = :step")
    suspend fun deleteSet(date: String, track: String, letter: String, round: Int, step: Int)

    @Query("DELETE FROM round_time WHERE date = :date AND track = :track AND letter = :letter")
    suspend fun deleteTimes(date: String, track: String, letter: String)

    @Query("DELETE FROM logged_set")
    suspend fun clearSets()

    @Query("DELETE FROM round_time")
    suspend fun clearTimes()

    /** A block done twice keeps the times of the last run only. */
    @Transaction
    suspend fun replaceTimes(section: SectionRef, times: List<RoundTimeRow>) {
        deleteTimes(section.date, section.track, section.letter)
        saveTimes(times)
    }

    @Transaction
    suspend fun replaceAll(sets: List<LoggedSetRow>, times: List<RoundTimeRow>) {
        clearSets()
        clearTimes()
        save(sets)
        saveTimes(times)
    }
}

/** Any change to the tables needs a new version and a migration: this is the only copy of the user's training. */
@Database(entities = [LoggedSetRow::class, RoundTimeRow::class], version = 1, exportSchema = false)
abstract class TrainingDatabase : RoomDatabase() {
    abstract fun dao(): TrainingDao
}

/** Every logged set and round time, in a database private to the app. */
class TrainingLog(context: Context) {
    private val dao = Room.databaseBuilder(context, TrainingDatabase::class.java, "training.db").build().dao()

    /** Outlives the screens: a set is saved even if the app is left right after. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val sets: StateFlow<List<LoggedSet>> = dao.sets().map { rows -> rows.map { it.toSet() }.filterNot { it.isBlockLoad } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** The loads typed for the conditioning blocks: not sets, so they stay out of the progress and the counts. */
    val loads: StateFlow<List<LoggedSet>> = dao.sets().map { rows -> rows.map { it.toSet() }.filter { it.isBlockLoad } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val times: StateFlow<List<RoundTime>> = dao.times().map { rows -> rows.map { it.toTime() } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    fun save(sets: List<LoggedSet>, onError: () -> Unit) = change(onError) { dao.save(sets.map { it.toRow() }) }

    /** Removes what was logged for every exercise of this step. */
    fun delete(key: SetKey, onError: () -> Unit) = change(onError) {
        dao.deleteSet(key.section.date, key.section.track, key.section.letter, key.round, key.step)
    }

    /** Keeps the round times of a block that has just ended, then runs [then]. */
    fun afterBlock(section: SectionRef, times: List<RoundTime>, then: suspend () -> Unit) {
        scope.launch {
            try {
                if (times.isNotEmpty()) dao.replaceTimes(section, times.map { it.toRow() })
            } catch (e: Exception) {
                Log.e("TrainingLog", "Round times not saved", e)
            }
            then()
        }
    }

    /** Straight from the database, so that a backup holds the set logged a moment ago. */
    suspend fun allSets(): List<LoggedSet> = dao.sets().first().map { it.toSet() }

    suspend fun allTimes(): List<RoundTime> = dao.times().first().map { it.toTime() }

    suspend fun replaceAll(sets: List<LoggedSet>, times: List<RoundTime>) = dao.replaceAll(sets.map { it.toRow() }, times.map { it.toRow() })

    private fun change(onError: () -> Unit, action: suspend () -> Unit) {
        scope.launch {
            try {
                action()
            } catch (e: Exception) {
                Log.e("TrainingLog", "Not saved", e)
                withContext(Dispatchers.Main) { onError() }
            }
        }
    }

    private fun LoggedSetRow.toSet() = LoggedSet(
        SetKey(SectionRef(date, track, letter), round, step, move), exercise, SetEntry(loadKg, amount, rpe),
        AmountUnit.entries.find { it.name == unit } ?: AmountUnit.REPS, loggedAt,
    )

    private fun RoundTimeRow.toTime() = RoundTime(SectionRef(date, track, letter), block, round, ms)

    private fun LoggedSet.toRow() = LoggedSetRow(
        key.section.date, key.section.track, key.section.letter, key.round, key.step, key.move,
        exercise, entry.loadKg, entry.amount, unit.name, entry.rpe, loggedAtEpochMs,
    )

    private fun RoundTime.toRow() = RoundTimeRow(section.date, section.track, section.letter, block, round, ms)
}

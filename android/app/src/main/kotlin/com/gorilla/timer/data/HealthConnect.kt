package com.gorilla.timer.data

import android.content.Context
import android.content.pm.PackageManager
import android.health.connect.HealthConnectException
import android.health.connect.HealthConnectManager
import android.health.connect.InsertRecordsResponse
import android.health.connect.ReadRecordsRequestUsingIds
import android.health.connect.ReadRecordsResponse
import android.health.connect.datatypes.ExerciseSegment
import android.health.connect.datatypes.ExerciseSegmentType
import android.health.connect.datatypes.ExerciseSessionRecord
import android.health.connect.datatypes.ExerciseSessionType
import android.health.connect.datatypes.Metadata
import android.health.connect.datatypes.units.Mass
import android.os.Build
import android.os.OutcomeReceiver
import android.util.Log
import androidx.annotation.RequiresApi
import com.gorilla.timer.core.Movement
import com.gorilla.timer.core.ShareUnit
import com.gorilla.timer.core.SharedSession
import com.gorilla.timer.core.TimedSet
import com.gorilla.timer.core.kiloText
import com.gorilla.timer.core.movement
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import java.time.Instant
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface SendResult {
    /** [check] tells how what Health Connect holds compares with what was sent. */
    data class Sent(val check: Check) : SendResult
    /** The session is there, with everything in its notes, but its sets were refused. */
    data class WithoutSets(val reason: String) : SendResult
    data class Failed(val reason: String) : SendResult
}

sealed interface Check {
    /** All [sets] sets are there, with their own values and no other. */
    data class Same(val sets: Int) : Check
    data class Different(val sets: Int, val example: String) : Check
    data class Unknown(val reason: String) : Check
}

/**
 * Writes finished sessions to Health Connect, which is part of Android since version 14. It reads back
 * the session it has just written, to check it, and nothing else.
 */
class HealthConnect(private val context: Context) {
    val isAvailable: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            context.getSystemService(HealthConnectManager::class.java) != null

    val isAllowed: Boolean
        get() = isAvailable && context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** Sends the session of [id], in place of the one already sent under the same id. */
    suspend fun send(id: String, title: String, session: SharedSession): SendResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || !isAllowed) return SendResult.Failed("not allowed")
        val refused = attempt { insert(record(id, title, session)) } ?: return SendResult.Sent(check(id, session))
        // Better a session without its cards than no session at all.
        val again = attempt { insert(record(id, title, session.copy(sets = emptyList()))) }
        return if (again == null) SendResult.WithoutSets(refused) else SendResult.Failed(again)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private suspend fun check(id: String, session: SharedSession): Check = try {
        val stored = read(id)?.segments?.sortedBy { it.startTime }
        val sent = session.sets.sortedBy { it.startMs }
        when {
            stored == null -> Check.Unknown("session not found")
            stored.size != sent.size -> Check.Different(sent.size, "${stored.size} sets stored, ${sent.size} sent")
            else -> {
                val wrong = sent.zip(stored).mapNotNull { (a, b) ->
                    val asked = listOf(a.set.amount?.takeIf { a.set.unit == ShareUnit.REPS } ?: 0, kiloText(a.set.loadKg ?: 0.0), a.set.rpe)
                    val held = listOf(b.repetitionsCount, b.weightKg()?.let { kiloText(it) }, b.rpe())
                    if (asked == held) null else "${a.set.exercise} ${a.set.set}: sent ${describe(asked)}, stored ${describe(held)}"
                }
                if (wrong.isEmpty()) Check.Same(sent.size) else Check.Different(wrong.size, wrong.first())
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e("HealthConnect", "Not checked", e)
        Check.Unknown(e.message?.take(120) ?: e.javaClass.simpleName)
    }

    private fun describe(values: List<Any?>) = "${values[0]} reps, ${values[1]?.let { "$it kg" } ?: "no load"}, ${values[2]?.let { "RPE $it" } ?: "no RPE"}"

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private suspend fun read(id: String): ExerciseSessionRecord? = suspendCancellableCoroutine { cont ->
        context.getSystemService(HealthConnectManager::class.java).readRecords(
            ReadRecordsRequestUsingIds.Builder(ExerciseSessionRecord::class.java).addClientRecordId(id).build(),
            context.mainExecutor,
            object : OutcomeReceiver<ReadRecordsResponse<ExerciseSessionRecord>, HealthConnectException> {
                override fun onResult(result: ReadRecordsResponse<ExerciseSessionRecord>) = cont.resume(result.records.firstOrNull())
                override fun onError(error: HealthConnectException) = cont.resumeWithException(error)
            },
        )
    }

    // As for writing: these came after the SDK this app is built with.
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun ExerciseSegment.weightKg(): Double? =
        (javaClass.getMethod("getWeight").invoke(this) as Mass?)?.let { Math.round(it.inGrams / 100) / 10.0 }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun ExerciseSegment.rpe(): Int? =
        if (javaClass.getMethod("hasRateOfPerceivedExertion").invoke(this) as Boolean) Math.round(javaClass.getMethod("getRateOfPerceivedExertion").invoke(this) as Float) else null

    /** Null when it worked, otherwise why not. */
    private suspend fun attempt(action: suspend () -> Unit): String? = try {
        action()
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e("HealthConnect", "Not sent", e)
        e.message?.take(200) ?: e.javaClass.simpleName
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private suspend fun insert(record: ExerciseSessionRecord) = suspendCancellableCoroutine { cont ->
        context.getSystemService(HealthConnectManager::class.java).insertRecords(
            listOf(record),
            context.mainExecutor,
            object : OutcomeReceiver<InsertRecordsResponse, HealthConnectException> {
                override fun onResult(result: InsertRecordsResponse) = cont.resume(Unit)
                override fun onError(error: HealthConnectException) = cont.resumeWithException(error)
            },
        )
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun record(id: String, title: String, session: SharedSession): ExerciseSessionRecord {
        val metadata = Metadata.Builder()
            .setClientRecordId(id)
            // The highest version wins: a session sent again after a correction replaces the first.
            .setClientRecordVersion(System.currentTimeMillis())
            .build()
        return ExerciseSessionRecord.Builder(
            metadata, Instant.ofEpochMilli(session.startMs), Instant.ofEpochMilli(session.endMs),
            ExerciseSessionType.EXERCISE_SESSION_TYPE_STRENGTH_TRAINING,
        ).setTitle(title).setNotes(session.notes.ifEmpty { null }).setSegments(session.sets.map { segment(it) }).build()
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun segment(timed: TimedSet): ExerciseSegment {
        val set = timed.set
        val builder = ExerciseSegment.Builder(Instant.ofEpochMilli(timed.startMs), Instant.ofEpochMilli(timed.endMs), set.movement().type())
        if (set.unit == ShareUnit.REPS) set.amount?.let { builder.setRepetitionsCount(it) }
        // The documentation counts sets from 0, but Health Connect shows the number as it is: "Set 0".
        // Added in Android 16 QPR2, after the SDK this app is built with. Where they are missing, the
        // notes still say it all.
        builder.callIfPresent("setSetIndex", Int::class.javaPrimitiveType!!, set.set)
        // Always a load, 0 when there is none: on a card without one, Health Connect shows another card's.
        builder.callIfPresent("setWeight", Mass::class.java, Mass.fromGrams((set.loadKg ?: 0.0) * 1000))
        set.rpe?.let { builder.callIfPresent("setRateOfPerceivedExertion", Float::class.javaPrimitiveType!!, it.toFloat()) }
        return builder.build()
    }

    private fun Any.callIfPresent(method: String, type: Class<*>, value: Any) {
        try {
            javaClass.getMethod(method, type).invoke(this, value)
        } catch (e: ReflectiveOperationException) {
            Log.i("HealthConnect", "$method isn't available on this phone")
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun Movement.type(): Int = when (this) {
        Movement.ARM_CURL -> ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_ARM_CURL
        Movement.BALL_SLAM -> ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_BALL_SLAM
        Movement.BENCH_PRESS -> ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_BENCH_PRESS
        // Health Connect refuses a strength session holding any of these three under its own type.
        Movement.BIKE, Movement.ROWING_MACHINE, Movement.RUNNING -> ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_OTHER_WORKOUT
        Movement.BURPEE -> ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_BURPEE
        Movement.CRUNCH -> ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_CRUNCH
        Movement.DEADLIFT -> ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_DEADLIFT
        Movement.DUMBBELL_FRONT_RAISE -> ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_DUMBBELL_FRONT_RAISE
        Movement.DUMBBELL_LATERAL_RAISE -> ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_DUMBBELL_LATERAL_RAISE
        Movement.DUMBBELL_ROW -> ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_DUMBBELL_ROW
        Movement.FRONT_RAISE -> ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_FRONT_RAISE
        Movement.HIP_THRUST -> ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_HIP_THRUST
        Movement.JUMP_ROPE -> ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_JUMP_ROPE
        Movement.KETTLEBELL_SWING -> ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_KETTLEBELL_SWING
        Movement.LATERAL_RAISE -> ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_LATERAL_RAISE
        Movement.LEG_CURL -> ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_LEG_CURL
        Movement.LUNGE -> ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_LUNGE
        Movement.PLANK -> ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_PLANK
        Movement.PULL_UP -> ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_PULL_UP
        Movement.SHOULDER_PRESS -> ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_SHOULDER_PRESS
        Movement.SIT_UP -> ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_SIT_UP
        Movement.SQUAT -> ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_SQUAT
        Movement.TRICEPS_EXTENSION -> ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_DOUBLE_ARM_TRICEPS_EXTENSION
        Movement.WEIGHTLIFTING -> ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_WEIGHTLIFTING
        Movement.OTHER -> ExerciseSegmentType.EXERCISE_SEGMENT_TYPE_OTHER_WORKOUT
    }

    companion object {
        const val PERMISSION = "android.permission.health.WRITE_EXERCISE"
    }
}

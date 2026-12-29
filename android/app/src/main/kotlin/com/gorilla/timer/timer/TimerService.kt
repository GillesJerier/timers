package com.gorilla.timer.timer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.gorilla.timer.GorillaApp
import com.gorilla.timer.MainActivity
import com.gorilla.timer.R
import com.gorilla.timer.core.SegmentKind
import com.gorilla.timer.core.formatClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Keeps the workout running while the app is in the background or the screen is off: a
 * foreground service (with its notification) plus a partial wake lock, so the CPU keeps the
 * tick loop and the cues going.
 */
class TimerService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loop: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private lateinit var player: CuePlayer
    private var lastNotificationText = ""
    @Volatile private var lastStartId = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        player = CuePlayer(this, (application as GorillaApp).storage)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        when (intent?.action) {
            ACTION_TOGGLE_PAUSE -> TimerController.togglePause()
            ACTION_STOP -> {
                TimerController.finishNow()
            }
        }
        val notification = buildNotification(notificationText())
        if (Build.VERSION.SDK_INT >= 34) {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        if (loop == null) startLoop()
        return START_NOT_STICKY
    }

    private fun startLoop() {
        acquireWakeLock()
        loop = scope.launch {
            var finishedTicks = 0
            while (isActive) {
                val cues = TimerController.tick()
                cues.forEach { player.play(it) }
                updateNotification()
                val state = TimerController.state.value ?: break
                if (state.snapshot.finished) {
                    // Let the final voice line and beep finish (about 4 s) before going away.
                    // A new workout started meanwhile resets the count and keeps the loop.
                    if (++finishedTicks > 16) break
                    delay(250)
                } else {
                    finishedTicks = 0
                    delay(if (state.snapshot.paused) 250 else 50)
                }
            }
            loop = null
            stopSelfNow()
        }
    }

    private fun stopSelfNow() {
        // stopSelfResult ignores the request if a newer start (a new workout) came in meanwhile.
        if (TimerController.state.value?.snapshot?.finished == false) {
            startLoop() // a new workout started just as the last one wound down
            return
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelfResult(lastStartId)
    }

    override fun onDestroy() {
        scope.cancel()
        player.release()
        wakeLock?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GorillaTimer:workout").apply {
            setReferenceCounted(false)
            acquire(4 * 60 * 60 * 1000L) // safety net: never hold it longer than 4 hours
        }
    }

    private fun notificationText(): String {
        val state = TimerController.state.value ?: return "Starting…"
        val s = state.snapshot
        if (s.finished) return "Finished · ${formatClock(s.totalElapsedMs)}"
        val phase = when (s.segment.kind) {
            SegmentKind.PREPARE -> "Get ready"
            SegmentKind.WORK -> s.segment.label
            SegmentKind.REST -> "Rest"
        }
        val round = when {
            s.segment.openRounds -> " · Round ${s.segment.round}"
            s.segment.totalRounds > 1 -> " · Round ${s.segment.round}/${s.segment.totalRounds}"
            else -> ""
        }
        val paused = if (s.paused) " · Paused" else ""
        return "$phase$round · ${formatClock(s.displayMs, roundUp = !s.segment.countsUp)}$paused"
    }

    private fun updateNotification() {
        val text = notificationText()
        if (text == lastNotificationText) return
        lastNotificationText = text
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun buildNotification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val paused = TimerController.state.value?.snapshot?.paused == true
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(TimerController.state.value?.workout?.name ?: getString(R.string.app_name))
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, if (paused) "Resume" else "Pause", serviceIntent(ACTION_TOGGLE_PAUSE, 1))
            .addAction(0, "Stop", serviceIntent(ACTION_STOP, 2))
            .build()
    }

    private fun serviceIntent(action: String, requestCode: Int): PendingIntent =
        PendingIntent.getService(
            this, requestCode,
            Intent(this, TimerService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun createChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Workout timer", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shows the running workout"
                setShowBadge(false)
            },
        )
    }

    companion object {
        private const val CHANNEL_ID = "workout"
        private const val NOTIFICATION_ID = 1
        const val ACTION_TOGGLE_PAUSE = "com.gorilla.timer.TOGGLE_PAUSE"
        const val ACTION_STOP = "com.gorilla.timer.STOP"
    }
}

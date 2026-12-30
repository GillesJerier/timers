package com.gorilla.timer.ui

import androidx.compose.foundation.layout.padding
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gorilla.timer.core.SharedSession
import com.gorilla.timer.data.Check
import com.gorilla.timer.data.HealthConnect
import com.gorilla.timer.data.SendResult
import com.gorilla.timer.data.Storage
import kotlinx.coroutines.delay

/** The switch that sends each finished session to Health Connect, asking for the permission when needed. */
@Composable
fun HealthConnectSwitch(storage: Storage, health: HealthConnect, description: (on: Boolean) -> String) {
    val context = LocalContext.current
    val wanted = storage.settings.collectAsStateWithLifecycle().value.healthConnect
    // The permission can be taken back in Android's settings while the app is open.
    var allowed by remember { mutableStateOf(health.isAllowed) }
    LifecycleResumeEffect(Unit) {
        allowed = health.isAllowed
        onPauseOrDispose { }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = granted
        storage.updateSettings { it.copy(healthConnect = granted) }
        if (!granted) Toast.makeText(context, "Not allowed. You can change this in Android's Health Connect settings.", Toast.LENGTH_LONG).show()
    }
    if (!health.isAvailable) {
        Text("Health Connect needs Android 14 or newer.", style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.padding(16.dp))
        return
    }
    val on = wanted && allowed
    SwitchRow(
        "Health Connect", on,
        { v -> if (v && !health.isAllowed) ask.launch(HealthConnect.PERMISSION) else storage.updateSettings { it.copy(healthConnect = v) } },
        description = description(on),
    )
}

/** At the end of a session: Health Connect, and the text to paste in Strava. */
@Composable
fun ShareSession(storage: Storage, health: HealthConnect, id: String, title: String, session: SharedSession?) {
    val text = session?.text.orEmpty()
    val context = LocalContext.current
    val wanted = storage.settings.collectAsStateWithLifecycle().value.healthConnect
    var sent by remember { mutableStateOf<SendResult?>(null) }
    // Sent again when a set was corrected meanwhile: the new one takes the place of the old.
    LaunchedEffect(wanted, session) {
        sent = null
        // Loads are typed one tap at a time: wait for the last one.
        delay(1_000)
        if (wanted && health.isAllowed && session != null) sent = health.send(id, title, session)
    }
    GlassRows {
        HealthConnectSwitch(storage, health) { on ->
            when {
                !on -> "Exercises, sets, reps and loads"
                session == null -> "Nothing to send"
                else -> when (val result = sent) {
                    null -> "Sending…"
                    is SendResult.Sent -> when (val check = result.check) {
                        is Check.Same -> "Session sent. ${check.sets} sets checked: all as logged"
                        is Check.Different -> "Session sent, but ${check.sets} sets differ in Health Connect. ${check.example}"
                        is Check.Unknown -> "Session sent, not checked: ${check.reason}"
                    }
                    is SendResult.WithoutSets -> "Sent, but without its sets: ${result.reason}"
                    is SendResult.Failed -> "Couldn't send this session: ${result.reason}"
                }
            }
        }
        if (text.isNotEmpty()) {
            var copied by remember(text) { mutableStateOf(false) }
            val strava = remember { context.packageManager.getLaunchIntentForPackage(STRAVA) }
            Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Strava", style = MaterialTheme.typography.bodyLarge, color = Ink)
                    Text(
                        if (copied) "Copied. In your activity: Add exercises, Text, then paste" else "Summary to paste in your activity",
                        style = MaterialTheme.typography.bodySmall, color = InkMuted,
                    )
                }
                Spacer(Modifier.width(12.dp))
                if (copied && strava != null) {
                    PillButton("Open", height = 44.dp, onClick = { runCatching { context.startActivity(strava) } })
                } else {
                    PillButton("Copy", height = 44.dp, onClick = {
                        context.copy(text)
                        copied = true
                    })
                }
            }
        }
    }
}

private const val STRAVA = "com.strava"

private fun Context.copy(text: String) =
    (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Workout", text))

package com.gorilla.timer.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gorilla.timer.data.Storage
import com.gorilla.timer.timer.CuePlayer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(storage: Storage, onBack: () -> Unit) {
    val s by storage.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val player = remember { CuePlayer(context, storage) }
    DisposableEffect(Unit) { onDispose { player.release() } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontWeight = FontWeight.Black) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        ) {
            Section("Sound")
            SwitchRow("Beeps", s.sound, { v -> storage.updateSettings { it.copy(sound = v) } })
            SwitchRow("Voice", s.voice, { v -> storage.updateSettings { it.copy(voice = v) } },
                description = "Says \"Go\", \"Rest\", \"Round 3\", \"Halfway\"…")
            if (s.voice) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                    FilterChip(selected = s.voiceLanguage == "en", onClick = { storage.updateSettings { it.copy(voiceLanguage = "en") } },
                        label = { Text("English") })
                    FilterChip(selected = s.voiceLanguage == "fr", onClick = { storage.updateSettings { it.copy(voiceLanguage = "fr") } },
                        label = { Text("Français") })
                }
                SwitchRow("Voice countdown", s.voiceCountdown, { v -> storage.updateSettings { it.copy(voiceCountdown = v) } },
                    description = "Say \"3, 2, 1\" instead of beeping")
            }
            OutlinedButton(onClick = { player.test() }, modifier = Modifier.padding(vertical = 4.dp)) { Text("Test sound") }
            SwitchRow("Vibration", s.vibrate, { v -> storage.updateSettings { it.copy(vibrate = v) } })

            Section("Cues")
            NumberRow("Countdown beeps", s.countdownSeconds, { v -> storage.updateSettings { it.copy(countdownSeconds = v) } },
                min = 0, max = 10, suffix = " s")
            SwitchRow("Halfway", s.halfway, { v -> storage.updateSettings { it.copy(halfway = v) } },
                description = "For work phases of 2 minutes or more")
            SwitchRow("One minute left", s.oneMinuteLeft, { v -> storage.updateSettings { it.copy(oneMinuteLeft = v) } },
                description = "For work phases of 3 minutes or more")
            SwitchRow("Minute marks", s.minuteMarks, { v -> storage.updateSettings { it.copy(minuteMarks = v) } },
                description = "Announce each minute while For Time counts up")

            Section("Timer")
            DurationRow("Default get-ready countdown", s.prepSeconds, { v -> storage.updateSettings { it.copy(prepSeconds = v) } },
                max = 60, zeroLabel = "Off")
            SwitchRow("Keep screen on", s.keepScreenOn, { v -> storage.updateSettings { it.copy(keepScreenOn = v) } },
                description = "While the timer screen is open")

            Section("Background")
            Text(
                "The timer keeps running with the screen off. Some phones (Xiaomi, Samsung, Huawei…) still stop apps " +
                    "in the background to save battery: if cues stop when the phone is locked, allow the app to run unrestricted.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            var ignoring by remember { mutableStateOf(isIgnoringBatteryOptimizations(context)) }
            OutlinedButton(
                onClick = {
                    requestIgnoreBatteryOptimizations(context)
                    ignoring = isIgnoringBatteryOptimizations(context)
                },
                enabled = !ignoring,
                modifier = Modifier.padding(vertical = 8.dp),
            ) { Text(if (ignoring) "Battery optimisation already off" else "Turn off battery optimisation") }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            val version = remember {
                runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
            }
            Text("Gorilla Timer ${version ?: ""}", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 24.dp))
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title.uppercase(),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 4.dp),
    )
}

private fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}

@SuppressLint("BatteryLife") // personal sideloaded app: asking directly is what we want
private fun requestIgnoreBatteryOptimizations(context: Context) {
    val intent = Intent(AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

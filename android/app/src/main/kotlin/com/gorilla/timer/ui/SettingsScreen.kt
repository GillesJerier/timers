package com.gorilla.timer.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gorilla.timer.data.Storage
import com.gorilla.timer.timer.CuePlayer
import kotlin.math.roundToInt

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
            if (s.voice) {
                var picking by remember { mutableStateOf(false) }
                val chosen = s.voiceNames[s.voiceLanguage]
                Row(
                    Modifier.fillMaxWidth().clickable { picking = true }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Voice", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(
                        chosen?.let { voiceLabel(it) } ?: "Phone default",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (picking) VoicePickerDialog(storage, player, onDismiss = { picking = false })

                SliderRow(
                    label = "Pitch",
                    hint = "Lower is deeper",
                    value = s.voicePitch,
                    range = 0.5f..1.5f,
                    onChange = { v -> storage.updateSettings { it.copy(voicePitch = v) } },
                    onDone = { player.sample() },
                )
                SliderRow(
                    label = "Speed",
                    hint = null,
                    value = s.voiceRate,
                    range = 0.7f..1.5f,
                    onChange = { v -> storage.updateSettings { it.copy(voiceRate = v) } },
                    onDone = { player.sample() },
                )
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
private fun SliderRow(label: String, hint: String?, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, onDone: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text("×%.1f".format(value), style = MaterialTheme.typography.bodyMedium)
        }
        if (hint != null) {
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = value,
            onValueChange = { onChange((it * 10).roundToInt() / 10f) },
            onValueChangeFinished = onDone,
            valueRange = range,
            steps = ((range.endInclusive - range.start) * 10).roundToInt() - 1,
        )
    }
}

/** "en-us-x-iom-local" → "United States · iom". Other engines' names are shown as they are. */
private fun voiceLabel(name: String): String {
    val parts = name.split('-')
    val x = parts.indexOf("x")
    if (x < 2 || x + 1 >= parts.size) return name
    val country = java.util.Locale(parts[0], parts[1].uppercase()).displayCountry
    val online = if (name.endsWith("-network")) " · online" else ""
    return "$country · ${parts[x + 1]}$online"
}

@Composable
private fun VoicePickerDialog(storage: Storage, player: CuePlayer, onDismiss: () -> Unit) {
    val s by storage.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val voices = remember(s.voiceLanguage) { player.voicesFor(s.voiceLanguage).map { it.name } }
    val chosen = s.voiceNames[s.voiceLanguage]
    fun choose(name: String?) {
        storage.updateSettings {
            it.copy(voiceNames = if (name == null) it.voiceNames - it.voiceLanguage else it.voiceNames + (it.voiceLanguage to name))
        }
        player.sample()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Voice") },
        text = {
            Column {
                Text(
                    "Tap a voice to hear it. Android doesn't say which voices are male: try them and keep the one you like.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyColumn(Modifier.heightIn(max = 380.dp).padding(top = 8.dp)) {
                    item { VoiceRow("Phone default", chosen == null) { choose(null) } }
                    items(voices) { name -> VoiceRow(voiceLabel(name), chosen == name) { choose(name) } }
                }
                if (voices.isEmpty()) {
                    Text(
                        "No voices listed yet: close and reopen this in a second, or add voices in Android's text-to-speech settings.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                TextButton(onClick = {
                    runCatching {
                        context.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }) { Text("Android text-to-speech settings") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun VoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, style = MaterialTheme.typography.bodyLarge)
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

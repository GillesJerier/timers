package com.gorilla.timer.ui

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gorilla.timer.data.Storage
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import com.gorilla.timer.data.Backup
import com.gorilla.timer.data.Backups
import com.gorilla.timer.data.HealthConnect
import com.gorilla.timer.data.TrainingLog
import com.gorilla.timer.core.Limits
import com.gorilla.timer.core.TooLargeException
import com.gorilla.timer.core.readAtMost
import com.gorilla.timer.core.trainingCsv
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.gorilla.timer.timer.CuePlayer
import com.gorilla.timer.timer.SoundPack
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(storage: Storage, backups: Backups, log: TrainingLog, health: HealthConnect, onBack: () -> Unit) {
    val s by storage.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val player = remember { CuePlayer(context, storage) }
    DisposableEffect(Unit) { onDispose { player.release() } }

    Column(Modifier.fillMaxSize()) {
        ScreenBar("Settings", onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp),
        ) {
            Section("Sound") {
                SwitchRow("Beeps", s.sound, { v -> storage.updateSettings { it.copy(sound = v) } })
                if (s.sound) {
                    var choosingSounds by remember { mutableStateOf(false) }
                    SettingRow("Sound type", SoundPack.byId(s.soundPack).label, valueIsWord = true, onClick = { choosingSounds = true })
                    if (choosingSounds) SoundPackDialog(storage, player, onDismiss = { choosingSounds = false })
                }
                SwitchRow("Voice", s.voice, { v -> storage.updateSettings { it.copy(voice = v) } },
                    description = "Says \"Get ready\", \"Round 2, go!\", \"Rest, 1 minute\", \"Halfway there!\", \"Last round!\"…")
                if (s.voice) {
                    SegmentedControl(
                        options = listOf("English", "Français"),
                        selected = if (s.voiceLanguage == "fr") 1 else 0,
                        onSelect = { i -> storage.updateSettings { it.copy(voiceLanguage = if (i == 1) "fr" else "en") } },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        fill = true,
                    )
                }
                if (s.voice) {
                    var picking by remember { mutableStateOf(false) }
                    val chosen = s.voiceNames[s.voiceLanguage]
                    SettingRow("Voice", chosen?.let { voiceLabel(it) } ?: "Phone default", valueIsWord = true, onClick = { picking = true })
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
                CardButton("Test sound", icon = Glyphs.Play) { player.test() }
                SwitchRow("Vibration", s.vibrate, { v -> storage.updateSettings { it.copy(vibrate = v) } })
            }

            Section("Cues") {
                NumberRow("Countdown beeps", s.countdownSeconds, { v -> storage.updateSettings { it.copy(countdownSeconds = v) } },
                    min = 0, max = 10, suffix = " s")
                SwitchRow("Halfway", s.halfway, { v -> storage.updateSettings { it.copy(halfway = v) } },
                    description = "\"Halfway there!\" for every work phase of 1 minute or more")
                SwitchRow("One minute left", s.oneMinuteLeft, { v -> storage.updateSettings { it.copy(oneMinuteLeft = v) } },
                    description = "For work phases of 3 minutes or more, and rests longer than 1 minute")
                SwitchRow("10 seconds left", s.tenSecondsLeft, { v -> storage.updateSettings { it.copy(tenSecondsLeft = v) } },
                    description = "For rests longer than 10 seconds")
                SwitchRow("Minute marks", s.minuteMarks, { v -> storage.updateSettings { it.copy(minuteMarks = v) } },
                    description = "Announce each minute while For Time counts up")
            }

            Section("Timer") {
                DurationRow("Get-ready countdown", s.prepSeconds, { v -> storage.updateSettings { it.copy(prepSeconds = v) } },
                    max = 60, zeroLabel = "Off")
                SwitchRow("Keep screen on", s.keepScreenOn, { v -> storage.updateSettings { it.copy(keepScreenOn = v) } },
                    description = "While the timer screen is open")
            }

            Section("Background") {
                Note(
                    "The timer keeps running with the screen off. Some phones (Xiaomi, Samsung, Huawei…) still stop apps " +
                        "in the background to save battery: if cues stop when the phone is locked, allow the app to run unrestricted.",
                )
                var ignoring by remember { mutableStateOf(isIgnoringBatteryOptimizations(context)) }
                CardButton(if (ignoring) "Battery optimisation already off" else "Turn off battery optimisation", enabled = !ignoring) {
                    requestIgnoreBatteryOptimizations(context)
                    ignoring = isIgnoringBatteryOptimizations(context)
                }
            }

            Section("Training history") {
                val sets by log.sets.collectAsStateWithLifecycle()
                val times by log.times.collectAsStateWithLifecycle()
                val export = rememberCsvExport { trainingCsv(sets, times) }
                Note(
                    if (sets.isEmpty() && times.isEmpty()) "Every set you log will be here, to export as CSV."
                    else "Every set and conditioning time, one per line, as CSV for Sheets.",
                )
                CardButton("Export all history", icon = Glyphs.Share, enabled = sets.isNotEmpty() || times.isNotEmpty()) {
                    export("gorilla-training-history-${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.csv")
                }
            }

            Section("Sharing") {
                HealthConnectSwitch(storage, health) { "Send each finished session" }
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("Conditioning values", style = MaterialTheme.typography.bodyLarge, color = Ink)
                    Text(
                        "The program gives two, like 15/12 cal: the one to share with Health Connect and Strava",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted,
                    )
                    SegmentedControl(
                        options = listOf("Men", "Women"),
                        selected = if (s.womenValues) 1 else 0,
                        onSelect = { i -> storage.updateSettings { it.copy(womenValues = i == 1) } },
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        fill = true,
                    )
                }
            }

            Section("Backup") {
                AutoBackupSection(backups)
                BackupSection(storage, backups)
            }

            val version = remember {
                runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
            }
            Text("Gorilla Training ${version ?: ""}", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 24.dp, bottom = 24.dp))
        }
    }
}

@Composable
private fun SliderRow(label: String, hint: String?, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, onDone: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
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

/** Lists the sound packs; tapping one selects it and plays "3, 2, 1, go" with it. */
@Composable
private fun SoundPackDialog(storage: Storage, player: CuePlayer, onDismiss: () -> Unit) {
    val s by storage.settings.collectAsStateWithLifecycle()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sound type") },
        text = {
            Column {
                Text(
                    "Tap a set to hear its countdown and start sound.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                SoundPack.entries.forEach { pack ->
                    val pick = {
                        storage.updateSettings { it.copy(soundPack = pack.id) }
                        player.previewPack(pack)
                    }
                    Row(
                        Modifier.fillMaxWidth().clickable(onClick = pick).padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = SoundPack.byId(s.soundPack) == pack, onClick = pick)
                        Column {
                            Text(pack.label, style = MaterialTheme.typography.bodyLarge)
                            Text(pack.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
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

/** A copy of everything after each block of a session, in a folder chosen once. */
@Composable
private fun AutoBackupSection(backups: Backups) {
    val auto by backups.auto.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) scope.launch { backups.setFolder(uri) }
    }
    SwitchRow(
        "Automatic backup", auto.folder != null,
        { on -> if (on) pick.launch(null) else scope.launch { backups.setFolder(null) } },
        description = when {
            auto.folder == null -> "After each block of a session, in a folder you choose"
            auto.failed -> null
            else -> auto.lastAtEpochMs?.let { "Last one: " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it)) }
        },
    )
    if (auto.failed) {
        Text(
            "The last automatic backup failed. Choose the folder again.",
            style = MaterialTheme.typography.bodySmall, color = PhasePrepare, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
        CardButton("Choose the folder") { pick.launch(null) }
    }
}

/**
 * Export writes everything to a JSON file the user picks (Downloads, Drive…);
 * import reads one back and, after confirmation, replaces what it holds.
 */
@Composable
private fun BackupSection(storage: Storage, backups: Backups) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Backup?>(null) }
    val presets by storage.presets.collectAsStateWithLifecycle()
    val history by storage.history.collectAsStateWithLifecycle()

    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val text = backups.export()
                    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
                }.isSuccess
            }
            toast(if (ok) "Backup saved" else "Couldn't write the backup file")
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)!!.use { readAtMost(it, Limits.MAX_FILE_BYTES).decodeToString() }
                }
            }
            val tooLarge = text.exceptionOrNull() is TooLargeException
            val read = text.getOrNull()
            if (read == null) {
                toast(if (tooLarge) "This file is too large to be a Gorilla Training backup." else "Couldn't read that file")
                return@launch
            }
            storage.parseBackup(read)
                .onSuccess { pending = it }
                .onFailure { toast(it.message ?: "This file isn't a Gorilla Training backup.") }
        }
    }

    Note(
        "Saves everything to a file: settings, presets, workouts, imported weeks and logged sets. Keep it somewhere safe (Drive, your computer): " +
            "uninstalling the app deletes its data.",
    )
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PillButton("Export backup", onClick = {
            val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            exportLauncher.launch("gorilla-timer-backup-$date.json")
        }, height = 48.dp, contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.weight(1f))
        PillButton("Import backup", onClick = {
            // Some file pickers don't tag .json files as JSON, so accept any file and check its content.
            importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*"))
        }, height = 48.dp, contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.weight(1f))
    }

    pending?.let { backup ->
        val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(backup.exportedAtEpochMs))
        ConfirmDialog(
            title = "Restore this backup?",
            text = "Backup from $date: ${backup.presets.size} presets, ${backup.history.size} workouts and ${backup.sets?.size ?: 0} logged sets.\n\n" +
                "It replaces your current settings, ${presets.size} presets and ${history.size} workouts" +
                if (backup.sets != null) ", and every set logged on this phone." else ". This older backup has no logged sets: yours stay as they are.",
            confirm = "Restore",
            onConfirm = {
                pending = null
                scope.launch {
                    toast(
                        when (backups.restore(backup)) {
                            Backups.Restored.ALL -> "Backup restored"
                            Backups.Restored.PARTLY -> "The backup couldn't be fully restored"
                            Backups.Restored.NOTHING -> "The backup couldn't be restored"
                            Backups.Restored.NO_COPY -> "Nothing was restored: the current data couldn't be kept first"
                        },
                    )
                }
            },
            onDismiss = { pending = null },
        )
    }
}

/** A label, and its settings as the rows of one card. */
@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Text(title.uppercase(), style = LabelStyle, color = InkMuted, modifier = Modifier.padding(start = 4.dp, top = 24.dp, bottom = 10.dp))
    GlassRows(content = content)
}

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = InkMuted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp))
}

/** A button on its own row of a card. */
@Composable
private fun CardButton(text: String, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        PillButton(text, onClick = onClick, icon = icon, enabled = enabled, height = 48.dp, contentPadding = PaddingValues(horizontal = 12.dp), modifier = Modifier.fillMaxWidth())
    }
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

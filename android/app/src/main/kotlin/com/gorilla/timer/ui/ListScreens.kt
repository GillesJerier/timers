package com.gorilla.timer.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gorilla.timer.core.describe
import com.gorilla.timer.core.formatClock
import com.gorilla.timer.core.plannedDurationMs
import com.gorilla.timer.data.Preset
import com.gorilla.timer.data.Storage
import java.text.DateFormat
import java.util.Date

@Composable
private fun ListScaffold(
    title: String,
    onBack: () -> Unit,
    action: @Composable () -> Unit = { Spacer(Modifier.width(48.dp)) },
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        ScreenBar(title, onBack, action)
        content()
    }
}

@Composable
private fun listPadding() =
    PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())

@Composable
private fun EmptyMessage(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun PresetsScreen(storage: Storage, onBack: () -> Unit, onEdit: (Preset) -> Unit, onStart: (Preset) -> Unit) {
    val presets by storage.presets.collectAsStateWithLifecycle()
    var toDelete by remember { mutableStateOf<Preset?>(null) }
    ListScaffold("Presets", onBack) {
        if (presets.isEmpty()) {
            EmptyMessage("No presets yet.\nSet up a workout and tap \"Save preset\".")
        } else {
            LazyColumn(
                contentPadding = listPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(presets, key = { it.id }) { preset ->
                    Box(Modifier.fillMaxWidth().glass().clickable(role = Role.Button) { onEdit(preset) }) {
                        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(preset.workout.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    preset.workout.blocks.joinToString(" → ") { it.describe() },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                preset.workout.plannedDurationMs()?.let {
                                    Text("Total ${formatClock(it)}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            RoundIconButton(Glyphs.Trash, "Delete", { toDelete = preset }, style = IconStyle.Bare)
                            RoundIconButton(Glyphs.Play, "Start", { onStart(preset) }, style = IconStyle.Outlined)
                        }
                    }
                }
            }
        }
    }
    toDelete?.let { p ->
        ConfirmDialog("Delete preset?", "\"${p.workout.name}\" will be removed.", "Delete",
            onConfirm = { storage.deletePreset(p.id); toDelete = null },
            onDismiss = { toDelete = null })
    }
}

@Composable
fun HistoryScreen(storage: Storage, onBack: () -> Unit) {
    val history by storage.history.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }
    val format = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    ListScaffold(
        "History", onBack,
        action = {
            if (history.isNotEmpty()) RoundIconButton(Glyphs.Trash, "Clear history", { confirmClear = true })
            else Spacer(Modifier.width(48.dp))
        },
    ) {
        if (history.isEmpty()) {
            EmptyMessage("No workouts yet.\nFinished workouts appear here.")
        } else {
            LazyColumn(
                contentPadding = listPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(history, key = { it.id }) { entry ->
                    Box(Modifier.fillMaxWidth().glass()) {
                        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(format.format(Date(entry.startedAtEpochMs)), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(entry.workout.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(entry.workout.blocks.joinToString(" → ") { it.describe() }, style = MaterialTheme.typography.bodySmall)
                                val rounds = entry.rounds.values.sum()
                                Text(
                                    buildString {
                                        append("Time ${formatClock(entry.workMs)}")
                                        if (entry.rounds.isNotEmpty()) append(" · $rounds round${if (rounds == 1) "" else "s"}")
                                        if (!entry.completed) append(" · stopped early")
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            RoundIconButton(Glyphs.Trash, "Delete", { storage.deleteHistory(entry.id) }, style = IconStyle.Bare)
                        }
                    }
                }
            }
        }
    }
    if (confirmClear) {
        ConfirmDialog("Clear history?", "All saved workouts will be removed.", "Clear",
            onConfirm = { storage.clearHistory(); confirmClear = false },
            onDismiss = { confirmClear = false })
    }
}

package com.gorilla.timer.ui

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ListScaffold(
    title: String,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, fontWeight = FontWeight.Black) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = { actions() },
            )
        },
        content = content,
    )
}

@Composable
private fun EmptyMessage(text: String, padding: PaddingValues) {
    Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun PresetsScreen(storage: Storage, onBack: () -> Unit, onEdit: (Preset) -> Unit, onStart: (Preset) -> Unit) {
    val presets by storage.presets.collectAsStateWithLifecycle()
    var toDelete by remember { mutableStateOf<Preset?>(null) }
    ListScaffold("Presets", onBack) { padding ->
        if (presets.isEmpty()) {
            EmptyMessage("No presets yet.\nSet up a workout and tap \"Save preset\".", padding)
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                items(presets, key = { it.id }) { preset ->
                    Card(
                        onClick = { onEdit(preset) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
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
                            IconButton(onClick = { toDelete = preset }) { Icon(Icons.Filled.Delete, contentDescription = "Delete") }
                            FilledIconButton(onClick = { onStart(preset) }) { Icon(Icons.Filled.PlayArrow, contentDescription = "Start") }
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
        actions = {
            if (history.isNotEmpty()) {
                IconButton(onClick = { confirmClear = true }) { Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear history") }
            }
        },
    ) { padding ->
        if (history.isEmpty()) {
            EmptyMessage("No workouts yet.\nFinished workouts appear here.", padding)
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                items(history, key = { it.id }) { entry ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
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
                            IconButton(onClick = { storage.deleteHistory(entry.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete")
                            }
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

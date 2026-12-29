package com.gorilla.timer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gorilla.timer.core.Block
import com.gorilla.timer.core.IntervalItem
import com.gorilla.timer.core.Workout
import com.gorilla.timer.core.WorkoutType
import com.gorilla.timer.core.formatClock
import com.gorilla.timer.core.plannedDurationMs
import com.gorilla.timer.data.Preset
import com.gorilla.timer.data.Storage
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(
    workout: Workout,
    presetId: String?,
    storage: Storage,
    onChange: (workout: Workout, presetId: String?) -> Unit,
    onBack: () -> Unit,
    onStart: (Workout) -> Unit,
) {
    var naming by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(modeTitle(workout.type)) },
                navigationIcon = {
                    RoundIconButton(Glyphs.ChevronLeft, "Back", onBack, outlined = false)
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Row(
                Modifier.fillMaxWidth().padding(16.dp).padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = { naming = true },
                    modifier = Modifier.weight(1f).height(56.dp),
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text(if (presetId == null) "Save preset" else "Update preset")
                }
                PillButton(
                    text = "Start",
                    icon = Glyphs.Play,
                    style = PillStyle.Brand,
                    onClick = { onStart(workout) },
                    enabled = workout.blocks.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                )
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {

            if (workout.type == WorkoutType.MIX) {
                MixEditor(workout.blocks) { onChange(workout.copy(blocks = it), presetId) }
            } else {
                workout.blocks.firstOrNull()?.let { block ->
                    BlockEditor(block) { onChange(workout.copy(blocks = listOf(it)), presetId) }
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            // The get-ready countdown is a setting (Settings > Timer), not part of the workout:
            // the total shown here is the workout itself.
            val total = workout.copy(prepSeconds = 0).plannedDurationMs()
            Text(
                if (total != null) "Total: ${formatClock(total)}" else "Total: open (ends when you tap Finish)",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(vertical = 12.dp),
            )
        }
    }
    if (naming) {
        PresetNameDialog(
            initialName = workout.name,
            updating = presetId != null,
            onDismiss = { naming = false },
            onSave = { name ->
                val preset = Preset(
                    id = presetId ?: java.util.UUID.randomUUID().toString(),
                    workout = workout.copy(name = name),
                )
                storage.savePreset(preset)
                onChange(preset.workout, preset.id)
                naming = false
                scope.launch { snackbar.showSnackbar("Saved \"$name\" to presets") }
            },
        )
    }
}

/** Asks for the preset's name; the only place where a workout gets named. */
@Composable
private fun PresetNameDialog(initialName: String, updating: Boolean, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (updating) "Update preset" else "Save preset") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(40) },
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(name.trim()) }, enabled = name.isNotBlank()) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

fun modeTitle(type: WorkoutType) = when (type) {
    WorkoutType.FOR_TIME -> "For Time"
    WorkoutType.AMRAP -> "AMRAP"
    WorkoutType.EMOM -> "EMOM"
    WorkoutType.TABATA -> "Tabata"
    WorkoutType.CUSTOM -> "Custom intervals"
    WorkoutType.MIX -> "Mix"
}

@Composable
private fun BlockEditor(block: Block, onChange: (Block) -> Unit) {
    when (block) {
        is Block.ForTime -> {
            SwitchRow(
                label = "Time cap",
                checked = block.capSeconds > 0,
                onChange = { on -> onChange(block.copy(capSeconds = if (on) 20 * 60 else 0)) },
                description = if (block.capSeconds > 0) null else "No cap: tap Finish when you're done",
            )
            if (block.capSeconds > 0) {
                DurationRow("Cap", block.capSeconds, { onChange(block.copy(capSeconds = it)) }, min = 15)
            }
        }
        is Block.Amrap -> DurationRow("Duration", block.durationSeconds, { onChange(block.copy(durationSeconds = it)) }, min = 15)
        is Block.Emom -> {
            DurationRow("Every", block.intervalSeconds, { onChange(block.copy(intervalSeconds = it)) }, min = 5)
            if (!block.deathBy) NumberRow("Rounds", block.rounds, { onChange(block.copy(rounds = it)) })
            SwitchRow(
                label = "Death by",
                checked = block.deathBy,
                onChange = { onChange(block.copy(deathBy = it)) },
                description = if (block.deathBy) "No round limit: tap Finish when you can't keep up" else "As long as possible, with no round limit",
            )
        }
        is Block.Tabata -> {
            DurationRow("Work", block.workSeconds, { onChange(block.copy(workSeconds = it)) }, min = 5)
            DurationRow("Rest", block.restSeconds, { onChange(block.copy(restSeconds = it)) })
            NumberRow("Rounds", block.rounds, { onChange(block.copy(rounds = it)) })
        }
        is Block.Intervals -> IntervalsEditor(block, onChange)
        // Made from a training day, never edited here.
        is Block.Sets -> NumberRow("${block.unit}s", block.rounds, { onChange(block.copy(rounds = it)) })
        is Block.Rest -> DurationRow("Rest", block.seconds, { onChange(block.copy(seconds = it)) }, min = 5)
    }
}

@Composable
private fun IntervalsEditor(block: Block.Intervals, onChange: (Block) -> Unit) {
    NumberRow("Rounds", block.rounds, { onChange(block.copy(rounds = it)) })
    block.items.forEachIndexed { i, item ->
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = item.label,
                        onValueChange = { v -> onChange(block.copy(items = block.items.replace(i, item.copy(label = v.take(30))))) },
                        label = { Text("Label") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { onChange(block.copy(items = block.items.filterIndexed { j, _ -> j != i })) },
                        enabled = block.items.size > 1,
                    ) { Icon(Icons.Filled.Delete, contentDescription = "Delete interval") }
                }
                SegmentedControl(
                    options = listOf("Work", "Rest"),
                    selected = if (item.rest) 1 else 0,
                    onSelect = { sel -> onChange(block.copy(items = block.items.replace(i, item.copy(rest = sel == 1)))) },
                    modifier = Modifier.padding(top = 6.dp),
                )
                DurationRow("Duration", item.seconds, { s ->
                    onChange(block.copy(items = block.items.replace(i, item.copy(seconds = s))))
                }, min = 1)
            }
        }
    }
    OutlinedButton(
        onClick = {
            val rest = block.items.lastOrNull()?.rest == false
            onChange(block.copy(items = block.items + IntervalItem(if (rest) "Rest" else "Work", if (rest) 20 else 40, rest)))
        },
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        Icon(Icons.Filled.Add, contentDescription = null)
        Text("Add interval")
    }
}

private fun <T> List<T>.replace(index: Int, value: T): List<T> = mapIndexed { i, v -> if (i == index) value else v }

private fun <T> List<T>.move(from: Int, to: Int): List<T> {
    if (to !in indices) return this
    val m = toMutableList()
    m.add(to, m.removeAt(from))
    return m
}

private fun blockTitle(block: Block) = when (block) {
    is Block.ForTime -> "For Time"
    is Block.Amrap -> "AMRAP"
    is Block.Emom -> "EMOM"
    is Block.Tabata -> "Tabata"
    is Block.Intervals -> "Intervals"
    is Block.Sets -> "${block.unit}s"
    is Block.Rest -> "Rest"
}

@Composable
private fun MixEditor(blocks: List<Block>, onChange: (List<Block>) -> Unit) {
    blocks.forEachIndexed { i, block ->
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${i + 1}. ${blockTitle(block)}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { onChange(blocks.move(i, i - 1)) }, enabled = i > 0) {
                        Icon(Icons.Filled.ArrowUpward, contentDescription = "Move up")
                    }
                    IconButton(onClick = { onChange(blocks.move(i, i + 1)) }, enabled = i < blocks.lastIndex) {
                        Icon(Icons.Filled.ArrowDownward, contentDescription = "Move down")
                    }
                    IconButton(onClick = { onChange(blocks.filterIndexed { j, _ -> j != i }) }) {
                        Icon(Icons.Filled.Close, contentDescription = "Remove part")
                    }
                }
                BlockEditor(block) { onChange(blocks.replace(i, it)) }
            }
        }
    }
    var menu by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Text("Add part")
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            listOf(
                "AMRAP" to Block.Amrap(),
                "EMOM" to Block.Emom(),
                "Tabata" to Block.Tabata(),
                "For Time" to Block.ForTime(10 * 60),
                "Intervals" to Block.Intervals(),
                "Rest" to Block.Rest(),
            ).forEach { (name, b) ->
                DropdownMenuItem(text = { Text(name) }, onClick = {
                    onChange(blocks + b)
                    menu = false
                })
            }
        }
    }
}

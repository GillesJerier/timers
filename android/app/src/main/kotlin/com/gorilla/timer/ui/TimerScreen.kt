package com.gorilla.timer.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gorilla.timer.core.SegmentKind
import com.gorilla.timer.core.describe
import com.gorilla.timer.core.formatClock
import com.gorilla.timer.data.Settings
import com.gorilla.timer.timer.TimerController
import com.gorilla.timer.timer.TimerState

@Composable
fun TimerScreen(
    state: TimerState,
    settings: Settings,
    onBack: () -> Unit,
    onDone: () -> Unit,
    onAgain: () -> Unit,
) {
    val snap = state.snapshot
    val view = LocalView.current
    DisposableEffect(settings.keepScreenOn) {
        view.keepScreenOn = settings.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    val target = when {
        snap.finished -> DoneColor
        snap.paused -> PausedColor
        else -> phaseColor(snap.segment.kind)
    }
    val background by animateColorAsState(target, label = "phase")
    var confirmStop by remember { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxSize()
            .background(background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        if (snap.finished) {
            Summary(state, onDone = onDone, onAgain = onAgain)
        } else {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val landscape = maxWidth > maxHeight
                Column(Modifier.fillMaxSize().padding(12.dp)) {
                    TopRow(state.workout.name, onBack = onBack, onStop = { confirmStop = true })
                    if (landscape) {
                        Row(Modifier.fillMaxSize()) {
                            Column(Modifier.weight(1.4f).fillMaxHeight()) {
                                PhaseInfo(state)
                                BigClock(state, Modifier.weight(1f))
                                Progress(state)
                            }
                            Spacer(Modifier.size(16.dp))
                            Column(
                                Modifier.weight(1f).fillMaxHeight(),
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Controls(state)
                            }
                        }
                    } else {
                        PhaseInfo(state)
                        BigClock(state, Modifier.weight(1f))
                        Progress(state)
                        Spacer(Modifier.height(16.dp))
                        Controls(state)
                    }
                }
            }
        }
    }

    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            title = { Text("Stop the workout?") },
            text = { Text("\"Stop\" ends it now and saves it to your history. \"Discard\" throws it away.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmStop = false
                    TimerController.finishNow()
                }) { Text("Stop") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        confirmStop = false
                        onDone()
                    }) { Text("Discard") }
                    TextButton(onClick = { confirmStop = false }) { Text("Cancel") }
                }
            },
        )
    }
}

@Composable
private fun TopRow(title: String, onBack: () -> Unit, onStop: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(Icons.Filled.ExpandMore, contentDescription = "Back (the timer keeps running)", tint = Color.White)
        }
        Text(
            title,
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onStop) { Icon(Icons.Filled.Close, contentDescription = "Stop", tint = Color.White) }
    }
}

@Composable
private fun PhaseInfo(state: TimerState) {
    val snap = state.snapshot
    val seg = snap.segment
    val phase = when {
        snap.paused -> "PAUSED"
        seg.kind == SegmentKind.PREPARE -> "GET READY"
        seg.kind == SegmentKind.REST -> seg.label.uppercase()
        else -> seg.label.uppercase()
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (state.workout.blocks.size > 1 && seg.blockIndex >= 0) {
            Text(
                "Part ${seg.blockIndex + 1}/${state.workout.blocks.size} · ${state.workout.blocks[seg.blockIndex].describe()}",
                color = Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Text(phase, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black)
        if (seg.totalRounds > 1) {
            Text(
                "ROUND ${seg.round} / ${seg.totalRounds}",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun BigClock(state: TimerState, modifier: Modifier = Modifier) {
    val snap = state.snapshot
    val text = formatClock(snap.displayMs, roundUp = !snap.segment.countsUp && snap.remainingInSegmentMs != null)
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        // The digital font is about 0.55 em wide per character: fill the width, but not the height.
        val byWidth = maxWidth.value / (text.length * 0.56f)
        val byHeight = maxHeight.value * 0.85f
        val size = with(density) { minOf(byWidth, byHeight).dp.toSp() }
        Text(text, color = Color.White, fontFamily = DigitalFont, fontSize = size, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun Progress(state: TimerState) {
    val snap = state.snapshot
    Column(Modifier.fillMaxWidth()) {
        snap.segmentProgress?.let { p ->
            LinearProgressIndicator(
                progress = { p },
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.25f),
                modifier = Modifier.fillMaxWidth().height(10.dp),
            )
        }
        val total = snap.totalDurationMs
        Text(
            if (total != null) "Total ${formatClock(snap.totalElapsedMs)} / ${formatClock(total)}"
            else "Total ${formatClock(snap.totalElapsedMs)}",
            color = Color.White.copy(alpha = 0.85f),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        )
    }
}

@Composable
private fun ColumnScope.Controls(state: TimerState) {
    val snap = state.snapshot
    val seg = snap.segment
    if (seg.tracksRounds && seg.kind == SegmentKind.WORK) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            FilledIconButton(
                onClick = { TimerController.removeRound() },
                enabled = state.roundsInCurrentBlock > 0,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White.copy(alpha = 0.2f), contentColor = Color.White),
                modifier = Modifier.size(56.dp),
            ) { Icon(Icons.Filled.Remove, contentDescription = "Undo round") }
            Spacer(Modifier.size(12.dp))
            Button(
                onClick = { TimerController.addRound() },
                enabled = !snap.paused,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                modifier = Modifier.weight(1f).height(72.dp),
            ) {
                Text("+1 ROUND", fontSize = 22.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.size(12.dp))
                Text("${state.roundsInCurrentBlock}", fontSize = 30.sp, fontWeight = FontWeight.Black)
            }
        }
        Spacer(Modifier.height(12.dp))
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Button(
            onClick = { TimerController.togglePause() },
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.Black.copy(alpha = 0.35f), contentColor = Color.White),
            modifier = Modifier.weight(1f).height(72.dp),
        ) {
            Icon(if (snap.paused) Icons.Filled.PlayArrow else Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(32.dp))
            Spacer(Modifier.size(8.dp))
            Text(if (snap.paused) "RESUME" else "PAUSE", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.size(12.dp))
        val isFinish = seg.countsUp && seg.kind == SegmentKind.WORK
        OutlinedButton(
            onClick = { TimerController.endSegment() },
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            modifier = Modifier.height(72.dp),
        ) {
            Icon(if (isFinish) Icons.Filled.Flag else Icons.Filled.SkipNext, contentDescription = null)
            Spacer(Modifier.size(6.dp))
            Text(if (isFinish) "FINISH" else "SKIP", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Summary(state: TimerState, onDone: () -> Unit, onAgain: () -> Unit) {
    val snap = state.snapshot
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("DONE!", color = Color.White, fontSize = 48.sp, fontWeight = FontWeight.Black)
        Text(state.workout.name, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(16.dp))
        Text(formatClock(snap.totalElapsedMs), color = Color.White, fontFamily = DigitalFont, fontSize = 96.sp)
        Text("total time", color = Color.White.copy(alpha = 0.7f))
        state.roundSplits.toSortedMap().forEach { (blockIndex, splits) ->
            Spacer(Modifier.height(20.dp))
            val title = state.workout.blocks.getOrNull(blockIndex)?.describe() ?: ""
            Text(
                "${splits.size} round${if (splits.size == 1) "" else "s"}" + if (state.workout.blocks.size > 1) " · $title" else "",
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )
            var previous = 0L
            splits.forEachIndexed { i, t ->
                Text(
                    "Round ${i + 1}: ${formatClock(t)}  (+${formatClock(t - previous)})",
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.bodyLarge,
                )
                previous = t
            }
        }
        Spacer(Modifier.height(32.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = onAgain,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                modifier = Modifier.weight(1f).height(56.dp),
            ) {
                Icon(Icons.Filled.Replay, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("AGAIN")
            }
            Button(onClick = onDone, modifier = Modifier.weight(1f).height(56.dp)) { Text("DONE") }
        }
    }
}

package com.gorilla.timer.ui

import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gorilla.timer.core.ProgramDay
import com.gorilla.timer.core.ProgramWeek
import com.gorilla.timer.core.ProgramWeeks
import com.gorilla.timer.core.WorkoutType
import com.gorilla.timer.data.Storage
import java.time.LocalDate

private val modes = listOf(
    WorkoutType.FOR_TIME to "For Time",
    WorkoutType.AMRAP to "AMRAP",
    WorkoutType.EMOM to "EMOM",
    WorkoutType.TABATA to "Tabata",
    WorkoutType.CUSTOM to "Custom",
    WorkoutType.MIX to "Mix",
)

@Composable
fun HomeScreen(
    storage: Storage,
    weeks: ProgramWeeks,
    date: LocalDate?,
    onDate: (LocalDate?) -> Unit,
    onImport: () -> Unit,
    onSession: (ProgramWeek, ProgramDay) -> Unit,
    timerRunning: Boolean,
    onMode: (WorkoutType) -> Unit,
    onResume: () -> Unit,
    onPresets: () -> Unit,
    onHistory: () -> Unit,
    /** Null until a set is logged. */
    onProgress: (() -> Unit)?,
    onSettings: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Gorilla Training", style = BigTitleStyle.copy(fontSize = 20.sp, lineHeight = 26.sp), color = Ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            RoundIconButton(Glyphs.Bookmark, "Presets", onPresets, style = IconStyle.Bare)
            RoundIconButton(Glyphs.History, "History", onHistory, style = IconStyle.Bare)
            RoundIconButton(Glyphs.Sliders, "Settings", onSettings, style = IconStyle.Bare)
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 100.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (timerRunning) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    PillButton(
                        text = "Workout running, back to the timer",
                        icon = Glyphs.Play,
                        style = PillStyle.Primary,
                        onClick = onResume,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                // One lime button at a time: a running timer comes first.
                WeekPanel(weeks, date, onDate, onImport, onSession, primary = !timerRunning)
            }
            if (onProgress != null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    PillButton("Progress", onClick = onProgress, icon = Glyphs.Chart, modifier = Modifier.fillMaxWidth())
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("QUICK TIMERS", style = LabelStyle, color = InkMuted, modifier = Modifier.padding(top = 4.dp))
            }
            items(modes) { (type, title) ->
                PillButton(title, onClick = { onMode(type) }, height = 48.dp, contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.fillMaxWidth())
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                val presets = storage.presets.collectAsStateWithLifecycle().value
                if (presets.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${presets.size} saved preset${if (presets.size > 1) "s" else ""}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkMuted,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onPresets) { Text("Open presets") }
                    }
                }
            }
        }
    }
}

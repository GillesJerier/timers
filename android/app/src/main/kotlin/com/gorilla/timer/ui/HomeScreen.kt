package com.gorilla.timer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gorilla.timer.core.ProgramDay
import com.gorilla.timer.core.ProgramWeek
import com.gorilla.timer.core.ProgramWeeks
import com.gorilla.timer.core.WorkoutType
import com.gorilla.timer.data.Storage
import java.time.LocalDate

private data class ModeInfo(val type: WorkoutType, val title: String, val color: Color)

private val modes = listOf(
    ModeInfo(WorkoutType.FOR_TIME, "FOR TIME", Color(0xFFC62828)),
    ModeInfo(WorkoutType.AMRAP, "AMRAP", Color(0xFF2E7D32)),
    ModeInfo(WorkoutType.EMOM, "EMOM", Color(0xFF1565C0)),
    ModeInfo(WorkoutType.TABATA, "TABATA", Color(0xFF6A1B9A)),
    ModeInfo(WorkoutType.CUSTOM, "CUSTOM", Color(0xFF00838F)),
    ModeInfo(WorkoutType.MIX, "MIX", GorillaOrange),
)

@OptIn(ExperimentalMaterial3Api::class)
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
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Gorilla Training", fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                actions = {
                    IconButton(onClick = onPresets) { Icon(Icons.Filled.Bookmarks, contentDescription = "Presets") }
                    IconButton(onClick = onHistory) { Icon(Icons.Filled.History, contentDescription = "History") }
                    IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = "Settings") }
                },
            )
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 100.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            if (timerRunning) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    PillButton(
                        text = "Workout in progress, back to the timer",
                        icon = Glyphs.Play,
                        style = PillStyle.Inverse,
                        onClick = onResume,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                WeekPanel(weeks, date, onDate, onImport, onSession)
            }
            if (onProgress != null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    PillButton("Progress", onClick = onProgress, modifier = Modifier.fillMaxWidth())
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("QUICK TIMERS", style = PhaseLabelStyle, color = InkMuted, modifier = Modifier.padding(top = 4.dp))
            }
            items(modes) { mode ->
                ModeTile(mode, onClick = { onMode(mode.type) })
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                val presets = storage.presets.collectAsStateWithLifecycle().value
                if (presets.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${presets.size} saved preset${if (presets.size > 1) "s" else ""}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        androidx.compose.material3.TextButton(onClick = onPresets) { Text("Open presets") }
                    }
                }
            }
        }
    }
}

/** A dark tile with the mode's colour as a glow and a dot, as in the design system's ModeCard. */
@Composable
private fun ModeTile(mode: ModeInfo, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 84.dp)
            .clip(shape)
            .background(Surface1)
            .border(1.dp, LineFaint, shape)
            .glow(mode.color, 60.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(14.dp),
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(mode.color))
        Spacer(Modifier.height(14.dp))
        Text(
            mode.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
            color = Ink,
            maxLines = 1,
        )
    }
}

/** A coloured light coming from the top right corner. */
fun Modifier.glow(color: Color, radius: Dp): Modifier = drawBehind {
    val r = radius.toPx()
    val c = Offset(size.width + 20.dp.toPx() - r, -10.dp.toPx())
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.55f), Color.Transparent), center = c, radius = r), radius = r, center = c)
}

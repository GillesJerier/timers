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
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.gorilla.timer.core.WorkoutType
import com.gorilla.timer.data.Storage

private data class ModeInfo(val type: WorkoutType, val title: String, val subtitle: String, val color: Color)

private val modes = listOf(
    ModeInfo(WorkoutType.FOR_TIME, "FOR TIME", "As fast as possible, with an optional time cap", Color(0xFFC62828)),
    ModeInfo(WorkoutType.AMRAP, "AMRAP", "As many rounds as possible in a set time", Color(0xFF2E7D32)),
    ModeInfo(WorkoutType.EMOM, "EMOM", "Every minute on the minute, or any interval", Color(0xFF1565C0)),
    ModeInfo(WorkoutType.TABATA, "TABATA", "Work / rest intervals, 20 s / 10 s × 8 by default", Color(0xFF6A1B9A)),
    ModeInfo(WorkoutType.CUSTOM, "CUSTOM", "Your own list of intervals, repeated", Color(0xFF00838F)),
    ModeInfo(WorkoutType.MIX, "MIX", "Chain AMRAPs, EMOMs, Tabatas and rests", GorillaOrange),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    storage: Storage,
    timerRunning: Boolean,
    onMode: (WorkoutType) -> Unit,
    onResume: () -> Unit,
    onPresets: () -> Unit,
    onHistory: () -> Unit,
    onSettings: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Gorilla Timer", fontWeight = FontWeight.ExtraBold) },
                actions = {
                    IconButton(onClick = onPresets) { Icon(Icons.Filled.Bookmarks, contentDescription = "Presets") }
                    IconButton(onClick = onHistory) { Icon(Icons.Filled.History, contentDescription = "History") }
                    IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = "Settings") }
                },
            )
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 160.dp),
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
    val shape = RoundedCornerShape(28.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .height(140.dp)
            .clip(shape)
            .background(Surface1)
            .border(1.dp, LineFaint, shape)
            .drawBehind {
                val glow = 90.dp.toPx()
                val c = Offset(size.width + 20.dp.toPx() - glow, -10.dp.toPx())
                drawCircle(
                    Brush.radialGradient(listOf(mode.color.copy(alpha = 0.55f), Color.Transparent), center = c, radius = glow),
                    radius = glow,
                    center = c,
                )
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp),
    ) {
        // Title at a fixed distance from the top, so every tile's title lines up whatever the
        // subtitle's length (anchoring at the bottom made 3-line subtitles push the title up).
        Column {
            Box(Modifier.size(10.dp).clip(CircleShape).background(mode.color))
            Spacer(Modifier.height(14.dp))
            Text(
                mode.title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, lineHeight = 26.sp),
                color = Ink,
                maxLines = 1,
            )
            Text(
                mode.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

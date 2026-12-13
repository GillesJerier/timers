package com.gorilla.timer.ui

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
                title = { Text("Gorilla Timer", fontWeight = FontWeight.Black) },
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
                    Button(onClick = onResume, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text("Workout in progress, back to the timer")
                    }
                }
            }
            items(modes) { mode ->
                Card(
                    onClick = { onMode(mode.type) },
                    colors = CardDefaults.cardColors(containerColor = mode.color),
                    modifier = Modifier.fillMaxWidth().height(140.dp),
                ) {
                    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
                        Text(mode.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, color = Color.White)
                        Text(mode.subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
                    }
                }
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

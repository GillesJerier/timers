package com.gorilla.timer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gorilla.timer.core.Workout
import com.gorilla.timer.data.Storage
import com.gorilla.timer.timer.TimerController

sealed interface Screen {
    data object Home : Screen
    data class Setup(val workout: Workout, val presetId: String? = null) : Screen
    data object Timer : Screen
    data object Presets : Screen
    data object History : Screen
    data object Settings : Screen
}

@Composable
fun GorillaTimerApp(storage: Storage) {
    GorillaTheme {
        val stack = remember { mutableStateListOf<Screen>(Screen.Home) }
        val timerState by TimerController.state.collectAsStateWithLifecycle()

        fun go(screen: Screen) { stack.add(screen) }
        fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
        fun startWorkout(workout: Workout) {
            // The get-ready countdown always comes from the settings, even for presets saved
            // with another value before it moved there.
            TimerController.start(workout.copy(prepSeconds = storage.settings.value.prepSeconds))
            stack.removeAll { it == Screen.Timer }
            stack.add(Screen.Timer)
        }

        // Re-opening the app during a workout shows the running timer.
        LaunchedEffect(Unit) {
            if (TimerController.state.value != null && stack.last() != Screen.Timer) stack.add(Screen.Timer)
        }

        BackHandler(enabled = stack.size > 1) { back() }

        when (val screen = stack.last()) {
            Screen.Home -> HomeScreen(
                storage = storage,
                timerRunning = timerState != null,
                onMode = { type -> go(Screen.Setup(storage.lastSetup(type))) },
                onResume = { go(Screen.Timer) },
                onPresets = { go(Screen.Presets) },
                onHistory = { go(Screen.History) },
                onSettings = { go(Screen.Settings) },
            )
            is Screen.Setup -> SetupScreen(
                workout = screen.workout,
                presetId = screen.presetId,
                storage = storage,
                // Kept in the stack, so the values are still there when the timer is cancelled.
                onChange = { workout, presetId ->
                    val i = stack.indexOfLast { it is Screen.Setup }
                    if (i >= 0) stack[i] = Screen.Setup(workout, presetId)
                    storage.rememberSetup(workout, presetId)
                },
                onBack = ::back,
                onStart = ::startWorkout,
            )
            Screen.Timer -> {
                val state = timerState
                if (state == null) {
                    LaunchedEffect(Unit) { back() }
                } else {
                    TimerScreen(
                        state = state,
                        settings = storage.settings.collectAsStateWithLifecycle().value,
                        onBack = ::back,
                        onDone = {
                            TimerController.reset()
                            stack.removeAll { it == Screen.Timer }
                        },
                        onAgain = { startWorkout(state.workout) },
                    )
                }
            }
            Screen.Presets -> PresetsScreen(
                storage = storage,
                onBack = ::back,
                onEdit = { preset -> go(Screen.Setup(preset.workout, preset.id)) },
                onStart = { preset -> startWorkout(preset.workout) },
            )
            Screen.History -> HistoryScreen(storage = storage, onBack = ::back)
            Screen.Settings -> SettingsScreen(storage = storage, onBack = ::back)
        }
    }
}

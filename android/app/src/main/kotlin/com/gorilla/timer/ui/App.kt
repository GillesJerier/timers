package com.gorilla.timer.ui

import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gorilla.timer.core.ProgramDay
import com.gorilla.timer.core.ProgramWeek
import com.gorilla.timer.core.SetEntry
import com.gorilla.timer.core.SetKey
import com.gorilla.timer.core.Workout
import com.gorilla.timer.data.Backups
import com.gorilla.timer.data.HealthConnect
import com.gorilla.timer.data.Storage
import com.gorilla.timer.data.TrainingLog
import com.gorilla.timer.data.WeekStore
import com.gorilla.timer.timer.TimerController
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalDate

sealed interface Screen {
    data object Home : Screen
    data class Setup(val workout: Workout, val presetId: String? = null) : Screen
    data object Timer : Screen
    data object Presets : Screen
    data object History : Screen
    data object Settings : Screen
    data class Progress(val exercise: String?) : Screen
    data object Exercises : Screen
    data class SessionDone(val week: ProgramWeek, val day: ProgramDay) : Screen
    data class Import(val pdf: Uri) : Screen
    data class Session(val week: ProgramWeek, val day: ProgramDay) : Screen
}

@Composable
fun GorillaTimerApp(storage: Storage, weeks: WeekStore, log: TrainingLog, backups: Backups, health: HealthConnect, sharedPdf: MutableStateFlow<Uri?>) {
    GorillaTheme {
        val stack = remember { mutableStateListOf<Screen>(Screen.Home) }
        val sets by log.sets.collectAsStateWithLifecycle()
        val drafts = remember { mutableStateMapOf<SetKey, SetEntry>() }
        val timerState by TimerController.state.collectAsStateWithLifecycle()

        fun go(screen: Screen) { stack.add(screen) }
        fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
        fun startWorkout(workout: Workout) {
            // The get-ready countdown always comes from the settings, even for presets saved
            // with another value before it moved there.
            TimerController.start(workout.copy(prepSeconds = storage.settings.value.prepSeconds), sets)
            stack.removeAll { it == Screen.Timer }
            stack.add(Screen.Timer)
        }

        // Re-opening the app during a workout shows the running timer.
        LaunchedEffect(Unit) {
            if (TimerController.state.value != null && stack.last() != Screen.Timer) stack.add(Screen.Timer)
        }

        // Short version and rounds chosen for a day, kept while its timers run.
        val sessionChoices = remember { mutableStateMapOf<String, SessionChoices>() }
        // The day shown on the home screen; null = today, even when the date changes meanwhile.
        var homeDate by remember { mutableStateOf<LocalDate?>(null) }

        fun openImport(pdf: Uri) {
            stack.removeAll { it is Screen.Import }
            stack.add(Screen.Import(pdf))
        }
        val shared by sharedPdf.collectAsStateWithLifecycle()
        LaunchedEffect(shared) {
            shared?.let {
                openImport(it)
                sharedPdf.value = null
            }
        }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(::openImport) }
        fun pickPdf() = picker.launch(arrayOf("application/pdf"))

        BackHandler(enabled = stack.size > 1) { back() }

        val shownNow = stack.last()
        // The light of the backdrop is full behind the timer, whose card holds no small text.
        Box(Modifier.fillMaxSize().backdrop(if (shownNow == Screen.Timer) 1f else 0.4f)) {
            when (val screen = shownNow) {
                Screen.Home -> HomeScreen(
                    storage = storage,
                    weeks = weeks.weeks.collectAsStateWithLifecycle().value,
                    date = homeDate,
                    onDate = { homeDate = it },
                    onImport = ::pickPdf,
                    onSession = { week, day -> go(Screen.Session(week, day)) },
                    timerRunning = timerState != null,
                    onMode = { type -> go(Screen.Setup(storage.lastSetup(type))) },
                    onResume = { go(Screen.Timer) },
                    onPresets = { go(Screen.Presets) },
                    onHistory = { go(Screen.History) },
                    onProgress = if (sets.isEmpty()) null else ({ go(Screen.Progress(null)) }),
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
                            sets = sets,
                            log = log,
                            drafts = drafts,
                            onProgress = { go(Screen.Progress(it)) },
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
                is Screen.Import -> ImportScreen(
                    uri = screen.pdf,
                    store = weeks,
                    onBack = ::back,
                    onPick = ::pickPdf,
                    onAdded = { week ->
                        homeDate = if (LocalDate.now() in week.start..week.end) null else week.start
                        // Straight to the week, whatever was open when the PDF was shared.
                        stack.removeAll { it != Screen.Home }
                    },
                )
                is Screen.Session -> SessionScreen(
                    week = screen.week,
                    day = screen.day,
                    history = storage.history.collectAsStateWithLifecycle().value,
                    sets = sets,
                    log = log,
                    choices = sessionChoices[screen.day.date] ?: SessionChoices(),
                    onChoices = { sessionChoices[screen.day.date] = it },
                    timerRunning = timerState?.snapshot?.finished == false,
                    onResume = { go(Screen.Timer) },
                    onStart = ::startWorkout,
                    onSummary = { go(Screen.SessionDone(screen.week, screen.day)) },
                    onBack = ::back,
                )
                is Screen.SessionDone -> SessionDoneScreen(
                    week = screen.week,
                    day = screen.day,
                    history = storage.history.collectAsStateWithLifecycle().value,
                    sets = sets,
                    times = log.times.collectAsStateWithLifecycle().value,
                    log = log,
                    storage = storage,
                    health = health,
                    onProgress = { go(Screen.Progress(it)) },
                    onDone = { stack.removeAll { it != Screen.Home } },
                )
                is Screen.Progress -> ProgressScreen(sets = sets, exercise = screen.exercise, onChoose = { go(Screen.Exercises) }, onBack = ::back)
                Screen.Exercises -> ExercisesScreen(
                    sets = sets,
                    onPick = { name ->
                        back()
                        // Takes the place of the exercise shown before, so that Back leaves Progress.
                        if (stack.last() is Screen.Progress) stack[stack.lastIndex] = Screen.Progress(name) else go(Screen.Progress(name))
                    },
                    onBack = ::back,
                )
                Screen.History -> HistoryScreen(storage = storage, onBack = ::back)
                Screen.Settings -> SettingsScreen(storage = storage, backups = backups, log = log, health = health, onBack = ::back)
            }
        }
    }
}

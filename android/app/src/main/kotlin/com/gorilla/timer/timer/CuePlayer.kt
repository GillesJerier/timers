package com.gorilla.timer.timer

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.gorilla.timer.R
import com.gorilla.timer.core.Cue
import com.gorilla.timer.core.SegmentKind
import com.gorilla.timer.data.Storage
import java.util.Locale

/** Turns cues into beeps, voice lines and vibrations, following the user's settings. */
class CuePlayer(context: Context, private val storage: Storage) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private val soundPool = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(attributes).build()
    private val tick = soundPool.load(context, R.raw.beep4, 1)
    private val go = soundPool.load(context, R.raw.beep2, 1)
    private val rest = soundPool.load(context, R.raw.beep1, 1)
    private val finish = soundPool.load(context, R.raw.beep3, 1)

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    /** Lowers the music while the voice speaks, then gives it back. */
    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes)
        .build()

    @Volatile private var ttsReady = false
    private var ttsLanguage: String? = null
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        ttsReady = status == TextToSpeech.SUCCESS
    }.apply {
        setAudioAttributes(attributes)
        setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { releaseFocusIfIdle() }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { releaseFocusIfIdle() }
        })
    }

    fun play(cue: Cue) {
        val s = storage.settings.value
        val phrases = Phrases.forLanguage(s.voiceLanguage)
        when (cue) {
            is Cue.Countdown -> {
                if (s.voice && s.voiceCountdown) speak(phrases.number(cue.secondsLeft), flush = true)
                else beep(tick)
                vibrate(60)
            }
            is Cue.SegmentStarted -> {
                val seg = cue.segment
                when (seg.kind) {
                    SegmentKind.PREPARE -> speak(phrases.getReady)
                    SegmentKind.WORK -> {
                        beep(go)
                        speak(
                            when {
                                cue.lastRound -> phrases.lastRound
                                seg.totalRounds > 1 && seg.label != "Work" && seg.label != "EMOM" -> "${seg.label}. ${phrases.round(seg.round)}"
                                seg.totalRounds > 1 -> phrases.round(seg.round)
                                seg.label != "Work" && seg.label != "AMRAP" && seg.label != "For Time" -> "${seg.label}. ${phrases.go}"
                                else -> phrases.go
                            },
                        )
                        vibrate(400)
                    }
                    SegmentKind.REST -> {
                        beep(rest)
                        speak(if (seg.label != "Rest") seg.label else phrases.rest)
                        vibrate(250)
                    }
                }
            }
            Cue.Halfway -> speak(phrases.halfway)
            Cue.OneMinuteLeft -> speak(phrases.oneMinuteLeft)
            is Cue.MinutesElapsed -> speak(phrases.minutes(cue.minutes))
            Cue.Finished -> {
                beep(finish)
                speak(phrases.finished)
                vibratePattern(longArrayOf(0, 300, 150, 300, 150, 600))
            }
        }
    }

    /** Lets the settings screen check the voice. */
    fun test() {
        val s = storage.settings.value
        beep(go)
        speak(Phrases.forLanguage(s.voiceLanguage).go)
    }

    private fun beep(soundId: Int) {
        if (storage.settings.value.sound) soundPool.play(soundId, 1f, 1f, 1, 0, 1f)
    }

    private fun speak(text: String, flush: Boolean = false) {
        val s = storage.settings.value
        if (!s.voice || !ttsReady) return
        if (ttsLanguage != s.voiceLanguage) {
            tts.language = if (s.voiceLanguage == "fr") Locale.FRENCH else Locale.US
            ttsLanguage = s.voiceLanguage
        }
        audioManager.requestAudioFocus(focusRequest)
        tts.speak(text, if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, Bundle(), text)
    }

    private fun releaseFocusIfIdle() {
        if (!tts.isSpeaking) audioManager.abandonAudioFocusRequest(focusRequest)
    }

    private fun vibrate(ms: Long) {
        if (!storage.settings.value.vibrate) return
        vibrator?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private fun vibratePattern(pattern: LongArray) {
        if (!storage.settings.value.vibrate) return
        vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
    }

    fun release() {
        tts.stop()
        tts.shutdown()
        soundPool.release()
        audioManager.abandonAudioFocusRequest(focusRequest)
    }
}

/** Voice lines in English and French. */
data class Phrases(
    val getReady: String,
    val go: String,
    val rest: String,
    val lastRound: String,
    val halfway: String,
    val oneMinuteLeft: String,
    val finished: String,
    val round: (Int) -> String,
    val minutes: (Int) -> String,
    val number: (Int) -> String,
) {
    companion object {
        private val english = Phrases(
            getReady = "Get ready",
            go = "Go!",
            rest = "Rest",
            lastRound = "Last round! Go!",
            halfway = "Halfway",
            oneMinuteLeft = "One minute left",
            finished = "Time! Great work.",
            round = { "Round $it" },
            minutes = { if (it == 1) "1 minute" else "$it minutes" },
            number = { it.toString() },
        )
        private val french = Phrases(
            getReady = "Préparez-vous",
            go = "C'est parti !",
            rest = "Repos",
            lastRound = "Dernier round ! C'est parti !",
            halfway = "Mi-parcours",
            oneMinuteLeft = "Plus qu'une minute",
            finished = "Terminé ! Bravo.",
            round = { "Round $it" },
            minutes = { if (it == 1) "1 minute" else "$it minutes" },
            number = { it.toString() },
        )

        fun forLanguage(language: String) = if (language == "fr") french else english
    }
}

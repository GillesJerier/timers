package com.gorilla.timer.timer

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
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
    /** Every pack's sounds, loaded once (they are small), so switching packs is instant. */
    private val loaded: Map<SoundPack, LoadedPack> = SoundPack.entries.associateWith { p ->
        LoadedPack(
            tick = soundPool.load(context, p.tick, 1),
            go = soundPool.load(context, p.go, 1),
            rest = soundPool.load(context, p.rest, 1),
            finish = soundPool.load(context, p.finish, 1),
        )
    }
    private class LoadedPack(val tick: Int, val go: Int, val rest: Int, val finish: Int)

    private val pack: LoadedPack get() = loaded.getValue(SoundPack.byId(storage.settings.value.soundPack))
    private val tick get() = pack.tick
    private val go get() = pack.go
    private val rest get() = pack.rest
    private val finish get() = pack.finish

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
                // The last seconds are always beeps, never spoken numbers.
                beep(tick)
                vibrate(60)
            }
            is Cue.SegmentStarted -> {
                val seg = cue.segment
                when (seg.kind) {
                    SegmentKind.PREPARE -> speak(phrases.getReady)
                    SegmentKind.WORK -> {
                        beep(go)
                        val line = when {
                            seg.step > 0 && seg.say != null -> phrases.go
                            seg.isOpenSet && seg.label == "Set" -> if (cue.lastRound) phrases.lastSet else phrases.setGo(seg.round)
                            cue.lastRound -> phrases.lastRound
                            seg.totalRounds > 1 && seg.label !in GENERIC_WORK_LABELS -> "${seg.label}. ${phrases.roundGo(seg.round)}"
                            seg.totalRounds > 1 || seg.openRounds -> phrases.roundGo(seg.round)
                            seg.label !in GENERIC_WORK_LABELS -> "${seg.label}. ${phrases.go}"
                            else -> phrases.go
                        }
                        // "Round 4, go! Forearm Plank": what to do, when it changes from one phase to the next.
                        speak(listOfNotNull(line, seg.say).joinToString(" "))
                        vibrate(400)
                    }
                    SegmentKind.REST -> {
                        beep(rest)
                        // "Rest, 1 minute": the phase and how long it lasts.
                        val name = if (seg.label != "Rest") seg.label else phrases.rest
                        speak(seg.durationMs?.let { "$name, ${phrases.duration(it)}" } ?: name)
                        vibrate(250)
                    }
                }
            }
            Cue.Halfway -> speak(phrases.halfway)
            Cue.OneMinuteLeft -> speak(phrases.oneMinuteLeft)
            Cue.TenSecondsLeft -> speak(phrases.tenSecondsLeft)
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

    /** Plays a pack's countdown and start sounds ("3, 2, 1, go") so the user can compare packs. */
    fun previewPack(pack: SoundPack) {
        val p = loaded.getValue(pack)
        previewHandler.removeCallbacksAndMessages(null)
        listOf(p.tick, p.tick, p.tick, p.go).forEachIndexed { i, id ->
            previewHandler.postDelayed({ soundPool.play(id, 1f, 1f, 1, 0, 1f) }, i * 600L)
        }
    }
    private val previewHandler = Handler(Looper.getMainLooper())

    private fun beep(soundId: Int) {
        if (storage.settings.value.sound) soundPool.play(soundId, 1f, 1f, 1, 0, 1f)
    }

    private fun speak(text: String, flush: Boolean = false) {
        val s = storage.settings.value
        if (!s.voice || !ttsReady) return
        applyVoice(s.voiceLanguage, s.voiceNames[s.voiceLanguage], s.voicePitch, s.voiceRate)
        audioManager.requestAudioFocus(focusRequest)
        tts.speak(text, if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, Bundle(), text)
    }

    private var appliedVoice: String? = null

    /** Sets language, voice, pitch and speed, only when they changed since the last line. */
    private fun applyVoice(language: String, voiceName: String?, pitch: Float, rate: Float) {
        val key = "$language|$voiceName|$pitch|$rate"
        if (key == appliedVoice) return
        tts.language = if (language == "fr") Locale.FRENCH else Locale.US
        if (voiceName != null) {
            runCatching { tts.voices?.firstOrNull { it.name == voiceName } }.getOrNull()?.let { tts.voice = it }
        }
        tts.setPitch(pitch)
        tts.setSpeechRate(rate)
        appliedVoice = key
    }

    /** The phone's voices for a language ("en"/"fr"), offline ones first. Empty until the engine is ready. */
    fun voicesFor(language: String): List<Voice> {
        if (!ttsReady) return emptyList()
        val voices = runCatching { tts.voices }.getOrNull() ?: return emptyList()
        return voices
            .filter { it.locale.language == language && !it.features.orEmpty().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) }
            .sortedWith(compareBy<Voice>({ it.isNetworkConnectionRequired }, { it.locale.country != defaultCountry(language) }, { it.name }))
    }

    private fun defaultCountry(language: String) = if (language == "fr") "FR" else "US"

    /** Speaks a sample line with the current settings, cutting off any line still playing. */
    fun sample() {
        val s = storage.settings.value
        if (!ttsReady) return
        applyVoice(s.voiceLanguage, s.voiceNames[s.voiceLanguage], s.voicePitch, s.voiceRate)
        audioManager.requestAudioFocus(focusRequest)
        val text = if (s.voiceLanguage == "fr") "Round 3. C'est parti !" else "Round 3. Go!"
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), "sample")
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
        previewHandler.removeCallbacksAndMessages(null)
        tts.stop()
        tts.shutdown()
        soundPool.release()
        audioManager.abandonAudioFocusRequest(focusRequest)
    }
}

/** Work labels that say nothing beyond "go", so the voice doesn't read them out. */
private val GENERIC_WORK_LABELS = setOf("Work", "EMOM", "AMRAP", "For Time", "Death by", "Round")

/** The sets of beeps the user can choose from (Settings > Sound type). */
enum class SoundPack(val id: String, val label: String, val description: String, val tick: Int, val go: Int, val rest: Int, val finish: Int) {
    CLASSIC("classic", "Classic", "The original beeps", R.raw.beep4, R.raw.beep2, R.raw.beep1, R.raw.beep3),
    GYM("gym", "Gym clock", "Sharp beeps, like an interval clock on the wall",
        R.raw.pack_gym_tick, R.raw.pack_gym_go, R.raw.pack_gym_rest, R.raw.pack_gym_finish),
    BELL("bell", "Boxing bell", "Wood clicks, then the bell",
        R.raw.pack_bell_tick, R.raw.pack_bell_go, R.raw.pack_bell_rest, R.raw.pack_bell_finish),
    SOFT("soft", "Soft chimes", "Gentle notes, rising to go and falling to rest",
        R.raw.pack_soft_tick, R.raw.pack_soft_go, R.raw.pack_soft_rest, R.raw.pack_soft_finish),
    WHISTLE("whistle", "Coach whistle", "Pips, then a whistle blast",
        R.raw.pack_whistle_tick, R.raw.pack_whistle_go, R.raw.pack_whistle_rest, R.raw.pack_whistle_finish);

    companion object {
        fun byId(id: String) = entries.firstOrNull { it.id == id } ?: CLASSIC
    }
}

/** Voice lines in English and French. */
data class Phrases(
    val getReady: String,
    val go: String,
    val rest: String,
    val lastRound: String,
    val lastSet: String,
    val halfway: String,
    val oneMinuteLeft: String,
    val tenSecondsLeft: String,
    val finished: String,
    val round: (Int) -> String,
    /** "Round 2, go!" at the start of each round. */
    val roundGo: (Int) -> String,
    val setGo: (Int) -> String,
    /** A phase length read aloud: "1 minute", "1 minute 30", "20 seconds". */
    val duration: (Long) -> String,
    val minutes: (Int) -> String,
    val number: (Int) -> String,
) {
    companion object {
        private val english = Phrases(
            getReady = "Get ready",
            go = "Go!",
            rest = "Rest",
            lastRound = "Last round! Go!",
            lastSet = "Last set! Go!",
            halfway = "Halfway there!",
            oneMinuteLeft = "One minute left",
            tenSecondsLeft = "Ten seconds left",
            finished = "Time! Great work.",
            round = { "Round $it" },
            roundGo = { "Round $it, go!" },
            setGo = { "Set $it, go!" },
            duration = { spokenDuration(it, "second", "seconds", "minute", "minutes") },
            minutes = { if (it == 1) "1 minute" else "$it minutes" },
            number = { it.toString() },
        )
        private val french = Phrases(
            getReady = "Préparez-vous",
            go = "C'est parti !",
            rest = "Repos",
            lastRound = "Dernier round ! C'est parti !",
            lastSet = "Dernière série ! C'est parti !",
            halfway = "À mi-parcours !",
            oneMinuteLeft = "Plus qu'une minute",
            tenSecondsLeft = "Plus que dix secondes",
            finished = "Terminé ! Bravo.",
            round = { "Round $it" },
            roundGo = { "Round $it, c'est parti !" },
            setGo = { "Série $it, c'est parti !" },
            duration = { spokenDuration(it, "seconde", "secondes", "minute", "minutes") },
            minutes = { if (it == 1) "1 minute" else "$it minutes" },
            number = { it.toString() },
        )

        /** 60 000 → "1 minute", 90 000 → "1 minute 30", 20 000 → "20 seconds". */
        private fun spokenDuration(ms: Long, second: String, seconds: String, minute: String, minutes: String): String {
            val total = ((ms + 500) / 1000).toInt()
            val m = total / 60
            val sec = total % 60
            return when {
                m == 0 -> "$sec ${if (sec == 1) second else seconds}"
                sec == 0 -> "$m ${if (m == 1) minute else minutes}"
                else -> "$m ${if (m == 1) minute else minutes} $sec"
            }
        }

        fun forLanguage(language: String) = if (language == "fr") french else english
    }
}

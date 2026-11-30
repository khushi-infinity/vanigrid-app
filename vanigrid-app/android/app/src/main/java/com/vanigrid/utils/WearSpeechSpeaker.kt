package com.vanigrid.utils

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.vanigrid.domain.VoiceLanguage
import java.util.Locale
import java.util.UUID

interface SpeechOutputEngine {
    val isTtsReady: Boolean
    fun speak(
        text: String,
        language: VoiceLanguage,
        onDone: () -> Unit,
        onUnavailable: (String) -> Unit,
    )
    fun stop()
    fun confirmHaptic()
    fun shutdown()
}

/**
 * Native Android TextToSpeech + Wear OS haptic confirmation engine.
 * Checks locale voice availability and falls back gracefully to visible on-screen text.
 */
class WearSpeechSpeaker(private val context: Context) : SpeechOutputEngine, TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    @Volatile
    override var isTtsReady: Boolean = false
        private set

    init {
        try {
            tts = TextToSpeech(context.applicationContext, this)
        } catch (_: Exception) {
            isTtsReady = false
        }
    }

    override fun onInit(status: Int) {
        isTtsReady = (status == TextToSpeech.SUCCESS)
    }

    override fun speak(
        text: String,
        language: VoiceLanguage,
        onDone: () -> Unit,
        onUnavailable: (String) -> Unit,
    ) {
        val engine = tts
        if (!isTtsReady || engine == null) {
            onUnavailable("Speech voice is unavailable on this watch. Response shown on screen.")
            onDone()
            return
        }

        val targetLocale = Locale.forLanguageTag(language.bcp47)
        val availability = engine.setLanguage(targetLocale)
        if (availability == TextToSpeech.LANG_MISSING_DATA || availability == TextToSpeech.LANG_NOT_SUPPORTED) {
            onUnavailable(
                "Spoken voice pack for ${language.displayName} (${language.bcp47}) is not installed on this watch. " +
                    "Showing response text on screen."
            )
            onDone()
            return
        }

        val utteranceId = UUID.randomUUID().toString()
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) = Unit
            override fun onDone(id: String?) {
                onDone()
            }

            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) {
                onDone()
            }

            override fun onError(id: String?, errorCode: Int) {
                onDone()
            }
        })

        engine.setSpeechRate(0.95f)
        val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (result == TextToSpeech.ERROR) {
            onUnavailable("Unable to play spoken audio. Showing response text.")
            onDone()
        }
    }

    override fun stop() {
        try {
            tts?.stop()
        } catch (_: Exception) {
            // Safe ignore
        }
    }

    override fun confirmHaptic() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.vibrate(
                VibrationEffect.createOneShot(60L, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        } catch (_: Exception) {
            // Haptics are optional on emulators without vibration support
        }
    }

    override fun shutdown() {
        stop()
        tts?.shutdown()
        tts = null
        isTtsReady = false
    }
}

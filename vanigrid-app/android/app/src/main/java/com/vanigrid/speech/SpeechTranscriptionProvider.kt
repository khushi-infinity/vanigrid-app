package com.vanigrid.speech

import com.vanigrid.domain.VoiceLanguage

/**
 * Runtime availability result for a speech-to-text provider and a specific user language.
 */
sealed class SpeechAvailability {
    data class Available(
        val providerLabel: String,
        val onDeviceSupported: Boolean,
        val languageVerified: Boolean,
        val notice: String? = null,
    ) : SpeechAvailability()

    data class UnsupportedLanguage(
        val language: VoiceLanguage,
        val providerLabel: String,
        val reason: String,
    ) : SpeechAvailability()

    data class Unavailable(
        val reason: String,
    ) : SpeechAvailability()
}

enum class SpeechRecognitionFailure {
    PERMISSION_DENIED,
    MICROPHONE_ERROR,
    NO_SPEECH_OR_TIMEOUT,
    UNSUPPORTED_LANGUAGE,
    SERVICE_UNAVAILABLE,
    EMPTY_TRANSCRIPT,
    NETWORK_ERROR,
    UNKNOWN,
}

data class SpeechError(
    val failure: SpeechRecognitionFailure,
    val message: String,
)

data class SpeechRecognitionCallbacks(
    val onReadyForSpeech: () -> Unit = {},
    val onPartialTranscript: (String) -> Unit = {},
    val onFinalTranscript: (transcript: String, providerLabel: String) -> Unit,
    val onError: (SpeechError) -> Unit,
)

/**
 * Modular speech-to-text boundary for VaniGrid on Wear OS.
 *
 * The default implementation uses Android's native SpeechRecognizer, which captures
 * audio from the watch microphone internally in one coherent pipeline. Alternative
 * providers (such as a self-hosted Whisper backend using WearAudioRecorder + WavEncoder)
 * can implement this same interface without changing UI or ViewModel orchestration.
 */
interface SpeechTranscriptionProvider {
    val providerName: String

    fun checkAvailability(
        language: VoiceLanguage,
        onResult: (SpeechAvailability) -> Unit,
    )

    fun startListening(
        language: VoiceLanguage,
        callbacks: SpeechRecognitionCallbacks,
    )

    fun stopListening()

    fun cancel()

    fun destroy()
}

package com.vanigrid.speech

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.vanigrid.domain.VoiceLanguage
import java.util.concurrent.Executors

/**
 * Native Wear OS speech-to-text provider backed by Android's official SpeechRecognizer API.
 *
 * - Requires zero external API keys or paid accounts.
 * - Uses SpeechRecognizer's internal microphone capture directly (single audio pipeline,
 *   preventing AudioRecord/SpeechRecognizer mic contention).
 * - Checks recognition service availability, on-device support (API 31+), and per-language
 *   support (API 33+) at runtime without silently switching the user's selected language.
 */
class AndroidSpeechRecognitionProvider(
    private val context: Context,
) : SpeechTranscriptionProvider {

    override val providerName: String = "Android SpeechRecognizer"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val supportExecutor = Executors.newSingleThreadExecutor()
    private var recognizer: SpeechRecognizer? = null
    private var activeProviderLabel: String = "Android Speech"

    override fun checkAvailability(
        language: VoiceLanguage,
        onResult: (SpeechAvailability) -> Unit,
    ) {
        runOnMain {
            val appCtx = context.applicationContext
            val standardAvailable = SpeechRecognizer.isRecognitionAvailable(appCtx)
            val onDeviceAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(appCtx)

            if (!standardAvailable && !onDeviceAvailable) {
                onResult(
                    SpeechAvailability.Unavailable(
                        "No Android Speech Recognition service is installed on this watch or emulator. " +
                            "Use a Wear OS image with Google Play / Speech Services."
                    )
                )
                return@runOnMain
            }

            val label = if (onDeviceAvailable) {
                "Android Speech (On-Device)"
            } else {
                "Android Speech (System Service)"
            }
            activeProviderLabel = label

            // On API 33+, query actual installed/supported locales for the selected language
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val probe = createRecognizerInstance(appCtx, onDeviceAvailable)
                if (probe == null) {
                    onResult(
                        SpeechAvailability.Available(
                            providerLabel = label,
                            onDeviceSupported = onDeviceAvailable,
                            languageVerified = false,
                            notice = "Speech service available; ${language.displayName} pack support will be verified on use.",
                        )
                    )
                    return@runOnMain
                }

                try {
                    val intent = buildRecognizerIntent(language, preferOnDevice = onDeviceAvailable)
                    probe.checkRecognitionSupport(
                        intent,
                        supportExecutor,
                        object : RecognitionSupportCallback {
                            override fun onSupportResult(recognitionSupport: RecognitionSupport) {
                                val installed = recognitionSupport.installedOnDeviceLanguages
                                val supportedOnDevice = recognitionSupport.supportedOnDeviceLanguages
                                val online = recognitionSupport.onlineLanguages
                                val allSupported = (installed + supportedOnDevice + online)
                                    .map { it.lowercase() }

                                val bcpLower = language.bcp47.lowercase()
                                val isoLower = language.iso6391.lowercase()
                                val exactOrPrefixSupported = allSupported.isEmpty() ||
                                    allSupported.any { it == bcpLower || it.startsWith("$isoLower-") || it == isoLower }

                                val installedLocally = installed.any {
                                    it.equals(language.bcp47, ignoreCase = true) ||
                                        it.lowercase().startsWith("$isoLower-")
                                }

                                runOnMain {
                                    probe.destroy()
                                    if (!exactOrPrefixSupported) {
                                        onResult(
                                            SpeechAvailability.UnsupportedLanguage(
                                                language = language,
                                                providerLabel = label,
                                                reason = "${language.displayName} (${language.bcp47}) is not supported by this watch's speech service.",
                                            )
                                        )
                                    } else {
                                        val modeNotice = if (installedLocally) {
                                            "${language.displayName} is installed for on-device recognition."
                                        } else if (online.any { it.lowercase().startsWith(isoLower) }) {
                                            "${language.displayName} uses the watch's online speech recognition service."
                                        } else {
                                            null
                                        }
                                        onResult(
                                            SpeechAvailability.Available(
                                                providerLabel = label,
                                                onDeviceSupported = installedLocally,
                                                languageVerified = allSupported.isNotEmpty(),
                                                notice = modeNotice,
                                            )
                                        )
                                    }
                                }
                            }

                            override fun onError(error: Int) {
                                runOnMain {
                                    probe.destroy()
                                    onResult(
                                        SpeechAvailability.Available(
                                            providerLabel = label,
                                            onDeviceSupported = onDeviceAvailable,
                                            languageVerified = false,
                                            notice = "Could not pre-verify ${language.displayName} pack; it will be checked when speaking.",
                                        )
                                    )
                                }
                            }
                        },
                    )
                } catch (_: Exception) {
                    probe.destroy()
                    onResult(
                        SpeechAvailability.Available(
                            providerLabel = label,
                            onDeviceSupported = onDeviceAvailable,
                            languageVerified = false,
                        )
                    )
                }
            } else {
                onResult(
                    SpeechAvailability.Available(
                        providerLabel = label,
                        onDeviceSupported = onDeviceAvailable,
                        languageVerified = false,
                        notice = if (language != VoiceLanguage.ENGLISH) {
                            "${language.displayName} recognition depends on the speech service installed on this watch."
                        } else {
                            null
                        },
                    )
                )
            }
        }
    }

    override fun startListening(
        language: VoiceLanguage,
        callbacks: SpeechRecognitionCallbacks,
    ) {
        runOnMain {
            destroyInternal()
            val appCtx = context.applicationContext
            val standardAvailable = SpeechRecognizer.isRecognitionAvailable(appCtx)
            val onDeviceAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(appCtx)

            if (!standardAvailable && !onDeviceAvailable) {
                callbacks.onError(
                    SpeechError(
                        failure = SpeechRecognitionFailure.SERVICE_UNAVAILABLE,
                        message = "Speech recognition service is not installed on this watch or emulator.",
                    )
                )
                return@runOnMain
            }

            // Prefer standard system recognizer when available (supports both on-device & network
            // Indian language packs), falling back to explicit on-device recognizer if only that exists.
            val useOnDeviceOnly = !standardAvailable && onDeviceAvailable
            activeProviderLabel = if (useOnDeviceOnly) {
                "Android Speech (On-Device)"
            } else {
                "Android Speech"
            }

            val instance = createRecognizerInstance(appCtx, preferOnDevice = useOnDeviceOnly)
            if (instance == null) {
                callbacks.onError(
                    SpeechError(
                        failure = SpeechRecognitionFailure.SERVICE_UNAVAILABLE,
                        message = "Unable to initialize Android SpeechRecognizer.",
                    )
                )
                return@runOnMain
            }

            recognizer = instance
            instance.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    callbacks.onReadyForSpeech()
                }

                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotEmpty()) {
                        callbacks.onPartialTranscript(partial)
                    }
                }

                override fun onResults(results: Bundle?) {
                    val transcript = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    destroyInternal()
                    if (transcript.isEmpty()) {
                        callbacks.onError(
                            SpeechError(
                                failure = SpeechRecognitionFailure.EMPTY_TRANSCRIPT,
                                message = "I didn't hear any words. Please tap the microphone and speak clearly.",
                            )
                        )
                    } else {
                        callbacks.onFinalTranscript(transcript, activeProviderLabel)
                    }
                }

                override fun onError(error: Int) {
                    destroyInternal()
                    callbacks.onError(mapAndroidError(error, language))
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            try {
                val intent = buildRecognizerIntent(language, preferOnDevice = useOnDeviceOnly)
                instance.startListening(intent)
            } catch (_: SecurityException) {
                destroyInternal()
                callbacks.onError(
                    SpeechError(
                        failure = SpeechRecognitionFailure.PERMISSION_DENIED,
                        message = "Microphone permission is required for speech recognition.",
                    )
                )
            } catch (_: Exception) {
                destroyInternal()
                callbacks.onError(
                    SpeechError(
                        failure = SpeechRecognitionFailure.MICROPHONE_ERROR,
                        message = "Could not start microphone listening on this watch.",
                    )
                )
            }
        }
    }

    override fun stopListening() {
        runOnMain {
            try {
                recognizer?.stopListening()
            } catch (_: Exception) {
                // Safe ignore
            }
        }
    }

    override fun cancel() {
        runOnMain {
            try {
                recognizer?.cancel()
            } catch (_: Exception) {
                // Safe ignore
            } finally {
                destroyInternal()
            }
        }
    }

    override fun destroy() {
        runOnMain {
            destroyInternal()
        }
        supportExecutor.shutdownNow()
    }

    private fun destroyInternal() {
        val current = recognizer
        recognizer = null
        if (current != null) {
            try {
                current.destroy()
            } catch (_: Exception) {
                // Safe ignore
            }
        }
    }

    private fun createRecognizerInstance(
        appCtx: Context,
        preferOnDevice: Boolean,
    ): SpeechRecognizer? {
        return try {
            if (preferOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(appCtx)
            } else {
                SpeechRecognizer.createSpeechRecognizer(appCtx)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun buildRecognizerIntent(
        language: VoiceLanguage,
        preferOnDevice: Boolean,
    ): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.bcp47)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language.bcp47)
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            if (preferOnDevice) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
        }
    }

    private fun mapAndroidError(errorCode: Int, language: VoiceLanguage): SpeechError {
        return when (errorCode) {
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> SpeechError(
                failure = SpeechRecognitionFailure.PERMISSION_DENIED,
                message = "Microphone permission was denied. Please allow microphone access to speak.",
            )
            SpeechRecognizer.ERROR_AUDIO -> SpeechError(
                failure = SpeechRecognitionFailure.MICROPHONE_ERROR,
                message = "Watch microphone audio error. If using an emulator, enable host audio input.",
            )
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
            SpeechRecognizer.ERROR_NO_MATCH -> SpeechError(
                failure = SpeechRecognitionFailure.NO_SPEECH_OR_TIMEOUT,
                message = "No speech was detected in time. Please tap the microphone and try again.",
            )
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> SpeechError(
                failure = SpeechRecognitionFailure.UNSUPPORTED_LANGUAGE,
                message = "${language.displayName} (${language.bcp47}) speech recognition is unavailable on this watch. Switch to English or install the language pack.",
            )
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> SpeechError(
                failure = SpeechRecognitionFailure.NETWORK_ERROR,
                message = "Speech recognition needs network access for ${language.displayName}. Please check connection.",
            )
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
            SpeechRecognizer.ERROR_SERVER,
            SpeechRecognizer.ERROR_CLIENT -> SpeechError(
                failure = SpeechRecognitionFailure.SERVICE_UNAVAILABLE,
                message = "Speech recognition service is currently unavailable. Please retry.",
            )
            else -> SpeechError(
                failure = SpeechRecognitionFailure.UNKNOWN,
                message = "Speech recognition failed (code $errorCode). Please retry.",
            )
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}

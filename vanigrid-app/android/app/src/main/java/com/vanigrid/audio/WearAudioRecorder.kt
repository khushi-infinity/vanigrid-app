package com.vanigrid.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * User-initiated native Wear OS microphone recorder using Android AudioRecord.
 * Captures 16 kHz, mono, 16-bit PCM WAV audio with full lifecycle cleanup.
 * Preserved as a verified reusable capture component for audio-upload speech providers
 * (e.g., self-hosted Whisper); the default AndroidSpeechRecognitionProvider handles
 * microphone capture internally to avoid dual-recorder mic contention.
 */
class WearAudioRecorder {
    private var audioRecord: AudioRecord? = null
    private var captureJob: Job? = null
    private val pcmStream = ByteArrayOutputStream()
    private val recording = AtomicBoolean(false)

    val isRecording: Boolean
        get() = recording.get()

    @SuppressLint("MissingPermission")
    fun startRecording(
        scope: CoroutineScope,
        onError: (String) -> Unit,
    ): Boolean {
        if (recording.get()) return true

        val minBuffer = AudioRecord.getMinBufferSize(
            WavEncoder.SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuffer == AudioRecord.ERROR || minBuffer == AudioRecord.ERROR_BAD_VALUE) {
            onError("Microphone hardware is unavailable on this watch or emulator.")
            return false
        }

        val bufferSize = maxOf(minBuffer * 2, 4096)
        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                WavEncoder.SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize,
            )
        } catch (exc: SecurityException) {
            onError("Microphone permission is required before recording.")
            return false
        } catch (exc: IllegalArgumentException) {
            onError("Unable to initialize 16 kHz microphone audio capture.")
            return false
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            onError("Microphone failed to initialize. Enable host microphone in emulator controls.")
            return false
        }

        synchronized(pcmStream) {
            pcmStream.reset()
        }

        audioRecord = recorder
        recording.set(true)

        try {
            recorder.startRecording()
        } catch (exc: IllegalStateException) {
            releaseInternal()
            onError("Microphone could not start recording.")
            return false
        }

        captureJob = scope.launch(Dispatchers.IO) {
            val readBuffer = ByteArray(bufferSize)
            try {
                while (isActive && recording.get()) {
                    val bytesRead = recorder.read(readBuffer, 0, readBuffer.size)
                    if (bytesRead > 0) {
                        synchronized(pcmStream) {
                            pcmStream.write(readBuffer, 0, bytesRead)
                        }
                    } else if (bytesRead < 0) {
                        withContext(Dispatchers.Main) {
                            onError("Microphone read interrupted (code $bytesRead).")
                        }
                        break
                    }
                }
            } catch (_: Exception) {
                // Cancellation or stop invoked cleanly
            }
        }
        return true
    }

    suspend fun stopAndBuildWav(): Result<ByteArray> = withContext(Dispatchers.IO) {
        recording.set(false)
        captureJob?.join()
        val rawPcm = synchronized(pcmStream) {
            val bytes = pcmStream.toByteArray()
            pcmStream.reset()
            bytes
        }
        releaseInternal()

        if (rawPcm.size < 3200) { // < 0.1s at 16kHz 16-bit mono
            Result.failure(IllegalStateException("Recording was too short or silent. Check watch microphone."))
        } else {
            Result.success(WavEncoder.encodePcmToWav(rawPcm))
        }
    }

    fun cancelAndRelease() {
        recording.set(false)
        captureJob?.cancel()
        synchronized(pcmStream) {
            pcmStream.reset()
        }
        releaseInternal()
    }

    private fun releaseInternal() {
        val recorder = audioRecord
        audioRecord = null
        captureJob = null
        if (recorder != null) {
            try {
                if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    recorder.stop()
                }
            } catch (_: IllegalStateException) {
                // Already stopped
            } finally {
                recorder.release()
            }
        }
    }
}

package com.vanigrid

import com.vanigrid.audio.WavEncoder
import com.vanigrid.data.PreferencesRepository
import com.vanigrid.domain.AssistantResponsePayload
import com.vanigrid.domain.DeleteResult
import com.vanigrid.domain.HealthStatus
import com.vanigrid.domain.MemoryItem
import com.vanigrid.domain.ReminderItem
import com.vanigrid.domain.SpeechPipelineInfo
import com.vanigrid.domain.VoiceLanguage
import com.vanigrid.domain.VoiceStage
import com.vanigrid.network.ApiException
import com.vanigrid.network.VaniGridApi
import com.vanigrid.network.VaniGridApiClient
import com.vanigrid.speech.SpeechAvailability
import com.vanigrid.speech.SpeechError
import com.vanigrid.speech.SpeechRecognitionCallbacks
import com.vanigrid.speech.SpeechRecognitionFailure
import com.vanigrid.speech.SpeechTranscriptionProvider
import com.vanigrid.ui.VaniGridViewModel
import com.vanigrid.utils.SpeechOutputEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

@OptIn(ExperimentalCoroutinesApi::class)
class VaniGridWearTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun wavEncoderProducesValid16kHzMono16BitPcmHeader() {
        val pcm = ByteArray(3200) // 0.1s at 16 kHz mono 16-bit
        val wav = WavEncoder.encodePcmToWav(pcm)

        assertEquals(44 + pcm.size, wav.size)
        assertEquals("RIFF", String(wav.copyOfRange(0, 4), Charsets.US_ASCII))
        assertEquals("WAVE", String(wav.copyOfRange(8, 12), Charsets.US_ASCII))
        val header = ByteBuffer.wrap(wav, 0, 44).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(1.toShort(), header.getShort(20)) // PCM
        assertEquals(1.toShort(), header.getShort(22)) // Mono
        assertEquals(16_000, header.getInt(24))        // 16 kHz
        assertEquals(16.toShort(), header.getShort(34)) // 16-bit
        assertEquals(pcm.size, header.getInt(40))
    }

    @Test
    fun apiClientHandlesHealthAssistantSuccessAndBackendFailure() = runTest {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "status": "ok",
                      "service": "VaniGrid API",
                      "version": "1.1.0",
                      "environment": "development",
                      "database_connected": true,
                      "speech_pipeline": {
                        "provider": "android_speech_recognizer",
                        "execution_location": "watch_client",
                        "requires_backend_credentials": false,
                        "notice": "No credentials required"
                      }
                    }
                    """.trimIndent()
                )
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "success": true,
                      "intent": "CREATE_REMINDER",
                      "response": "I've saved a reminder for you to call my granddaughter for tomorrow morning.",
                      "language": "en-IN",
                      "needs_clarification": false
                    }
                    """.trimIndent()
                )
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(500)
                .setBody("""{"detail":"Database unavailable"}""")
        )
        server.start()
        try {
            val client = VaniGridApiClient(server.url("/").toString())
            val health = client.fetchHealth().getOrThrow()
            assertEquals("ok", health.status)
            assertEquals("android_speech_recognizer", health.speechPipeline.provider)
            assertFalse(health.speechPipeline.requiresBackendCredentials)

            val reply = client.processAssistant(
                "Remind me to call my granddaughter tomorrow morning.",
                "en-IN",
            ).getOrThrow()
            assertEquals("CREATE_REMINDER", reply.intent)

            val failure = client.listReminders()
            assertTrue(failure.isFailure)
            assertTrue(failure.exceptionOrNull() is ApiException)
            assertEquals("Database unavailable", failure.exceptionOrNull()?.message)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun providerAvailabilityChecksHandleUnavailableAndUnsupportedLanguageWithoutSilentSwitch() = runTest {
        val fakePrefs = FakePreferencesRepository()
        val fakeProvider = FakeSpeechProvider(
            availabilityResolver = { lang ->
                if (lang == VoiceLanguage.MALAYALAM) {
                    SpeechAvailability.UnsupportedLanguage(
                        language = lang,
                        providerLabel = "Android Speech",
                        reason = "Malayalam (ml-IN) is not installed on this watch.",
                    )
                } else {
                    SpeechAvailability.Available(
                        providerLabel = "Android Speech (On-Device)",
                        onDeviceSupported = true,
                        languageVerified = true,
                    )
                }
            }
        )
        val viewModel = VaniGridViewModel(
            api = FakeVaniGridApi(),
            preferences = fakePrefs,
            speechProvider = fakeProvider,
            speechSpeaker = FakeSpeechEngine(simulateUnavailable = false),
        )
        viewModel.updateMicPermission(true)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isSpeechServiceAvailable)
        assertEquals("On-Device Speech", viewModel.uiState.value.statusSummary)

        // Select unsupported language -> must NOT silently switch back to English
        viewModel.selectLanguage(VoiceLanguage.MALAYALAM)
        advanceUntilIdle()
        assertEquals(VoiceLanguage.MALAYALAM, viewModel.uiState.value.selectedLanguage)
        assertTrue(viewModel.uiState.value.isSelectedLanguageUnsupported)

        viewModel.startVoiceListening()
        assertEquals(VoiceStage.ERROR, viewModel.uiState.value.voiceStage)
        assertEquals(SpeechRecognitionFailure.UNSUPPORTED_LANGUAGE, viewModel.uiState.value.lastFailure)
        assertEquals(VoiceLanguage.MALAYALAM, viewModel.uiState.value.selectedLanguage)
    }

    @Test
    fun voiceFlowHandlesPermissionDenialMicErrorTimeoutAndEmptyTranscript() = runTest {
        val fakeProvider = FakeSpeechProvider()
        val viewModel = VaniGridViewModel(
            api = FakeVaniGridApi(),
            preferences = FakePreferencesRepository(),
            speechProvider = fakeProvider,
            speechSpeaker = FakeSpeechEngine(simulateUnavailable = false),
        )
        advanceUntilIdle()

        // 1. Permission denied
        viewModel.updateMicPermission(false)
        viewModel.startVoiceListening()
        assertEquals(VoiceStage.ERROR, viewModel.uiState.value.voiceStage)
        assertEquals(SpeechRecognitionFailure.PERMISSION_DENIED, viewModel.uiState.value.lastFailure)

        // Grant permission
        viewModel.updateMicPermission(true)

        // 2. Microphone capture error
        fakeProvider.nextAction = { cb ->
            cb.onError(SpeechError(SpeechRecognitionFailure.MICROPHONE_ERROR, "Microphone audio error"))
        }
        viewModel.startVoiceListening()
        assertEquals(SpeechRecognitionFailure.MICROPHONE_ERROR, viewModel.uiState.value.lastFailure)

        // 3. Recognition timeout
        fakeProvider.nextAction = { cb ->
            cb.onError(SpeechError(SpeechRecognitionFailure.NO_SPEECH_OR_TIMEOUT, "No speech detected"))
        }
        viewModel.startVoiceListening()
        assertEquals(SpeechRecognitionFailure.NO_SPEECH_OR_TIMEOUT, viewModel.uiState.value.lastFailure)

        // 4. Empty transcript rejected cleanly
        fakeProvider.nextAction = { cb ->
            cb.onFinalTranscript("   ", "Android Speech")
        }
        viewModel.startVoiceListening()
        assertEquals(SpeechRecognitionFailure.EMPTY_TRANSCRIPT, viewModel.uiState.value.lastFailure)
    }

    @Test
    fun recognizedSpeechCreatesRetrievesRemindersMemoriesAndTriggersTtsFallback() = runTest {
        val fakeProvider = FakeSpeechProvider()
        val fakeApi = FakeVaniGridApi()
        val fakeSpeaker = FakeSpeechEngine(simulateUnavailable = true)
        val viewModel = VaniGridViewModel(
            api = fakeApi,
            preferences = FakePreferencesRepository(),
            speechProvider = fakeProvider,
            speechSpeaker = fakeSpeaker,
        )
        viewModel.updateMicPermission(true)
        advanceUntilIdle()

        // 1. Reminder creation through recognized speech
        fakeProvider.nextAction = { cb ->
            cb.onPartialTranscript("Remind me to call")
            cb.onFinalTranscript(
                "Remind me to call my granddaughter tomorrow morning.",
                "Android Speech (On-Device)",
            )
        }
        viewModel.startVoiceListening()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isSimulatedTranscript)
        assertEquals("Android Speech (On-Device)", viewModel.uiState.value.transcriptProviderLabel)
        assertEquals(1, viewModel.uiState.value.reminders.size)
        assertTrue(viewModel.uiState.value.assistantResponse.contains("granddaughter"))
        assertNotNull(viewModel.uiState.value.ttsNotice)

        // 2. Reminder retrieval through recognized speech
        fakeProvider.nextAction = { cb ->
            cb.onFinalTranscript("What do I need to do tomorrow?", "Android Speech (On-Device)")
        }
        viewModel.startVoiceListening()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.assistantResponse.contains("Call my granddaughter"))

        // 3. Memory creation and search through recognized speech
        fakeProvider.nextAction = { cb ->
            cb.onFinalTranscript(
                "Remember that I promised Ravi I would visit him on Sunday.",
                "Android Speech (On-Device)",
            )
        }
        viewModel.startVoiceListening()
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.memories.size)

        fakeProvider.nextAction = { cb ->
            cb.onFinalTranscript("What did I promise Ravi?", "Android Speech (On-Device)")
        }
        viewModel.startVoiceListening()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.assistantResponse.contains("Ravi"))

        // 4. Development fixture is explicitly labeled simulated
        viewModel.runDevelopmentFixture("What do I need to do tomorrow?")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isSimulatedTranscript)
        assertTrue(viewModel.uiState.value.transcriptProviderLabel.contains("Simulated"))
    }

    @Test
    fun backendFailureDuringAssistantProcessingSurfacesClearError() = runTest {
        val fakeProvider = FakeSpeechProvider()
        val failingApi = FakeVaniGridApi(failAssistant = true)
        val viewModel = VaniGridViewModel(
            api = failingApi,
            preferences = FakePreferencesRepository(),
            speechProvider = fakeProvider,
            speechSpeaker = FakeSpeechEngine(simulateUnavailable = false),
        )
        viewModel.updateMicPermission(true)
        advanceUntilIdle()

        fakeProvider.nextAction = { cb ->
            cb.onFinalTranscript("Remind me to walk", "Android Speech")
        }
        viewModel.startVoiceListening()
        advanceUntilIdle()

        assertEquals(VoiceStage.ERROR, viewModel.uiState.value.voiceStage)
        assertEquals("Backend offline", viewModel.uiState.value.errorMessage)
    }

    private class FakePreferencesRepository : PreferencesRepository {
        private val langFlow = MutableStateFlow(VoiceLanguage.ENGLISH)
        override val selectedLanguage: Flow<VoiceLanguage> = langFlow
        override suspend fun setLanguage(language: VoiceLanguage) {
            langFlow.value = language
        }
    }

    private class FakeSpeechProvider(
        private val availabilityResolver: (VoiceLanguage) -> SpeechAvailability = {
            SpeechAvailability.Available("Android Speech (On-Device)", true, true)
        },
    ) : SpeechTranscriptionProvider {
        override val providerName: String = "FakeSpeechProvider"
        var nextAction: (SpeechRecognitionCallbacks) -> Unit = {}

        override fun checkAvailability(
            language: VoiceLanguage,
            onResult: (SpeechAvailability) -> Unit,
        ) {
            onResult(availabilityResolver(language))
        }

        override fun startListening(
            language: VoiceLanguage,
            callbacks: SpeechRecognitionCallbacks,
        ) {
            callbacks.onReadyForSpeech()
            nextAction(callbacks)
        }

        override fun stopListening() = Unit
        override fun cancel() = Unit
        override fun destroy() = Unit
    }

    private class FakeSpeechEngine(private val simulateUnavailable: Boolean) : SpeechOutputEngine {
        override val isTtsReady: Boolean = !simulateUnavailable
        override fun speak(
            text: String,
            language: VoiceLanguage,
            onDone: () -> Unit,
            onUnavailable: (String) -> Unit,
        ) {
            if (simulateUnavailable) {
                onUnavailable("Voice pack unavailable; showing response text on screen.")
            }
            onDone()
        }

        override fun stop() = Unit
        override fun confirmHaptic() = Unit
        override fun shutdown() = Unit
    }

    private class FakeVaniGridApi(private val failAssistant: Boolean = false) : VaniGridApi {
        private val reminders = mutableListOf<ReminderItem>()
        private val memories = mutableListOf<MemoryItem>()

        override suspend fun fetchHealth(): Result<HealthStatus> = Result.success(
            HealthStatus(
                status = "ok",
                databaseConnected = true,
                speechPipeline = SpeechPipelineInfo(
                    provider = "android_speech_recognizer",
                    executionLocation = "watch_client",
                    requiresBackendCredentials = false,
                ),
            )
        )

        override suspend fun processAssistant(
            message: String,
            languageBcp47: String,
        ): Result<AssistantResponsePayload> {
            if (failAssistant) {
                return Result.failure(ApiException("Backend offline"))
            }
            return when {
                message.contains("Remind me", ignoreCase = true) -> {
                    reminders.add(
                        ReminderItem(id = "rem-1", title = "Call my granddaughter", status = "PENDING")
                    )
                    Result.success(
                        AssistantResponsePayload(
                            success = true,
                            intent = "CREATE_REMINDER",
                            response = "I've saved a reminder for you to call my granddaughter for tomorrow morning.",
                            language = languageBcp47,
                        )
                    )
                }
                message.contains("tomorrow", ignoreCase = true) -> {
                    Result.success(
                        AssistantResponsePayload(
                            success = true,
                            intent = "LIST_REMINDERS",
                            response = "You have 1 reminder for tomorrow: Call my granddaughter at 8:00 AM.",
                            language = languageBcp47,
                        )
                    )
                }
                message.contains("Remember that", ignoreCase = true) -> {
                    memories.add(
                        MemoryItem(
                            id = "mem-1",
                            content = "I promised Ravi I would visit him on Sunday",
                            category = "commitment",
                        )
                    )
                    Result.success(
                        AssistantResponsePayload(
                            success = true,
                            intent = "SAVE_MEMORY",
                            response = "I've remembered that: I promised Ravi I would visit him on Sunday.",
                            language = languageBcp47,
                        )
                    )
                }
                else -> {
                    Result.success(
                        AssistantResponsePayload(
                            success = true,
                            intent = "SEARCH_MEMORY",
                            response = "Here is what I remembered: I promised Ravi I would visit him on Sunday.",
                            language = languageBcp47,
                        )
                    )
                }
            }
        }

        override suspend fun listReminders(): Result<List<ReminderItem>> = Result.success(reminders.toList())
        override suspend fun markReminderCompleted(reminderId: String): Result<ReminderItem> =
            Result.success(ReminderItem(id = reminderId, title = "Done", status = "COMPLETED"))

        override suspend fun deleteReminder(reminderId: String): Result<DeleteResult> =
            Result.success(DeleteResult(true, reminderId))

        override suspend fun listMemories(): Result<List<MemoryItem>> = Result.success(memories.toList())
        override suspend fun deleteMemory(memoryId: String): Result<DeleteResult> =
            Result.success(DeleteResult(true, memoryId))
    }
}

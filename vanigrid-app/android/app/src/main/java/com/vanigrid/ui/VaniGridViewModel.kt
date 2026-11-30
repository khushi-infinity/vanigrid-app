package com.vanigrid.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vanigrid.data.PreferencesRepository
import com.vanigrid.domain.HealthStatus
import com.vanigrid.domain.MemoryItem
import com.vanigrid.domain.ReminderItem
import com.vanigrid.domain.VoiceLanguage
import com.vanigrid.domain.VoiceStage
import com.vanigrid.network.VaniGridApi
import com.vanigrid.speech.SpeechAvailability
import com.vanigrid.speech.SpeechError
import com.vanigrid.speech.SpeechRecognitionCallbacks
import com.vanigrid.speech.SpeechRecognitionFailure
import com.vanigrid.speech.SpeechTranscriptionProvider
import com.vanigrid.utils.SpeechOutputEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VaniGridUiState(
    val selectedLanguage: VoiceLanguage = VoiceLanguage.ENGLISH,
    val healthStatus: HealthStatus? = null,
    val backendConnected: Boolean = false,
    val speechAvailability: SpeechAvailability = SpeechAvailability.Unavailable("Checking speech service..."),
    val statusSummary: String = "Checking server...",
    val voiceStage: VoiceStage = VoiceStage.READY,
    val partialTranscript: String = "",
    val transcript: String = "",
    val transcriptProviderLabel: String = "",
    val isSimulatedTranscript: Boolean = false,
    val assistantResponse: String = "",
    val ttsNotice: String? = null,
    val languageNotice: String? = null,
    val errorMessage: String? = null,
    val lastFailure: SpeechRecognitionFailure? = null,
    val reminders: List<ReminderItem> = emptyList(),
    val memories: List<MemoryItem> = emptyList(),
    val isLoadingLists: Boolean = false,
    val hasMicPermission: Boolean = false,
) {
    val upcomingReminder: ReminderItem?
        get() = reminders.firstOrNull { it.status == "PENDING" }

    val isSpeechServiceAvailable: Boolean
        get() = speechAvailability is SpeechAvailability.Available

    val isSelectedLanguageUnsupported: Boolean
        get() = speechAvailability is SpeechAvailability.UnsupportedLanguage ||
            lastFailure == SpeechRecognitionFailure.UNSUPPORTED_LANGUAGE
}

class VaniGridViewModel(
    private val api: VaniGridApi,
    private val preferences: PreferencesRepository,
    private val speechProvider: SpeechTranscriptionProvider,
    private val speechSpeaker: SpeechOutputEngine,
) : ViewModel() {

    private val _uiState = MutableStateFlow(VaniGridUiState())
    val uiState: StateFlow<VaniGridUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            preferences.selectedLanguage.collect { lang ->
                _uiState.update { it.copy(selectedLanguage = lang) }
                checkSpeechAvailability(lang)
            }
        }
        refreshAll()
    }

    fun updateMicPermission(granted: Boolean) {
        _uiState.update { it.copy(hasMicPermission = granted) }
    }

    fun checkSpeechAvailability(language: VoiceLanguage = _uiState.value.selectedLanguage) {
        speechProvider.checkAvailability(language) { availability ->
            val notice = when (availability) {
                is SpeechAvailability.Available -> availability.notice
                is SpeechAvailability.UnsupportedLanguage -> availability.reason
                is SpeechAvailability.Unavailable -> availability.reason
            }
            _uiState.update { state ->
                state.copy(
                    speechAvailability = availability,
                    languageNotice = notice,
                    statusSummary = computeStatusSummary(state.backendConnected, availability),
                )
            }
        }
    }

    private fun computeStatusSummary(
        backendConnected: Boolean,
        availability: SpeechAvailability,
    ): String {
        if (!backendConnected) return "Backend Offline"
        return when (availability) {
            is SpeechAvailability.Available -> if (availability.onDeviceSupported) {
                "On-Device Speech"
            } else {
                "Android Speech Ready"
            }
            is SpeechAvailability.UnsupportedLanguage -> "Language Unsupported"
            is SpeechAvailability.Unavailable -> "Speech Unavailable"
        }
    }

    fun refreshAll() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingLists = true) }
            val healthResult = api.fetchHealth()
            healthResult.fold(
                onSuccess = { health ->
                    _uiState.update { state ->
                        state.copy(
                            healthStatus = health,
                            backendConnected = true,
                            statusSummary = computeStatusSummary(true, state.speechAvailability),
                        )
                    }
                },
                onFailure = {
                    _uiState.update { state ->
                        state.copy(
                            backendConnected = false,
                            statusSummary = "Backend Offline",
                        )
                    }
                },
            )
            checkSpeechAvailability(_uiState.value.selectedLanguage)
            refreshRemindersInternal()
            refreshMemoriesInternal()
            _uiState.update { it.copy(isLoadingLists = false) }
        }
    }

    private suspend fun refreshRemindersInternal() {
        api.listReminders().onSuccess { list ->
            _uiState.update { it.copy(reminders = list) }
        }
    }

    private suspend fun refreshMemoriesInternal() {
        api.listMemories().onSuccess { list ->
            _uiState.update { it.copy(memories = list) }
        }
    }

    fun selectLanguage(language: VoiceLanguage) {
        viewModelScope.launch {
            preferences.setLanguage(language)
            _uiState.update {
                it.copy(
                    selectedLanguage = language,
                    lastFailure = null,
                    errorMessage = null,
                )
            }
            checkSpeechAvailability(language)
        }
    }

    fun startVoiceListening() {
        if (!_uiState.value.hasMicPermission) {
            _uiState.update {
                it.copy(
                    voiceStage = VoiceStage.ERROR,
                    lastFailure = SpeechRecognitionFailure.PERMISSION_DENIED,
                    errorMessage = "Please allow microphone permission to speak.",
                )
            }
            return
        }

        val currentAvailability = _uiState.value.speechAvailability
        if (currentAvailability is SpeechAvailability.Unavailable) {
            _uiState.update {
                it.copy(
                    voiceStage = VoiceStage.ERROR,
                    lastFailure = SpeechRecognitionFailure.SERVICE_UNAVAILABLE,
                    errorMessage = currentAvailability.reason,
                )
            }
            return
        }

        if (currentAvailability is SpeechAvailability.UnsupportedLanguage) {
            // Never silently switch languages; inform the user clearly so they can choose fallback
            _uiState.update {
                it.copy(
                    voiceStage = VoiceStage.ERROR,
                    lastFailure = SpeechRecognitionFailure.UNSUPPORTED_LANGUAGE,
                    errorMessage = currentAvailability.reason,
                )
            }
            return
        }

        speechSpeaker.stop()
        val lang = _uiState.value.selectedLanguage
        _uiState.update {
            it.copy(
                voiceStage = VoiceStage.LISTENING,
                partialTranscript = "",
                transcript = "",
                transcriptProviderLabel = "",
                isSimulatedTranscript = false,
                assistantResponse = "",
                ttsNotice = null,
                errorMessage = null,
                lastFailure = null,
            )
        }

        speechProvider.startListening(
            language = lang,
            callbacks = SpeechRecognitionCallbacks(
                onReadyForSpeech = {
                    _uiState.update { it.copy(voiceStage = VoiceStage.LISTENING) }
                },
                onPartialTranscript = { partial ->
                    _uiState.update { it.copy(partialTranscript = partial) }
                },
                onFinalTranscript = { recognizedText, providerLabel ->
                    val cleaned = recognizedText.trim()
                    if (cleaned.isEmpty()) {
                        handleSpeechError(
                            SpeechError(
                                failure = SpeechRecognitionFailure.EMPTY_TRANSCRIPT,
                                message = "No words were recognized. Please tap the microphone and speak again.",
                            )
                        )
                    } else {
                        viewModelScope.launch {
                            handleTranscriptAndExecute(
                                transcript = cleaned,
                                providerLabel = providerLabel,
                                isSimulated = false,
                            )
                        }
                    }
                },
                onError = { speechError ->
                    handleSpeechError(speechError)
                },
            ),
        )
    }

    fun stopListeningAndRecognize() {
        if (_uiState.value.voiceStage != VoiceStage.LISTENING) return
        _uiState.update { it.copy(voiceStage = VoiceStage.RECOGNIZING) }
        speechProvider.stopListening()
    }

    private fun handleSpeechError(error: SpeechError) {
        _uiState.update {
            it.copy(
                voiceStage = VoiceStage.ERROR,
                lastFailure = error.failure,
                errorMessage = error.message,
                partialTranscript = "",
            )
        }
    }

    /**
     * Explicit debug-only development fixture path for automated testing and headless
     * emulators without host microphone or Speech Services.
     * Clearly labeled as simulated and never presented as live microphone recognition.
     */
    fun runDevelopmentFixture(sampleUtterance: String) {
        val cleaned = sampleUtterance.trim()
        if (cleaned.isEmpty()) {
            handleSpeechError(
                SpeechError(
                    failure = SpeechRecognitionFailure.EMPTY_TRANSCRIPT,
                    message = "Fixture transcript cannot be empty.",
                )
            )
            return
        }
        viewModelScope.launch {
            speechSpeaker.stop()
            _uiState.update {
                it.copy(
                    partialTranscript = "",
                    transcript = "",
                    assistantResponse = "",
                    ttsNotice = null,
                    errorMessage = null,
                    lastFailure = null,
                )
            }
            handleTranscriptAndExecute(
                transcript = cleaned,
                providerLabel = "DEV FIXTURE (Simulated — Not Live Speech)",
                isSimulated = true,
            )
        }
    }

    private suspend fun handleTranscriptAndExecute(
        transcript: String,
        providerLabel: String,
        isSimulated: Boolean,
    ) {
        _uiState.update {
            it.copy(
                voiceStage = VoiceStage.UNDERSTANDING,
                partialTranscript = "",
                transcript = transcript,
                transcriptProviderLabel = providerLabel,
                isSimulatedTranscript = isSimulated,
            )
        }

        val lang = _uiState.value.selectedLanguage
        _uiState.update { it.copy(voiceStage = VoiceStage.SAVING) }
        val assistantResult = api.processAssistant(transcript, lang.bcp47)
        val reply = assistantResult.getOrElse { err ->
            _uiState.update {
                it.copy(
                    voiceStage = VoiceStage.ERROR,
                    errorMessage = err.message ?: "Could not process your request.",
                )
            }
            return
        }

        // Refresh persisted lists after backend DB commit succeeds
        refreshRemindersInternal()
        refreshMemoriesInternal()

        _uiState.update {
            it.copy(
                voiceStage = VoiceStage.SPEAKING,
                assistantResponse = reply.response,
            )
        }
        speechSpeaker.confirmHaptic()

        speechSpeaker.speak(
            text = reply.response,
            language = lang,
            onDone = {
                _uiState.update { state ->
                    if (state.voiceStage == VoiceStage.SPEAKING) {
                        state.copy(voiceStage = VoiceStage.READY)
                    } else {
                        state
                    }
                }
            },
            onUnavailable = { notice ->
                _uiState.update { it.copy(ttsNotice = notice) }
            },
        )
    }

    fun cancelVoiceSession() {
        speechProvider.cancel()
        speechSpeaker.stop()
        _uiState.update {
            it.copy(
                voiceStage = VoiceStage.READY,
                partialTranscript = "",
                errorMessage = null,
                lastFailure = null,
            )
        }
    }

    fun stopSpeaking() {
        speechSpeaker.stop()
        _uiState.update {
            if (it.voiceStage == VoiceStage.SPEAKING) {
                it.copy(voiceStage = VoiceStage.READY)
            } else {
                it
            }
        }
    }

    fun markReminderCompleted(reminderId: String) {
        viewModelScope.launch {
            api.markReminderCompleted(reminderId).onSuccess {
                speechSpeaker.confirmHaptic()
                refreshRemindersInternal()
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message) }
            }
        }
    }

    fun deleteReminder(reminderId: String) {
        viewModelScope.launch {
            api.deleteReminder(reminderId).onSuccess {
                refreshRemindersInternal()
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message) }
            }
        }
    }

    fun deleteMemory(memoryId: String) {
        viewModelScope.launch {
            api.deleteMemory(memoryId).onSuccess {
                refreshMemoriesInternal()
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message) }
            }
        }
    }

    fun onWatchPaused() {
        if (_uiState.value.voiceStage == VoiceStage.LISTENING ||
            _uiState.value.voiceStage == VoiceStage.RECOGNIZING
        ) {
            speechProvider.cancel()
            _uiState.update { it.copy(voiceStage = VoiceStage.READY, partialTranscript = "") }
        }
        speechSpeaker.stop()
    }

    override fun onCleared() {
        super.onCleared()
        speechProvider.destroy()
        speechSpeaker.shutdown()
    }
}

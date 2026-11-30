package com.vanigrid.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class VoiceLanguage(
    val bcp47: String,
    val iso6391: String,
    val displayName: String,
    val nativeLabel: String,
) {
    ENGLISH("en-IN", "en", "English", "English"),
    HINDI("hi-IN", "hi", "Hindi", "हिन्दी"),
    KANNADA("kn-IN", "kn", "Kannada", "ಕನ್ನಡ"),
    TAMIL("ta-IN", "ta", "Tamil", "தமிழ்"),
    TELUGU("te-IN", "te", "Telugu", "తెలుగు"),
    MALAYALAM("ml-IN", "ml", "Malayalam", "മലയാളം");

    companion object {
        fun fromBcp47(code: String?): VoiceLanguage {
            return entries.firstOrNull { it.bcp47.equals(code, ignoreCase = true) } ?: ENGLISH
        }
    }
}

enum class VoiceStage(val label: String) {
    READY("Ready"),
    LISTENING("Listening"),
    RECOGNIZING("Recognizing speech"),
    UNDERSTANDING("Understanding request"),
    SAVING("Saving information"),
    SPEAKING("Speaking"),
    ERROR("Error"),
}

@Serializable
data class SpeechPipelineInfo(
    val provider: String = "android_speech_recognizer",
    @SerialName("execution_location") val executionLocation: String = "watch_client",
    @SerialName("requires_backend_credentials") val requiresBackendCredentials: Boolean = false,
    val notice: String = "",
)

@Serializable
data class HealthStatus(
    val status: String = "unknown",
    val service: String = "VaniGrid API",
    val version: String = "",
    val environment: String = "",
    @SerialName("database_connected") val databaseConnected: Boolean = false,
    @SerialName("speech_pipeline") val speechPipeline: SpeechPipelineInfo = SpeechPipelineInfo(),
)

@Serializable
data class AssistantRequest(
    val message: String,
    val language: String,
)

@Serializable
data class AssistantResponsePayload(
    val success: Boolean,
    val intent: String,
    val response: String,
    val language: String,
    @SerialName("needs_clarification") val needsClarification: Boolean = false,
)

@Serializable
data class ReminderItem(
    val id: String,
    val title: String,
    val description: String? = null,
    @SerialName("scheduled_at") val scheduledAt: String? = null,
    val timezone: String = "Asia/Kolkata",
    @SerialName("original_utterance") val originalUtterance: String = "",
    val language: String = "en-IN",
    val status: String = "PENDING",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("completed_at") val completedAt: String? = null,
)

@Serializable
data class ReminderPatchRequest(
    val status: String,
)

@Serializable
data class MemoryItem(
    val id: String,
    val content: String,
    val category: String = "general",
    @SerialName("original_utterance") val originalUtterance: String = "",
    val language: String = "en-IN",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
)

@Serializable
data class DeleteResult(
    val success: Boolean,
    @SerialName("deleted_id") val deletedId: String,
)

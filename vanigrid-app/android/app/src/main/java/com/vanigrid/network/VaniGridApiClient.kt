package com.vanigrid.network

import com.vanigrid.domain.AssistantRequest
import com.vanigrid.domain.AssistantResponsePayload
import com.vanigrid.domain.DeleteResult
import com.vanigrid.domain.HealthStatus
import com.vanigrid.domain.MemoryItem
import com.vanigrid.domain.ReminderItem
import com.vanigrid.domain.ReminderPatchRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

class ApiException(message: String, val statusCode: Int? = null) : Exception(message)

interface VaniGridApi {
    suspend fun fetchHealth(): Result<HealthStatus>
    suspend fun processAssistant(
        message: String,
        languageBcp47: String,
    ): Result<AssistantResponsePayload>
    suspend fun listReminders(): Result<List<ReminderItem>>
    suspend fun markReminderCompleted(reminderId: String): Result<ReminderItem>
    suspend fun deleteReminder(reminderId: String): Result<DeleteResult>
    suspend fun listMemories(): Result<List<MemoryItem>>
    suspend fun deleteMemory(memoryId: String): Result<DeleteResult>
}

/**
 * OkHttp client communicating with the Dockerized VaniGrid FastAPI backend.
 * Receives recognized text transcripts from the watch's SpeechTranscriptionProvider
 * rather than uploading unnecessary raw audio files.
 */
class VaniGridApiClient(
    private val baseUrl: String,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build(),
) : VaniGridApi {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val cleanBase = baseUrl.trimEnd('/')

    override suspend fun fetchHealth(): Result<HealthStatus> = executeRequest(
        Request.Builder().url("$cleanBase/health").get().build()
    ) { body -> json.decodeFromString(body) }

    override suspend fun processAssistant(
        message: String,
        languageBcp47: String,
    ): Result<AssistantResponsePayload> {
        val payload = json.encodeToString(AssistantRequest(message, languageBcp47))
        val request = Request.Builder()
            .url("$cleanBase/api/v1/assistant/process")
            .post(payload.toRequestBody(jsonMediaType))
            .build()
        return executeRequest(request) { body -> json.decodeFromString(body) }
    }

    override suspend fun listReminders(): Result<List<ReminderItem>> = executeRequest(
        Request.Builder().url("$cleanBase/api/v1/reminders").get().build()
    ) { body -> json.decodeFromString(body) }

    override suspend fun markReminderCompleted(reminderId: String): Result<ReminderItem> {
        val payload = json.encodeToString(ReminderPatchRequest(status = "COMPLETED"))
        val request = Request.Builder()
            .url("$cleanBase/api/v1/reminders/$reminderId")
            .patch(payload.toRequestBody(jsonMediaType))
            .build()
        return executeRequest(request) { body -> json.decodeFromString(body) }
    }

    override suspend fun deleteReminder(reminderId: String): Result<DeleteResult> = executeRequest(
        Request.Builder().url("$cleanBase/api/v1/reminders/$reminderId").delete().build()
    ) { body -> json.decodeFromString(body) }

    override suspend fun listMemories(): Result<List<MemoryItem>> = executeRequest(
        Request.Builder().url("$cleanBase/api/v1/memories").get().build()
    ) { body -> json.decodeFromString(body) }

    override suspend fun deleteMemory(memoryId: String): Result<DeleteResult> = executeRequest(
        Request.Builder().url("$cleanBase/api/v1/memories/$memoryId").delete().build()
    ) { body -> json.decodeFromString(body) }

    private suspend fun <T> executeRequest(
        request: Request,
        parser: (String) -> T,
    ): Result<T> = withContext(Dispatchers.IO) {
        try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val detail = extractErrorDetail(rawBody)
                        ?: "Backend returned error ${response.code}."
                    return@withContext Result.failure(ApiException(detail, response.code))
                }
                try {
                    Result.success(parser(rawBody))
                } catch (_: Exception) {
                    Result.failure(ApiException("Received an invalid response from VaniGrid backend."))
                }
            }
        } catch (_: SocketTimeoutException) {
            Result.failure(ApiException("Connection timed out. Please check your network and retry."))
        } catch (_: IOException) {
            Result.failure(ApiException("Cannot reach VaniGrid backend. Verify server is running."))
        } catch (exc: Exception) {
            Result.failure(ApiException(exc.message ?: "Unexpected network error."))
        }
    }

    private fun extractErrorDetail(rawBody: String): String? {
        if (rawBody.isBlank()) return null
        return try {
            json.parseToJsonElement(rawBody).jsonObject["detail"]?.jsonPrimitive?.content
        } catch (_: Exception) {
            null
        }
    }
}

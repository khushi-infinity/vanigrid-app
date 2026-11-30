# VaniGrid Backend API Reference

Base URL (local Docker): `http://localhost:8000`  
Base URL (Wear OS Emulator Debug): `http://10.0.2.2:8000`

Speech recognition runs natively on the Wear OS watch through Android's `SpeechRecognizer` (`SpeechTranscriptionProvider`). The backend receives recognized text transcripts directly and requires **zero external API keys**.

## Health

### `GET /health`
Returns service health, SQLite connectivity, and speech pipeline metadata.

```json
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
    "configured_languages": [
      {"bcp47": "en-IN", "iso639_1": "en", "english_name": "English (India)", "native_name": "English"}
    ],
    "notice": "Speech recognition runs natively on the Wear OS client via Android SpeechRecognizer. No external speech API credentials are required by the backend."
  }
}
```

## Assistant Intent Execution

### `POST /api/v1/assistant/process`
Accepts a non-empty recognized transcript and BCP-47 language tag, classifies intent, executes the SQLite transaction, logs the conversation, and returns a localized response for Android `TextToSpeech`.

Request:
```json
{
  "message": "Remind me to call my granddaughter tomorrow morning",
  "language": "en-IN"
}
```

Response (`200 OK`):
```json
{
  "success": true,
  "intent": "CREATE_REMINDER",
  "response": "I've saved a reminder for you to call my granddaughter for tomorrow morning.",
  "language": "en-IN",
  "needs_clarification": false,
  "data": {
    "id": "uuid",
    "title": "Call my granddaughter",
    "status": "PENDING"
  }
}
```

Validation: Blank or empty `message` payloads are rejected with `422 Unprocessable Entity`.

Supported intents:
- `CREATE_REMINDER`
- `LIST_REMINDERS`
- `COMPLETE_REMINDER`
- `DELETE_REMINDER`
- `SAVE_MEMORY`
- `SEARCH_MEMORY`
- `GENERAL_HELP`
- `UNKNOWN`

## Reminders CRUD

- `GET /api/v1/reminders` (optional query `?status=PENDING|COMPLETED`)
- `POST /api/v1/reminders`
- `PATCH /api/v1/reminders/{id}`
- `DELETE /api/v1/reminders/{id}`

## Memories CRUD

- `GET /api/v1/memories` (optional query `?q=Ravi`)
- `POST /api/v1/memories`
- `DELETE /api/v1/memories/{id}`

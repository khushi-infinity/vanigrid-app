# VaniGrid Architecture

## System Overview

```text
+----------------------------------------------------------+
|         Native Wear OS Smartwatch App (Kotlin)           |
|      Jetpack Compose for Wear OS Material 3 (1.5.0)      |
|                                                          |
|  [Home] -> [Voice] -> [Reminders] / [Memories] / [Lang]  |
|                |                                         |
|                v                                         |
|    SpeechTranscriptionProvider (Modular Interface)       |
|       └── AndroidSpeechRecognitionProvider               |
|           - Single coherent watch mic pipeline           |
|           - Runtime service & locale support checks      |
|           - On-device (API 31+/33+) or system service    |
|                                                          |
|    Preserved Audio Module (Ready for future providers)   |
|       └── WearAudioRecorder + WavEncoder (16kHz PCM WAV) |
|                                                          |
|    Voice Output: WearSpeechSpeaker (Android TTS + Haptic)|
+----------------------------|-----------------------------+
                             | JSON Text Transcript Only
                             | HTTPS (Release) / HTTP 10.0.2.2 (Debug Emulator)
                             v
+----------------------------------------------------------+
|         Dockerized VaniGrid Backend (FastAPI)            |
|      Non-root Python 3.12 Container (Zero API Keys)      |
|                                                          |
|  GET  /health                                            |
|  POST /api/v1/assistant/process                          |
|  CRUD /api/v1/reminders & /api/v1/memories               |
|                |                                         |
|                v                                         |
|  Deterministic Intent Engine (Asia/Kolkata IST)          |
|   - CREATE / LIST / COMPLETE / DELETE_REMINDER           |
|   - SAVE / SEARCH_MEMORY / GENERAL_HELP / UNKNOWN        |
|   - Ambiguity clarification (never fabricates times)     |
|                |                                         |
|                v                                         |
|  SQLAlchemy 2.0 ORM -> SQLite WAL (/data/vanigrid.db)    |
|               (Persistent Docker Named Volume)           |
+----------------------------------------------------------+
```

## Key Architectural Decisions

1. **Single Coherent Audio Pipeline:** Android's `SpeechRecognizer` captures watch microphone audio internally when the user taps Speak. VaniGrid avoids running `AudioRecord` concurrently so there is no microphone lock contention. `WearAudioRecorder.kt` and `WavEncoder.kt` (16 kHz, mono, 16-bit PCM WAV) remain preserved and unit-tested behind the modular `SpeechTranscriptionProvider` boundary in case a self-hosted Whisper provider is plugged in later.
2. **Text-Only Backend Transport:** Because speech-to-text happens on the Wear OS client via Android's Speech Services, the backend receives lightweight JSON transcript payloads (`POST /api/v1/assistant/process`) rather than uploading raw audio files.
3. **Zero External API Credentials:** Neither the Android APK nor the FastAPI container requires third-party speech API keys.
4. **Honest Runtime Capability & Locale Checks:** Before listening, `AndroidSpeechRecognitionProvider` checks `SpeechRecognizer.isRecognitionAvailable`, `isOnDeviceRecognitionAvailable` (API 31+), and `checkRecognitionSupport` (API 33+). Unsupported languages or missing TTS voice packs are surfaced explicitly to the user without silent language switching.

## Security & Privacy Boundaries

1. **No Embedded Secrets:** Zero API keys exist in the Android APK or backend runtime configuration.
2. **Transport Security:** Release builds enforce HTTPS-only via `src/main/res/xml/network_security_config.xml`. Debug builds permit cleartext strictly for `10.0.2.2` (Android Emulator host loopback).
3. **Database Integrity:** All reminder, memory, and conversation queries use SQLAlchemy 2.0 parameterized statements against SQLite in WAL mode persisted on the named Docker volume `vanigrid_sqlite_data`.

## Database Schema (SQLite)

- **`reminders`**: `id`, `title`, `description`, `scheduled_at`, `timezone`, `original_utterance`, `language`, `status`, `created_at`, `updated_at`, `completed_at`
- **`memories`**: `id`, `content`, `category`, `original_utterance`, `language`, `created_at`, `updated_at`
- **`conversations`**: `id`, `user_message`, `assistant_response`, `detected_intent`, `language`, `created_at`

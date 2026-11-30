# VaniGrid

**A Voice-First Native Wear OS Companion for Older Adults in India**

VaniGrid is a standalone native Android Wear OS smartwatch application paired with a Dockerized Python FastAPI backend. Built specifically for older adults (55+) in India, VaniGrid turns a small round smartwatch into a calm, natural voice companion—letting users speak everyday commitments, set and check reminders, and save personal memories without typing on tiny screens, navigating complex menus, or configuring third-party API keys.

> **Repository Separation:** The separate VaniGrid marketing website (`https://vanigrid.netlify.app/`) lives in its own repository. This repository (`vanigrid-app`) contains exclusively the native Wear OS application, the Dockerized backend, automated tests, and engineering documentation.

---

## Table of Contents

1. [The Problem](#1-the-problem)
2. [The Solution](#2-the-solution)
3. [Core Features](#3-core-features)
4. [System Architecture](#4-system-architecture)
5. [Tech Stack](#5-tech-stack)
6. [User Flows](#6-user-flows)
7. [Database Schema & API Reference](#7-database-schema--api-reference)
8. [Repository Structure](#8-repository-structure)
9. [Instructions to Build & Run](#9-instructions-to-build--run)
10. [Automated Testing](#10-automated-testing)
11. [Language Support & Verification Status](#11-language-support--verification-status)
12. [Privacy, Security & Safety](#12-privacy-security--safety)
13. [Troubleshooting & Known Limitations](#13-troubleshooting--known-limitations)
14. [Future Roadmap](#14-future-roadmap)

---

## 1. The Problem

Older adults in India frequently face usability barriers with smartphones and conventional smartwatches:

- **Tiny screens and small touch targets** make typing, scrolling dense forms, or picking dates/times frustrating and error-prone.
- **Complex navigation and fragmented apps** require remembering where reminders, notes, and settings live across multiple nested menus.
- **Language barriers** exclude users who are more comfortable speaking naturally in Indian languages or mixed speech than typing in English.
- **Privacy trade-offs**: many senior-focused tools default to family tracking or surveillance dashboards rather than preserving the older adult's independence.

Even when a smartwatch can display notifications, setting up a reminder or recalling a personal commitment still requires tedious manual input.

---

## 2. The Solution

VaniGrid replaces small-screen typing and nested menus with a **wrist-first voice-to-action workflow**:

- **One-tap entry:** Raising the wrist opens a high-contrast, round-display Home screen centered around a single large (`84dp`) circular microphone button.
- **Natural voice capture with zero API keys:** Speech is captured directly on the watch via Android's official `SpeechRecognizer` behind a modular `SpeechTranscriptionProvider` interface.
- **Deterministic intent execution in IST (`Asia/Kolkata`):** Recognized transcripts are sent as lightweight JSON to the FastAPI backend, which classifies the intent, extracts dates/times (asking for clarification when ambiguous rather than guessing), persists data in SQLite, and returns a concise response.
- **Spoken + visible + haptic confirmation:** The watch speaks the answer aloud using Android `TextToSpeech` in the user's chosen language, displays readable high-contrast text on screen, and gives a gentle vibration cue.
- **Independence-first design:** No surveillance, no background recording, no account lock-in, and full user control to complete or delete any reminder or personal note directly on the watch.

---

## 3. Core Features

### Native Wear OS Smartwatch App
- **Round-Screen Material 3 UI (`androidx.wear.compose:compose-material3:1.5.0`):** Built with `AppScaffold`, `ScreenScaffold`, `TimeText`, `TransformingLazyColumn`, and `SwipeDismissableNavHost`.
- **Five Purpose-Built Screens:**
  1. **Home:** Time-of-day greeting, selected language + service status dot, large `84dp` circular microphone button, next upcoming reminder card, and large navigation buttons.
  2. **Voice:** Clear stage indicator (`Ready`, `Listening`, `Recognizing speech`, `Understanding request`, `Saving information`, `Speaking`, `Error`), live partial transcript while speaking, final transcript card, spoken/visible assistant response, `Stop Speaking`, `Cancel`, and `Retry` controls.
  3. **Reminders:** Upcoming and Completed sections with large green **Mark Complete** and **Delete** touch targets.
  4. **Memories:** Saved personal notes and commitments categorized automatically (`commitment`, `health_note`, `family`, `personal_note`) with voice-search shortcut and **Delete** action.
  5. **Language Settings:** Large accessible selectors for 6 Indian languages, runtime availability notices, and clear speech-processing disclosure.
- **Native Voice Output & Haptics:** `WearSpeechSpeaker` uses Android `TextToSpeech` with locale-pack checking, visible-text fallback notices when a voice pack is missing, and `VibratorManager`/`Vibrator` confirmation.
- **Local Preference Persistence:** Selected language persists locally on the watch using Jetpack DataStore Preferences.

### Dockerized FastAPI Backend
- **Zero External Credentials Required:** Starts immediately via `docker compose up --build` with no third-party speech or LLM API keys.
- **Modular Intent Engine (8 Intents):**
  - `CREATE_REMINDER`
  - `LIST_REMINDERS`
  - `COMPLETE_REMINDER`
  - `DELETE_REMINDER`
  - `SAVE_MEMORY`
  - `SEARCH_MEMORY`
  - `GENERAL_HELP`
  - `UNKNOWN`
- **IST Date/Time & Ambiguity Engine:** Parses relative expressions (`tomorrow morning`, `today`, `in 30 minutes`, `at 6:30 PM`, weekdays, plus Hindi day/period cues) in `Asia/Kolkata`. If a user specifies a day without a time or period (e.g., *"Remind me to visit the temple on Sunday"*), VaniGrid asks: *"Would you like me to set that reminder for Sunday morning or Sunday evening?"* instead of fabricating a time.
- **Durable SQLite Persistence:** SQLite in WAL mode mounted to a named Docker volume (`vanigrid_sqlite_data:/data`) so reminders, memories, and conversation logs survive container restarts and recreations.

---

## 4. System Architecture

```text
+---------------------------------------------------------------+
|          Native Wear OS Smartwatch App (Kotlin)               |
|       Jetpack Compose for Wear OS Material 3 (1.5.0)          |
|                                                               |
|  [Home] --> [Voice] --> [Reminders] / [Memories] / [Language] |
|                |                                              |
|                v                                              |
|   SpeechTranscriptionProvider (Modular Interface)             |
|      └── AndroidSpeechRecognitionProvider                     |
|          • Single watch microphone pipeline (no mic conflict) |
|          • Runtime availability & API 31+/33+ locale checks   |
|          • On-device recognition when installed, else system  |
|                                                               |
|   Preserved Audio Utility (Ready for future pluggable STT)    |
|      └── WearAudioRecorder + WavEncoder (16 kHz mono PCM WAV) |
|                                                               |
|   Voice Output: WearSpeechSpeaker (Android TTS + Haptics)     |
|   Preferences:  UserPreferencesRepository (Jetpack DataStore) |
+------------------------------|--------------------------------+
                               | JSON Transcript Over HTTP/HTTPS
                               | Debug Emulator: http://10.0.2.2:8000
                               | Release Build:  HTTPS Only
                               v
+---------------------------------------------------------------+
|          Dockerized VaniGrid Backend (FastAPI)                |
|        Non-Root Python 3.12 Container (Zero API Keys)         |
|                                                               |
|   GET  /health                                                |
|   POST /api/v1/assistant/process                              |
|   CRUD /api/v1/reminders  &  /api/v1/memories                 |
|                |                                              |
|                v                                              |
|   Intent Engine + IST Datetime Parser (Asia/Kolkata)          |
|                |                                              |
|                v                                              |
|   SQLAlchemy 2.0 ORM (Parameterized Queries)                  |
|                |                                              |
|                v                                              |
|   SQLite WAL Database (/data/vanigrid.db)                     |
|          (Named Docker Volume: vanigrid_sqlite_data)          |
+---------------------------------------------------------------+
```

### Architectural Highlights
1. **Single Coherent Audio Pipeline:** Android's `SpeechRecognizer` manages microphone capture internally while listening, preventing `AudioRecord` lock contention. `WearAudioRecorder.kt` and `WavEncoder.kt` (16 kHz, mono, 16-bit PCM WAV) remain intact and tested in `audio/` so a future audio-upload provider (such as a self-hosted Whisper server) can implement `SpeechTranscriptionProvider` without changing ViewModels or UI.
2. **Text-Only Backend Communication:** Because speech-to-text happens on the watch via Android Speech Services, the watch transmits compact JSON transcripts rather than raw audio uploads—improving responsiveness and battery life over watch connectivity.
3. **No Silent Language Switching:** If a selected language is unsupported by the watch's speech recognition service or missing a TTS voice pack, VaniGrid informs the user transparently and lets them choose whether to switch to English (`en-IN`).

---

## 5. Tech Stack

### Native Wear OS Application (`android/`)
| Layer | Technology |
| --- | --- |
| Language & Async | Kotlin 2.0.21, Kotlin Coroutines 1.9.0 |
| UI Framework | Jetpack Compose for Wear OS (`compose-foundation:1.5.0`, `compose-material3:1.5.0`, `compose-navigation:1.5.0`) |
| Speech-to-Text | Android `SpeechRecognizer` (`SpeechTranscriptionProvider` abstraction) |
| Preserved Audio Capture | Android `AudioRecord` + custom RIFF/WAVE `WavEncoder` (16 kHz, mono, 16-bit PCM) |
| Voice Output & Haptics | Android `TextToSpeech`, `VibratorManager` / `Vibrator` |
| Networking & Serialization | OkHttp 4.12.0, Kotlinx Serialization JSON 1.7.3 |
| Local Storage | Jetpack DataStore Preferences 1.1.1 |
| Build & Testing | Gradle 8.11.1 Kotlin DSL, AGP 8.7.3, JUnit 4, OkHttp `MockWebServer`, `kotlinx-coroutines-test` |

### Backend & Infrastructure (`backend/` + root)
| Layer | Technology |
| --- | --- |
| Runtime & API | Python 3.12 (compatible with 3.11+), FastAPI 0.115.6, Uvicorn 0.34.0 |
| Validation & Config | Pydantic v2 (`2.10.4`), `pydantic-settings` (`2.7.0`) |
| Database & ORM | SQLAlchemy 2.0.36, SQLite (WAL mode, foreign keys enabled) |
| Timezone Handling | Python `zoneinfo` + `tzdata` (`Asia/Kolkata`) |
| Containerization | Multi-stage non-root `Dockerfile`, `docker-compose.yml` with named volume & `HEALTHCHECK` |
| Backend Testing | Pytest 8.3.4, `pytest-asyncio`, FastAPI `TestClient` (`httpx`) |

---

## 6. User Flows

### Journey 1: Creating a Reminder by Voice
1. User raises their wrist, opens **VaniGrid**, and taps the large circular **Speak** button on the Home screen.
2. If not yet granted, VaniGrid displays a plain-language microphone rationale and requests `RECORD_AUDIO`.
3. Watch enters **Listening** state and displays live partial words as the user speaks:
   > *"Remind me to call my granddaughter tomorrow morning."*
4. `AndroidSpeechRecognitionProvider` produces the final transcript and sends it to `POST /api/v1/assistant/process`.
5. Backend classifies `CREATE_REMINDER`, parses `tomorrow morning` as `08:00 AM IST` (`Asia/Kolkata`), commits the reminder to SQLite, and returns the confirmation text.
6. Watch displays the confirmation card, gives haptic feedback, and speaks aloud via Android `TextToSpeech`:
   > *"I've saved a reminder for you to call my granddaughter for tomorrow morning."*

### Journey 2: Retrieving Scheduled Reminders
1. User taps the microphone and asks:
   > *"What do I need to do tomorrow?"*
2. Backend classifies `LIST_REMINDERS`, computes the UTC window for tomorrow's IST calendar day, queries pending reminders, and returns a spoken summary.
3. Watch displays and reads aloud:
   > *"You have 1 reminder for tomorrow: Call my granddaughter at 8:00 AM."*

### Journey 3: Handling Ambiguous Times Safely
1. User says: *"Remind me to visit the temple on Sunday."*
2. Because no morning/evening period or clock time was provided, the backend sets `needs_clarification: true` and does **not** fabricate a time.
3. Watch asks: *"Would you like me to set that reminder for Sunday morning or Sunday evening?"*

### Journey 4: Saving & Recalling Personal Memories
1. User says: *"Remember that I promised Ravi I would visit him on Sunday."*
   - Saved under category `commitment` in the `memories` table and confirmed aloud.
2. Later, user asks: *"What did I promise Ravi?"*
   - Backend searches saved memories using token scoring and responds aloud with the stored promise.

### Journey 5: Managing Reminders & Memories on the Watch
- **Voice completion:** *"Mark my morning walk as completed."* -> Matches the pending reminder and updates its status to `COMPLETED` (never falsely claiming completion if no match exists).
- **Touch controls:** Swiping into **Reminders** or **Memories** exposes large **Complete** and **Delete** buttons synchronized immediately with the backend.

### Journey 6: Graceful Fallbacks
- **Missing TTS voice pack:** Watch displays a clear amber notice explaining the missing voice pack while showing the full assistant response in high-contrast text.
- **Unsupported speech language:** Watch keeps the user's selected language, displays a clear notice, and offers an explicit `Switch to English (en-IN)` button.
- **Headless emulator without Speech Services (Debug builds only):** Clearly labeled `DEV FIXTURES (SIMULATED — NOT LIVE SPEECH)` test buttons appear so evaluators can still verify the full intent, persistence, and TTS flow.

---

## 7. Database Schema & API Reference

### SQLite Tables (`backend/app/models/entities.py`)
- **`reminders`**: `id`, `title`, `description`, `scheduled_at`, `timezone`, `original_utterance`, `language`, `status` (`PENDING` | `COMPLETED`), `created_at`, `updated_at`, `completed_at`
- **`memories`**: `id`, `content`, `category`, `original_utterance`, `language`, `created_at`, `updated_at`
- **`conversations`**: `id`, `user_message`, `assistant_response`, `detected_intent`, `language`, `created_at`

### REST Endpoints (see `vanigrid-app/docs/api.md` for full schemas)
| Method | Endpoint | Purpose |
| --- | --- | --- |
| `GET` | `/health` | Service status, SQLite check, and speech pipeline metadata |
| `POST` | `/api/v1/assistant/process` | Process recognized transcript -> intent -> DB action -> localized reply |
| `GET` | `/api/v1/reminders` | List reminders (optional `?status=PENDING\|COMPLETED`) |
| `POST` | `/api/v1/reminders` | Create a reminder directly |
| `PATCH` | `/api/v1/reminders/{id}` | Update title, schedule, or mark `COMPLETED` |
| `DELETE` | `/api/v1/reminders/{id}` | Delete a reminder |
| `GET` | `/api/v1/memories` | List or keyword-search memories (optional `?q=...`) |
| `POST` | `/api/v1/memories` | Save a personal memory directly |
| `DELETE` | `/api/v1/memories/{id}` | Delete a memory |

---

## 8. Repository Structure

```text
├── README.md
└── vanigrid-app/
    ├── android/                                  # Native Wear OS Kotlin + Compose Material 3 app
    │   ├── app/
    │   │   ├── build.gradle.kts                  # Wear OS SDK 30–35, Compose 1.5.0, BuildConfig URLs
    │   │   ├── proguard-rules.pro
    │   │   └── src/
    │   │       ├── main/
    │   │       │   ├── AndroidManifest.xml       # Standalone watch flag, permissions, RecognitionService query
    │   │       │   ├── res/
    │   │       │   │   ├── values/               # strings.xml, themes.xml
    │   │       │   │   └── xml/                  # HTTPS-only release network_security_config.xml
    │   │       │   └── java/com/vanigrid/
    │   │       │       ├── MainActivity.kt       # AppScaffold, SwipeDismissableNavHost, permission & lifecycle hooks
    │   │       │       ├── speech/               # SpeechTranscriptionProvider + AndroidSpeechRecognitionProvider
    │   │       │       ├── audio/                # WearAudioRecorder.kt + WavEncoder.kt (16 kHz mono PCM WAV)
    │   │       │       ├── data/                 # UserPreferencesRepository.kt (DataStore)
    │   │       │       ├── domain/               # Models.kt (DTOs, VoiceLanguage, VoiceStage)
    │   │       │       ├── network/              # VaniGridApiClient.kt (OkHttp)
    │   │       │       ├── ui/
    │   │       │       │   ├── VaniGridViewModel.kt
    │   │       │       │   ├── theme/            # VaniGridTheme.kt
    │   │       │       │   ├── home/             # HomeScreen.kt
    │   │       │       │   ├── voice/            # VoiceScreen.kt
    │   │       │       │   ├── reminders/        # RemindersScreen.kt
    │   │       │       │   ├── memories/         # MemoriesScreen.kt
    │   │       │       │   └── settings/         # LanguageSettingsScreen.kt
    │   │       │       └── utils/                # WearSpeechSpeaker.kt (Android TTS + haptics)
    │   │       ├── debug/res/xml/                # Debug-only cleartext exception strictly for 10.0.2.2
    │   │       └── test/java/com/vanigrid/       # VaniGridWearTest.kt (JUnit + MockWebServer)
    │   ├── build.gradle.kts
    │   ├── settings.gradle.kts
    │   ├── gradle.properties
    │   ├── gradlew
    │   ├── gradlew.bat
    │   └── gradle/wrapper/
    │       ├── gradle-wrapper.jar
    │       └── gradle-wrapper.properties
    ├── backend/                                  # Python FastAPI + SQLite backend
    │   ├── app/
    │   │   ├── main.py                           # FastAPI app, lifespan DB init, safe exception handler
    │   │   ├── api/routes.py                     # Health, Assistant, Reminders, Memories routes
    │   │   ├── core/                             # config.py, languages.py (6 Indian languages)
    │   │   ├── database/session.py               # SQLAlchemy 2.0 + SQLite WAL engine
    │   │   ├── models/entities.py                # Reminder, Memory, Conversation ORM models
    │   │   ├── schemas/contracts.py              # Pydantic v2 request/response models
    │   │   └── services/
    │   │       ├── intent/                       # engine.py, datetime_parser.py
    │   │       ├── reminders/service.py
    │   │       └── memories/service.py
    │   ├── tests/test_backend.py                 # Pytest unit, API, and persistence test suite
    │   ├── Dockerfile                            # Multi-stage non-root Python 3.12 container
    │   ├── pytest.ini
    │   └── requirements.txt
    ├── docs/
    │   ├── architecture.md
    │   ├── api.md
    │   └── demo-script.md
    ├── docker-compose.yml                        # vanigrid-api + persistent vanigrid_sqlite_data volume
    ├── .dockerignore
    ├── .env.example
    └── .gitignore
```

---

## 9. Instructions to Build & Run

### Prerequisites
- **Backend:** Docker & Docker Compose (or Python 3.11+ for local non-Docker execution)
- **Smartwatch App:** Android Studio (Ladybug / Meerkat or newer), JDK 17, Android SDK 35, and a **Wear OS 4 or Wear OS 5 Small Round Emulator** image with **Google Play / Speech Services**

### Step 1: Start the Dockerized Backend (No API Keys Needed)

```bash
cd vanigrid-app
# Optional: cp .env.example .env if you want to customize API_PORT or DEFAULT_TIMEZONE
docker compose up --build
```

Verify the backend is healthy:

```bash
curl http://localhost:8000/health
```

Verify SQLite persistence across container restarts:

```bash
curl -X POST http://localhost:8000/api/v1/assistant/process \
  -H "Content-Type: application/json" \
  -d '{"message":"Remind me to call my granddaughter tomorrow morning.","language":"en-IN"}'

docker compose down
docker compose up -d

curl http://localhost:8000/api/v1/reminders
```

#### Alternative: Run Backend Directly Without Docker

```bash
cd vanigrid-app/backend
python3 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
uvicorn app.main:app --host 0.0.0.0 --port 8000
```

### Step 2: Build & Install the Native Wear OS App

```bash
cd vanigrid-app/android
./gradlew assembleDebug
```

Install and launch on your running Wear OS emulator:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.vanigrid.wear/com.vanigrid.MainActivity
```

- **Default Debug Backend URL:** `http://10.0.2.2:8000` (Android Emulator loopback to your host machine's Docker backend).
- **Custom Backend URL Override:**
  ```bash
  ./gradlew assembleDebug -PvanigridApiBaseUrl=https://your-https-backend.example.com
  ```
- **Release APK (HTTPS enforced):**
  ```bash
  ./gradlew assembleRelease -PvanigridApiBaseUrl=https://your-https-backend.example.com
  ```

### Step 3: Enable Host Microphone on the Wear OS Emulator

The Android Emulator disables host microphone passthrough by default:
1. Open the Wear OS Emulator **Extended Controls (`...`)**.
2. Select **Microphone**.
3. Toggle on **"Virtual microphone uses host audio input"**.
4. Open VaniGrid on the watch, tap the large teal microphone button, and approve `RECORD_AUDIO` permission when prompted.

---

## 10. Automated Testing

### Run Backend Tests (Pytest)

```bash
cd vanigrid-app/backend
python3 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
pytest -v
```

Covers: zero-credential `/health`, blank/empty transcript rejection (`422`), 6-language normalization, all 8 intent classifications, `Asia/Kolkata` date/time & ambiguity parsing, Reminder & Memory CRUD, localized Hindi responses, and SQLite persistence across engine restarts.

### Run Native Android Unit Tests (JUnit + MockWebServer)

```bash
cd vanigrid-app/android
./gradlew testDebugUnitTest
```

Covers: 16 kHz mono 16-bit PCM WAV header encoding (`WavEncoder`), OkHttp API client success & error handling (`MockWebServer`), runtime speech availability & unsupported-language handling without silent switching, permission denial, microphone error, speech timeout, empty transcript rejection, reminder creation/retrieval, memory save/search, TTS voice fallback notices, and simulated fixture labeling.

---

## 11. Language Support & Verification Status

VaniGrid includes 6 Indian language configurations across the Watch UI, DataStore preferences, and FastAPI response templates, with runtime availability checks via Android `SpeechRecognizer` and `TextToSpeech`:

| Language | BCP-47 | Watch UI & Preferences | Backend Response Templates | Live Watch Speech Verification |
| --- | --- | --- | --- | --- |
| English (India) | `en-IN` | Implemented | Implemented & unit-tested | Requires local Wear OS emulator/device with Speech Services |
| Hindi | `hi-IN` | Implemented | Implemented & unit-tested | Not yet verified on live hardware/emulator |
| Kannada | `kn-IN` | Implemented | Implemented | Not yet verified on live hardware/emulator |
| Tamil | `ta-IN` | Implemented | Implemented | Not yet verified on live hardware/emulator |
| Telugu | `te-IN` | Implemented | Implemented | Not yet verified on live hardware/emulator |
| Malayalam | `ml-IN` | Implemented | Implemented | Not yet verified on live hardware/emulator |

---

## 12. Privacy, Security & Safety

- **Explicit Microphone Consent:** `RECORD_AUDIO` is requested only with a plain-language rationale; recording starts strictly on user tap and releases immediately on stop, cancel, or `MainActivity.onStop()`. No background wake-word listening exists.
- **No Raw Audio Stored or Uploaded:** In the default Android `SpeechRecognizer` pipeline, only the recognized text transcript is sent to the backend.
- **Zero Embedded Secrets:** Neither the APK nor the backend requires or embeds third-party speech API keys.
- **Transport & Database Security:**
  - Release builds enforce HTTPS-only via `src/main/res/xml/network_security_config.xml`; debug cleartext is restricted solely to `10.0.2.2`.
  - All SQLite queries use SQLAlchemy 2.0 parameterized ORM statements.
  - Docker container runs as a dedicated non-root user (`vanigrid`).
- **Clear Safety Scope:** VaniGrid is an everyday personal companion for reminders and notes. It is **not** a medical device, clinical adherence tool, or emergency dispatch service.

---

## 13. Troubleshooting & Known Limitations

### Troubleshooting
- **"No Android Speech Recognition service is installed"**: Use a Wear OS AVD image that includes **Google Play / Speech Services** rather than a bare AOSP image. On headless emulators without Speech Services, debug builds display clearly labeled simulated `DEV FIXTURES` to test the backend and TTS flow.
- **"Language is unavailable on this watch"**: Install the desired language speech/TTS pack in Wear OS Settings, or tap the explicit `Switch to English (en-IN)` button on the Voice screen.
- **"Cannot reach VaniGrid backend"**: Confirm the backend is running on host port `8000` (`curl http://localhost:8000/health`) and that the emulator uses `10.0.2.2:8000` (never `localhost:8000`).

### Known Limitations
- Live speech recognition accuracy and regional Indian language support depend on the Android Speech Services and TTS voice packs installed on the target Wear OS device/emulator.
- Reminders are stored with IST timestamps and retrievable by voice or on the Reminders screen, but scheduled background Android `AlarmManager` notification triggers are not yet implemented.
- Single local user profile on the SQLite backend (no multi-user authentication layer yet).

---

## 14. Future Roadmap

- **Pluggable Self-Hosted Whisper Provider:** Implement an optional `WhisperTranscriptionProvider` behind `SpeechTranscriptionProvider` using the preserved `WearAudioRecorder` + `WavEncoder` (16 kHz mono 16-bit PCM WAV) for fully offline/self-hosted Indian-language ASR.
- **Proactive Scheduled Notifications:** Schedule Wear OS `AlarmManager` / `NotificationCompat` alerts at each reminder's `scheduled_at` time.
- **Wear OS Tile & Watch Face Complication:** One-tap speak tile and next-reminder watch face complication for even faster access.
- **Expanded Regional Intent Cues:** Native-script date/time and action phrase coverage for Kannada, Tamil, Telugu, and Malayalam utterances.

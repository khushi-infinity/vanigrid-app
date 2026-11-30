# VaniGrid — Voice-First Native Wear OS Companion

**Platform:** Native Android Wear OS (Kotlin + Jetpack Compose for Wear OS Material 3) + Dockerized Python FastAPI Backend  
**Speech-to-Text:** Android Native `SpeechRecognizer` (behind a modular `SpeechTranscriptionProvider` interface) — **zero external API keys required**  
**Voice Output:** Android Native `TextToSpeech` + Wear OS Haptics

VaniGrid is a standalone native smartwatch companion designed for older adults in India (55+). Users raise their wrist, tap one large microphone button, speak naturally, and hear clear spoken confirmation—without typing on tiny screens or configuring external API credentials.

> **Note on existing marketing site:** The public marketing website (`https://vanigrid.netlify.app/` / `khushi-infinity/VaniGrid`) is kept separate. This repository (`vanigrid-app`) contains only the native Wear OS application and Dockerized backend.

---

## Repository Layout

```text
vanigrid-app/
├── android/                  # Native Wear OS Kotlin + Compose Material 3 app
│   ├── app/
│   │   ├── src/main/
│   │   │   ├── java/com/vanigrid/
│   │   │   │   ├── MainActivity.kt
│   │   │   │   ├── speech/   # SpeechTranscriptionProvider + AndroidSpeechRecognitionProvider
│   │   │   │   ├── audio/    # Preserved WearAudioRecorder + WavEncoder (16 kHz mono PCM WAV)
│   │   │   │   ├── ui/       # Home, Voice, Reminders, Memories, Language Settings, ViewModel
│   │   │   │   ├── network/  # OkHttp client (sends recognized transcripts to FastAPI)
│   │   │   │   ├── data/     # DataStore language preferences
│   │   │   │   ├── domain/   # Kotlinx Serialization models
│   │   │   │   └── utils/    # WearSpeechSpeaker (Android TextToSpeech + haptics)
│   │   │   └── AndroidManifest.xml
│   │   ├── src/debug/        # Emulator-only network_security_config (10.0.2.2)
│   │   └── src/test/         # JUnit + MockWebServer + Coroutines unit tests
│   ├── build.gradle.kts
│   ├── settings.gradle.kts
│   └── gradle/wrapper/
├── backend/                  # Python 3.12 + FastAPI + SQLAlchemy + SQLite backend
│   ├── app/
│   │   ├── api/              # /health, /api/v1/assistant/process, reminders & memories CRUD
│   │   ├── core/             # Zero-credential config + 6 Indian language response templates
│   │   ├── database/         # SQLite WAL persistence engine
│   │   ├── models/           # Reminder, Memory, Conversation tables
│   │   ├── schemas/          # Pydantic v2 contracts
│   │   └── services/
│   │       ├── intent/       # Deterministic intent classifier + Asia/Kolkata IST parser
│   │       ├── reminders/    # Reminder CRUD + fuzzy token matching
│   │       └── memories/     # Memory CRUD + keyword search
│   ├── tests/                # Pytest backend test suite
│   ├── Dockerfile            # Multi-stage non-root container
│   └── requirements.txt
├── docs/
│   ├── architecture.md       # System architecture & speech pipeline details
│   ├── api.md                # REST API specification
│   └── demo-script.md        # <= 3-minute demonstration walkthrough
├── docker-compose.yml        # vanigrid-api + persistent SQLite named volume
├── .dockerignore
├── .env.example
└── .gitignore
```

---

## 1. Speech Recognition Architecture (No API Keys Required)

- **Provider:** Android's official `android.speech.SpeechRecognizer` (`AndroidSpeechRecognitionProvider`), abstracted behind `SpeechTranscriptionProvider`.
- **Where audio is captured:** Directly on the Wear OS watch microphone by `SpeechRecognizer` in a single coherent audio pipeline (avoiding dual-recording mic contention). Only the recognized text transcript is sent to the FastAPI backend via `POST /api/v1/assistant/process`.
- **On-device vs. external processing:** At runtime, VaniGrid checks `SpeechRecognizer.isRecognitionAvailable(context)`, `SpeechRecognizer.isOnDeviceRecognitionAvailable(context)` (API 31+), and `checkRecognitionSupport(...)` (API 33+). When on-device language packs are installed on the watch, recognition runs on-device; otherwise Android's configured system speech service (such as Google Speech Services) handles recognition.
- **Preserved raw audio utilities:** `WearAudioRecorder.kt` and `WavEncoder.kt` (16 kHz, mono, 16-bit PCM WAV) remain intact and unit-tested in `android/.../audio/` so an alternative audio-upload provider (such as a self-hosted Whisper server) can implement `SpeechTranscriptionProvider` in the future without rewriting the watch app.
- **When recognition or a language is unavailable:** VaniGrid detects unavailability at runtime, displays a clear notice on the watch, and **never silently switches languages**. For an unsupported language, the Voice screen presents an explicit user-controlled `Switch to English (en-IN)` button. On headless emulators lacking Speech Services, debug builds expose clearly labeled `DEV FIXTURES (SIMULATED — NOT LIVE SPEECH)` buttons for testing intent, persistence, and TTS flows.

### Configured Languages & Verification Status

| Language | BCP-47 | Backend Templates | Watch Selection & Runtime Check | Live Watch Speech Verification |
| --- | --- | --- | --- | --- |
| English (India) | `en-IN` | Implemented & tested | Implemented | Requires Wear OS emulator/device with Speech Services |
| Hindi | `hi-IN` | Implemented & tested | Implemented | Not yet verified on live hardware/emulator |
| Kannada | `kn-IN` | Implemented | Implemented | Not yet verified on live hardware/emulator |
| Tamil | `ta-IN` | Implemented | Implemented | Not yet verified on live hardware/emulator |
| Telugu | `te-IN` | Implemented | Implemented | Not yet verified on live hardware/emulator |
| Malayalam | `ml-IN` | Implemented | Implemented | Not yet verified on live hardware/emulator |

---

## 2. Quick Start: Dockerized Backend (Zero Credentials)

No `.env` secrets or third-party API keys are required.

```bash
cd vanigrid-app
docker compose up --build
```

Verify health:

```bash
curl http://localhost:8000/health
```

Verify SQLite persistence across container restarts:

```bash
# Save a reminder
curl -X POST http://localhost:8000/api/v1/assistant/process \
  -H "Content-Type: application/json" \
  -d '{"message":"Remind me to call my granddaughter tomorrow morning.","language":"en-IN"}'

# Recreate the container
docker compose down
docker compose up -d

# Confirm the reminder survived restart
curl http://localhost:8000/api/v1/reminders
```

---

## 3. Build & Run Native Wear OS App (Android Studio / Emulator)

### Prerequisites

- Android Studio Ladybug / Meerkat or newer (JDK 17)
- Android SDK 35
- **Wear OS 4 / Wear OS 5 Small Round Emulator image with Google Play** (recommended so Android's Speech Services and TextToSpeech voices are available)

### Build & Install Debug APK

```bash
cd vanigrid-app/android
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.vanigrid.wear/com.vanigrid.MainActivity
```

By default, debug builds connect to the host machine's Dockerized backend at **`http://10.0.2.2:8000`**. To override the backend URL:

```bash
./gradlew assembleDebug -PvanigridApiBaseUrl=https://your-https-backend.example.com
```

> Release builds (`./gradlew assembleRelease`) strictly enforce HTTPS via `network_security_config.xml`.

### Enable Host Microphone on the Wear OS Emulator

The Android Emulator disables host microphone input by default:
1. Open Wear OS Emulator **Extended Controls (`...`)**.
2. Go to **Microphone**.
3. Enable **"Virtual microphone uses host audio input"**.
4. In VaniGrid on the watch, tap the large microphone button and grant `RECORD_AUDIO` permission when prompted.

### Troubleshooting

- **"No Android Speech Recognition service is installed"**: Create a Wear OS AVD image that includes **Google Play / Speech Services** (AOSP-only Wear images often omit `RecognitionService`). On emulators without Speech Services, debug builds display clearly labeled simulated `DEV FIXTURES` to verify the backend and TTS flow.
- **"Language is unavailable on this watch"**: Install the desired language voice pack in Wear OS Settings -> System -> Speech / Text-to-speech, or tap the explicit `Switch to English (en-IN)` button on the Voice screen.
- **"Cannot reach VaniGrid backend"**: Confirm `docker compose up` is running on port `8000` on your host machine and `curl http://localhost:8000/health` returns `200 OK`.

---

## 4. Running Automated Tests

### Backend Tests (Pytest)

```bash
cd vanigrid-app/backend
python3 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
pytest -v
```

### Native Android Unit Tests

```bash
cd vanigrid-app/android
./gradlew testDebugUnitTest
```

---

## 5. Privacy & Safety Commitments

- Explicit runtime `RECORD_AUDIO` permission with plain-language rationale before capturing audio.
- User-initiated recording only (no wake-word or background listening); clear red `Listening` indicator and immediate `Stop` / `Cancel` controls.
- Only recognized text transcripts are sent to the VaniGrid backend; raw audio is never uploaded or persisted on the backend.
- Users can mark complete or delete any reminder or personal memory directly from the watch.
- VaniGrid is an everyday companion and **not** a medical device or emergency dispatch service.

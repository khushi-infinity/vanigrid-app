# VaniGrid Demo Script (<= 3 Minutes)

## Setup Before Recording (Zero External API Keys)
1. Start the Dockerized backend: `cd vanigrid-app && docker compose up --build`.
2. Confirm `curl http://localhost:8000/health` reports `"status": "ok"` and `"requires_backend_credentials": false`.
3. Launch a Wear OS Small Round Emulator image (with Google Play / Speech Services) and enable **Extended Controls -> Microphone -> Virtual microphone uses host audio input**.
4. Build and install `app-debug.apk` on the emulator.

## Demo Walkthrough (2:45 Target)

- **0:00–0:25 — Problem & Wrist-First Design:** Show the round Wear OS Home screen. Highlight large accessible typography, high-contrast OLED layout, single primary circular microphone button, and zero cluttered menus.
- **0:25–1:05 — Core Voice-to-Action Journey (Android SpeechRecognizer -> FastAPI -> TTS):**
  1. Tap the large microphone button on the watch and grant `RECORD_AUDIO` permission.
  2. Speak clearly: *"Remind me to call my granddaughter tomorrow morning."*
  3. Watch displays live partial transcript via Android `SpeechRecognizer`, sends the final transcript to FastAPI, extracts IST schedule (`Asia/Kolkata`), persists to SQLite, displays confirmation, vibrates, and speaks the confirmation aloud via Android `TextToSpeech`.
- **1:05–1:35 — Voice Retrieval:**
  1. Tap the microphone again and ask: *"What do I need to do tomorrow?"*
  2. VaniGrid retrieves the persisted reminder from SQLite and speaks it aloud.
- **1:35–2:05 — Personal Memory & Language Controls:**
  1. Speak: *"Remember that I promised Ravi I would visit him on Sunday."* -> Saved to Memories.
  2. Ask: *"What did I promise Ravi?"* -> Retrieved and spoken.
  3. Open Language Settings, show the 6 Indian language options, runtime locale support notice, and speech privacy disclosure.
- **2:05–2:35 — Reminders Management & Docker Persistence:**
  1. Open Reminders screen, tap the large green checkmark to mark a reminder complete.
  2. Run `docker compose down && docker compose up -d` and refresh the watch to demonstrate SQLite volume persistence.
- **2:35–2:45 — Closing:** Summarize VaniGrid's zero-credential architecture: native Wear OS Kotlin app, modular `SpeechTranscriptionProvider` powered by Android `SpeechRecognizer`, deterministic IST intent engine, and reproducible Dockerized FastAPI backend.

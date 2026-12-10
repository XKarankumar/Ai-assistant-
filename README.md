# AITrendPilot — Production Android AI Assistant

**AITrendPilot** is an Obsidian & Crimson OnePlus-styled Android AI Command Suite built in Kotlin, Jetpack Compose, Material 3, MVVM + Clean Architecture.

## Architecture Overview

- **Android App (`app/`)**:
  - **Authentication**: Google Sign-In via Jetpack Credential Manager + Firebase Auth (`GetSignInWithGoogleOption`).
  - **Cloud Persistence**: Firebase Firestore with strict per-user zero-trust security rules (`firestore.rules`) covering all user-scoped collections and an immutable audit log.
  - **AI Engine**: Firebase AI Logic (`gemini-4-hydrogen` + `gemini-3.5-flash-lite` automatic failover + `gemini-nano-banana-2.1` storyboard frame generation) protected by Firebase App Check.
  - **AI Teams**:
    1. **Personal Assistant**: Hindi (`hi-IN`) & English (`en-IN`) voice (`SpeechRecognizer` + `TextToSpeech`) and streaming text conversation.
    2. **AI Video Team**: 9:16 Instagram Reels pipeline (7s, 15s, 30s, 60s; 1080p & provider-gated 4K; Review Mode & Full Auto; Batch 1–5; Gemini script/scene/audio breakdown + HTTPS render backend dispatch).
    3. **Instagram Team**: Trending hooks, scripts, captions, hashtags, Content Calendar, and Official Meta Graph API connection/publishing/analytics.
    4. **Research Team**: Structured executive summaries, findings, action plans, and source citations.
    5. **Finance Team**: Separate Personal & Business accounts, Income/Expense ledger, P&L calculation, mandatory user approval before recording any transaction, AI ledger insights, and native CSV & PDF export.
    6. **Automation Team**: Low-battery `AlarmManager` job scheduling + notifications (`POST_NOTIFICATIONS`) + AI natural-language scheduler.
  - **Security & Privacy**: Zero hardcoded API keys, HTTPS-only backend client, immutable Audit Log, Full JSON Data Export, and Account Deletion.

- **PostgreSQL HTTPS Backend (`backend/`)**:
  - Express + TypeScript + PostgreSQL (`schema.sql`) + Firebase ID token verification + AES-256-GCM secret encryption + Video Provider proxy + Official Meta Graph API OAuth routes.

## Setup Instructions

### 1. Android App
1. Open the project in Android Studio (or build via CLI).
2. Firebase AI Logic, App Check, Firestore, and Google Sign-In are pre-wired in `app/google-services.json` and `app/src/main/res/values/firebase_applet_config.xml`.
3. Build & test:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ./gradlew :app:assembleDebug
   ```

### 2. PostgreSQL HTTPS Backend (for MP4 Video Rendering & Official Instagram Graph API)
1. Provision a PostgreSQL 15+ database and apply `backend/schema.sql`:
   ```bash
   psql "$DATABASE_URL" -f backend/schema.sql
   ```
2. Copy `backend/.env.example` to `backend/.env` and set server-side secrets (`DATABASE_URL`, `SECRETS_ENCRYPTION_KEY`, `VIDEO_PROVIDER_API_URL`, `VIDEO_PROVIDER_API_KEY`, `META_APP_ID`, `META_APP_SECRET`).
3. Deploy `backend/Dockerfile` behind TLS/HTTPS (e.g., Cloud Run / Fly.io / Nginx TLS).
4. In the AITrendPilot Android app, open **Security** -> **PostgreSQL & Render HTTPS Backend** and save your `https://...` URL.

### 3. GitHub Actions CI & APK Download
Push to `main` or `master` (or trigger manually via **Actions -> AITrendPilot Android CI -> Run workflow**) to execute `.github/workflows/android-ci.yml`:
1. Sets up JDK 17, Android SDK, and Gradle 9.3.1 (auto-generating the Gradle wrapper if missing and restoring `debug.keystore` from `debug.keystore.base64`).
2. Validates Gradle configuration, runs `:app:testDebugUnitTest`, and compiles `:app:assembleDebug`.
3. Uploads `AITrendPilot-debug-apk` (`app/build/outputs/apk/debug/app-debug.apk`) as a downloadable artifact.

**APK डाउनलोड और इंस्टॉल करने के निर्देश (Hindi):**
1. GitHub पर अपने repository के **Actions** टैब में जाएँ और सबसे ऊपर वाले हरे (Successful) **AITrendPilot Android CI** रन पर क्लिक करें।
2. नीचे **Artifacts** सेक्शन से **AITrendPilot-debug-apk** डाउनलोड करें और ZIP को अनज़िप करके `app-debug.apk` निकालें।
3. अपने Android फोन (जैसे vivo X300) पर `app-debug.apk` पर टैप करें, यदि अनुमति माँगी जाए तो **Install unknown apps** को अनुमति दें और **Install** दबाएँ।

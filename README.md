# Aftab | آفتاب

A local-first Android health and fitness companion MVP with Persian/English UI, RTL/LTR switching, manual logging, a review-before-save summary importer, Health Connect reads, and an optional OpenAI Responses API proxy.

## What works in this MVP

- Android app in Kotlin and Jetpack Compose (min Android 9 / API 28).
- Persian and English labels with right-to-left and left-to-right layout.
- Local SQLite storage for manual entries and imported notes. No cloud account is required.
- Health Connect permission flow and reads for steps, heart rate, sleep sessions, and weight. Missing permissions/data display as unavailable; the app does not invent wearable readings.
- Xiaomi band onboarding guidance: pair the band in Mi Fitness, enable its Health Connect sync if the model/app version offers it, then grant this app only the Health Connect data types you choose. This is device-agnostic and does not claim direct Bluetooth pairing.
- Chat summary paste/import with extracted values shown for review before the user confirms saving.
- AI coach connected to an optional backend proxy. The OpenAI key is only read by the backend process and is never part of the Android build.
- GitHub Actions assembles a debug APK and publishes it as a workflow artifact.

Cloud sync, background wearable refresh, nutrition database, notifications/reminders, and production-grade account management are not enabled in this MVP. The screens avoid presenting sample data as live measurements.

## Build the Android app

Requirements: Android SDK platform 36, JDK 17, and Gradle 8.11.1 (Android Gradle Plugin 8.9.1).

```bash
gradle --no-daemon assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

This repository intentionally uses the Gradle executable from the environment instead of committing a wrapper JAR. GitHub Actions installs Gradle and the Android SDK, builds the debug APK on pushes, pull requests, or manual dispatch, and uploads it as `aftab-debug-apk`.

## Connect a Xiaomi band

1. Pair the band with Xiaomi's Mi Fitness app and sync it there.
2. In Mi Fitness, check whether Health Connect sharing is available and enable the desired categories.
3. In Aftab, choose **Connect health data** and grant only the read permissions you want.
4. Open the dashboard again to read the currently shared Health Connect records.

Availability depends on the specific band, Mi Fitness release, Android version, Health Connect provider, and granted permissions. Aftab does not access Mi Fitness directly and does not guarantee that each record type is exported.

## AI proxy

Deploy `backend/` on a trusted HTTPS host with Node.js 20+. Configure server environment variables from `backend/.env.example`; keep `OPENAI_API_KEY` and `APP_TOKEN` in the deployment's secret manager. The app keeps the access token in memory for the current run; the URL is stored locally. Do not put an OpenAI key in the Android project, APK, or public repository. This scaffold is not a full identity/rate-limit layer; add user authentication, rate limiting, monitoring, and an appropriate privacy notice before public deployment. A shared static app token is unsuitable as the only protection for a public multi-user service.

```bash
cd backend
npm start
```

The `/health` endpoint provides a basic readiness check; `POST /api/coach` accepts `{ "prompt": "..." }`.

## Local checks

```bash
gradle testDebugUnitTest
gradle assembleDebug
```

The unit test covers the summary parser. Review Health Connect permissions and the app's privacy disclosures before any public Play Store release.

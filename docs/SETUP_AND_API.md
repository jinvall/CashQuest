# CashQuest Radar — Setup, Build & Deployment Guide

CashQuest Radar is a standalone, offline-capable Android intelligence terminal built with Kotlin, Jetpack Compose (Material 3), Room, WorkManager, OkHttp/Retrofit, Moshi, and Jsoup, plus an optional Python FastAPI + PostgreSQL backend crawler.

## Quick Start (Android)
1. Open the project in Android Studio (AGP 9.1+, JDK 17/21, Kotlin 2.4+).
2. Run **Sync Project with Gradle Files**.
3. Build a debug APK:
   ```bash
   ./gradlew :app:assembleDebug
   ```
   Output: `app/build/outputs/apk/debug/app-debug.apk`
4. Run all local JVM & Robolectric unit tests:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
5. Release build configuration:
   Set `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` environment variables before running `./gradlew :app:assembleRelease`.

## Optional Backend Setup (FastAPI + PostgreSQL)
```bash
cd backend
python3 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
export DATABASE_URL="postgresql://user:password@localhost:5432/cashquest_radar"
uvicorn main:app --host 0.0.0.0 --port 8000
```
Deploy behind an HTTPS reverse proxy (e.g., Caddy, Nginx, or Cloud Run) and enter your HTTPS endpoint in **Settings → Optional FastAPI Backend Sync**.

## API Endpoints
- `GET /api/v1/health` — Server and database readiness probe.
- `GET /api/v1/sync?since=<epoch_ms>` — Incremental delta sync of platforms and payout evidence.
- `POST /api/v1/discovery/run` — Trigger a robots.txt-compliant public HTTPS discovery batch.

## Security & Compliance Guarantees
- Strict HTTPS-only networking (`usesCleartextTraffic="false"`) and SSRF blocking on private/loopback IP literals.
- Respects `robots.txt`; never bypasses CAPTCHAs, paywalls, authentication, or geolocation controls.
- Sensitive personal redemption tracker notes are encrypted locally with hardware-backed Android Keystore **AES-256-GCM**.
- Zero bank passwords collected; zero automated deposits, bets, account creation, or redemptions.
- Zero fabricated platforms or placeholder payout statistics preloaded in production.

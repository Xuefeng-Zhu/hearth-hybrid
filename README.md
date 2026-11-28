# Hearth Hybrid

**A private household helper that decides, in front of you, where each thought runs.**

Hearth Hybrid ("Ember") helps a busy parent with household notes, reminders and planning. Every request is classified **on the device** first. Private, simple things never leave the device. Heavy planning goes to cloud Gemini. Complex requests that contain private details are **redacted on the device**, sent to the cloud with placeholders, and the real details are put back in on the device. Every reply carries a route badge so you can see what happened:

| Badge | Meaning |
| --- | --- |
| **On device** | Ran on the on-device model (Gemini Nano in Chrome/Android, Apple Foundation Models on iOS) |
| **Cloud** | Ran on cloud Gemini |
| **Redacted → Cloud** | Names, health terms, money, addresses, phones and emails were swapped for placeholders on the device before the cloud call, then restored locally |
| **Offline fallback** | No network; answered on the device |

Tap **Why?** on any reply to see the classifier signals, the routing rule that fired, where it ran, and (for redacted replies) the exact prompt that left the device.

Memory notes marked **private** stay on the device and are never synced (Android: AndroidKeyStore AES-256-GCM; iOS: complete file protection; web: browser localStorage). The backend rejects any note marked private with `400`.

All AI inference goes through **Firebase AI Logic** hybrid inference on three clients:

- **Chrome web** (desktop Chrome built-in AI) — Firebase JS SDK `firebase/ai`
- **Android** (Gemini Nano via AICore) — `firebase-ai` + `firebase-ai-ondevice`, Kotlin + Jetpack Compose
- **iOS** (Apple Foundation Models / Apple Intelligence) — `FirebaseAILogic`, SwiftUI

All three share one small **stdlib-Python "Sprite" backend** for non-private memory sync, reminders, timeline/undo and anonymous routing stats. **The backend makes no LLM calls at all** — a unit test fails the build if any model SDK or model endpoint appears in `server/`.

Built for **#BuildHybridAI 2026**.

---

## Architecture

```text
 ┌──────────── Client (Chrome / Android / iOS) ─────────────────────────────┐
 │                                                                           │
 │  user message ──► classifier (ONLY_ON_DEVICE)                             │
 │                     │  {sensitive, complexity, needs_world_knowledge}     │
 │                     │  (if on-device model unavailable → local regex/     │
 │                     │   keyword classifier; never a cloud call)           │
 │                     ▼                                                     │
 │               shared router (shared/routing-policy.json, first match wins)│
 │        ┌──────────┬──────────────┬──────────────────────┬──────────┐      │
 │        ▼          ▼              ▼                      ▼          │      │
 │     local       hybrid         cloud          redact_then_cloud    │      │
 │  ONLY_ON_     PREFER_ON_     PREFER_IN_     redact on device ──►   │      │
 │   DEVICE        DEVICE         CLOUD        cloud ──► re-insert    │      │
 │        └──────────┴──────────────┴──────────────────────┘          │      │
 │                     ▼                                                     │
 │      reply + route badge (from the side that actually ran)                │
 │                                                                           │
 │  Private memory notes: stored on the device only, never synced           │
 └───────────────────────────────┬───────────────────────────────────────────┘
                                 │ HTTPS, bearer device token (+ App Check header)
                                 ▼
 ┌──────────── Sprite backend (server/, Python 3.12 stdlib + SQLite) ───────┐
 │  /v1/devices  /v1/memory (non-private only; private → 400)               │
 │  /v1/reminders + scheduler  /v1/timeline + undo  /v1/route-log (stats)   │
 │  NO model calls (enforced by tests/test_no_model_calls.py)               │
 └──────────────────────────────────────────────────────────────────────────┘
```

### Model instances (same four roles on every client)

| Role | Firebase AI Logic inference mode | Used for |
| --- | --- | --- |
| `classifier` | `ONLY_ON_DEVICE` | JSON classification `{sensitive, complexity: low\|high, needs_world_knowledge}` |
| `local` | `ONLY_ON_DEVICE` | Private, offline, or "Keep on device" requests; also the redaction step |
| `hybrid` | `PREFER_ON_DEVICE` | Simple, non-private requests |
| `cloud` | `PREFER_IN_CLOUD` | Complex or world-knowledge requests, and the redacted cloud call |

On iOS the modes map to `ai.generativeModelSession(model:)` with the system model alone (only on device), `.hybridModel(primary: system, secondary: gemini)` (prefer on device), or the reverse order (prefer cloud).

### Routing rules (`shared/routing-policy.json`, first match wins)

1. **Keep on device** toggle is on → `local`, badge *On device*.
2. Offline → `local`, badge *Offline fallback*.
3. `sensitive` and `complexity = low` → `local`, badge *On device*.
4. `sensitive` and `complexity = high` → **redact on device → `cloud` → re-insert on device**, badge *Redacted → Cloud*.
5. `complexity = low` and no world knowledge needed → `hybrid`, badge *On device*.
6. Everything else → `cloud`, badge *Cloud*.

The badge reports the side that **actually** ran (read from the SDK response's inference source where the SDK exposes it), not just the side the router intended.

### Redaction

`shared/redaction.md` specifies a deterministic on-device redactor (email, phone, street address, money, a household health lexicon, person names) with stable per-category placeholders such as `[PERSON_1]`, `[HEALTH_1]`, `[MONEY_1]`. The placeholder → original map lives only in memory on the device and is never sent to the cloud or the Sprite. After the cloud reply arrives, placeholders are replaced with the originals locally.

Example: *"Plan a week of school lunches for Liam Chen, who has a peanut allergy and asthma, with a $60 budget"* leaves the device as *"Plan a week of school lunches for [PERSON_1], who has a [HEALTH_1] and [HEALTH_2], with a [MONEY_1] budget"*.

### One spec, three implementations

`shared/` holds the single source of truth, and every client runs the same vectors in its own unit tests:

| File | Purpose |
| --- | --- |
| `shared/routing-policy.json` | Routing rules, routes, badges |
| `shared/router-test-vectors.json` | 22 router cases |
| `shared/redaction.md` + `shared/redaction-test-vectors.json` | Redaction spec + 8 cases |
| `shared/reference_router.py` | Reference implementation (Python) |
| `shared/api.openapi.yaml` | Sprite backend API |

## Repo layout

```text
shared/   routing policy, test vectors, redaction spec, OpenAPI schema, reference router
server/   Sprite backend (Python 3.12 stdlib + SQLite) and unittest suite
web/      Chrome web client: vanilla JS (ES modules) + Vite, installable PWA
android/  Kotlin + Jetpack Compose app
ios/      SwiftUI app (XcodeGen project) + HearthCore Swift package (router, redaction)
docs/     plan, demo script, Devpost draft
```

Where Firebase AI Logic is imported and called at runtime:

- Web: `web/src/firebase.js` (`getAI`, `getGenerativeModel` with `InferenceMode`), `web/src/assistant.js` (`generateContent`)
- Android: `android/app/src/main/java/com/frankzhu/hearthhybrid/ai/HybridAi.kt` (`Firebase.ai(...).generativeModel(..., onDeviceConfig = OnDeviceConfig(mode = InferenceMode.X))`)
- iOS: `ios/HearthHybrid/AI/HybridAI.swift` (`FirebaseAI.firebaseAI(backend: .googleAI())`, `generativeModelSession`)

The cloud model name is one config value per client (default `gemini-3.8-flash`): `VITE_CLOUD_MODEL` (web), `CLOUD_MODEL_NAME` (Android `local.properties`), `CLOUD_MODEL` (iOS `Info.plist`).

---

## Firebase setup (all clients)

1. Create a Firebase project and enable **Firebase AI Logic** with the **Gemini Developer API** backend.
2. Register the apps you want to run: a Web app, an Android app with package `com.frankzhu.hearthhybrid`, an iOS app with bundle ID `com.frankzhu.hearthhybrid`.
3. Enable **App Check** for each app (see below).
4. Download the config for each platform and put it where that platform's section says. **These files are gitignored — never commit them.**

### App Check (debug token)

App Check is initialized before any AI call on every client. For local development each client uses the App Check **debug provider**:

| Client | Debug provider | Where the debug token appears |
| --- | --- | --- |
| Web | `self.FIREBASE_APPCHECK_DEBUG_TOKEN` set in dev mode before `initializeAppCheck()` (`web/src/firebase.js`) | Chrome DevTools console |
| Android | `DebugAppCheckProviderFactory` in the `debug` source set (`app/src/debug/.../AppCheckInstaller.kt`) | Logcat, filter `DebugAppCheckProvider` |
| iOS | `AppCheckDebugProviderFactory` in `DEBUG` builds (`HearthHybridApp.swift`) | Xcode debug console |

Copy the printed token and add it in **Firebase Console → App Check → Apps → (your app) → Manage debug tokens**. Release builds use reCAPTCHA Enterprise (web), Play Integrity (Android) and App Attest (iOS). Never commit a debug token.

---

## Run it

### Sprite backend (`server/`)

Requires Python 3.12 (stdlib only, nothing to install).

```bash
cd server
python3 -m hearth_server --port 8080 --db /tmp/hearth.db
curl http://localhost:8080/healthz
```

Flags/env vars (`--host`/`HEARTH_HOST`, `--port`/`PORT`, `--db`/`HEARTH_DB_PATH`, `--poll-interval`/`HEARTH_POLL_INTERVAL`) are listed in `server/README.md`.

### Chrome web (`web/`)

Requires Node.js ≥ 20 and desktop Chrome ≥ 139 for on-device inference.

1. In `chrome://flags`, enable **"Gemma 4 for Built-in AI"** and relaunch Chrome. The status chip in the app's top bar shows whether the on-device model is ready.
2. Configure and run:

   ```bash
   cd web
   npm i
   cp .env.example .env        # fill in your Firebase web config; .env is gitignored
   npm run dev
   ```

3. Open the URL Vite prints, copy the App Check debug token from the DevTools console and register it (see App Check above).

`VITE_SPRITE_URL` (default `http://localhost:8080`) points the app at the backend. `npm run build` produces the PWA bundle in `web/dist/`; `npm run preview` serves it.

### Android (`android/`)

1. Open `android/` in **Android Studio** (JDK 17+). It bootstraps Gradle from `gradle/wrapper/gradle-wrapper.properties` (no wrapper jar is committed; run `gradle wrapper` in `android/` if you want `./gradlew` on the command line).
2. Download `google-services.json` for the Android app from the Firebase Console and place it at `android/app/google-services.json` (gitignored).
3. Optional: set `SPRITE_URL=...` (and `CLOUD_MODEL_NAME=...`) in `android/local.properties`. The default `http://10.0.2.2:8080` only reaches your computer from the emulator; a physical device needs your machine's LAN IP or a deployed backend URL.
4. Run on a **Gemini Nano-capable device** (e.g. a Pixel 9 / Pixel 10-class phone). **The Android emulator cannot run Gemini Nano**; on it, only the cloud and redacted-cloud paths can work. The chat screen's **Nano** chip shows *Ready*, *Downloadable* (tap **Download**) or *Unavailable*.
5. Register the App Check debug token from Logcat.

Preview SDK symbols that may need adjusting against the resolved AARs are marked `// VERIFY` in `HybridAi.kt`. More detail: `android/README.md`.

### iOS (`ios/`)

```bash
brew install xcodegen
cd ios
xcodegen
open HearthHybrid.xcodeproj
```

1. Download `GoogleService-Info.plist` for the iOS app and place it at `ios/HearthHybrid/GoogleService-Info.plist` (gitignored), then re-run `xcodegen`.
2. Set `SPRITE_URL` in `ios/HearthHybrid/Info.plist` to your machine's LAN IP or deployed backend URL.
3. Pick your signing team, and run on an **iOS 26 device with Apple Intelligence turned on** (iPhone 15 Pro or later; Settings → Apple Intelligence & Siri).
4. Register the App Check debug token from the Xcode console.

Uncertain SDK symbols are marked `// VERIFY` in `HybridAI.swift`. More detail: `ios/README.md`.

---

## Tests

```bash
# Backend: API end-to-end, router vectors, and the no-model-calls guard (6 tests)
cd server && python3 -m unittest discover -s tests -v

# Web: 22 router vectors + 8 redaction vectors (35 tests)
cd web && npm test

# Android: JVM unit tests over the shared vectors
cd android && ./gradlew testDebugUnitTest

# iOS: HearthCore package tests over the shared vectors (on a Mac)
cd ios && swift test
```

If `shared/*.json` changes, run `android/scripts/sync-shared-vectors.sh` and `ios/scripts/sync-shared-vectors.sh` to refresh the test resource copies.

## Status and what is still to be verified

This README describes what the code does; it does not claim more than has been checked.

| Area | Status |
| --- | --- |
| Backend | Unit and end-to-end tests pass locally. **Not yet deployed** to a Sprite. |
| Web | Unit tests pass and the Vite production build succeeds. **Live Firebase AI Logic calls and Chrome on-device inference are to be verified** on a machine with Chrome built-in AI (a CPU-only Linux VM reported the Prompt API as unavailable). |
| Android | `assembleDebug` and the JVM unit tests pass on a Linux build VM. **Not yet run on a device**; on-device (Nano) inference is to be verified on a Nano-capable phone. |
| iOS | Written but **not yet compiled**; to be built with Xcode and verified on an Apple Intelligence iPhone. |
| App Check on the backend | Clients send the `X-Firebase-AppCheck` header; server-side verification is a TODO hook in `server/hearth_server/auth.py` (backend currently authenticates with a per-device bearer token). |
| Push notifications | The reminder scheduler runs and is tested with a fake pusher. Real FCM delivery (`FcmV1Pusher`) is a stub, and the clients do not register push tokens yet. |

## Existing code disclosure

Hearth Hybrid is derived from Frank Zhu's earlier **Hearth** project, a household assistant built for a different hackathon. The concept (Ember, a household helper for a busy parent) and the backend ideas (memory, reminders, scheduler, checkpoint/undo) come from Hearth. This repository was started on 2026-11-27 and was significantly rebuilt after 2026-11-11 for #BuildHybridAI: the hybrid on-device/cloud router, on-device redaction, the shared spec and test vectors, the Firebase AI Logic integration, the stdlib Sprite backend, and the Chrome, Android and iOS clients are all new in this repo. The original Hearth repository is not modified.

## License

[Apache License 2.0](LICENSE).

# Hearth Hybrid

Hearth Hybrid is a personal AI assistant that helps you organize your day. Save a private note, set an appointment reminder or ask Ember for a weekend itinerary.

Ember checks each chat request on the device before deciding where to answer it. Simple private requests stay local when an on-device model is ready. More involved requests can use cloud Gemini, with supported sensitive details replaced locally before the request leaves the device. Open **Why?** on a reply to see the matched rule, reported inference side and any redacted prompt body.

Built for **#BuildHybridAI 2026** with Firebase AI Logic and Firebase App Check on Chrome, Android and iOS.

## Architecture

```mermaid
flowchart LR
    U["Prompt in Chrome, Android or iOS"] --> C["Firebase AI Logic classifier<br/>ONLY_ON_DEVICE"]
    C --> R["Shared first-match router<br/>Local regex fallback if the classifier fails"]
    R --> L["Firebase AI Logic local<br/>ONLY_ON_DEVICE"]
    R --> H["Firebase AI Logic hybrid<br/>PREFER_ON_DEVICE"]
    R --> G["Firebase AI Logic cloud<br/>PREFER_IN_CLOUD"]
    R --> D["Deterministic redaction on device"] --> G
    L --> B["Reply, route badge and Why?"]
    H --> B
    G --> B
    G -->|"Redacted route"| P["Restore returned placeholders on device"] --> B
    U -->|"Non-private notes, reminders and timeline"| S["Sprite API<br/>Python stdlib and SQLite<br/>No model calls"]
    B -->|"Route counts, estimated tokens and latency"| S
```

All model inference goes through Firebase AI Logic. Chrome uses the built-in Prompt API, Android uses Gemini Nano via AICore, and iOS uses Apple Foundation Models. The iOS client uses the system model alone for its classifier and local roles. For hybrid and cloud roles it builds Firebase AI Logic sessions with the models in the appropriate primary and secondary order. Cloud inference defaults to `gemini-3.8-flash` through Firebase AI Logic's Gemini Developer API backend.

The [shared routing policy](shared/routing-policy.json) uses the first matching rule.

| Priority | Request | Route |
| --- | --- | --- |
| 1 | **Keep on device** is enabled | Local only |
| 2 | Offline | Local only, with the **Offline fallback** badge |
| 3 | On-device model unavailable and request is sensitive | Redact on device, prefer cloud, then restore locally |
| 4 | On-device model unavailable | Prefer cloud |
| 5 | Sensitive and low complexity | Local only |
| 6 | Sensitive and high complexity | Redact on device, prefer cloud, then restore locally |
| 7 | Low complexity with no world knowledge needed | Prefer on device |
| 8 | Remaining requests | Prefer cloud |

The classifier uses a local keyword and regex fallback when on-device model classification fails. A separate deterministic access-code check also preserves the sensitive flag for supported labeled numeric codes. The redactor matches supported forms of names, contact details, street addresses, money amounts, health terms and labeled numeric access codes. Its placeholder map remains on the device. Restoration requires the response to repeat the placeholder. The route badge uses Firebase AI Logic response metadata to identify the model that answered. [Redaction rules and examples](shared/redaction.md)

Runtime entry points are [web/src/firebase.js](web/src/firebase.js) and [web/src/assistant.js](web/src/assistant.js), [Android HybridAi.kt](android/app/src/main/java/com/frankzhu/hearthhybrid/ai/HybridAi.kt), and [iOS HybridAI.swift](ios/HearthHybrid/AI/HybridAI.swift). [Shared test vectors](shared/) exercise the routing and redaction rules. The [Sprite API contract](shared/api.openapi.yaml) covers sync, reminders, timeline and routing stats.

## Run locally

### Firebase and App Check

1. In your Firebase project, set up **AI Logic** with **Gemini Developer API**. Register a web app and the native apps you plan to run. Both native apps use the identifier `com.frankzhu.hearthhybrid`.
2. Add the platform config as described below. For debug runs, register your own generated debug token in **Firebase Console → App Check → Apps → Manage debug tokens** for the matching app.
3. Keep local config files, debug tokens, API keys and signing material out of Git and recordings. Configure reCAPTCHA Enterprise for a production web build, Play Integrity for Android release builds and App Attest for iOS release builds. Keep debug tokens out of distributed builds.

[Firebase AI Logic setup](https://firebase.google.com/docs/ai-logic/get-started)

### Chrome desktop

Requires Node 20.19+ on the 20.x line or Node 22.12+, and a compatible desktop Chrome. Turn on **On-device AI** in **Chrome Settings → AI Innovations**. For Gemma 4, enable **Gemma 4 for Built-in AI** at `chrome://flags/#gemma4-for-built-in-ai` if available, then relaunch Chrome. If Hearth shows **Downloadable**, turn on **Keep on device**, send a short test prompt, and leave Chrome open while the model downloads. [Chrome Prompt API and hardware requirements](https://developer.chrome.com/docs/ai/prompt-api)

```bash
cd web
npm ci
cp .env.example .env.local
```

Fill in the Firebase web app settings in `.env.local` and leave `VITE_APPCHECK_DEBUG_TOKEN` blank for local development. Run `npm run dev`, open the Vite URL in Chrome and register the generated App Check debug token from the browser console. Retry the cloud request after registration. `npm run build` produces the PWA in `web/dist/`.

### Android

1. Use Android Studio with JDK 17, Gradle 8.13 and Android SDK 36. Place the matching Firebase `google-services.json` at `android/app/google-services.json`. The repository includes the wrapper properties. [Gradle setup](android/README.md)
2. Run the `app` debug configuration on a physical AICore-capable phone for on-device inference. Check the **Nano** status chip and download the model if prompted.
3. Register the App Check debug token from Logcat, using the `DebugAppCheckProvider` filter. An emulator or streamed device without usable AICore can exercise cloud inference. [Android setup](android/README.md)

### iOS

1. Use Xcode with the iOS 26 SDK or newer and install XcodeGen with `brew install xcodegen`. Place the matching Firebase `GoogleService-Info.plist` in `ios/HearthHybrid/` before generating the project.
2. Run `cd ios && xcodegen generate && open HearthHybrid.xcodeproj`. Select your Apple development team under **Signing & Capabilities**.
3. Connect and unlock a compatible iPhone running iOS 26 or later. Enable Developer Mode and Apple Intelligence, then wait for its model to be ready. Select the phone and run the Debug scheme.
4. Register the App Check debug token from the Xcode console. The Firebase package requirement is `12.13.0..<13.0.0`, and the signed build used `12.19.3`. [iOS setup](ios/README.md)

### Sprite API

Optional for chat. Start a local instance with Python 3.12 and an isolated demo database.

```bash
cd server
python3 -m hearth_server --port 8080 --db /tmp/hearth-hybrid-demo.db
```

From another terminal, check `curl --fail http://localhost:8080/healthz`. To sync across clients, point all of them at the same reachable endpoint.

| Client | Backend URL setting | Registration key setting | Cloud model override |
| --- | --- | --- | --- |
| Web | `VITE_SPRITE_URL` in `web/.env.local` | `VITE_HEARTH_KEY` in `web/.env.local` | `VITE_CLOUD_MODEL` |
| Android | `SPRITE_URL` in `android/local.properties` | `HEARTH_KEY` in `android/local.properties` | `CLOUD_MODEL_NAME` |
| iOS | `SPRITE_URL` in `ios/HearthHybrid/Info.plist` | `HEARTH_KEY` in `ios/Secrets.xcconfig` | `CLOUD_MODEL` |

If the server sets `HEARTH_REGISTRATION_KEY`, set the matching key in the client's ignored local config. For iOS, create `ios/Secrets.xcconfig` from `ios/Secrets.xcconfig.example`. Use a reachable HTTPS URL for physical devices. The checked-in iOS config uses the hosted Hearth Hybrid Sprite. To use your own local backend, set web and the iOS simulator to `http://localhost:8080`, or set Android Emulator to `http://10.0.2.2:8080`. Save a non-private note in **Memory**, open **Memory** on a second client, then create a future reminder and check **Reminders**. Use **Timeline** to review or undo changes and **Settings → Routing log** to inspect counts after a chat reply. [Server documentation](server/README.md)

## Tests and verification

Run each command from the named directory.

| Directory | Command |
| --- | --- |
| `web/` | `npm ci`, `npm test`, `npm run build` |
| `android/` | `./gradlew testDebugUnitTest assembleDebug` after local wrapper setup |
| `ios/` | `swift test` |
| `server/` | `python3 -m unittest discover -s tests -v` |

After editing the shared JSON vectors, run `android/scripts/sync-shared-vectors.sh` and `ios/scripts/sync-shared-vectors.sh` from their respective client directories.

- **Web.** Desktop Chrome showed the garage-code reply with the **On device** badge and the Seattle itinerary with the **Cloud** badge. The health-budget example also produced a **Redacted → Cloud** reply.
- **Android.** A streamed Pixel 9 returned a cloud reply. AICore did not make Nano available on the streamed Pixel 10 or Galaxy S26, so Android on-device inference remains unverified.
- **iOS.** A signed build on iPhone 17 showed the garage-code **On device** reply and the Seattle **Cloud** reply. The school-lunch example showed **Redacted → Cloud**, placeholders in **Why?**, and restored details in the reply.
- **Sprite.** The hosted endpoint passed health, shared-note and reminder checks across two device registrations. Chrome displayed the hosted note, reminder and routing totals. The synthetic note and reminder were undone afterward.

## Prototype limits

- Private notes stay in the client. Android uses AndroidKeyStore AES-256-GCM, iOS uses complete file protection, and Chrome uses **unencrypted `localStorage`**. The Sprite rejects writes marked private.
- The classifier and redactor cover a finite set of patterns, and a model may omit a placeholder in its reply. Use **Keep on device** when a prompt must stay local. That route requires a ready local model.
- Synced data is one shared demo workspace per Sprite instance. Device bearer tokens identify registered clients. Per-user workspace isolation and server-side App Check verification are still TODO. Use synthetic data for shared demos.
- Reminder scheduling is implemented. Real push delivery through `FcmV1Pusher` is a stub, and clients do not register push tokens. Routing token counts are estimates.

## Project origins

The original [Hearth](https://github.com/Xuefeng-Zhu/Hearth) started on November 24, 2026 for Fly.io Hacksgiving. Hearth Hybrid started in a separate repository on November 27, 2026 for #BuildHybridAI. Both projects were built during the #BuildHybridAI submission period, which opened on November 11.

Hearth Hybrid carries forward Ember’s mascot implementation, Hearth’s visual styling, and the ideas behind memory, reminders, and timeline undo. Work built for Hearth Hybrid includes the Firebase AI Logic integrations across all three clients, the shared routing policy and test vectors, on-device redaction and placeholder restoration, per-reply routing explanations, and the Python/SQLite sync API.

[Demo script](docs/DEMO-SCRIPT.md) · [Devpost write-up](docs/DEVPOST.md) · [Apache License 2.0](LICENSE)

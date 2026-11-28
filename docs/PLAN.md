# Hearth Hybrid: plan (#BuildHybridAI 2026)

Updated 2026-11-27 16:52 PST. Deadline **Mon 2026-11-30 2:00 PM PST** (fixed; later commits aren't evaluated).

## Decision (Frank, 2026-11-27 16:30 to 16:33 PST)
- Build **all three clients**: Chrome web, native Android (Gemini Nano 4), native iOS (Apple Foundation Models).
- All three share **one Sprite backend** (Fly Sprite) that makes **no LLM calls**.
- Code is written by **Antigravity CLI (agy)**, then verified by Hark (diff + tests) before reporting.
- Multi-platform is preferred by judges, and a project can win one grand prize plus one "Best of" (iOS / Android / Web, $3K each).

## Hard rules (from the FAQ, re-read 2026-11-27)
- Every AI call goes through Firebase AI Logic. No other model APIs anywhere, backend included.
- Both on-device and cloud inference must be used; judges score how well hybrid is used.
- App Check is required (debug token OK). Never commit debug tokens, service-account keys, `.env`, `GoogleService-Info.plist` secrets.
- Public repo with an OSS license (Apache-2.0), run instructions, AI Logic imported and called at runtime.
- YouTube demo ≤3 min, English. First 30 s: who it's for, the problem, how AI Logic makes it work. Show it running on each platform claimed.
- Do NOT touch the original Hearth (project f53bc078, Hacksgiving). Read only.

## Product: Hearth, a private household helper that decides where each thought runs
Ember (the assistant) helps a busy parent with notes, reminders and household planning. The twist: **every request is routed in front of the user**: private things never leave the phone; heavy thinking goes to cloud Gemini only after on-device redaction.

MVP features (same on all three clients):
1. **Chat with a visible route badge** ("On device", "Cloud", "Redacted → Cloud", "Offline fallback") and a tap-to-see "why".
2. **Memory** notes (household facts). Notes tagged private are stored encrypted on device only; the rest sync through the Sprite.
3. **Reminders**: created in chat, scheduled on the Sprite, delivered as push (FCM on Android/web, APNs via FCM on iOS); opening it runs an on-device prep summary.
4. **Timeline + Undo**: every change the assistant makes is a checkpoint on the Sprite and can be undone.
5. **Routing log** screen: counts of on-device vs cloud calls, tokens kept local, latency. (Great for the demo and the "Technological Implementation" score.)

## Smart router (shared spec, implemented 3 times)
`shared/routing-policy.json` + `shared/router-test-vectors.json` define the policy so all clients behave the same; each client has a unit test that runs the vectors.

Model instances per client (AI Logic gives one instance per inference mode):
- `classifier`: ONLY_ON_DEVICE. Returns JSON `{sensitive: bool, complexity: "low"|"high", needs_world_knowledge: bool}`. If the on-device model is unavailable, fall back to a local keyword/regex classifier (no cloud call for classification, ever).
- `local`: ONLY_ON_DEVICE (private work).
- `hybrid`: PREFER_ON_DEVICE (simple, non-private work).
- `cloud`: PREFER_IN_CLOUD (complex, non-private work; falls back on-device when offline).

Rules (first match wins):
1. Offline → `local` (or `hybrid`), badge "Offline".
2. `sensitive` and `complexity=low` → `local`.
3. `sensitive` and `complexity=high` → **redact on device** (`local` replaces names, addresses, health, money with placeholders) → `cloud` → re-insert placeholders on device. Badge "Redacted → Cloud".
4. `complexity=low` → `hybrid`.
5. else → `cloud`.
User override per message: "Keep on device" toggle forces `local`.
The SDK response says which side actually ran; the badge shows the real side, not the intended one.

Platform specifics:
- **Web**: Firebase JS SDK ≥12.5, Chrome desktop ≥139, flag "Gemma 4 for Built-in AI". `getGenerativeModel(ai, {mode: ...})`.
- **Android**: Firebase BoM ≥34.10.0, `firebase-ai` + `firebase-ai-ondevice`, `OnDeviceConfig(mode = InferenceMode.X)`. Check/download the on-device model at app start (FriendlyMeals-Android pattern). Kotlin + Compose.
- **iOS**: Firebase iOS SDK ≥12.13.0 (`FirebaseAILogic`, `FirebaseAppCheck`), Apple Intelligence device. `ai.generativeModelSession(model: .hybridModel(primary: SystemLanguageModel.default, secondary: cloudModel))`; on-device only = system model alone; prefer cloud = swap primary/secondary. SwiftUI.
- Cloud model name: pick from the Firebase AI Logic models list marked "billing not required"; keep it in one config value per client.

## Sprite backend (`server/`)
Small Python (stdlib or FastAPI) service on a **new** Sprite (`hearth-hybrid`, not the Hacksgiving one). No model calls; enforced by a test that fails if any model SDK/endpoint is imported.
- `POST /v1/devices` register device + push token.
- `GET/PUT /v1/memory` non-private notes (private notes never sent).
- `POST /v1/reminders`, `GET /v1/reminders`; scheduler sends FCM push when due.
- `GET /v1/timeline`, `POST /v1/timeline/{id}/undo` checkpoint before every write.
- `POST /v1/route-log` anonymous routing stats for the dashboard.
- Auth: Firebase Auth anonymous ID token verified on the Sprite (or a per-device secret for the demo). App Check token forwarded and verified when available.
- Reuse ideas (not code wholesale) from Hearth: checkpoints.py, reminders.py, scheduler.py, memory.py.

## Repo layout (`hearth-hybrid/`, Apache-2.0)
```
shared/   routing-policy.json, router-test-vectors.json, api.openapi.yaml
server/   Sprite backend + tests
web/      Vite + TypeScript Chrome app (PWA)
android/  Kotlin + Compose app
ios/      SwiftUI app (Xcode project)
docs/     architecture.md, demo-script.md, devpost.md, disclosure.md
```

## Schedule (PST)
- **Fri 11/27 evening**: repo + shared spec + Sprite server with tests; web client with router (cloud path testable in sandbox). Frank: confirm devices + Firebase project.
- **Sat 11/28**: Chrome web finished + on-device test in Frank's Chrome (Gemma 4 flag); iOS app (agy) starts. Frank builds in Xcode on his iPhone 17 (Apple Intelligence on).
- **Sun 11/29**: iOS finished; Android app (agy) last. No Pixel: test on Android Device Streaming (Firebase, ~30 free min/month; Nano availability on streamed devices unverified), else cloud fallback. Deploy Sprite (with OK).
- **Mon 11/30 by 11:00**: record demo (3 platforms, route badges, offline flip, redaction), README, Devpost text, disclosure. **Submit before 1:00 PM** (1 h buffer), only with Frank's OK.

Cut order if late: iOS push → Android push → Timeline undo on mobile → web PWA install. Never cut: router + badges on all three.

## Build constraints
- Hark sandbox: aarch64 Linux, 2 vCPU, 8 GB, no Java/Android SDK, no Xcode. It can build/test `server/` and `web/` only.
- Android and iOS are written here but **built and run on Frank's Mac and phones**. Needs: Android Studio + JDK 17; Xcode with iOS 26+ SDK; an Android phone with Gemini Nano (Pixel 10/11, Galaxy S26+, Z Fold8/Flip8); an iPhone with Apple Intelligence on (15 Pro or later).
- On-device Chrome inference also has to run on Frank's own machine (Chrome desktop with the flag).
- Agy runs one at a time (sandbox is often overloaded); small local commits per step.

## Demo outline (≤3 min)
0:00–0:30 Who/problem/how: a parent's private household life; Hearth routes each request; AI Logic on-device + Gemini cloud.
0:30–1:20 Android: private memory → On device; meal plan → Cloud; airplane mode → Offline fallback.
1:20–2:00 iOS: health note → Redacted → Cloud, show placeholders; reminder push opens with on-device prep.
2:00–2:40 Chrome: same household, routing log dashboard, undo in Timeline.
2:40–3:00 Architecture slide: three clients, one Sprite with no LLM calls.

## Risks
- **Devices/tools**: no Nano-capable Android or Apple Intelligence iPhone → on-device can't be shown on that platform (fallback still works, but weak for judging). Ask Frank now.
- **Firebase project**: lab accounts have been deleted before (2309). Submission should use a project on Frank's own Google account. Nothing is created there without his OK.
- Hybrid APIs are preview/experimental; API names may differ from docs. Pin SDK versions; check the not-yet-supported features list per platform.
- Mobile code unverified until Frank builds it; round-trips cost time.
- Free-tier quota (429/503): retry with backoff, small prompts.

## Guardrails
Local commits only. No push, deploy, Sprite creation, Firebase project creation, registration or submission without Frank's explicit OK. Frank creates the GitHub repo `Xuefeng-Zhu/hearth-hybrid`.

## Status
- [x] PLAN.md (this file)
- [ ] Frank: devices list, Firebase project choice, repo created
  - 2026-11-27 16:37: latest Xcode; NO Pixel (Android on-device can't be demoed unless a Galaxy S26-class device appears) -> proposed order Chrome, iOS, then Android last. Firebase on his own Google account OK'd; which account pending. React Native rejected (no on-device path).
- [x] shared spec + server (2026-11-27 16:51, 22 router vectors, 6 tests OK, no model imports)
- [x] web (2026-11-27 17:00, 35 tests OK, vite build OK; needs Firebase config + Chrome on-device test by Frank)
- [x] android code (2026-11-27 17:51; compiles on GCP VM 18:03 after fix b283207: Kotlin 2.4.0; assembleDebug + unit tests green). Run needs Nano device or Device Streaming (Android CLI `android device remote`, Pixel 9).
- [ ] Chrome Prompt API on CPU-only Linux VM: unavailable (2026-11-27 18:16). Demo Chrome on-device on Frank's Mac.
- [x] ios code (2026-11-27 17:17, not compiled here; Frank builds via XcodeGen on Mac)
- [ ] deploy Sprite, demo, submission

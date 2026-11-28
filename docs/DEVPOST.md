# Hearth Hybrid — Devpost submission draft

**Tagline:** A private household helper that decides, in front of you, where each thought runs — on the device, in the cloud, or redacted first.

> Draft. Before submitting: replace the bracketed placeholders, only keep claims about on-device runs that the demo video actually shows, and drop "Fly Sprites" from Built with if the backend is not deployed there.

## Inspiration

Running a household with a toddler means carrying a lot of private detail: the pediatrician's name, which inhaler, the allergy list, what the budget can take this week. AI assistants are great at turning that into a plan, but using one usually means sending all of it to a server.

On-device models change that, but they are small. Cloud models are smart, but they see everything. We wanted a helper that uses both on purpose — and shows you, for every single reply, which one it used and why. Hearth Hybrid grew out of my earlier household assistant, Hearth, rebuilt from the ground up around Firebase AI Logic's hybrid inference.

## What it does

Ember, the assistant, helps a busy parent with household notes, reminders and planning, on Chrome, Android and iOS.

- **On-device classification.** Every message is first classified on the device (sensitive? complex? needs world knowledge?). If the on-device model isn't available, a deterministic local classifier takes over. Classification never goes to the cloud.
- **Smart routing with a visible badge.** One shared policy decides where each request runs:
  - private + simple → **On device** only
  - private + complex → **Redacted → Cloud**: names, health terms, money, addresses, phones and emails are replaced with placeholders like `[PERSON_1]` and `[HEALTH_1]` on the device, the redacted prompt goes to Gemini, and the real details are restored on the device when the answer comes back
  - simple, non-private → prefer on device
  - complex or world-knowledge → **Cloud**
  - offline → **Offline fallback** on the device
  - a **Keep on device** toggle forces any message to stay local
- **Why?** on each reply shows the classifier signals, the rule that fired, where it actually ran, and the exact redacted text that left the device.
- **Memory** notes: private notes stay on the device; non-private notes sync across your devices.
- **Reminders** and a **Timeline** where every change Ember makes is a checkpoint you can undo.
- **Routing log**: on-device vs cloud vs redacted counts, tokens kept local, latency.

## How we built it

- **Firebase AI Logic hybrid inference on three platforms**, each with the same four model instances:
  - `classifier` and `local`: `ONLY_ON_DEVICE`
  - `hybrid`: `PREFER_ON_DEVICE`
  - `cloud`: `PREFER_IN_CLOUD` (Gemini, `gemini-3.8-flash` by default)
- **Chrome web:** vanilla JS + Vite PWA, Firebase JS SDK (`firebase/ai`, `getGenerativeModel` with `InferenceMode`) on top of Chrome's built-in on-device model.
- **Android:** Kotlin + Jetpack Compose, `firebase-ai` + `firebase-ai-ondevice` with `OnDeviceConfig(mode = InferenceMode.…)` for Gemini Nano, including a model status check and download flow. Private notes are encrypted with an AndroidKeyStore AES-256-GCM key.
- **iOS:** SwiftUI, `FirebaseAILogic` with Apple's on-device system language model as primary or secondary in a hybrid session, Gemini as the other side.
- **App Check** on every client: debug providers in development; reCAPTCHA Enterprise, Play Integrity and App Attest in release builds.
- **One spec, three implementations.** `shared/routing-policy.json`, 22 router test vectors, a redaction spec with 8 test vectors, and an OpenAPI schema. A Python reference router, the web client (Node test runner), Android (JUnit) and iOS (a Swift package, `HearthCore`) all test against the same vectors.
- **A Sprite backend with zero LLM calls.** Python 3.12 standard library + SQLite: device registration, non-private memory sync (it rejects anything marked private), reminders with a scheduler, timeline checkpoints with undo, and anonymous routing stats. A unit test fails if any model SDK or model endpoint appears in the server code, so every bit of inference stays in Firebase AI Logic on the clients.

## Challenges we ran into

- **Three SDKs, three shapes of "hybrid".** The web and Android SDKs take an inference mode per model; on iOS, hybrid is a session over a primary and secondary model, so "prefer cloud" means swapping their order. We isolated every Firebase AI Logic call in one file per platform so preview-API differences are a one-file fix.
- **Badges that tell the truth.** A "prefer" mode can fall back to the other side, so the badge reads the side that actually ran from the SDK response wherever the SDK exposes it, instead of trusting the router's intent.
- **Redaction a cloud model won't break.** Placeholders have to survive the round trip, so the system prompt tells Gemini to keep `[CATEGORY_N]` tokens intact, and re-insertion is deterministic and local.
- **Keeping three codebases in sync** without shared code: we made the JSON policy and test vectors the single source of truth and ran them in every client's test suite.
- **Hardware.** On-device models need specific hardware: Chrome built-in AI on a capable desktop, Gemini Nano on recent Android phones (not the emulator), Apple Intelligence on iOS 26 devices.

## Accomplishments that we're proud of

- The same routing behavior on Chrome, Android and iOS, checked against the same test vectors.
- Redact-on-device → cloud → restore-on-device: the cloud gets the hard part of the problem without the private part.
- A backend that provably makes no model calls.
- A UI that makes privacy visible on every reply instead of burying it in a settings page.

## What we learned

- Hybrid inference is most useful when routing is per request, driven by what the request contains, not a single app-wide setting.
- A small on-device model is a good privacy gatekeeper (classify, redact, short answers) even when it isn't the best planner.
- Writing the policy as data with test vectors first made building three native clients much faster and kept them honest.

## What's next

- Wire real push notifications (FCM) for reminders, with an on-device "prep summary" when you open one.
- Verify App Check tokens on the backend, not just on the Firebase side.
- Let the on-device model do the redaction itself, with the deterministic redactor as a safety net, and add more categories (school names, door codes).
- Family sharing: several devices in one household with per-person private notes.
- A Chrome extension that uses the same router on any page.

## Built with

Firebase AI Logic · Firebase App Check · Gemini · Gemini Nano · Chrome built-in AI · Apple Foundation Models · Kotlin · Jetpack Compose · Swift · SwiftUI · XcodeGen · JavaScript · Vite · Python · SQLite · Fly Sprites

## Links

- Code: [GitHub repo URL]
- Demo video: [YouTube URL]
- License: Apache-2.0

## Existing code disclosure

Hearth Hybrid is derived from my earlier Hearth project (a household assistant built for a different hackathon). The concept and backend ideas (memory, reminders, checkpoint/undo) carry over. This repository was started on 2026-11-27 and significantly rebuilt after 2026-11-11: the hybrid router, on-device redaction, shared spec and test vectors, Firebase AI Logic integration, stdlib backend, and the Chrome, Android and iOS clients are new.

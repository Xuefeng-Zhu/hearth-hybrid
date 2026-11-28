# Hearth Hybrid — Chrome Web Client (PWA)

Vanilla JS (ES modules) + Vite web client for **Ember**, Hearth's private household helper powered by **Firebase AI Logic** hybrid inference (`ONLY_ON_DEVICE`, `PREFER_ON_DEVICE`, `PREFER_IN_CLOUD`) and the shared Sprite backend.

## Prerequisites

- **Node.js ≥ 20** (for Vite and `node:test`)
- **Chrome desktop ≥ 139** for on-device inference (falls back cleanly to cloud / local redaction when unavailable)
- A Firebase project with **Firebase AI Logic** (Gemini Developer API) and **App Check** enabled

## 1. Enable Chrome Built-in AI Flag (On-Device Model)

To run `ONLY_ON_DEVICE` and `PREFER_ON_DEVICE` inference locally in Chrome:

1. Open `chrome://flags` in Chrome desktop (≥ 139).
2. Search for **"Gemma 4 for Built-in AI"** and set it to **Enabled**.
3. Relaunch Chrome.
4. Open Hearth and check the **On-device AI** status chip in the top bar (click it anytime for status/instructions).

## 2. Configure Environment Variables

Copy the example file and fill in your Firebase Web App credentials (never commit `.env`):

```bash
cp .env.example .env
```

Variables in `.env`:

| Variable | Description |
| --- | --- |
| `VITE_FIREBASE_API_KEY` | Firebase Web API key |
| `VITE_FIREBASE_AUTH_DOMAIN` | Firebase Auth domain (`<project>.firebaseapp.com`) |
| `VITE_FIREBASE_PROJECT_ID` | Firebase project ID |
| `VITE_FIREBASE_STORAGE_BUCKET` | Firebase storage bucket |
| `VITE_FIREBASE_MESSAGING_SENDER_ID` | Firebase messaging sender ID |
| `VITE_FIREBASE_APP_ID` | Firebase Web App ID |
| `VITE_APPCHECK_RECAPTCHA_SITE_KEY` | reCAPTCHA Enterprise site key (production) |
| `VITE_APPCHECK_DEBUG_TOKEN` | Optional App Check debug token for local dev (leave blank to auto-generate in console; **never commit**) |
| `VITE_CLOUD_MODEL` | Gemini cloud model name (default: `gemini-2.5-flash`) |
| `VITE_SPRITE_URL` | Sprite backend base URL (default: `http://localhost:8080`) |

## 3. Firebase App Check Debug Token (Local Dev)

In development (`npm run dev`), `src/firebase.js` sets `self.FIREBASE_APPCHECK_DEBUG_TOKEN` automatically before calling `initializeAppCheck()`:

1. Leave `VITE_APPCHECK_DEBUG_TOKEN` blank (or set it to `true`) in your local `.env`.
2. Start the dev server and open Chrome DevTools Console.
3. Copy the printed App Check debug token UUID and register it in **Firebase Console → App Check → Apps → Manage debug tokens**.
4. Optionally paste that UUID into your local `.env` as `VITE_APPCHECK_DEBUG_TOKEN` so it persists across browser clears. Never commit `.env` or any token.

## 4. Run, Test, and Build

```bash
# Run shared router (22 vectors) + redaction (8 vectors) unit tests
npm test

# Start local Vite dev server
npm run dev

# Build production PWA bundle
npm run build
```

## Architecture

- `src/router.js` — Exact port of `shared/reference_router.py` and `shared/routing-policy.json`, plus deterministic regex/keyword classifier fallback (never calls cloud to classify).
- `src/redact.js` — Deterministic local PII/health/money redaction and placeholder restoration per `shared/redaction.md`.
- `src/firebase.js` — Firebase App, App Check, and four AI Logic model instances (`classifier`, `local`, `hybrid`, `cloud`).
- `src/assistant.js` — Orchestrates classify → route → execute (with `Keep on device` override, offline fallback, `Redacted → Cloud`, and real `response.inferenceSource` reporting).
- `src/api.js` — Sprite backend HTTP client per `shared/api.openapi.yaml` (device registration, non-private memory sync, reminders, timeline + undo, route logs).
- `public/manifest.webmanifest`, `public/sw.js` — Installable PWA manifest and app-shell service worker.

# Hearth Hybrid for Chrome

The installable Vite web app uses the Chrome Prompt API and cloud Gemini through Firebase AI Logic.

## Run the app

Use Node 20.19+ on the 20.x line or Node 22.12+, and a compatible desktop Chrome. Turn on **On-device AI** in **Chrome Settings → AI Innovations**. To use Gemma 4, enable **Gemma 4 for Built-in AI** at `chrome://flags/#gemma4-for-built-in-ai` if available, then relaunch Chrome. If Hearth shows **Downloadable**, send an on-device request and leave Chrome open while the model downloads. [Chrome Prompt API and system requirements](https://developer.chrome.com/docs/ai/prompt-api)

```bash
cd web
npm ci
cp .env.example .env.local
```

Fill in the `VITE_FIREBASE_*` values in `.env.local` from the web app settings in your Firebase project with AI Logic and App Check enabled. Run `npm run dev` and open the Vite URL in Chrome.

Leave `VITE_APPCHECK_DEBUG_TOKEN` blank to generate a token in Chrome. Open the browser console after launch, find the App Check debug token and register it under **Firebase Console → App Check → Apps → Manage debug tokens** for the matching web app. If you pre-register a local token, put it in the ignored `.env.development.local` file. Keep it out of Git, recordings and production builds. Configure `VITE_APPCHECK_RECAPTCHA_SITE_KEY` for a production build. [Firebase web App Check debug setup](https://firebase.google.com/docs/app-check/web/debug-provider)

You can override these settings in `.env.local`.

| Setting | Default |
| --- | --- |
| `VITE_SPRITE_URL` | `http://localhost:8080` |
| `VITE_CLOUD_MODEL` | `gemini-3.8-flash` |

Save synthetic notes explicitly in **Memory** when testing sync. Private web notes stay in unencrypted browser `localStorage`.

## Test and build

Run both commands from `web/`.

```bash
npm test
npm run build
```

The tests validate shared routing and redaction vectors and cover client logic. The production PWA is written to `dist/`.

## Code paths

- `src/firebase.js` initializes App Check and the four Firebase AI Logic roles.
- `src/assistant.js`, `src/router.js` and `src/redact.js` run the on-device classification, routing, redaction and restoration pipeline.
- `src/api.js` calls the Sprite API for shared data and routing stats.

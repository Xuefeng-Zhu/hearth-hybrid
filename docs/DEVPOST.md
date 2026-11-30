# Hearth Hybrid · Devpost submission copy

## Copy for Devpost

**Project name**

Hearth Hybrid

**Tagline**

A personal AI assistant that shows when it answers on your device, in the cloud, or after local redaction.

**Description**

You might ask for a trip itinerary in one message and share a private note, a budget or a garage code in the next. Hearth Hybrid gives those requests different paths and shows which model answered. Ember, the assistant, is built for Chrome, Android and iPhone.

Firebase AI Logic classifies the request on the device, with a local keyword and pattern fallback when the classifier is unavailable. The same routing policy on all three clients keeps simple sensitive requests local when the on-device model is ready and prefers cloud Gemini for more involved non-private requests. For complex requests with supported sensitive details, the client replaces matches with placeholders before cloud inference and restores returned placeholders in the displayed reply. **Keep on device** makes the request local-only. **Why?** shows the matched rule and reported execution side, along with the redacted prompt body when applicable.

The clients use Firebase AI Logic with Chrome's built-in Prompt API, Android's Gemini Nano through AICore, and Apple Foundation Models on iPhone. Cloud calls use Gemini Flash through Firebase AI Logic. App Check is part of the client setup. Chrome and Android on-device inference depend on a compatible device and the model available there.

Hearth Hybrid also has explicit local private notes and shared non-private notes, reminders, timeline undo, and routing statistics. A small Python and SQLite backend handles shared data and makes no model calls. The prototype uses one shared demo workspace per backend instance. Chrome private notes use unencrypted browser storage. The Sprite has a server-side App Check verification hook still to implement, and reminder push delivery is a stub.

**Project origins**

I started the original [Hearth](https://github.com/Xuefeng-Zhu/Hearth) on November 24, 2026 for Fly.io Hacksgiving and started Hearth Hybrid in a separate repository on November 27, 2026 for #BuildHybridAI. Both projects were built during the #BuildHybridAI submission period, which opened on November 11.

Hearth Hybrid carries forward Ember’s mascot implementation, Hearth’s visual styling, and the ideas behind memory, reminders, and timeline undo. For this entry, I built the Firebase AI Logic integrations across all three clients, the shared routing policy and test vectors, on-device redaction and placeholder restoration, per-reply routing explanations, and the Python/SQLite sync API.

**Built with**

Firebase AI Logic, Firebase App Check, Gemini, Chrome Prompt API, Kotlin, Jetpack Compose, SwiftUI, JavaScript, Vite, Python and SQLite.

**Source code**

[Public GitHub repository](https://github.com/Xuefeng-Zhu/hearth-hybrid) · [Apache-2.0 license](https://github.com/Xuefeng-Zhu/hearth-hybrid/blob/main/LICENSE)

## Internal submission checklist

- **YouTube URL** is pending recording and publication. Add the public video link to the Devpost video field after checking it in a signed-out browser. The official rules call for public YouTube visibility, English or English subtitles, and functioning footage for the submitted platforms. Keep the cut under 3:00. [Official rules](https://firebasehybridaihackathon.devpost.com/rules)
- Select platform categories after rehearsal confirms the required Firebase AI Logic path and supported model on each. At least one platform is required. Keep the Android cloud recording labeled as a cloud run unless on-device inference has also been captured on supported hardware.
- Use the public repository and setup guide for reproducing the build. Share a working judge demo or test-build link if available. The hosted Sprite is reachable and serves the data API. Verify judge access to a running client through December 16 at 2:00 p.m. PST, using test data and keeping project secrets and debug tokens private.
- Target submission is **Monday, November 30, 2026 at 1:00 p.m. PST**. Devpost closes at **2:00 p.m. PST**. Check that the public repository matches the demo and that Devpost shows the entry as submitted. [Official schedule](https://firebasehybridaihackathon.devpost.com/details/dates)

# Hearth Hybrid

Hearth Hybrid is a private household assistant ("Ember") that transparently decides where every thought runs: private notes and quick tasks stay strictly on-device, complex non-private planning uses cloud Gemini, and complex private requests are redacted on-device with placeholders before cloud inference and restored locally. Every reply displays a live route badge ("On device", "Cloud", "Redacted → Cloud", or "Offline fallback") so busy parents always know what stayed on their device.

## Architecture

- **Three native/web clients, one routing spec**: Chrome Web (Built-in AI), Android (Gemini Nano), and iOS (Apple Foundation Models) all call Firebase AI Logic and implement the identical policy in `shared/routing-policy.json` (verified against `shared/router-test-vectors.json`).
- **On-device classification & redaction**: A local-only classifier decides sensitivity, complexity, and world-knowledge needs; sensitive complex prompts are redacted locally before cloud inference (with a deterministic regex/lexicon fallback in `shared/redaction.md`).
- **Zero-LLM Sprite backend (`server/`)**: A small Python 3.12 stdlib-only HTTP + SQLite service that syncs non-private household memory, schedules push reminders, records checkpointed timeline undo history, and aggregates anonymous routing stats—making zero model calls.
- **Privacy by construction**: Private memory notes stay encrypted on-device and are rejected (`400`) if ever sent to the server.

## Repo Layout

```text
shared/   Routing policy, router & redaction test vectors, redaction spec, OpenAPI schema, reference router
server/   Python 3.12 stdlib Sprite backend + unittest suite
docs/     Project plan and hackathon documentation
```

*(Client apps under `web/`, `android/`, and `ios/` are added in subsequent steps.)*

## Hackathon Note

Built during the **#BuildHybridAI 2026** hackathon. Licensed under Apache-2.0 (see [LICENSE](LICENSE)).

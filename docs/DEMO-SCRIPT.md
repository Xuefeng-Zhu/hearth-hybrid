# Hearth Hybrid — demo video script (≤ 3:00, English)

Target length 2:50, leaving 10 s of slack. Voice-over (VO) is what you say; ON SCREEN is what the viewer sees. Keep the route badge large and in frame every time a reply lands; zoom or crop in post if needed.

## Before recording

- Backend running and reachable from all three clients (`SPRITE_URL` / `VITE_SPRITE_URL` set).
- Chrome: "Gemma 4 for Built-in AI" flag on, top-bar status chip says the on-device model is ready.
- Android: Nano-capable phone (not the emulator), **Nano: Ready** chip.
- iOS: iOS 26 iPhone with Apple Intelligence on, **Apple Intelligence ready** chip.
- App Check debug tokens registered for all three apps.
- Seed one private note and one synced note so Memory isn't empty.
- **Rehearse each prompt once per platform** and confirm the badge matches the script. The on-device classifier decides the route, so its output can differ from the deterministic fallback. If a prompt lands on a different badge, tweak the wording until it is stable; do not fake or edit badges in post.
- Record only what actually ran. If one platform's on-device path can't be shown, cut that beat rather than claim it.

Prompts used (with the routes they produce under the deterministic fallback classifier):

| # | Prompt | Expected badge |
| --- | --- | --- |
| P1 | `Note: Liam's pediatrician is Dr. Sarah Lin, and he uses an albuterol inhaler.` | On device |
| P2 | `Plan a 5-day kid-friendly dinner menu with a grocery list under a budget` | Cloud |
| P3 | `Plan a week of school lunches for Liam Chen, who has a peanut allergy and asthma, with a $60 budget` | Redacted → Cloud |
| P4 | `What should I pack for a toddler day trip to the beach?` | On device (offline: Offline fallback) |

---

## 0:00–0:30 — Who, problem, how

ON SCREEN: Quick cuts of the three apps side by side (Chrome, Android, iPhone), then a title card "Hearth Hybrid".

VO:
> "If you're a busy parent, your head is full of private details: your kid's doctor, his asthma meds, the family budget. An AI helper could plan the week for you, but that usually means sending all of it to the cloud.
> Hearth Hybrid fixes that with Firebase AI Logic hybrid inference. Every request is classified on the device first. Private, simple things stay on the device. Big planning goes to cloud Gemini — and if it contains private details, they're redacted on the device first and put back when the answer returns. One badge on every reply shows exactly where it ran."

## 0:30–1:15 — Chrome (web)

ON SCREEN: Chrome desktop, Ember chat. Status chip shows on-device model ready.

1. Type **P1**. Reply arrives with **On device** badge. Click **Why?**: rule `sensitive_low_local`, ran on device.
   VO: "A private note about my son's doctor and medication. Gemini Nano in Chrome handles it — nothing leaves the laptop."
2. Type **P2**. Reply arrives with **Cloud** badge.
   VO: "A full week's dinner plan isn't private but it's heavy, so it goes to cloud Gemini."
3. Click the **Routing log** tab: counts of on-device vs cloud vs redacted calls and tokens kept local.
   VO: "The routing log tracks how much stayed local."
4. (If time allows, 5 s) **Timeline** tab, click **Undo** on the last memory change.
   VO: "Every change Ember makes is a checkpoint you can undo."

## 1:15–1:55 — iOS (Apple Foundation Models)

ON SCREEN: iPhone screen recording, Ember chat. Chip: "Apple Intelligence ready".

1. Type **P3**. Reply arrives with **Redacted → Cloud** badge.
2. Open **Why?**: show the redacted prompt `Plan a week of school lunches for [PERSON_1], who has a [HEALTH_1] and [HEALTH_2], with a [MONEY_1] budget`, then the reply, which shows the real name, allergy and budget again.
   VO: "Here the request is complex *and* private. On the iPhone, Apple's on-device model and a local redactor swap the name, the allergy, the asthma and the budget for placeholders. Only this version goes to Gemini. When the plan comes back, the iPhone puts the real details back in — the cloud never saw them."
3. Flip on **Keep on device**, send P2 again → **On device**.
   VO: "And if I want, one toggle keeps anything on the phone."

## 1:55–2:35 — Android (Gemini Nano)

ON SCREEN: Android phone screen recording. Chip: "Nano: Ready".

1. Type **P4** → **On device**.
   VO: "On Android, Gemini Nano runs the same router, built from the same shared policy and test vectors."
2. Swipe down, turn on **airplane mode**. Type **P4** again → **Offline fallback** badge.
   VO: "No signal at the playground? Ember still answers, on the device."
3. Turn airplane mode off, open **Memory**: the "Private (On Device Only)" section sits above the synced notes.
   VO: "Private notes are stored on the phone and never synced."

## 2:35–2:50 — Architecture and close

ON SCREEN: Architecture diagram (from README): three clients → shared router → four Firebase AI Logic instances (ONLY_ON_DEVICE classifier and local, PREFER_ON_DEVICE hybrid, PREFER_IN_CLOUD cloud); one Sprite backend with "no LLM calls".

VO:
> "Three clients, one routing spec, all inference through Firebase AI Logic. The small Python backend only syncs non-private notes, reminders and undo history — it never calls a model. Hearth Hybrid: smart answers, private household."

End card: repo URL, "Apache-2.0", "#BuildHybridAI".

---

## Notes

- Keep it under 3:00 total; trim the Timeline beat first, then the Keep-on-device beat.
- Don't show push notifications: FCM delivery is not wired up yet.
- Don't show the Firebase console, `.env`, `google-services.json`, `GoogleService-Info.plist`, or any App Check debug token on screen.

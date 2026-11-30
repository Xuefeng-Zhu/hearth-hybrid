# Hearth Hybrid · English YouTube demo

Target **2:45**. The script opens with the audience, problem and Firebase AI Logic in the first 27 seconds. Film real replies, their badges and the **Why?** panel. Trim idle model time while keeping the prompt and its result legible.

## Before recording

| Client | Evidence to capture |
| --- | --- |
| Chrome on Mac | Open the real app in desktop Chrome. The garage-code prompt returned **On device** with **Keep on device** off, and the Seattle prompt returned **Cloud**. Wait for the built-in AI chip to report readiness before recording. |
| iPhone 17 | Open the installed signed build. The physical-device runtime tests confirmed the garage-code **On device** reply and the Seattle **Cloud** reply. The school-lunch recording showed **Redacted → Cloud** and restored details in the reply. |
| Android | Capture a real cloud reply on the running Android app. A streamed Pixel 9 previously returned a cloud reply. Label footage from Device Streaming accordingly. Capture a Nano or offline beat only if a supported physical phone actually produces the local reply and badge. |
| Backend | Use synthetic notes to demonstrate sync. The local API tests passed, two device registrations read back a hosted note and reminder, and Chrome showed them with routing totals. For the video, show the note on a second running client and record route-stat changes only after a real reply. |

The demo Firebase project has AI Logic enabled with App Check enforced. Capture the actual result of each prompt before choosing clips and use the matching badge in the voice-over. Keep settings screens, Firebase config and debug-token logs outside the recording.

## Rehearsal prompts

All inputs below are fictional. For route comparisons leave **Keep on device** off.

| Beat | Prompt | Evidence |
| --- | --- | --- |
| A · Private | `Remember my garage code is 4821` | **On device** and **Why?** shows `sensitive_low_local`. This exercises routing. To show a saved note, save it explicitly under **Memory**. |
| B · Planning | `Plan a 3-day Seattle trip with a toddler` | **Cloud** and **Why?** reports cloud execution. |
| C · Redaction | `Plan a week of school lunches for Liam Chen, who has a peanut allergy and asthma, with a $60 budget. Start your reply with the exact name, allergy, condition and budget from my request, then give the plan. Preserve any bracketed placeholders exactly.` | **Redacted → Cloud**. Show the placeholder-bearing prompt body in **Why?** and the restored details in the reply. |

For C, the deterministic redaction fixture was checked with the prompt above. Its beginning reads `Plan a week of school lunches for [PERSON_1], who has a [HEALTH_1] and [HEALTH_2], with a [MONEY_1] budget.` The model must preserve placeholders for restoration. Rehearse the exact wording and show the values that actually reappear.

## 0:00–0:27 · Who, problem and how

**On screen** · Start in Ember's running app. Show a fictional private note, then close-ups of a genuine **On device** and **Cloud** badge as they land.

**Voice-over**

> If you use an assistant to plan your day, you might ask for a trip itinerary in one message and mention a garage code or an allergy in the next. Hearth Hybrid is a personal AI assistant that uses Firebase AI Logic to choose how to answer each request. A simple private request can stay on the device. A bigger planning request can use cloud Gemini. The badge shows where the reply ran.

## 0:27–1:05 · Chrome on Mac

**On screen** · Send A and show the **On device** reply. Open **Why?** briefly to show the sensitive, low-complexity rule. Send B and keep its **Cloud** badge and itinerary in frame.

**Voice-over**

> On this Mac, I ask Ember to remember a fictional garage code. The answer comes from Chrome's built-in model. When I ask for a three-day Seattle itinerary, Firebase AI Logic uses Gemini in the cloud. The Why panel lets me inspect the rule behind either reply.

If Chrome on-device inference is unavailable, use a verified Chrome cloud reply for its clip and move the local example to a verified iPhone recording. Say which device answered and visibly keep the corresponding badge. Both beats need genuine evidence somewhere in the cut.

## 1:05–1:55 · iPhone redaction

**On screen** · In the running iPhone app, send C. Hold on **Redacted → Cloud**. Open **Why?** and zoom on the placeholders. Return to the actual reply and show the restored details.

**Voice-over**

> This school-lunch plan includes a fictional name, two health details, and a budget. The iPhone replaces those matches with placeholders before cloud Gemini sees the prompt. In Why, you can read the redacted version. As the reply comes back, the iPhone puts the original values back wherever the answer repeats their placeholders.

If the model omits an expected value, show the values actually restored. If no values are restored, rehearse again before recording this beat.

If Firebase AI Logic falls back to Apple Intelligence and the iPhone shows **On device**, use that clip for the local or fallback beat. Use the cloud-redaction narration only over a verified **Redacted → Cloud** reply, whether captured on iPhone or Chrome.

## 1:55–2:20 · Android

**On screen** · Show the running Android app. Send B and show the actual **Cloud** result and badge. Tap **Why?** to show the route details. Label a streamed-device capture with the actual phone model.

**Voice-over**

> The Android app uses the same routing policy. Here it sends the Seattle planning request through Firebase AI Logic and shows the cloud result in the same Why view.

With a verified on-device capture on a supported phone, A or an offline local prompt can replace this cloud clip. Update the narration to match the recorded path.

## 2:20–2:45 · Architecture and close

**On screen** · Show the [README architecture diagram](../README.md#architecture). Highlight on-device classification, the four AI Logic roles, local redaction and restoration, and the Sprite API. If already verified, use a brief cut of a synthetic note visible on a second client. End on Hearth Hybrid, the public repository, and **#BuildHybridAI**.

**Voice-over**

> The three clients share one routing policy, and every model call goes through Firebase AI Logic. The Python backend handles shared notes, reminders, undo history and routing counts. Hearth Hybrid shows which model handled each request.

Final delivery is a public English YouTube video under three minutes. Review the final file for legibility and remove any settings or notification frames with private data before publication. [Official rules](https://firebasehybridaihackathon.devpost.com/rules)

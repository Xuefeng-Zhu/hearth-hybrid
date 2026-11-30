# Hearth Hybrid release checklist

Submit on Devpost by **Monday, November 30, 2026 at 1:00 p.m. PST**. The contest closes at **2:00 p.m. PST**. [Official schedule](https://firebasehybridaihackathon.devpost.com/details/dates)

## Verify the demo in order

1. **iOS.** Run `swift test`, generate the Xcode project with the ignored Firebase plist in place, then sign and run on the iPhone. Check Home, the Main chat and its composer, and the top status bar. Run the garage-code, Seattle and redaction examples below.
2. **Chrome.** Start Vite with the ignored local Firebase web config. Enable the built-in model and register the web App Check debug token. Check the garage-code and Seattle routes on desktop Chrome.
3. **Sprite.** iOS defaults to the hosted endpoint. Set the same reachable URL in the local Chrome and Android configs for cross-device sync. The API test read the same synthetic note and reminder through separate device registrations, and Chrome displayed both alongside routing totals. Capture live stats after a model reply and verify sync again on whichever physical clients appear in the video.
4. **Documentation.** Use the root README for setup, architecture, verification and the disclosure of pre-existing Hearth work.
5. **Video and Devpost.** Record functioning clients and actual badges. Finish the English demo within three minutes. Cover the audience, the personal planning problem and how Firebase AI Logic hybrid inference solves it in the first 30 seconds. Add the public YouTube and public repository links to the Devpost entry. [Official rules](https://firebasehybridaihackathon.devpost.com/rules)

| Example prompt | Check |
| --- | --- |
| `Remember my garage code is 4821` | **On device**, with `sensitive_low_local` in **Why?**. Use a fictional code. |
| `Plan a 3-day Seattle trip with a toddler` | **Cloud**, with a cloud execution badge. |
| `Plan a week of school lunches for Liam Chen, who has a peanut allergy and asthma, with a $60 budget. Include the name, allergies and budget in your answer.` | **Redacted → Cloud**. Inspect the redacted prompt in **Why?** and confirm an original detail appears in the reply after its placeholder was restored. |

The exact route depends on the on-device classifier and model availability. The shared policy checks **Keep on device** and offline first. If the on-device model is unavailable, sensitive requests are redacted locally before cloud inference and other requests prefer cloud. With the model available, low-complexity sensitive requests stay on device, complex sensitive requests use redaction, simple non-sensitive requests prefer the device, and remaining requests prefer cloud. **Memory** is where notes are explicitly saved.

## Release checks

- Keep every inference call behind Firebase AI Logic. Sprite handles only data and route stats.
- Keep App Check enabled for Firebase AI Logic. The backend uses per-device bearer credentials, and its App Check verification hook is a TODO.
- Check the Android cloud path on a working device. A streamed Pixel 9 previously returned a cloud reply. The streamed Pixel 10 and Galaxy S26 did not offer Nano. Record Android on-device inference only when a supported physical phone produces the **On device** badge.
- Use synthetic demo data. A Sprite instance is a shared workspace. Chrome private notes use unencrypted browser storage, and real reminder push delivery is a stub.
- Keep Firebase config files, API keys, App Check debug tokens and keystores out of Git and recordings. Ask before pushing, changing repository visibility, deploying, modifying Firebase or App Check configuration, or publishing the submission.

[Run and test instructions](../README.md) · [Recording script](DEMO-SCRIPT.md) · [Devpost text](DEVPOST.md)

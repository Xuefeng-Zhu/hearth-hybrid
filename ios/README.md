# Hearth Hybrid for iOS

The SwiftUI client uses Firebase AI Logic sessions to run Apple Foundation Models on the device and Gemini in the cloud. `project.yml` keeps the Firebase Apple SDK requirement at `12.13.0..<13.0.0` for the hybrid session API. The signed iPhone build resolved `12.19.3`.

## Run a debug build on iPhone

1. Use Xcode with the iOS 26 SDK or newer. In your Firebase project with AI Logic enabled, download `GoogleService-Info.plist` for the iOS app with bundle identifier `com.frankzhu.hearthhybrid`.
2. Place the plist at `ios/HearthHybrid/GoogleService-Info.plist`. Git ignores this file. Generate the Xcode project after placing it so XcodeGen adds it to the app bundle.

   ```bash
   brew install xcodegen
   cd ios
   xcodegen generate
   open HearthHybrid.xcodeproj
   ```

3. In Xcode, select the **HearthHybrid** target and choose your team under **Signing & Capabilities**. Connect and unlock a compatible iPhone running iOS 26 or later. Enable Developer Mode and Apple Intelligence, then wait for the on-device model to be ready.
4. Choose the iPhone and run the Debug scheme. Open the Xcode console and find the App Check debug token. A cloud request triggers the token exchange if needed. Register the token for the matching iOS app under **Firebase Console → App Check → Apps → Manage debug tokens**. [Firebase App Check debug setup](https://firebase.google.com/docs/app-check/ios/debug-provider)
5. Confirm the Apple Intelligence status in the app. Send a synthetic private input and a complex non-private input, then open **Why?** on each reply to check the matched rule and model that answered.

For sync, `SPRITE_URL` in `HearthHybrid/Info.plist` points to the hosted Hearth Hybrid Sprite. Set it to your own reachable HTTPS backend or to `http://localhost:8080` for a local backend and the simulator. `CLOUD_MODEL` defaults to `gemini-3.8-flash`.

## Tests

Run the Swift package tests from `ios/`.

```bash
swift test
```

The `HearthCore` Swift package tests routing and redaction against the shared vectors, without a Firebase project or device. If the shared JSON vectors change, run `./scripts/sync-shared-vectors.sh` from `ios/` before testing.

## Code paths

- `HearthHybrid/AI/HybridAI.swift` creates Firebase AI Logic sessions and reads the model version from their responses.
- `HearthHybrid/HearthHybridApp.swift` configures App Check before Firebase. Debug builds use the debug provider, and Release builds use App Attest.
- `HearthHybrid/Services/` holds routing coordination, networking, the Sprite client and on-device private notes with complete file protection.

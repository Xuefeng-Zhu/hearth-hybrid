# Hearth Hybrid — Native iOS App (SwiftUI + Firebase AI Logic)

Native SwiftUI client for **Hearth Hybrid**, pairing **Apple Intelligence** (on-device Foundation Models) with **Gemini** (cloud) through **Firebase AI Logic SDK (v12.13.0+)** and **Firebase App Check**.

## Project Layout

- `Package.swift` — Pure-Swift `HearthCore` package (`Router` + `Redaction`, Foundation-only, Swift 6) plus `HearthCoreTests` verifying all 22 shared router vectors and 8 redaction vectors.
- `project.yml` — XcodeGen spec generating `HearthHybrid.xcodeproj` (`com.frankzhu.hearthhybrid`, iOS 26 deployment target, `firebase-ios-sdk` ≥ 12.13.0, local package `HearthCore`).
- `HearthHybrid/` — SwiftUI app sources:
  - `AI/HybridAI.swift` — **All** Firebase AI Logic & FoundationModels calls isolated behind `HybridAIProviding` (any SDK API name adjustment is a one-file fix; uncertain APIs are marked `// VERIFY`).
  - `HearthHybridApp.swift` — Sets `AppCheckDebugProviderFactory` in `DEBUG` (`AppAttestProvider` in Release) **before** `FirebaseApp.configure()`.
  - `Services/` — `AssistantCoordinator`, `NetworkMonitor` (`NWPathMonitor`), `SpriteClient` (`URLSession`), and `PrivateMemoryStore` (`.completeFileProtection` on-device storage).
  - `Views/` — Warm "Ember" UI (`ChatView`, `WhySheetView`, `MemoryView`, `RemindersView`, `ActivityView`, `RootTabView`).

## Run on Mac + iPhone 17 (Apple Intelligence)

### 1. Generate the Xcode project

```bash
brew install xcodegen
cd ios
xcodegen
open HearthHybrid.xcodeproj
```

### 2. Add `GoogleService-Info.plist` (do NOT commit)

1. In the Firebase Console, register an iOS app with bundle ID **`com.frankzhu.hearthhybrid`** and download `GoogleService-Info.plist`.
2. Drop it at:
   ```text
   ios/HearthHybrid/GoogleService-Info.plist
   ```
   (`GoogleService-Info.plist` is gitignored — never commit it.)
3. Re-run `xcodegen` (or drag `GoogleService-Info.plist` into the `HearthHybrid` target in Xcode with **Copy items if needed** unchecked and target membership checked).

### 3. Point to the Sprite backend

Edit `SPRITE_URL` in `ios/HearthHybrid/Info.plist`:
- Local Mac testing on a physical iPhone: set to your Mac's LAN IP (e.g. `http://192.168.1.42:8080`). `NSAllowsLocalNetworking` is already enabled.
- Deployed backend: set to your Fly Sprite HTTPS URL.

### 4. Select signing team & run on iPhone 17

1. In Xcode → **HearthHybrid** target → **Signing & Capabilities**, select your Apple Developer Team.
2. On your iPhone 17 (iOS 26+), ensure **Settings → Apple Intelligence & Siri → Apple Intelligence** is turned **On** (wait for models to finish downloading if prompted).
3. Select your iPhone 17 as the run destination and press **⌘R**.

### 5. Register the Firebase App Check debug token

1. On the first launch in `DEBUG` mode, open Xcode's debug console and look for:
   ```text
   Firebase App Check debug token: <UUID>
   ```
   *(Tip: if it doesn't appear immediately, send one chat message or add `-FIRDebugEnabled` under Product → Scheme → Edit Scheme → Run → Arguments Passed On Launch.)*
2. Copy that `<UUID>` and register it in **Firebase Console → Build → App Check → Apps → HearthHybrid (iOS) → Manage debug tokens**.
3. Never commit debug tokens or `GoogleService-Info.plist`.

## Running Pure-Swift Unit Tests (`HearthCore`)

`HearthCore` has zero Firebase or Apple-only dependencies and validates every vector in `shared/router-test-vectors.json` and `shared/redaction-test-vectors.json`:

```bash
cd ios
swift test
```

If `shared/*.json` vectors change, re-sync the test resource copies with:

```bash
cd ios
./scripts/sync-shared-vectors.sh
swift test
```

## Notes for First Xcode 26 Build

All Firebase AI Logic calls live in `ios/HearthHybrid/AI/HybridAI.swift`. Search for `// VERIFY` in that file if any Firebase AI Logic 12.13.0+ symbol (such as `SystemLanguageModel.availability` or response `inferenceSource`) needs adjustment against the resolved SPM package.

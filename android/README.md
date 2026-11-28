# Hearth Hybrid — Native Android App (Kotlin + Jetpack Compose)

Native Android client for **Hearth Hybrid**, pairing **Gemini Nano** (on-device via AICore) with **Gemini** in the cloud (`gemini-3.8-flash` by default) through **Firebase AI Logic** (`firebase-ai:18.2.0` + `firebase-ai-ondevice:16.0.0-beta08`) and **Firebase App Check**.

## Project Layout

- `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml` — Gradle Kotlin DSL build (`applicationId = com.frankzhu.hearthhybrid`, `minSdk = 31`, `compileSdk/targetSdk = 36`, Compose BOM).
- `app/src/main/java/com/frankzhu/hearthhybrid/core/` — Pure-Kotlin logic with zero Android/Firebase dependencies:
  - `Router.kt` — Shared 6-rule smart-routing policy (`shared/routing-policy.json`).
  - `Redactor.kt` — Deterministic local redactor and placeholder re-insertion (`shared/redaction.md`).
  - `FallbackClassifier.kt` — Deterministic local regex/keyword classifier fallback (never calls cloud to classify) plus strict JSON parser.
- `app/src/main/java/com/frankzhu/hearthhybrid/ai/HybridAi.kt` — **All** Firebase AI Logic & on-device model calls isolated behind `HybridAiClient` (search for `// VERIFY` if any preview SDK symbol needs adjustment in Android Studio).
- `app/src/debug/.../AppCheckInstaller.kt` & `app/src/release/.../AppCheckInstaller.kt` — Installs `DebugAppCheckProviderFactory` in debug builds and `PlayIntegrityAppCheckProviderFactory` in release builds before any AI call.
- `app/src/main/java/com/frankzhu/hearthhybrid/data/` — `NetworkMonitor` (`ConnectivityManager`), `SpriteClient` (`HttpURLConnection`, base URL from `BuildConfig.SPRITE_URL`), and `PrivateMemoryStore` (AndroidKeyStore AES-256-GCM on-device-only storage).
- `app/src/main/java/com/frankzhu/hearthhybrid/assistant/AssistantOrchestrator.kt` — End-to-end 4-role hybrid pipeline (`classifier`, `local`, `hybrid`, `cloud`) with on-device redaction → cloud → local restoration.
- `app/src/main/java/com/frankzhu/hearthhybrid/ui/` — Warm "Ember" Jetpack Compose UI (`ChatScreen`, `WhyBottomSheet`, `RouteBadge`, `MemoryScreen`, `RemindersScreen`, `ActivityScreen`).
- `app/src/test/` — JVM JUnit tests checking all 22 shared router vectors and all 8 shared redaction vectors.

## Setup & Run in Android Studio

### 1. Open the project (or generate the Gradle wrapper)

No binary `gradle-wrapper.jar` is committed to git. Either:
- Open `android/` directly in **Android Studio** (JDK 17+), which automatically bootstraps Gradle 8.13 from `gradle/wrapper/gradle-wrapper.properties`, **or**
- Generate the wrapper locally if you want CLI `./gradlew`:
  ```bash
  cd android
  gradle wrapper
  ```

### 2. Add `google-services.json` (do NOT commit)

1. In the Firebase Console, open the Android app **`hearth-android`** (`com.frankzhu.hearthhybrid`) and download `google-services.json`.
2. Drop it at:
   ```text
   android/app/google-services.json
   ```
   (`google-services.json` is gitignored — never commit it, keystores, tokens, or `.env` files.)

### 3. Point to the Sprite backend (optional)

`BuildConfig.SPRITE_URL` defaults to `http://10.0.2.2:8080` (Android Emulator localhost). To point at your Mac's LAN IP or deployed Fly Sprite URL, add to `android/local.properties` (gitignored):

```properties
SPRITE_URL=https://your-hearth-sprite.example.com
# Optional override (defaults to gemini-3.8-flash):
# CLOUD_MODEL_NAME=gemini-3.8-flash
```

Or pass `-PSPRITE_URL=http://192.168.1.42:8080` on the Gradle command line.

### 4. Run on a Gemini Nano device or Android Device Streaming

1. Connect a Gemini Nano-capable Android device (e.g., **Pixel 10** / **Galaxy S26**), **or** open **Device Manager → Firebase → Android Device Streaming** in Android Studio and reserve a **Pixel 10** or **Galaxy S26** test device.
2. Click **Run (`app`)** in Android Studio.
3. Look at the **Nano** status chip at the top of the Ember chat screen:
   - **`Nano: Ready`** — on-device Gemini Nano is ready.
   - **`Nano: Downloadable`** — tap the inline **Download** button to download the on-device model via `FirebaseAIOnDevice.download()`.
   - **`Nano: Unavailable`** — non-Nano device/emulator; cloud and redacted-cloud paths still work while private/offline routes report clearly.

### 5. Register the App Check debug token from Logcat

1. On the first debug launch, open **Logcat** in Android Studio and filter by `DebugAppCheckProvider` (or `HearthAppCheck`). Look for:
   ```text
   Enter this debug secret into the allow list in the Firebase Console for your project: <UUID>
   ```
   *(If it doesn't appear immediately, send one message in chat to trigger the first App Check token request.)*
2. Copy `<UUID>` and register it in **Firebase Console → Build → App Check → Apps → `hearth-android` → Manage debug tokens**.
3. Never commit debug tokens or `google-services.json`.

## Running Pure-Kotlin Unit Tests

The `core/` package has zero Android or Firebase dependencies and validates every shared JSON test vector:

```bash
cd android
./gradlew testDebugUnitTest
```

If `shared/*.json` changes, re-sync the test resource copies with:

```bash
cd android
./scripts/sync-shared-vectors.sh
./gradlew testDebugUnitTest
```

## Notes for First Android Studio Build

All Firebase AI Logic calls are isolated in `android/app/src/main/java/com/frankzhu/hearthhybrid/ai/HybridAi.kt`. Search for `// VERIFY` in that file if any preview symbol in `firebase-ai:18.2.0` or `firebase-ai-ondevice:16.0.0-beta08` (such as package imports for `FirebaseAIOnDevice` or direct `response.inferenceSource` / `DownloadStatus` properties) needs adjustment against the resolved AARs.

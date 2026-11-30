# Hearth Hybrid for Android

The Kotlin and Jetpack Compose client uses `firebase-ai:18.2.0` and `firebase-ai-ondevice:16.0.0-beta08` for Gemini Nano via AICore and cloud Gemini. The app uses AICore's default model selection and displays model readiness in the **Nano** status chip.

## Run a debug build

1. Use Android Studio with JDK 17 and Android SDK 36. The repository includes the Gradle 8.13 wrapper properties. Configure Android Studio to use a local Gradle 8.13 distribution or generate the wrapper with an installed Gradle 8.13.

   ```bash
   cd android
   gradle wrapper --gradle-version 8.13
   ```

2. In your Firebase project with AI Logic enabled, download `google-services.json` for the Android app with package name `com.frankzhu.hearthhybrid`. Put it in `android/app/`. Git ignores the config file. Keep tokens and keystores out of Git.
3. Connect a physical phone with working AICore and USB debugging enabled, then run the `app` debug configuration. If the **Nano** chip offers **Get**, tap it and wait for **Nano ready**. Supported on-device models depend on the phone and its AICore model configuration. [Android Firebase AI Logic setup](https://firebase.google.com/docs/ai-logic/hybrid/android/get-started)
4. Look for the App Check debug token in Logcat with the `DebugAppCheckProvider` filter. A cloud request triggers the token exchange if needed. Register the token under **Firebase Console → App Check → Apps → Manage debug tokens** for the matching Android app. [Android App Check debug setup](https://firebase.google.com/docs/app-check/android/debug-provider)

Android Device Streaming or an emulator can exercise the cloud path when the on-device model is unavailable. A streamed Pixel 9 previously returned a cloud response. Nano remained unavailable on the streamed Pixel 10 and Galaxy S26. Use a compatible physical phone with functioning AICore to verify on-device inference. The **Why?** view shows the matched rule and reported inference side.

For sync, add a reachable HTTPS endpoint to the ignored `android/local.properties`.

```properties
SPRITE_URL=https://your-hearth-sprite.example.com
```

If your Sprite uses a registration key, also set `HEARTH_KEY` in the ignored `android/local.properties`. The emulator default is `http://10.0.2.2:8080`. Override the default cloud model (`gemini-3.8-flash`) with `CLOUD_MODEL_NAME` in the same file.

## Build and test

Run the following command from `android/` with the Firebase config and wrapper in place.

```bash
./gradlew testDebugUnitTest assembleDebug
```

Run `./scripts/sync-shared-vectors.sh` from `android/` after changing the shared JSON vectors.

## Code paths

- `app/src/main/java/com/frankzhu/hearthhybrid/ai/HybridAi.kt` defines the four Firebase AI Logic roles.
- `app/src/main/java/com/frankzhu/hearthhybrid/core/` contains the shared-policy port, fallback classifier and deterministic redactor.
- `app/src/main/java/com/frankzhu/hearthhybrid/data/` contains the Sprite client and AndroidKeyStore AES-256-GCM private note storage.
- The debug source set uses the App Check debug provider. The release source set uses Play Integrity.

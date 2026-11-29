package com.frankzhu.hearthhybrid

import android.app.Application
import android.util.Log
import com.frankzhu.hearthhybrid.ai.FirebaseHybridAiClient
import com.frankzhu.hearthhybrid.ai.HybridAiClient
import com.frankzhu.hearthhybrid.assistant.AssistantOrchestrator
import com.frankzhu.hearthhybrid.data.NetworkMonitor
import com.frankzhu.hearthhybrid.data.PrivateMemoryStore
import com.frankzhu.hearthhybrid.data.SpriteClient
import com.google.firebase.FirebaseApp

/**
 * Application entry point.
 * Initializes Firebase and installs Firebase App Check BEFORE any Firebase AI Logic call.
 */
class HearthApp : Application() {
    lateinit var hybridAi: HybridAiClient
        private set

    lateinit var networkMonitor: NetworkMonitor
        private set

    lateinit var spriteClient: SpriteClient
        private set

    lateinit var privateMemoryStore: PrivateMemoryStore
        private set

    lateinit var assistant: AssistantOrchestrator
        private set

    override fun onCreate() {
        super.onCreate()

        try {
            FirebaseApp.initializeApp(this)
        } catch (t: Throwable) {
            Log.w(TAG, "FirebaseApp.initializeApp failed (missing google-services.json?): ${t.message}")
        }

        // Install App Check (Debug in debug builds, Play Integrity in release) BEFORE any AI call.
        AppCheckInstaller.install(this)

        hybridAi = FirebaseHybridAiClient(
            cloudModelName = BuildConfig.CLOUD_MODEL_NAME,
        )
        networkMonitor = NetworkMonitor(this)
        spriteClient = SpriteClient(
            context = this,
            baseUrl = BuildConfig.SPRITE_URL,
            hearthKey = BuildConfig.HEARTH_KEY,
            appCheckTokenProvider = { AppCheckInstaller.getTokenOrNull() },
        )
        privateMemoryStore = PrivateMemoryStore(this)
        assistant = AssistantOrchestrator(
            aiClient = hybridAi,
            spriteClient = spriteClient,
        )
    }

    companion object {
        private const val TAG = "HearthApp"
    }
}

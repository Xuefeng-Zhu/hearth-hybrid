package com.frankzhu.hearthhybrid

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import kotlinx.coroutines.tasks.await

/**
 * Debug-build Firebase App Check installer.
 * Installs [DebugAppCheckProviderFactory] before any Firebase AI Logic call so
 * Logcat prints the debug secret to register in Firebase Console -> App Check.
 */
object AppCheckInstaller {
    private const val TAG = "HearthAppCheck"

    fun install(context: Context) {
        if (FirebaseApp.getApps(context).isEmpty()) {
            Log.w(TAG, "FirebaseApp not initialized; add android/app/google-services.json")
            return
        }
        try {
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.i(TAG, "Installed DebugAppCheckProviderFactory (check Logcat for debug token)")
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to install Debug App Check provider: ${t.message}")
        }
    }

    suspend fun getTokenOrNull(): String? = try {
        FirebaseAppCheck.getInstance().getAppCheckToken(false).await().token
    } catch (_: Throwable) {
        null
    }
}

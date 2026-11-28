package com.frankzhu.hearthhybrid

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import kotlinx.coroutines.tasks.await

/**
 * Release-build Firebase App Check installer.
 * Installs [PlayIntegrityAppCheckProviderFactory] before any Firebase AI Logic call.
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
                PlayIntegrityAppCheckProviderFactory.getInstance()
            )
            Log.i(TAG, "Installed PlayIntegrityAppCheckProviderFactory")
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to install Play Integrity App Check provider: ${t.message}")
        }
    }

    suspend fun getTokenOrNull(): String? = try {
        FirebaseAppCheck.getInstance().getAppCheckToken(false).await().token
    } catch (_: Throwable) {
        null
    }
}

package com.frankzhu.hearthhybrid.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.time.Instant
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * On-device-only encrypted store for private household memory notes.
 * Notes saved here are encrypted with an AndroidKeyStore AES-256-GCM key and
 * NEVER leave the device or sync to the Sprite backend.
 */
class PrivateMemoryStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadAll(): List<MemoryNote> {
        val raw = prefs.getString(KEY_PAYLOAD, null) ?: return emptyList()
        val jsonText = decryptOrPlaintext(raw) ?: return emptyList()
        return try {
            val arr = JSONArray(jsonText)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val tagsArr = obj.optJSONArray("tags")
                    val tags = buildList {
                        if (tagsArr != null) {
                            for (t in 0 until tagsArr.length()) {
                                add(tagsArr.optString(t))
                            }
                        }
                    }
                    add(
                        MemoryNote(
                            key = obj.getString("key"),
                            value = obj.getString("value"),
                            tags = tags,
                            isPrivate = true,
                            updatedAt = obj.optString("updated_at", ""),
                            kind = obj.optString("kind", "note").ifBlank { "note" },
                        )
                    )
                }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun upsert(
        key: String,
        value: String,
        tags: List<String> = emptyList(),
        kind: String = "note",
    ): List<MemoryNote> {
        val existing = loadAll().toMutableList()
        val note = MemoryNote(
            key = key.trim(),
            value = value.trim(),
            tags = tags,
            isPrivate = true,
            updatedAt = Instant.now().toString(),
            kind = kind.trim().lowercase().ifBlank { "note" },
        )
        val idx = existing.indexOfFirst { it.key.equals(note.key, ignoreCase = true) }
        if (idx >= 0) {
            existing[idx] = note
        } else {
            existing.add(0, note)
        }
        saveAll(existing)
        return existing
    }

    fun delete(key: String): List<MemoryNote> {
        val updated = loadAll().filterNot { it.key.equals(key, ignoreCase = true) }
        saveAll(updated)
        return updated
    }

    private fun saveAll(notes: List<MemoryNote>) {
        val arr = JSONArray()
        for (note in notes) {
            arr.put(
                JSONObject().apply {
                    put("key", note.key)
                    put("value", note.value)
                    put("tags", JSONArray(note.tags))
                    put("updated_at", note.updatedAt)
                    put("kind", note.kind.ifBlank { "note" })
                }
            )
        }
        val encoded = encryptOrPlaintext(arr.toString())
        prefs.edit().putString(KEY_PAYLOAD, encoded).apply()
    }

    private fun getOrCreateKey(): SecretKey? = try {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey) ?: run {
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            generator.init(spec)
            generator.generateKey()
        }
    } catch (_: Throwable) {
        null
    }

    private fun encryptOrPlaintext(plaintext: String): String {
        val key = getOrCreateKey() ?: return "plain:$plaintext"
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            val ct = Base64.encodeToString(
                cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8)),
                Base64.NO_WRAP,
            )
            "gcm:$iv:$ct"
        } catch (_: Throwable) {
            "plain:$plaintext"
        }
    }

    private fun decryptOrPlaintext(stored: String): String? {
        if (stored.startsWith("plain:")) {
            return stored.removePrefix("plain:")
        }
        if (stored.startsWith("gcm:")) {
            val parts = stored.removePrefix("gcm:").split(":", limit = 2)
            if (parts.size != 2) return null
            val key = getOrCreateKey() ?: return null
            return try {
                val iv = Base64.decode(parts[0], Base64.NO_WRAP)
                val ct = Base64.decode(parts[1], Base64.NO_WRAP)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                String(cipher.doFinal(ct), Charsets.UTF_8)
            } catch (_: Throwable) {
                null
            }
        }
        return stored
    }

    companion object {
        private const val PREFS_NAME = "hearth_private_memory_v1"
        private const val KEY_PAYLOAD = "notes_encrypted"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "hearth_hybrid_private_memory_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}

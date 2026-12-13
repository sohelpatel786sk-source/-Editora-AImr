package com.example.data.social

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class OAuthTokens(
    val accessToken: String,
    val refreshToken: String = "",
    val expiresAtEpochMs: Long = 0L,
    val externalAccountId: String = "",
    val handle: String = "",
    val displayName: String = ""
)

/**
 * Stores OAuth tokens strictly on-device encrypted with Android Keystore AES-GCM.
 * Raw access/refresh tokens are never written to Firestore.
 */
class SocialTokenStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + cipherBytes.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String? {
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            val ivLen = combined[0].toInt() and 0xFF
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val cipherBytes = combined.copyOfRange(1 + ivLen, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun saveTokens(userId: String, platform: String, tokens: OAuthTokens) {
        val json = JSONObject().apply {
            put("accessToken", tokens.accessToken)
            put("refreshToken", tokens.refreshToken)
            put("expiresAtEpochMs", tokens.expiresAtEpochMs)
            put("externalAccountId", tokens.externalAccountId)
            put("handle", tokens.handle)
            put("displayName", tokens.displayName)
        }.toString()
        prefs.edit().putString("${userId}_$platform", encrypt(json)).apply()
    }

    fun getTokens(userId: String, platform: String): OAuthTokens? {
        val raw = prefs.getString("${userId}_$platform", null) ?: return null
        val decrypted = decrypt(raw) ?: return null
        return try {
            val obj = JSONObject(decrypted)
            val access = obj.optString("accessToken", "")
            if (access.isBlank()) return null
            OAuthTokens(
                accessToken = access,
                refreshToken = obj.optString("refreshToken", ""),
                expiresAtEpochMs = obj.optLong("expiresAtEpochMs", 0L),
                externalAccountId = obj.optString("externalAccountId", ""),
                handle = obj.optString("handle", ""),
                displayName = obj.optString("displayName", "")
            )
        } catch (_: Exception) {
            null
        }
    }

    fun removeTokens(userId: String, platform: String) {
        prefs.edit().remove("${userId}_$platform").apply()
    }

    fun clearAllForUser(userId: String) {
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith("${userId}_") }.forEach { editor.remove(it) }
        editor.apply()
    }

    fun savePendingPkce(state: String, platform: String, codeVerifier: String) {
        val json = JSONObject().apply {
            put("state", state)
            put("platform", platform)
            put("codeVerifier", codeVerifier)
        }.toString()
        prefs.edit().putString(KEY_PENDING_PKCE, encrypt(json)).apply()
    }

    fun consumePendingPkce(expectedState: String): Pair<String, String>? {
        val raw = prefs.getString(KEY_PENDING_PKCE, null) ?: return null
        prefs.edit().remove(KEY_PENDING_PKCE).apply()
        val decrypted = decrypt(raw) ?: return null
        return try {
            val obj = JSONObject(decrypted)
            if (obj.optString("state") != expectedState) return null
            obj.optString("platform") to obj.optString("codeVerifier")
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val PREFS_NAME = "ai_studio_social_oauth_vault"
        private const val KEY_ALIAS = "ai_studio_social_oauth_aes_key"
        private const val KEY_PENDING_PKCE = "pending_pkce_flow"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}

package com.gituploader.storage

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.gituploader.model.GhUser
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores the personal access token encrypted with an AES-256-GCM key that lives in the Android Keystore.
 * Only the ciphertext reaches SharedPreferences; the key never leaves the secure hardware/TEE.
 */
class SecureStore(context: Context) {
    private val prefs = context.getSharedPreferences("git_uploader", Context.MODE_PRIVATE)

    @Volatile
    private var cached: String? = null

    val token: String?
        get() {
            cached?.let { return it }
            val blob = prefs.getString(KEY_TOKEN, null) ?: return null
            return try {
                decrypt(blob).also { cached = it }
            } catch (e: Exception) {
                // Key invalidated or data corrupted: treat as signed out.
                clear()
                null
            }
        }

    fun save(token: String, user: GhUser) {
        prefs.edit()
            .putString(KEY_TOKEN, encrypt(token))
            .putString(KEY_LOGIN, user.login)
            .putString(KEY_NAME, user.name)
            .putString(KEY_AVATAR, user.avatarUrl)
            .putInt(KEY_PUBLIC, user.publicRepos)
            .putInt(KEY_PRIVATE, user.privateRepos)
            .apply()
        cached = token
    }

    fun cachedUser(): GhUser? {
        val login = prefs.getString(KEY_LOGIN, null) ?: return null
        return GhUser(
            login = login,
            name = prefs.getString(KEY_NAME, null),
            avatarUrl = prefs.getString(KEY_AVATAR, null),
            publicRepos = prefs.getInt(KEY_PUBLIC, 0),
            privateRepos = prefs.getInt(KEY_PRIVATE, 0)
        )
    }

    fun clear() {
        cached = null
        prefs.edit().clear().apply()
        try {
            val ks = KeyStore.getInstance(ANDROID_KS).apply { load(null) }
            if (ks.containsAlias(ALIAS)) ks.deleteEntry(ALIAS)
        } catch (_: Exception) {
        }
    }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KS).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KS)
        gen.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        val c = Cipher.getInstance(TRANSFORM)
        c.init(Cipher.ENCRYPT_MODE, key())
        val ct = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(c.iv + ct, Base64.NO_WRAP)
    }

    private fun decrypt(blob: String): String {
        val raw = Base64.decode(blob, Base64.NO_WRAP)
        val iv = raw.copyOfRange(0, IV_LEN)
        val c = Cipher.getInstance(TRANSFORM)
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return String(c.doFinal(raw, IV_LEN, raw.size - IV_LEN), Charsets.UTF_8)
    }

    private companion object {
        const val ANDROID_KS = "AndroidKeyStore"
        const val ALIAS = "git_uploader_token_key"
        const val TRANSFORM = "AES/GCM/NoPadding"
        const val IV_LEN = 12
        const val KEY_TOKEN = "t"
        const val KEY_LOGIN = "login"
        const val KEY_NAME = "name"
        const val KEY_AVATAR = "avatar"
        const val KEY_PUBLIC = "pub"
        const val KEY_PRIVATE = "priv"
    }
}

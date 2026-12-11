package com.gituploader.data

import android.content.Context
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/** Stores the GitHub token encrypted (AES-256) using the Android Keystore. */
class TokenStore(context: Context) {
    private val prefs = EncryptedSharedPreferences.create(
        context, "git_uploader_secure",
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )
    var token: String?
        get() = prefs.getString("token", null)
        set(v) = prefs.edit { if (v == null) remove("token") else putString("token", v) }
    fun clear() { token = null }
}

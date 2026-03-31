package com.example.mapapp.auth

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.google.gson.Gson

object UserManager {
    private const val PREFS_NAME = "user_prefs"
    private const val SECURE_PREFS_NAME = "secure_user_prefs"
    private const val KEY_USER = "user"
    private const val KEY_ACCESS_TOKEN = "access_token"
    private const val KEY_REFRESH_TOKEN = "refresh_token"

    private lateinit var prefs: SharedPreferences
    private lateinit var securePrefs: SharedPreferences

    private val gson = Gson()
    private var currentUser: User? = null
    private val unauthorizedListeners = mutableListOf<() -> Unit>()

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        securePrefs = EncryptedSharedPreferences.create(
            context,
            SECURE_PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )

        migrateLegacyTokenIfNeeded()
    }

    fun addUnauthorizedListener(listener: () -> Unit) {
        unauthorizedListeners.add(listener)
    }

    fun removeUnauthorizedListener(listener: () -> Unit) {
        unauthorizedListeners.remove(listener)
    }

    fun notifyUnauthorized() {
        unauthorizedListeners.forEach { it() }
    }

    fun saveUser(user: User) {
        currentUser = user
        val userJson = gson.toJson(user)
        prefs.edit().putString(KEY_USER, userJson).apply()
    }

    fun loadUser(): User? {
        if (currentUser == null) {
            val userJson = prefs.getString(KEY_USER, null)
            currentUser = gson.fromJson(userJson, User::class.java)
        }
        return currentUser
    }

    fun signOut() {
        currentUser = null
        prefs.edit().remove(KEY_USER).apply()
        clearTokens()
    }

    fun saveTokens(tokens: SessionTokens) {
        val editor = securePrefs.edit().putString(KEY_ACCESS_TOKEN, tokens.accessToken)
        tokens.refreshToken?.let { editor.putString(KEY_REFRESH_TOKEN, it) }
        editor.apply()
    }

    fun updateTokensFromHeaders(headers: okhttp3.Headers) {
        val refreshedTokens = extractSessionTokens(
            headers = headers,
            fallbackRefreshToken = getRefreshToken()
        ) ?: return
        saveTokens(refreshedTokens)
    }

    fun getAccessToken(): String? {
        return securePrefs.getString(KEY_ACCESS_TOKEN, null)
    }

    fun getRefreshToken(): String? {
        return securePrefs.getString(KEY_REFRESH_TOKEN, null)
    }

    private fun clearTokens() {
        securePrefs.edit()
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_REFRESH_TOKEN)
            .apply()
    }

    private fun migrateLegacyTokenIfNeeded() {
        if (getAccessToken() != null) {
            return
        }

        val legacyToken = loadUser()?.idToken?.takeIf { it.isNotBlank() } ?: return
        saveTokens(SessionTokens(accessToken = legacyToken))
    }
}

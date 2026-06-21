package com.dmcdev.yama.auth

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import io.github.jan.supabase.auth.SessionManager
import io.github.jan.supabase.auth.user.UserSession
import kotlinx.serialization.json.Json

private const val SECURE_SESSION_PREFS_NAME = "secure_supabase_session"
private const val KEY_SUPABASE_SESSION = "supabase_session"

class SupabaseSecureSessionManager(context: Context) : SessionManager {
    private val securePrefs: SharedPreferences
    private val json = Json { ignoreUnknownKeys = true }

    init {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        securePrefs = EncryptedSharedPreferences.create(
            context,
            SECURE_SESSION_PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    override suspend fun saveSession(session: UserSession) {
        securePrefs.edit()
            .putString(KEY_SUPABASE_SESSION, json.encodeToString(UserSession.serializer(), session))
            .apply()
    }

    override suspend fun loadSession(): UserSession {
        val sessionJson = securePrefs.getString(KEY_SUPABASE_SESSION, null)
            ?: error("No session stored")
        return json.decodeFromString(UserSession.serializer(), sessionJson)
    }

    override suspend fun deleteSession() {
        securePrefs.edit().remove(KEY_SUPABASE_SESSION).apply()
    }
}

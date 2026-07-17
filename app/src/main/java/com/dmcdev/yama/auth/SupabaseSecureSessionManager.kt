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

class SupabaseSecureSessionManager(
    private val securePrefs: SharedPreferences,
) : SessionManager {
    fun hasPersistedSession(): Boolean = securePrefs.contains(KEY_SUPABASE_SESSION)
    private val json = Json { ignoreUnknownKeys = true }

    constructor(context: Context) : this(
        createSecurePrefs(context)
    )

    override suspend fun saveSession(session: UserSession) {
        securePrefs.edit()
            .putString(KEY_SUPABASE_SESSION, json.encodeToString(UserSession.serializer(), session))
            .apply()
    }

    override suspend fun loadSession(): UserSession {
        val sessionJson = securePrefs.getString(KEY_SUPABASE_SESSION, null)
            ?: throw IllegalStateException("No session found")
        return json.decodeFromString(UserSession.serializer(), sessionJson)
    }

    companion object {
        private fun createSecurePrefs(context: Context): SharedPreferences {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            return EncryptedSharedPreferences.create(
                context,
                SECURE_SESSION_PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }
    }

    override suspend fun deleteSession() {
        securePrefs.edit().remove(KEY_SUPABASE_SESSION).apply()
    }
}

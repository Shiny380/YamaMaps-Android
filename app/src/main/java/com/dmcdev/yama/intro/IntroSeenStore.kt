package com.dmcdev.yama.intro

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private const val INTRO_SEEN_DATASTORE_NAME = "intro_seen"
private const val INTRO_SEEN_KEY_PREFIX = "intro_seen_"

private val Context.introSeenDataStore: DataStore<Preferences> by preferencesDataStore(
    name = INTRO_SEEN_DATASTORE_NAME,
)

object IntroSeenStore {
    suspend fun hasSeenIntro(context: Context, userId: String): Boolean {
        return context.introSeenDataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .map { preferences ->
                hasSeenIntroFrom(preferences[introSeenPreferenceKey(userId)])
            }
            .first()
    }

    suspend fun markIntroSeen(context: Context, userId: String) {
        context.introSeenDataStore.edit { preferences ->
            preferences[introSeenPreferenceKey(userId)] = true
        }
    }

    suspend fun resetIntroSeen(context: Context, userId: String) {
        context.introSeenDataStore.edit { preferences ->
            preferences.remove(introSeenPreferenceKey(userId))
        }
    }

    private fun introSeenPreferenceKey(userId: String) =
        booleanPreferencesKey(introSeenPreferenceKeyNameFor(userId))

    internal fun introSeenPreferenceKeyNameFor(userId: String): String =
        "$INTRO_SEEN_KEY_PREFIX$userId"

    internal fun hasSeenIntroFrom(storedValue: Boolean?): Boolean = storedValue == true
}

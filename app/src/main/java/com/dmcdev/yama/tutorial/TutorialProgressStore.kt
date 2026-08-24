package com.dmcdev.yama.tutorial

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import java.io.IOException
import java.util.Base64

private const val TUTORIAL_PROGRESS_DATASTORE_NAME = "tutorial_progress"
private const val TUTORIAL_PROGRESS_KEY_PREFIX = "tutorial_complete_"
private const val TUTORIAL_STEP_KEY_PREFIX = "tutorial_step_"

private val Context.tutorialProgressDataStore: DataStore<Preferences> by preferencesDataStore(
    name = TUTORIAL_PROGRESS_DATASTORE_NAME,
)

interface TutorialProgressStore {
    suspend fun hasCompleted(userId: String, tutorialId: TutorialId): Boolean

    suspend fun markCompleted(userId: String, tutorialId: TutorialId)

    suspend fun loadStep(userId: String, tutorialId: TutorialId): Int?

    suspend fun saveStep(userId: String, tutorialId: TutorialId, stepIndex: Int)

    suspend fun reset(userId: String, tutorialId: TutorialId)
}

class DataStoreTutorialProgressStore(
    context: Context,
) : TutorialProgressStore {
    private val appContext = context.applicationContext

    override suspend fun hasCompleted(userId: String, tutorialId: TutorialId): Boolean {
        val preferences = appContext.tutorialProgressDataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .first()
        return preferences[tutorialProgressPreferenceKey(userId, tutorialId)] == true
    }

    override suspend fun markCompleted(userId: String, tutorialId: TutorialId) {
        appContext.tutorialProgressDataStore.edit { preferences ->
            preferences[tutorialProgressPreferenceKey(userId, tutorialId)] = true
            preferences.remove(tutorialStepPreferenceKey(userId, tutorialId))
        }
    }

    override suspend fun loadStep(userId: String, tutorialId: TutorialId): Int? =
        appContext.tutorialProgressDataStore.data
            .catch { exception ->
                if (exception is IOException) emit(emptyPreferences()) else throw exception
            }
            .first()[tutorialStepPreferenceKey(userId, tutorialId)]

    override suspend fun saveStep(userId: String, tutorialId: TutorialId, stepIndex: Int) {
        require(stepIndex >= 0) { "Tutorial step index must not be negative." }
        appContext.tutorialProgressDataStore.edit { preferences ->
            preferences[tutorialStepPreferenceKey(userId, tutorialId)] = stepIndex
        }
    }

    override suspend fun reset(userId: String, tutorialId: TutorialId) {
        appContext.tutorialProgressDataStore.edit { preferences ->
            preferences.remove(tutorialProgressPreferenceKey(userId, tutorialId))
            preferences.remove(tutorialStepPreferenceKey(userId, tutorialId))
        }
    }
}

internal fun tutorialProgressPreferenceKeyNameFor(userId: String, tutorialId: TutorialId): String {
    require(userId.isNotBlank()) { "Tutorial progress user ID must not be blank." }
    return "$TUTORIAL_PROGRESS_KEY_PREFIX${encodeKeyComponent(userId)}.${
        encodeKeyComponent(
            tutorialId.value
        )
    }"
}

private fun encodeKeyComponent(value: String): String = Base64.getUrlEncoder()
    .withoutPadding()
    .encodeToString(value.toByteArray(Charsets.UTF_8))

private fun tutorialProgressPreferenceKey(userId: String, tutorialId: TutorialId) =
    booleanPreferencesKey(tutorialProgressPreferenceKeyNameFor(userId, tutorialId))

private fun tutorialStepPreferenceKey(userId: String, tutorialId: TutorialId) =
    androidx.datastore.preferences.core.intPreferencesKey(
        "$TUTORIAL_STEP_KEY_PREFIX${encodeKeyComponent(userId)}.${encodeKeyComponent(tutorialId.value)}",
    )


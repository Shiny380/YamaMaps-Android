package com.dmcdev.yama.record.cloud

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.activitySyncPreferencesDataStore by preferencesDataStore(
    name = "activity_sync_preferences",
)

object ActivitySyncPreferencesStore {
    private val automaticSyncKey = booleanPreferencesKey("automatic_activity_syncing")

    fun automaticSyncFlow(context: Context): Flow<Boolean> =
        context.activitySyncPreferencesDataStore.data.map { it[automaticSyncKey] ?: false }

    suspend fun isAutomaticSyncEnabled(context: Context): Boolean =
        context.activitySyncPreferencesDataStore.data.map { it[automaticSyncKey] ?: false }.first()

    suspend fun setAutomaticSyncEnabled(context: Context, enabled: Boolean) {
        context.activitySyncPreferencesDataStore.edit { preferences ->
            preferences[automaticSyncKey] = enabled
        }
    }
}

package com.dmcdev.yama.profile

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import java.io.IOException

private const val PROFILE_CACHE_DATASTORE_NAME = "profile_cache"
private const val PROFILE_CACHE_LOG_TAG = "ProfileCacheStore"

private val Context.profileCacheDataStore by preferencesDataStore(
    name = PROFILE_CACHE_DATASTORE_NAME,
)

internal sealed interface CachedProfileState {
    data object Unknown : CachedProfileState
    data object NoProfile : CachedProfileState
    data class Profile(val profile: UserProfile) : CachedProfileState
}

internal interface ProfileCacheStore {
    suspend fun load(userId: String): CachedProfileState
    suspend fun saveProfile(userId: String, profile: UserProfile)
    suspend fun saveNoProfile(userId: String)
}

internal class DataStoreProfileCacheStore(
    private val context: Context,
) : ProfileCacheStore {
    override suspend fun load(userId: String): CachedProfileState {
        val normalizedUserId = userId.trim().takeIf { it.isNotEmpty() }
            ?: return CachedProfileState.Unknown
        val preferences = context.profileCacheDataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    Log.w(PROFILE_CACHE_LOG_TAG, "Failed to read profile cache.", exception)
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .first()
        return decodeSnapshots(preferences[snapshotsKey])[normalizedUserId]
            ?: CachedProfileState.Unknown
    }

    override suspend fun saveProfile(userId: String, profile: UserProfile) {
        updateSnapshot(userId, CachedProfileState.Profile(profile))
    }

    override suspend fun saveNoProfile(userId: String) {
        updateSnapshot(userId, CachedProfileState.NoProfile)
    }

    private suspend fun updateSnapshot(
        userId: String,
        state: CachedProfileState,
    ) {
        val normalizedUserId = userId.trim().takeIf { it.isNotEmpty() } ?: return
        context.profileCacheDataStore.edit { preferences ->
            val snapshots = decodeSnapshots(preferences[snapshotsKey]).toMutableMap()
            snapshots[normalizedUserId] = state
            preferences[snapshotsKey] = encodeSnapshots(snapshots)
        }
    }

    companion object {
        internal val snapshotsKey = stringPreferencesKey("profile_cache_snapshots_v1")

        internal fun decodeSnapshots(rawJson: String?): Map<String, CachedProfileState> {
            if (rawJson.isNullOrBlank()) return emptyMap()
            return runCatching {
                val root = JSONObject(rawJson)
                buildMap {
                    root.keys().forEach { userId ->
                        val snapshot = root.optJSONObject(userId) ?: return@forEach
                        if (!snapshot.has("exists")) return@forEach
                        when (snapshot.optBoolean("exists")) {
                            false -> put(userId, CachedProfileState.NoProfile)
                            true -> {
                                val profileObject =
                                    snapshot.optJSONObject("profile") ?: return@forEach
                                val id = profileObject.optString("id").takeIf { it.isNotBlank() }
                                    ?: return@forEach
                                val username =
                                    profileObject.optString("username").takeIf { it.isNotBlank() }
                                        ?: return@forEach
                                put(
                                    userId,
                                    CachedProfileState.Profile(
                                        UserProfile(
                                            id = id,
                                            username = username,
                                            displayName = profileObject.optionalString("display_name"),
                                            avatarPath = profileObject.optionalString("avatar_path"),
                                            bio = profileObject.optionalString("bio"),
                                            websiteUrl = profileObject.optionalString("website_url"),
                                        ),
                                    ),
                                )
                            }
                        }
                    }
                }
            }.getOrDefault(emptyMap())
        }

        internal fun encodeSnapshots(
            snapshots: Map<String, CachedProfileState>,
        ): String {
            val root = JSONObject()
            snapshots.forEach { (userId, state) ->
                when (state) {
                    CachedProfileState.Unknown -> Unit
                    CachedProfileState.NoProfile -> {
                        root.put(
                            userId,
                            JSONObject().put("exists", false),
                        )
                    }

                    is CachedProfileState.Profile -> {
                        val profile = state.profile
                        root.put(
                            userId,
                            JSONObject()
                                .put("exists", true)
                                .put(
                                    "profile",
                                    JSONObject()
                                        .put("id", profile.id)
                                        .put("username", profile.username)
                                        .putNullable("display_name", profile.displayName)
                                        .putNullable("avatar_path", profile.avatarPath)
                                        .putNullable("bio", profile.bio)
                                        .putNullable("website_url", profile.websiteUrl),
                                ),
                        )
                    }
                }
            }
            return root.toString()
        }
    }
}

private fun JSONObject.putNullable(key: String, value: String?): JSONObject =
    put(key, value ?: JSONObject.NULL)

private fun JSONObject.optionalString(key: String): String? =
    if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

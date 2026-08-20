package com.dmcdev.yama.subscriptions

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import java.io.IOException
import java.time.Instant

private const val ENTITLEMENTS_CACHE_DATASTORE_NAME = "entitlements_cache"
private const val LOG_TAG = "EntitlementsCacheStore"

private val Context.entitlementsCacheDataStore by preferencesDataStore(
    name = ENTITLEMENTS_CACHE_DATASTORE_NAME,
)

interface EntitlementsCacheStore {
    suspend fun load(userId: String, now: Instant): UserEntitlements

    suspend fun save(entitlements: UserEntitlements, userId: String)
}

class DataStoreEntitlementsCacheStore(
    private val context: Context,
) : EntitlementsCacheStore {
    override suspend fun load(userId: String, now: Instant): UserEntitlements {
        val normalizedUserId =
            normalizedEntitlementUserIdOrNull(userId) ?: return UserEntitlements.Free
        val preferences = context.entitlementsCacheDataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    Log.w(LOG_TAG, "Failed to read cached entitlements.", exception)
                    emit(androidx.datastore.preferences.core.emptyPreferences())
                } else {
                    throw exception
                }
            }
            .first()
        return decodeSnapshots(preferences[snapshotsKey])[normalizedUserId]
            ?.takeIf { it.hasActivePro(at = now) }
            ?: UserEntitlements.Free
    }

    override suspend fun save(entitlements: UserEntitlements, userId: String) {
        val normalizedUserId = normalizedEntitlementUserIdOrNull(userId) ?: return
        context.entitlementsCacheDataStore.edit { preferences ->
            val snapshots = decodeSnapshots(preferences[snapshotsKey]).toMutableMap()
            snapshots[normalizedUserId] = entitlements
            preferences[snapshotsKey] = encodeSnapshots(snapshots)
        }
    }

    companion object {
        internal val snapshotsKey = stringPreferencesKey("entitlement_cache_snapshots_v1")

        internal fun decodeSnapshots(rawJson: String?): Map<String, UserEntitlements> {
            if (rawJson.isNullOrBlank()) return emptyMap()

            return runCatching {
                val root = JSONObject(rawJson)
                buildMap {
                    root.keys().forEach { userId ->
                        val snapshot = root.optJSONObject(userId) ?: return@forEach
                        val isPro = snapshot.opt("is_pro") as? Boolean ?: return@forEach
                        put(
                            userId,
                            UserEntitlements(
                                isPro = isPro,
                                expiresAt = parseInstantOrNull(
                                    if (snapshot.isNull("expires_at")) {
                                        null
                                    } else {
                                        snapshot.optString("expires_at")
                                    },
                                ),
                                productId = normalizedProductIdOrNull(
                                    if (snapshot.isNull("product_id")) {
                                        null
                                    } else {
                                        snapshot.optString("product_id")
                                    },
                                ),
                            ),
                        )
                    }
                }
            }.getOrDefault(emptyMap())
        }

        internal fun encodeSnapshots(snapshots: Map<String, UserEntitlements>): String {
            val root = JSONObject()
            snapshots.forEach { (userId, entitlements) ->
                val normalizedUserId = normalizedEntitlementUserIdOrNull(userId) ?: return@forEach
                root.put(
                    normalizedUserId,
                    JSONObject().apply {
                        put("is_pro", entitlements.isPro)
                        put("expires_at", entitlements.expiresAt?.toString())
                        put("product_id", entitlements.productId)
                    },
                )
            }
            return root.toString()
        }
    }
}

internal fun normalizedEntitlementUserIdOrNull(userId: String): String? =
    userId.trim().ifEmpty { null }

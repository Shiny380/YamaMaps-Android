package com.dmcdev.yama.subscriptions

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.Instant

private const val GOOGLE_SUBSCRIPTION_QUEUE_LEGACY_DATASTORE_NAME = "google_subscription_queue"
private const val GOOGLE_SUBSCRIPTION_QUEUE_PREFS_NAME = "google_subscription_queue_secure"
private const val GOOGLE_SUBSCRIPTION_QUEUE_LOG_TAG = "GoogleSubscriptionQueue"
private const val GOOGLE_SUBSCRIPTION_QUEUE_STATE_KEY = "google_subscription_queue_v1"
private const val GOOGLE_SUBSCRIPTION_QUEUE_MIGRATED_KEY = "google_subscription_queue_migrated_v1"

private val Context.legacyGoogleSubscriptionQueueDataStore by preferencesDataStore(
    name = GOOGLE_SUBSCRIPTION_QUEUE_LEGACY_DATASTORE_NAME,
)

enum class GoogleSubscriptionFailureCategory {
    INVALID_REQUEST,
    UNAUTHORIZED,
    FORBIDDEN,
    ACCOUNT_MISMATCH,
    INVALID_RESPONSE,
    SERVER,
    NETWORK,
}

data class PendingGoogleSubscription(
    val token: String,
    val tokenHash: String,
    val userId: String,
    val createdAt: Instant,
    val attemptCount: Int = 0,
    val nextRetryAt: Instant = createdAt,
    val lastFailure: GoogleSubscriptionFailureCategory? = null,
)

interface GoogleSubscriptionQueueStore {
    suspend fun enqueue(
        userId: String,
        purchaseToken: String,
        force: Boolean = false
    ): PendingGoogleSubscription?

    suspend fun pendingFor(userId: String): List<PendingGoogleSubscription>

    suspend fun isSynced(userId: String, tokenHash: String): Boolean

    suspend fun recordFailure(pending: PendingGoogleSubscription): Boolean

    suspend fun markSynced(pending: PendingGoogleSubscription): Boolean
}

/** Stores raw Google purchase tokens only in Android Keystore-backed preferences. */
class EncryptedGoogleSubscriptionQueueStore(
    private val context: Context,
    private val now: () -> Instant = Instant::now,
) : GoogleSubscriptionQueueStore {
    private val mutationMutex = Mutex()
    private val securePrefs: SharedPreferences by lazy { createSecurePrefs(context) }
    private var hasClearedLegacyQueue = false

    override suspend fun enqueue(
        userId: String,
        purchaseToken: String,
        force: Boolean,
    ): PendingGoogleSubscription? = mutate { state ->
        val normalizedUserId =
            normalizedEntitlementUserIdOrNull(userId) ?: return@mutate state to null
        val token = purchaseToken.trim().ifEmpty { return@mutate state to null }
        val tokenHash = googlePurchaseTokenHash(token)
        val userPending = state.pending[normalizedUserId].orEmpty()
        userPending.firstOrNull { it.tokenHash == tokenHash }?.let { return@mutate state to it }
        if (!force && tokenHash in state.synced[normalizedUserId].orEmpty()) return@mutate state to null

        val pending = PendingGoogleSubscription(
            token = token,
            tokenHash = tokenHash,
            userId = normalizedUserId,
            createdAt = now(),
        )
        val nextSynced = state.synced.toMutableMap().apply {
            if (force) this[normalizedUserId] = get(normalizedUserId).orEmpty() - tokenHash
        }
        val nextPending = state.pending.toMutableMap().apply {
            this[normalizedUserId] = userPending + pending
        }
        QueueState(nextPending, nextSynced) to pending
    }

    override suspend fun pendingFor(userId: String): List<PendingGoogleSubscription> =
        read { state ->
            val normalizedUserId =
                normalizedEntitlementUserIdOrNull(userId) ?: return@read emptyList()
            state.pending[normalizedUserId].orEmpty()
                .filter { it.userId == normalizedUserId }
                .sortedBy { it.nextRetryAt }
        }

    override suspend fun isSynced(userId: String, tokenHash: String): Boolean = read { state ->
        val normalizedUserId = normalizedEntitlementUserIdOrNull(userId) ?: return@read false
        tokenHash in state.synced[normalizedUserId].orEmpty()
    }

    override suspend fun recordFailure(pending: PendingGoogleSubscription): Boolean =
        mutate { state ->
            val userId =
                normalizedEntitlementUserIdOrNull(pending.userId) ?: return@mutate state to false
            val current = state.pending[userId].orEmpty()
            if (current.none { it.tokenHash == pending.tokenHash }) return@mutate state to false
            val nextPending = state.pending.toMutableMap().apply {
                this[userId] =
                    current.map { if (it.tokenHash == pending.tokenHash) pending else it }
            }
            state.copy(pending = nextPending) to true
        }

    override suspend fun markSynced(pending: PendingGoogleSubscription): Boolean = mutate { state ->
        val userId =
            normalizedEntitlementUserIdOrNull(pending.userId) ?: return@mutate state to false
        val current = state.pending[userId].orEmpty()
        if (current.none { it.tokenHash == pending.tokenHash }) return@mutate state to false
        val nextPending = state.pending.toMutableMap().apply {
            val remaining = current.filterNot { it.tokenHash == pending.tokenHash }
            if (remaining.isEmpty()) remove(userId) else this[userId] = remaining
        }
        val nextSynced = state.synced.toMutableMap().apply {
            this[userId] = get(userId).orEmpty() + pending.tokenHash
        }
        QueueState(nextPending, nextSynced) to true
    }

    private suspend fun <T> read(block: (QueueState) -> T): T = withContext(Dispatchers.IO) {
        mutationMutex.withLock {
            ensureMigrated()
            block(decode(securePrefs.getString(GOOGLE_SUBSCRIPTION_QUEUE_STATE_KEY, null)))
        }
    }

    private suspend fun <T> mutate(block: (QueueState) -> Pair<QueueState, T>): T =
        withContext(Dispatchers.IO) {
            mutationMutex.withLock {
                ensureMigrated()
                val (updated, result) = block(
                    decode(securePrefs.getString(GOOGLE_SUBSCRIPTION_QUEUE_STATE_KEY, null)),
                )
                if (!securePrefs.edit()
                        .putString(GOOGLE_SUBSCRIPTION_QUEUE_STATE_KEY, encode(updated)).commit()
                ) {
                    throw IOException("Failed to persist encrypted purchase queue.")
                }
                result
            }
        }

    private suspend fun ensureMigrated() {
        if (!securePrefs.getBoolean(GOOGLE_SUBSCRIPTION_QUEUE_MIGRATED_KEY, false)) {
            val legacyState = context.legacyGoogleSubscriptionQueueDataStore.data.first()
                .let { decode(it[legacyQueueStateKey]) }
            if (!securePrefs.edit()
                    .putString(GOOGLE_SUBSCRIPTION_QUEUE_STATE_KEY, encode(legacyState))
                    .putBoolean(GOOGLE_SUBSCRIPTION_QUEUE_MIGRATED_KEY, true)
                    .commit()
            ) {
                throw IOException("Failed to migrate purchase queue to encrypted storage.")
            }
        }
        if (!hasClearedLegacyQueue) {
            hasClearedLegacyQueue = clearLegacyQueue()
        }
    }

    private suspend fun clearLegacyQueue(): Boolean = try {
        context.legacyGoogleSubscriptionQueueDataStore.edit { preferences ->
            preferences.remove(legacyQueueStateKey)
        }
        true
    } catch (error: IOException) {
        Log.w(GOOGLE_SUBSCRIPTION_QUEUE_LOG_TAG, "Failed to remove legacy purchase queue.", error)
        false
    }

    companion object {
        internal val legacyQueueStateKey = stringPreferencesKey(GOOGLE_SUBSCRIPTION_QUEUE_STATE_KEY)

        internal fun decode(raw: String?): QueueState = runCatching {
            val root = JSONObject(raw ?: return QueueState())
            val pending = buildMap {
                root.optJSONObject("pending")?.keys()?.forEach { userId ->
                    val records =
                        root.optJSONObject("pending")?.optJSONArray(userId) ?: return@forEach
                    val parsed = buildList {
                        for (index in 0 until records.length()) {
                            val row = records.optJSONObject(index) ?: continue
                            parsePending(row, userId)?.let(::add)
                        }
                    }
                    if (parsed.isNotEmpty()) put(userId, parsed)
                }
            }
            val synced = buildMap {
                root.optJSONObject("synced")?.keys()?.forEach { userId ->
                    val hashes =
                        root.optJSONObject("synced")?.optJSONArray(userId) ?: return@forEach
                    val parsed = buildSet {
                        for (index in 0 until hashes.length()) {
                            hashes.optString(index).takeIf { it.length == 64 }?.let(::add)
                        }
                    }
                    if (parsed.isNotEmpty()) put(userId, parsed)
                }
            }
            QueueState(pending, synced)
        }.getOrElse { QueueState() }

        internal fun encode(state: QueueState): String = JSONObject().apply {
            put("pending", JSONObject().apply {
                state.pending.forEach { (userId, records) ->
                    put(userId, JSONArray().apply {
                        records.forEach { record ->
                            put(JSONObject().apply {
                                put("token", record.token)
                                put("token_hash", record.tokenHash)
                                put("created_at", record.createdAt.toString())
                                put("attempt_count", record.attemptCount)
                                put("next_retry_at", record.nextRetryAt.toString())
                                put("last_failure", record.lastFailure?.name)
                            })
                        }
                    })
                }
            })
            put("synced", JSONObject().apply {
                state.synced.forEach { (userId, hashes) -> put(userId, JSONArray(hashes.toList())) }
            })
        }.toString()

        private fun parsePending(row: JSONObject, userId: String): PendingGoogleSubscription? {
            val normalizedUserId = normalizedEntitlementUserIdOrNull(userId) ?: return null
            val token = row.optString("token").trim().ifEmpty { return null }
            val tokenHash =
                row.optString("token_hash").takeIf { it == googlePurchaseTokenHash(token) }
                    ?: return null
            val createdAt = parseInstantOrNull(row.optString("created_at")) ?: return null
            val nextRetryAt = parseInstantOrNull(row.optString("next_retry_at")) ?: return null
            return PendingGoogleSubscription(
                token = token,
                tokenHash = tokenHash,
                userId = normalizedUserId,
                createdAt = createdAt,
                attemptCount = row.optInt("attempt_count", 0).coerceAtLeast(0),
                nextRetryAt = nextRetryAt,
                lastFailure = row.optString("last_failure").let {
                    runCatching { GoogleSubscriptionFailureCategory.valueOf(it) }.getOrNull()
                },
            )
        }

        private fun createSecurePrefs(context: Context): SharedPreferences {
            val masterKey = MasterKey.Builder(context.applicationContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            return EncryptedSharedPreferences.create(
                context.applicationContext,
                GOOGLE_SUBSCRIPTION_QUEUE_PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }
    }
}

internal data class QueueState(
    val pending: Map<String, List<PendingGoogleSubscription>> = emptyMap(),
    val synced: Map<String, Set<String>> = emptyMap(),
)

internal fun googlePurchaseTokenHash(token: String): String = MessageDigest.getInstance("SHA-256")
    .digest(token.toByteArray(StandardCharsets.UTF_8))
    .joinToString("") { "%02x".format(it) }

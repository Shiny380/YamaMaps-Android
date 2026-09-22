package com.dmcdev.yama.record.cloud

import android.util.Log
import com.dmcdev.yama.cloud.TransientActivity
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.record.ImportedRouteSaveResult
import com.dmcdev.yama.record.RecordedRoute
import com.dmcdev.yama.record.RouteGpxRepository
import com.dmcdev.yama.record.SavedRouteRecording
import com.dmcdev.yama.utils.getEntitlementsURL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

interface ActivityEntitlementDataSource {
    suspend fun hasActivePro(): Boolean
}

class ActivityEntitlementApi(private val httpClient: OkHttpClient) : ActivityEntitlementDataSource {
    override suspend fun hasActivePro(): Boolean = withContext(Dispatchers.IO) {
        try {
            httpClient.newCall(Request.Builder().url(getEntitlementsURL()).get().build()).execute()
                .use { response ->
                    val body = response.body.string()
                    if (!response.isSuccessful) throw mapActivityCloudException(response.code)
                    parseActivityEntitlementIsActive(body)
                }
        } catch (error: ActivityCloudException) {
            throw error
        } catch (error: java.io.IOException) {
            throw ActivityCloudException.NetworkFailure(error)
        }
    }
}

internal fun parseActivityEntitlementIsActive(
    body: String,
    now: Instant = Instant.now(),
): Boolean {
    val entitlement = runCatching { JSONObject(body) }.getOrNull() ?: return false
    val isPro = entitlement.opt("is_pro") as? Boolean ?: return false
    val expiry = entitlement.optString("expires_at")
        .takeIf(String::isNotBlank)
        ?.let { runCatching { Instant.parse(it) }.getOrNull() }
    return isPro && expiry?.isAfter(now) == true
}

private const val ACTIVITY_CLOUD_SYNC_TAG = "ActivityCloudSync"

private fun logActivityCloudSync(message: String) {
    runCatching { Log.d(ACTIVITY_CLOUD_SYNC_TAG, message) }
}

internal class ActivityCloudSyncCoordinator(
    private val routeRepository: RouteGpxRepository,
    private val stateStore: ActivityCloudStateStore,
    private val cloudApi: ActivityCloudDataSource,
    private val entitlementApi: ActivityEntitlementDataSource,
    private val summaryStore: ActivityCloudSummaryStore,
    private val automaticSyncEnabled: suspend () -> Boolean = { false },
    private val nowProvider: () -> Long = System::currentTimeMillis,
) {
    private val activityMutexes = ConcurrentHashMap<String, Mutex>()

    fun stateFor(userId: String, recording: SavedRouteRecording): ActivityCloudState? =
        stateStore.find(userId, recording)

    suspend fun reconcileRemoteSummaries(
        userId: String,
        regionRoot: NavRegion? = null,
    ): List<ActivityCloudSummary> {
        val summaries = cloudApi.list().activities
        summaryStore.save(userId, summaries, regionRoot)
        val remoteByActivityId = summaries.associateBy(ActivityCloudSummary::activityId)
        val remoteActivityIds = remoteByActivityId.keys
        val localStates = stateStore.all(userId)
        logActivityCloudSync(
            "Reconcile remote=${remoteActivityIds} local=${
                localStates.map { state ->
                    "${state.activityId}:${state.serverVersion}:${state.status}"
                }
            }",
        )
        localStates
            .filter { state ->
                state.serverVersion != null &&
                        state.status != ActivityCloudSyncStatus.DELETING &&
                        java.io.File(state.filePath).exists() &&
                        state.activityId !in remoteActivityIds
            }
            .forEach { state ->
                stateStore.replace(
                    userId,
                    state.copy(
                        syncedContentHash = null,
                        serverVersion = null,
                        status = ActivityCloudSyncStatus.REMOTE_MISSING,
                        lastError = "Cloud copy was deleted.",
                        retryCount = 0,
                        nextRetryAtEpochMs = null,
                    ),
                )
            }
        localStates
            .filter { state ->
                state.status == ActivityCloudSyncStatus.REMOTE_MISSING &&
                        java.io.File(state.filePath).exists()
            }
            .forEach { state ->
                remoteByActivityId[state.activityId]?.let { remote ->
                    stateStore.replace(
                        userId,
                        state.copy(
                            syncedContentHash = state.contentHash,
                            serverVersion = remote.version,
                            status = ActivityCloudSyncStatus.SYNCED,
                            lastError = null,
                            retryCount = 0,
                            nextRetryAtEpochMs = null,
                        ),
                    )
                }
            }
        logActivityCloudSync(
            "Reconcile result local=${
                stateStore.all(userId).map { state ->
                    "${state.activityId}:${state.serverVersion}:${state.status}"
                }
            }",
        )
        return summaries
    }

    fun cloudOnlySummaries(userId: String): List<ActivityCloudSummary> {
        val localActivityIds = stateStore.all(userId).map(ActivityCloudState::activityId).toSet()
        val remoteSummaries = summaryStore.load(userId)
        return remoteSummaries.filterNot { it.activityId in localActivityIds }
    }

    suspend fun restoreCloudActivity(
        userId: String,
        summary: ActivityCloudSummary,
        availableRegionsRoot: NavRegion?,
    ): ImportedRouteSaveResult {
        val gpxBytes = cloudApi.downloadGpx(summary.activityId)
        val restored = withContext(Dispatchers.IO) {
            routeRepository.restoreRouteFromCloudBytes(
                userId = userId,
                sourceBytes = gpxBytes,
                fileDisplayName = summary.name,
                availableRegionsRoot = availableRegionsRoot,
                fallbackRegionMetadata = resolveCloudActivityRegion(summary, availableRegionsRoot),
            )
        }
        withContext(Dispatchers.IO) {
            stateStore.registerRestored(
                userId,
                restored.recording,
                summary.activityId,
                summary.version
            )
        }
        return restored
    }

    internal suspend fun loadCloudOnlyActivity(
        summary: ActivityCloudSummary,
        availableRegionsRoot: NavRegion?,
    ): TransientActivity {
        val gpxBytes = cloudApi.downloadGpx(summary.activityId)
        val imported = withContext(Dispatchers.IO) {
            routeRepository.importRouteBytes(
                sourceBytes = gpxBytes,
                fileDisplayName = summary.name,
                availableRegionsRoot = availableRegionsRoot,
                fallbackRegionMetadata = resolveCloudActivityRegion(summary, availableRegionsRoot),
            )
        }
        return TransientActivity(
            cloudActivityId = summary.activityId,
            route = imported.route,
            cloudSummary = summary,
        )
    }

    suspend fun enableSync(userId: String, recording: SavedRouteRecording): ActivityCloudState =
        sync(userId, recording)

    suspend fun disableSync(userId: String, recording: SavedRouteRecording) {
        val state = stateStore.find(userId, recording) ?: return
        mutexFor(state.activityId).withLock {
            val latest = stateStore.find(userId, recording) ?: return@withLock
            if (latest.serverVersion == null) {
                stateStore.remove(userId, latest.activityId)
                return@withLock
            }
            try {
                cloudApi.delete(latest.activityId)
            } catch (_: ActivityCloudException.NotFound) {
                // Cloud copy is already gone, so local sync metadata can be removed.
            }
            stateStore.remove(userId, latest.activityId)
            summaryStore.remove(userId, latest.activityId)
        }
    }

    suspend fun onLocalRecordingSaved(
        userId: String,
        recording: SavedRouteRecording,
    ): ActivityCloudState? = if (automaticSyncEnabled()) {
        sync(userId, recording)
    } else {
        null
    }

    suspend fun refreshOnForeground(userId: String) {
        runCatching { reconcileRemoteSummaries(userId) }
        retryPendingDeletes(userId, nowProvider())
        syncAutomaticPending(userId)
    }

    suspend fun syncAutomaticPending(userId: String) {
        if (!automaticSyncEnabled()) return
        val recordingsByPath = withContext(Dispatchers.IO) {
            routeRepository.listAllSavedRecordingsForUser(userId)
                .associateBy { it.backingFile.absolutePath }
        }
        val now = nowProvider()
        stateStore.all(userId)
            .filter { state ->
                state.status == ActivityCloudSyncStatus.WAITING ||
                        state.status == ActivityCloudSyncStatus.PAUSED_PRO ||
                        (state.status == ActivityCloudSyncStatus.FAILED &&
                                state.retryCount < MAX_AUTOMATIC_RETRIES &&
                                (state.nextRetryAtEpochMs ?: Long.MAX_VALUE) <= now)
            }
            .mapNotNull { state -> recordingsByPath[state.filePath] }
            .forEach { recording -> sync(userId, recording) }
    }

    suspend fun retrySync(userId: String, recording: SavedRouteRecording): ActivityCloudState =
        sync(userId, recording)

    suspend fun updateAfterLocalEdit(
        userId: String,
        previousRecording: SavedRouteRecording,
        updatedRecording: SavedRouteRecording,
        forceSync: Boolean = false,
    ): ActivityCloudState? {
        stateStore.move(userId, previousRecording, updatedRecording)
        val state = stateStore.find(userId, updatedRecording) ?: return null
        return if (automaticSyncEnabled() || forceSync) {
            sync(userId, updatedRecording)
        } else {
            state.copy(
                contentHash = withContext(Dispatchers.IO) {
                    ActivityCloudStateStore.sha256(updatedRecording.backingFile.readBytes())
                },
                status = ActivityCloudSyncStatus.WAITING,
                lastError = null,
            ).also { stateStore.replace(userId, it) }
        }
    }

    suspend fun updateCloudOnlyActivityAndSync(
        userId: String,
        summary: ActivityCloudSummary,
        route: RecordedRoute,
        requestedName: String,
        requestedNotes: String,
    ): SavedRouteRecording {
        val editedRoute = route.copy(
            name = requestedName.trim(),
            notes = requestedNotes.takeUnless(String::isBlank).orEmpty(),
        )
        val recording = withContext(Dispatchers.IO) {
            routeRepository.saveRouteAsNewRecording(
                userId = userId,
                route = editedRoute,
                requestedFileName = editedRoute.name,
            )
        }
        withContext(Dispatchers.IO) {
            val hash = ActivityCloudStateStore.sha256(recording.backingFile.readBytes())
            stateStore.replace(
                userId,
                ActivityCloudState(
                    activityId = summary.activityId,
                    filePath = recording.backingFile.absolutePath,
                    contentHash = hash,
                    syncedContentHash = null,
                    serverVersion = summary.version,
                    status = ActivityCloudSyncStatus.WAITING,
                ),
            )
        }
        sync(userId, recording)
        return recording
    }

    suspend fun deleteActivity(
        userId: String,
        recording: SavedRouteRecording,
        deleteCloudCopy: Boolean = true,
    ): Boolean {
        val state = stateStore.find(userId, recording)
        if (deleteCloudCopy) {
            state?.let {
                stateStore.replace(
                    userId,
                    it.copy(status = ActivityCloudSyncStatus.DELETING, lastError = null)
                )
            }
        }
        val deleted =
            withContext(Dispatchers.IO) { routeRepository.deleteSavedRecording(userId, recording) }
        if (!deleted) return false
        if (!deleteCloudCopy || state?.serverVersion == null) {
            state?.let { stateStore.remove(userId, it.activityId) }
            return true
        }
        return try {
            cloudApi.delete(state.activityId)
            stateStore.remove(userId, state.activityId)
            summaryStore.remove(userId, state.activityId)
            true
        } catch (_: ActivityCloudException.NotFound) {
            stateStore.remove(userId, state.activityId)
            summaryStore.remove(userId, state.activityId)
            true
        } catch (error: ActivityCloudException.ProRequired) {
            stateStore.replace(
                userId,
                state.copy(
                    status = ActivityCloudSyncStatus.PAUSED_PRO,
                    lastError = error.message,
                    nextRetryAtEpochMs = null,
                ),
            )
            true
        } catch (error: Exception) {
            stateStore.replace(
                userId,
                state.withRetryFailure(error, nowProvider(), deleting = true)
            )
            true
        }
    }

    private suspend fun sync(userId: String, recording: SavedRouteRecording): ActivityCloudState {
        val initial = withContext(Dispatchers.IO) { stateStore.ensure(userId, recording) }
        return mutexFor(initial.activityId).withLock {
            val current = withContext(Dispatchers.IO) { stateStore.ensure(userId, recording) }
            val gpxBytes = withContext(Dispatchers.IO) { recording.backingFile.readBytes() }
            val hash = ActivityCloudStateStore.sha256(gpxBytes)
            val syncing = current.copy(
                contentHash = hash,
                status = ActivityCloudSyncStatus.SYNCING,
                lastError = null,
            )
            stateStore.replace(userId, syncing)
            try {
                if (!entitlementApi.hasActivePro()) {
                    return@withLock syncing.copy(
                        status = ActivityCloudSyncStatus.PAUSED_PRO,
                        lastError = "Active Pro subscription required to sync activities.",
                        nextRetryAtEpochMs = null,
                    ).also { stateStore.replace(userId, it) }
                }
                val response = if (syncing.serverVersion == null) {
                    logActivityCloudSync("Creating activity cloud copy id=${syncing.activityId}")
                    cloudApi.create(syncing.activityId, gpxBytes)
                } else if (syncing.syncedContentHash == hash) {
                    return@withLock syncing.copy(
                        status = ActivityCloudSyncStatus.SYNCED,
                        retryCount = 0,
                        nextRetryAtEpochMs = null,
                    ).also { stateStore.replace(userId, it) }
                } else {
                    cloudApi.replace(syncing.activityId, gpxBytes)
                }
                logActivityCloudSync(
                    "Activity sync succeeded id=${syncing.activityId} version=${response.version}",
                )
                syncing.copy(
                    serverVersion = response.version,
                    syncedContentHash = hash,
                    status = ActivityCloudSyncStatus.SYNCED,
                    lastError = null,
                    retryCount = 0,
                    nextRetryAtEpochMs = null,
                ).also { stateStore.replace(userId, it) }
            } catch (error: ActivityCloudException.ProRequired) {
                syncing.copy(
                    status = ActivityCloudSyncStatus.PAUSED_PRO,
                    lastError = error.message,
                    nextRetryAtEpochMs = null,
                ).also { stateStore.replace(userId, it) }
            } catch (error: Exception) {
                syncing.withRetryFailure(error, nowProvider()).also {
                    stateStore.replace(userId, it)
                }
            }
        }
    }

    private suspend fun retryPendingDeletes(userId: String, now: Long) {
        stateStore.all(userId)
            .filter { state ->
                (state.status == ActivityCloudSyncStatus.DELETING ||
                        (state.status == ActivityCloudSyncStatus.PAUSED_PRO && !java.io.File(state.filePath)
                            .exists())) &&
                        state.retryCount < MAX_AUTOMATIC_RETRIES &&
                        (state.nextRetryAtEpochMs ?: 0L) <= now
            }
            .forEach { state ->
                try {
                    cloudApi.delete(state.activityId)
                    stateStore.remove(userId, state.activityId)
                    summaryStore.remove(userId, state.activityId)
                } catch (_: ActivityCloudException.NotFound) {
                    stateStore.remove(userId, state.activityId)
                    summaryStore.remove(userId, state.activityId)
                } catch (error: ActivityCloudException.ProRequired) {
                    stateStore.replace(
                        userId,
                        state.copy(
                            status = ActivityCloudSyncStatus.PAUSED_PRO,
                            lastError = error.message,
                            nextRetryAtEpochMs = null,
                        ),
                    )
                } catch (error: Exception) {
                    stateStore.replace(userId, state.withRetryFailure(error, now, deleting = true))
                }
            }
    }

    private fun ActivityCloudState.withRetryFailure(
        error: Exception,
        now: Long,
        deleting: Boolean = false,
    ): ActivityCloudState {
        if (error !is ActivityCloudException.NetworkFailure &&
            error !is ActivityCloudException.ServerFailure
        ) {
            return copy(
                status = if (deleting) ActivityCloudSyncStatus.DELETING else ActivityCloudSyncStatus.FAILED,
                lastError = error.message,
                nextRetryAtEpochMs = null,
                retryCount = MAX_AUTOMATIC_RETRIES,
            )
        }
        val attempts = retryCount + 1
        val delayMs = RETRY_BASE_DELAY_MS * (1L shl (attempts - 1).coerceAtMost(5))
        return copy(
            status = if (deleting) ActivityCloudSyncStatus.DELETING else ActivityCloudSyncStatus.FAILED,
            lastError = error.message,
            retryCount = attempts,
            nextRetryAtEpochMs = now + delayMs,
        )
    }

    private fun mutexFor(activityId: String): Mutex =
        activityMutexes.getOrPut(activityId) { Mutex() }

    private companion object {
        const val MAX_AUTOMATIC_RETRIES = 5
        const val RETRY_BASE_DELAY_MS = 5_000L
    }
}

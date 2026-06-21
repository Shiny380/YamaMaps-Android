package com.dmcdev.yama.draw.cloud

import android.util.Log
import com.dmcdev.yama.draw.CanvasInfo
import com.dmcdev.yama.draw.DrawingCanvasSessionState
import com.dmcdev.yama.draw.DrawingGeoJsonExporter
import com.dmcdev.yama.draw.DrawingGeoJsonImporter
import com.dmcdev.yama.draw.ExportScope
import com.dmcdev.yama.draw.ExportableCanvasMetadata
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.SavedCanvasCloudDeleteState
import com.dmcdev.yama.draw.SavedCanvasCloudErrorCode
import com.dmcdev.yama.draw.SavedCanvasCloudState
import com.dmcdev.yama.draw.SavedCanvasCloudSyncStatus
import com.dmcdev.yama.draw.SavedCanvasPublishState
import com.dmcdev.yama.draw.SavedCanvasStore
import com.dmcdev.yama.draw.deepCopy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.OffsetDateTime
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.Boolean
import kotlin.Exception
import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlin.also
import kotlin.collections.List
import kotlin.collections.associateBy
import kotlin.collections.buildList
import kotlin.collections.containsKey
import kotlin.collections.copy
import kotlin.collections.firstOrNull
import kotlin.collections.forEach
import kotlin.collections.getOrPut
import kotlin.collections.isNotEmpty
import kotlin.collections.joinToString
import kotlin.collections.listOf
import kotlin.collections.map
import kotlin.collections.mapNotNull
import kotlin.collections.plusAssign
import kotlin.collections.toList
import kotlin.collections.toMap
import kotlin.compareTo
import kotlin.getOrElse
import kotlin.let
import kotlin.onFailure
import kotlin.requireNotNull
import kotlin.runCatching
import kotlin.sequences.associateBy
import kotlin.sequences.firstOrNull
import kotlin.sequences.mapNotNull
import kotlin.takeIf
import kotlin.takeUnless
import kotlin.text.associateBy
import kotlin.text.compareTo
import kotlin.text.firstOrNull
import kotlin.text.get
import kotlin.text.ifBlank
import kotlin.text.isNotBlank
import kotlin.text.isNullOrBlank
import kotlin.text.mapNotNull
import kotlin.text.orEmpty
import kotlin.to

private const val SYNC_TAG = "GeoJsonSync"

enum class GeoJsonSyncConflictAction {
    SYNC_LOCAL,
    COPY_AND_SYNC,
    OVERWRITE_LOCAL,
    OVERWRITE_CLOUD,
}

data class GeoJsonSyncPromptAction(
    val action: GeoJsonSyncConflictAction,
    val label: String,
)

data class GeoJsonSyncConflictPrompt(
    val title: String,
    val message: String,
    val actions: List<GeoJsonSyncPromptAction>,
)

data class GeoJsonSyncReconcileResult(
    val canvases: List<SavedCanvas>,
    val downloadedDocumentCount: Int = 0,
    val remoteMissingCount: Int = 0,
    val outOfDateCount: Int = 0,
    val conflictCount: Int = 0,
) {
    val userMessage: String?
        get() {
            val parts = buildList {
                if (downloadedDocumentCount > 0) {
                    add(
                        "Downloaded $downloadedDocumentCount cloud plan" +
                                if (downloadedDocumentCount == 1) "" else "s"
                    )
                }
                if (remoteMissingCount > 0) {
                    add(
                        "$remoteMissingCount missing cloud plan" +
                                if (remoteMissingCount == 1) " was" else "s were" +
                                        " kept locally"
                    )
                }
            }
            return parts.takeIf { it.isNotEmpty() }?.joinToString(separator = ". ", postfix = ".")
        }
}

fun SavedCanvas.toGeoJsonSyncConflictPrompt(): GeoJsonSyncConflictPrompt? =
    when (cloud.syncStatus) {
        SavedCanvasCloudSyncStatus.OUT_OF_DATE -> GeoJsonSyncConflictPrompt(
            title = "Cloud version changed",
            message = "A newer cloud version is available for this plan. Replace this local copy, or keep this version as a separate local plan before syncing the cloud version here.",
            actions = listOf(
                GeoJsonSyncPromptAction(
                    action = GeoJsonSyncConflictAction.SYNC_LOCAL,
                    label = "Sync local",
                ),
                GeoJsonSyncPromptAction(
                    action = GeoJsonSyncConflictAction.COPY_AND_SYNC,
                    label = "Copy and sync",
                ),
            ),
        )

        SavedCanvasCloudSyncStatus.CONFLICT -> GeoJsonSyncConflictPrompt(
            title = "Sync conflict",
            message = "This plan changed locally and in the cloud. Replace local changes, overwrite the cloud with this local version, or keep this local version as a separate plan before syncing the cloud version here.",
            actions = listOf(
                GeoJsonSyncPromptAction(
                    action = GeoJsonSyncConflictAction.OVERWRITE_LOCAL,
                    label = "Overwrite local",
                ),
                GeoJsonSyncPromptAction(
                    action = GeoJsonSyncConflictAction.OVERWRITE_CLOUD,
                    label = "Overwrite cloud",
                ),
                GeoJsonSyncPromptAction(
                    action = GeoJsonSyncConflictAction.COPY_AND_SYNC,
                    label = "Copy and sync",
                ),
            ),
        )

        else -> null
    }

interface GeoJsonPrivateCloudDataSource {
    suspend fun listPrivateDocuments(): GeoJsonPrivateDocumentListResponse

    suspend fun downloadPrivateDocument(documentId: String): String

    suspend fun createPrivateDocument(geoJson: String): GeoJsonPrivateDocumentUpsertResponse

    suspend fun updateOrRestorePrivateDocument(
        documentId: String,
        geoJson: String,
    ): GeoJsonPrivateDocumentUpsertResponse

    suspend fun deletePrivateDocument(documentId: String)
}

class GeoJsonSyncCoordinator(
    private val canvasRepository: SavedCanvasStore,
    private val cloudApi: GeoJsonPrivateCloudDataSource,
    private val drawingCanvasSession: DrawingCanvasSessionState,
    private val backgroundScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val uuidProvider: () -> String = { UUID.randomUUID().toString() },
) {
    private val docMutexes = ConcurrentHashMap<String, Mutex>()
    private val _changeToken = MutableStateFlow(0L)

    val changeToken: StateFlow<Long> = _changeToken.asStateFlow()

    suspend fun reconcileLibraryCanvases(userId: String): GeoJsonSyncReconcileResult {
        val remoteDocuments = cloudApi.listPrivateDocuments().documents
        val remoteById = remoteDocuments.associateBy(GeoJsonPrivateDocumentListItem::documentId)
        val localCanvases = canvasRepository.loadAllCanvases(userId)
        val localByActiveDocumentId = localCanvases.mapNotNull { canvas ->
            canvas.cloud.cloudDocumentId?.takeIf(String::isNotBlank)?.let { documentId ->
                documentId to canvas
            }
        }.toMap()

        var downloadedDocumentCount = 0
        var remoteMissingCount = 0
        var outOfDateCount = 0
        var conflictCount = 0
        var changed = false

        localCanvases.forEach { canvas ->
            val reconciled = when {
                !canvas.cloud.syncEnabled -> normalizeLocalOnlyCanvas(canvas)
                canvas.cloud.cloudDocumentId.isNullOrBlank() -> normalizePendingSyncCanvas(canvas)
                else -> {
                    val remote = remoteById[canvas.cloud.cloudDocumentId]
                    when {
                        remote == null -> {
                            remoteMissingCount += 1
                            convertToRemoteMissingLocalCanvas(canvas)
                        }

                        canvas.cloud.cloudVersion == null -> markDirtyPendingSync(canvas)
                        remote.version > canvas.cloud.cloudVersion -> {
                            if (canvas.cloud.cloudSyncDirty) {
                                conflictCount += 1
                                markConflict(canvas)
                            } else {
                                outOfDateCount += 1
                                markOutOfDate(canvas)
                            }
                        }

                        remote.version == canvas.cloud.cloudVersion && canvas.cloud.cloudSyncDirty ->
                            markDirtyPendingSync(canvas)

                        else -> markClean(canvas)
                    }
                }
            }

            if (reconciled != canvas) {
                canvasRepository.saveCanvas(reconciled)
                changed = true
            }
        }

        remoteDocuments.forEach { remote ->
            if (localByActiveDocumentId.containsKey(remote.documentId)) return@forEach
            val downloaded = runCatching { downloadMissingRemoteDocument(userId, remote) }
                .getOrElse { error ->
                    Log.w(
                        SYNC_TAG,
                        "Failed to auto-download private cloud document ${remote.documentId}",
                        error,
                    )
                    return@forEach
                }
            canvasRepository.saveCanvas(downloaded)
            downloadedDocumentCount += 1
            changed = true
        }

        if (changed) {
            bumpChangeToken()
        }

        return GeoJsonSyncReconcileResult(
            canvases = canvasRepository.loadAllCanvases(userId),
            downloadedDocumentCount = downloadedDocumentCount,
            remoteMissingCount = remoteMissingCount,
            outOfDateCount = outOfDateCount,
            conflictCount = conflictCount,
        )
    }

    suspend fun saveCanvasAndScheduleSync(
        userId: String,
        regionId: String,
        canvasId: String?,
        name: String,
        notes: String = "",
        drawings: List<MapDrawing>,
    ): SavedCanvas {
        val existingCanvas = canvasId?.let { existingId ->
            canvasRepository.loadCanvas(userId, regionId, existingId)
        }
        val now = nowProvider()
        val savedCanvas = if (existingCanvas != null) {
            existingCanvas.copy(
                info = CanvasInfo(
                    title = name,
                    notes = notes,
                ),
                updatedAtEpochMs = now,
                drawings = drawings.map { it.deepCopy() },
                cloud = existingCanvas.cloud.markLocalSave(),
            )
        } else {
            SavedCanvas(
                id = uuidProvider(),
                userId = userId,
                regionId = regionId,
                info = CanvasInfo(
                    title = name,
                    notes = notes,
                ),
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
                drawings = drawings.map { it.deepCopy() },
            )
        }
        persistCanvas(savedCanvas)
        if (savedCanvas.cloud.syncEnabled) {
            scheduleSync(
                userId = userId,
                regionId = regionId,
                canvasId = savedCanvas.id,
            )
        }
        return savedCanvas
    }

    suspend fun enableSync(
        userId: String,
        regionId: String,
        canvasId: String,
    ): SavedCanvas? {
        val canvas = canvasRepository.loadCanvas(userId, regionId, canvasId) ?: return null
        if (canvas.cloud.syncEnabled && canvas.cloud.syncStatus == SavedCanvasCloudSyncStatus.CLEAN) {
            return canvas
        }
        val updated = canvas.copy(
            cloud = canvas.cloud.copy(
                syncEnabled = true,
                cloudSyncDirty = true,
                syncStatus = SavedCanvasCloudSyncStatus.DIRTY,
                syncErrorCode = null,
                syncErrorMessage = null,
            ),
        )
        persistCanvas(updated)
        scheduleSync(userId, regionId, updated.id)
        return updated
    }

    suspend fun disableSync(
        userId: String,
        regionId: String,
        canvasId: String,
    ): SavedCanvas? {
        val canvas = canvasRepository.loadCanvas(userId, regionId, canvasId) ?: return null
        val documentId = canvas.cloud.cloudDocumentId ?: canvas.cloud.restorableCloudDocumentId
        if (documentId.isNullOrBlank()) {
            val updated = normalizeLocalOnlyCanvas(canvas)
            persistCanvas(updated)
            return updated
        }

        val lock = mutexFor(documentId)
        return lock.withLock {
            val latest =
                canvasRepository.loadCanvas(userId, regionId, canvasId) ?: return@withLock null
            val latestDocumentId =
                latest.cloud.cloudDocumentId ?: latest.cloud.restorableCloudDocumentId
                ?: return@withLock normalizeLocalOnlyCanvas(latest).also {
                    canvasRepository.saveCanvas(it)
                    bumpChangeToken()
                }
            val deleteResolution = resolveGeoJsonPrivateDeleteResolution(
                documentId = latestDocumentId,
                hasPublishedSnapshot = latest.publish.isPublished,
            )
            try {
                cloudApi.deletePrivateDocument(latestDocumentId)
                val updated = when (deleteResolution.mode) {
                    GeoJsonPrivateDeleteMode.FULL_DELETE -> normalizeLocalOnlyCanvas(
                        latest.copy(
                            cloud = latest.cloud.copy(
                                deletedAtEpochMs = nowProvider(),
                            ),
                        ),
                    )

                    GeoJsonPrivateDeleteMode.SOFT_DELETE_PUBLISHED -> latest.copy(
                        cloud = SavedCanvasCloudState(
                            syncEnabled = false,
                            cloudDocumentId = null,
                            cloudVersion = null,
                            cloudSyncDirty = false,
                            syncStatus = SavedCanvasCloudSyncStatus.LOCAL_ONLY,
                            syncErrorCode = null,
                            syncErrorMessage = null,
                            lastSyncAttemptAtEpochMs = latest.cloud.lastSyncAttemptAtEpochMs,
                            lastSyncSucceededAtEpochMs = latest.cloud.lastSyncSucceededAtEpochMs,
                            deleteState = SavedCanvasCloudDeleteState.SOFT_DELETED_PUBLISHED,
                            restorableCloudDocumentId = latestDocumentId,
                            deletedAtEpochMs = nowProvider(),
                        ),
                    )
                }
                canvasRepository.saveCanvas(updated)
                bumpChangeToken()
                updated
            } catch (error: Exception) {
                val failed = latest.copy(
                    cloud = latest.cloud.copy(
                        syncStatus = SavedCanvasCloudSyncStatus.ERROR,
                        syncErrorCode = error.toCloudErrorCode(),
                        syncErrorMessage = error.message,
                        lastSyncAttemptAtEpochMs = nowProvider(),
                    ),
                )
                canvasRepository.saveCanvas(failed)
                bumpChangeToken()
                throw error
            }
        }
    }

    suspend fun retrySync(
        userId: String,
        regionId: String,
        canvasId: String,
    ): SavedCanvas? {
        val canvas = canvasRepository.loadCanvas(userId, regionId, canvasId) ?: return null
        if (!canvas.cloud.syncEnabled) {
            return canvas
        }
        return syncCanvas(userId, regionId, canvasId)
    }

    suspend fun resolveConflict(
        userId: String,
        regionId: String,
        canvasId: String,
        action: GeoJsonSyncConflictAction,
    ): SavedCanvas? {
        val canvas = canvasRepository.loadCanvas(userId, regionId, canvasId) ?: return null
        val documentId = canvas.cloud.cloudDocumentId ?: return canvas
        val remote = cloudApi.listPrivateDocuments().documents
            .firstOrNull { it.documentId == documentId }
            ?: return convertToRemoteMissingLocalCanvas(canvas).also {
                canvasRepository.saveCanvas(it)
                bumpChangeToken()
            }
        return when (action) {
            GeoJsonSyncConflictAction.SYNC_LOCAL,
            GeoJsonSyncConflictAction.OVERWRITE_LOCAL -> overwriteLocalWithRemote(
                canvas = canvas,
                remote = remote,
            )

            GeoJsonSyncConflictAction.COPY_AND_SYNC -> {
                saveLocalConflictCopy(canvas)
                overwriteLocalWithRemote(canvas = canvas, remote = remote)
            }

            GeoJsonSyncConflictAction.OVERWRITE_CLOUD -> {
                val updated = canvas.copy(
                    cloud = canvas.cloud.copy(
                        cloudSyncDirty = true,
                        syncStatus = SavedCanvasCloudSyncStatus.DIRTY,
                        syncErrorCode = null,
                        syncErrorMessage = null,
                    ),
                )
                persistCanvas(updated)
                syncCanvas(
                    userId = updated.userId,
                    regionId = updated.regionId,
                    canvasId = updated.id,
                    ignoreRemoteVersionConflict = true,
                )
            }
        }
    }

    private fun scheduleSync(
        userId: String,
        regionId: String,
        canvasId: String,
    ) {
        backgroundScope.launch {
            runCatching {
                syncCanvas(userId = userId, regionId = regionId, canvasId = canvasId)
            }.onFailure { error ->
                Log.w(SYNC_TAG, "Background sync failed for canvas=$canvasId", error)
            }
        }
    }

    private suspend fun syncCanvas(
        userId: String,
        regionId: String,
        canvasId: String,
        ignoreRemoteVersionConflict: Boolean = false,
    ): SavedCanvas? {
        val canvas = canvasRepository.loadCanvas(userId, regionId, canvasId) ?: return null
        val lock = mutexFor(
            canvas.cloud.cloudDocumentId ?: canvas.cloud.restorableCloudDocumentId ?: canvas.id
        )
        return lock.withLock {
            val latestCanvas =
                canvasRepository.loadCanvas(userId, regionId, canvasId) ?: return@withLock null
            if (!latestCanvas.cloud.syncEnabled) {
                return@withLock latestCanvas
            }
            when {
                latestCanvas.cloud.cloudDocumentId.isNullOrBlank() &&
                        latestCanvas.cloud.canRestoreDeletedCloudDocument -> syncRestoredCanvas(
                    latestCanvas
                )

                latestCanvas.cloud.cloudDocumentId.isNullOrBlank() -> syncNewCanvas(latestCanvas)
                else -> syncExistingCanvas(
                    canvas = latestCanvas,
                    ignoreRemoteVersionConflict = ignoreRemoteVersionConflict,
                )
            }
        }
    }

    private suspend fun syncNewCanvas(canvas: SavedCanvas): SavedCanvas {
        val syncingCanvas = markSyncing(canvas)
        canvasRepository.saveCanvas(syncingCanvas)
        bumpChangeToken()
        val payload = buildCloudGeoJson(syncingCanvas)
        return try {
            val response = cloudApi.createPrivateDocument(payload)
            val latestLocal = loadCanvasByEitherId(
                userId = syncingCanvas.userId,
                regionId = syncingCanvas.regionId,
                canvasId = syncingCanvas.id,
                alternateCanvasId = response.documentId,
            ) ?: syncingCanvas
            val changedDuringUpload = latestLocal.updatedAtEpochMs != syncingCanvas.updatedAtEpochMs
            val merged = latestLocal.copy(
                id = response.documentId,
                cloud = latestLocal.cloud.copy(
                    syncEnabled = true,
                    cloudDocumentId = response.documentId,
                    cloudVersion = response.version,
                    cloudSyncDirty = changedDuringUpload,
                    syncStatus = if (changedDuringUpload) {
                        SavedCanvasCloudSyncStatus.DIRTY
                    } else {
                        SavedCanvasCloudSyncStatus.CLEAN
                    },
                    syncErrorCode = null,
                    syncErrorMessage = null,
                    lastSyncSucceededAtEpochMs = nowProvider(),
                    deleteState = SavedCanvasCloudDeleteState.NONE,
                    restorableCloudDocumentId = null,
                    deletedAtEpochMs = null,
                ),
            )
            canvasRepository.saveCanvas(
                canvas = merged,
                previousCanvasId = syncingCanvas.id,
            )
            drawingCanvasSession.replaceCanvasSourceId(
                oldCanvasId = syncingCanvas.id,
                newCanvasId = response.documentId,
            )
            bumpChangeToken()
            if (changedDuringUpload) {
                scheduleSync(merged.userId, merged.regionId, merged.id)
            }
            merged
        } catch (error: Exception) {
            handleSyncFailure(syncingCanvas, error)
        }
    }

    private suspend fun syncRestoredCanvas(canvas: SavedCanvas): SavedCanvas {
        val documentId = requireNotNull(canvas.cloud.restorableCloudDocumentId)
        val syncingCanvas = markSyncing(canvas)
        canvasRepository.saveCanvas(syncingCanvas)
        bumpChangeToken()
        val payload = buildCloudGeoJson(syncingCanvas)
        return try {
            val response = cloudApi.updateOrRestorePrivateDocument(documentId, payload)
            val latestLocal = loadCanvasByEitherId(
                userId = syncingCanvas.userId,
                regionId = syncingCanvas.regionId,
                canvasId = syncingCanvas.id,
                alternateCanvasId = response.documentId,
            ) ?: syncingCanvas
            val changedDuringUpload = latestLocal.updatedAtEpochMs != syncingCanvas.updatedAtEpochMs
            val merged = latestLocal.copy(
                id = response.documentId,
                cloud = latestLocal.cloud.copy(
                    syncEnabled = true,
                    cloudDocumentId = response.documentId,
                    cloudVersion = response.version,
                    cloudSyncDirty = changedDuringUpload,
                    syncStatus = if (changedDuringUpload) {
                        SavedCanvasCloudSyncStatus.DIRTY
                    } else {
                        SavedCanvasCloudSyncStatus.CLEAN
                    },
                    syncErrorCode = null,
                    syncErrorMessage = null,
                    lastSyncSucceededAtEpochMs = nowProvider(),
                    deleteState = SavedCanvasCloudDeleteState.NONE,
                    restorableCloudDocumentId = null,
                    deletedAtEpochMs = null,
                ),
            )
            canvasRepository.saveCanvas(
                canvas = merged,
                previousCanvasId = syncingCanvas.id,
            )
            if (changedDuringUpload) {
                scheduleSync(merged.userId, merged.regionId, merged.id)
            }
            bumpChangeToken()
            merged
        } catch (error: Exception) {
            handleSyncFailure(syncingCanvas, error)
        }
    }

    private suspend fun syncExistingCanvas(
        canvas: SavedCanvas,
        ignoreRemoteVersionConflict: Boolean,
    ): SavedCanvas {
        val documentId = requireNotNull(canvas.cloud.cloudDocumentId)
        val remote = cloudApi.listPrivateDocuments().documents
            .firstOrNull { it.documentId == documentId }
            ?: return convertToRemoteMissingLocalCanvas(canvas).also {
                canvasRepository.saveCanvas(it)
                bumpChangeToken()
            }

        val localVersion = canvas.cloud.cloudVersion
        if (!ignoreRemoteVersionConflict && localVersion != null && remote.version > localVersion) {
            val conflicted = if (canvas.cloud.cloudSyncDirty) {
                markConflict(canvas)
            } else {
                markOutOfDate(canvas)
            }
            canvasRepository.saveCanvas(conflicted)
            bumpChangeToken()
            return conflicted
        }
        if (!canvas.cloud.cloudSyncDirty && localVersion == remote.version) {
            val clean = markClean(canvas)
            canvasRepository.saveCanvas(clean)
            bumpChangeToken()
            return clean
        }

        val syncingCanvas = markSyncing(canvas)
        canvasRepository.saveCanvas(syncingCanvas)
        bumpChangeToken()
        val payload = buildCloudGeoJson(syncingCanvas)
        return try {
            val response = cloudApi.updateOrRestorePrivateDocument(documentId, payload)
            val latestLocal = loadCanvasByEitherId(
                userId = syncingCanvas.userId,
                regionId = syncingCanvas.regionId,
                canvasId = syncingCanvas.id,
                alternateCanvasId = response.documentId,
            ) ?: syncingCanvas
            val changedDuringUpload = latestLocal.updatedAtEpochMs != syncingCanvas.updatedAtEpochMs
            val merged = latestLocal.copy(
                cloud = latestLocal.cloud.copy(
                    syncEnabled = true,
                    cloudDocumentId = response.documentId,
                    cloudVersion = response.version,
                    cloudSyncDirty = changedDuringUpload,
                    syncStatus = if (changedDuringUpload) {
                        SavedCanvasCloudSyncStatus.DIRTY
                    } else {
                        SavedCanvasCloudSyncStatus.CLEAN
                    },
                    syncErrorCode = null,
                    syncErrorMessage = null,
                    lastSyncSucceededAtEpochMs = nowProvider(),
                    deleteState = SavedCanvasCloudDeleteState.NONE,
                    restorableCloudDocumentId = null,
                    deletedAtEpochMs = null,
                ),
            )
            canvasRepository.saveCanvas(merged)
            bumpChangeToken()
            if (changedDuringUpload) {
                scheduleSync(merged.userId, merged.regionId, merged.id)
            }
            merged
        } catch (error: Exception) {
            handleSyncFailure(syncingCanvas, error)
        }
    }

    private suspend fun overwriteLocalWithRemote(
        canvas: SavedCanvas,
        remote: GeoJsonPrivateDocumentListItem,
    ): SavedCanvas {
        val downloaded = downloadRemoteDocument(
            userId = canvas.userId,
            regionIdFallback = canvas.regionId,
            remote = remote,
            existingCanvas = canvas,
        )
        persistCanvas(downloaded)
        return downloaded
    }

    private suspend fun saveLocalConflictCopy(canvas: SavedCanvas) {
        val localCopy = canvas.copy(
            id = uuidProvider(),
            updatedAtEpochMs = nowProvider(),
            cloud = SavedCanvasCloudState(),
            publish = SavedCanvasPublishState(),
        ).deepCopy()
        persistCanvas(localCopy)
    }

    private suspend fun downloadMissingRemoteDocument(
        userId: String,
        remote: GeoJsonPrivateDocumentListItem,
    ): SavedCanvas = downloadRemoteDocument(
        userId = userId,
        regionIdFallback = null,
        remote = remote,
        existingCanvas = null,
    )

    private suspend fun downloadRemoteDocument(
        userId: String,
        regionIdFallback: String?,
        remote: GeoJsonPrivateDocumentListItem,
        existingCanvas: SavedCanvas?,
    ): SavedCanvas {
        val geoJson = cloudApi.downloadPrivateDocument(remote.documentId)
        val payload = DrawingGeoJsonImporter.parseGeoJson(
            geoJson = geoJson,
            fileDisplayName = null,
        )
        val now = nowProvider()
        return SavedCanvas(
            id = remote.documentId,
            userId = userId,
            regionId = payload.regionId.ifBlank { regionIdFallback.orEmpty() },
            info = payload.info,
            createdAtEpochMs = existingCanvas?.createdAtEpochMs ?: now,
            updatedAtEpochMs = now,
            drawings = payload.drawings.map { it.deepCopy() },
            cloud = SavedCanvasCloudState(
                syncEnabled = true,
                cloudDocumentId = remote.documentId,
                cloudVersion = remote.version,
                cloudSyncDirty = false,
                syncStatus = SavedCanvasCloudSyncStatus.CLEAN,
                lastSyncAttemptAtEpochMs = existingCanvas?.cloud?.lastSyncAttemptAtEpochMs,
                lastSyncSucceededAtEpochMs = now,
                deleteState = SavedCanvasCloudDeleteState.NONE,
            ),
            publish = existingCanvas?.publish ?: SavedCanvasPublishState(),
        )
    }

    private suspend fun loadCanvasByEitherId(
        userId: String,
        regionId: String,
        canvasId: String,
        alternateCanvasId: String?,
    ): SavedCanvas? = canvasRepository.loadCanvas(userId, regionId, canvasId)
        ?: alternateCanvasId?.takeUnless { it == canvasId }?.let { otherId ->
            canvasRepository.loadCanvas(userId, regionId, otherId)
        }

    private suspend fun handleSyncFailure(
        canvas: SavedCanvas,
        error: Exception,
    ): SavedCanvas {
        val failed = canvas.copy(
            cloud = canvas.cloud.copy(
                cloudSyncDirty = true,
                syncStatus = SavedCanvasCloudSyncStatus.ERROR,
                syncErrorCode = error.toCloudErrorCode(),
                syncErrorMessage = error.message,
                lastSyncAttemptAtEpochMs = nowProvider(),
            ),
        )
        persistCanvas(failed)
        throw error
    }

    private fun markSyncing(canvas: SavedCanvas): SavedCanvas = canvas.copy(
        cloud = canvas.cloud.copy(
            syncStatus = SavedCanvasCloudSyncStatus.SYNCING,
            syncErrorCode = null,
            syncErrorMessage = null,
            lastSyncAttemptAtEpochMs = nowProvider(),
        ),
    )

    private fun normalizePendingSyncCanvas(canvas: SavedCanvas): SavedCanvas =
        if (canvas.cloud.syncEnabled) {
            markDirtyPendingSync(canvas)
        } else {
            normalizeLocalOnlyCanvas(canvas)
        }

    private fun normalizeLocalOnlyCanvas(canvas: SavedCanvas): SavedCanvas = canvas.copy(
        cloud = canvas.cloud.copy(
            syncEnabled = false,
            cloudDocumentId = null,
            cloudVersion = null,
            cloudSyncDirty = false,
            syncStatus = SavedCanvasCloudSyncStatus.LOCAL_ONLY,
            syncErrorCode = null,
            syncErrorMessage = null,
            restorableCloudDocumentId = if (
                canvas.cloud.deleteState == SavedCanvasCloudDeleteState.SOFT_DELETED_PUBLISHED
            ) {
                canvas.cloud.restorableCloudDocumentId
            } else {
                null
            },
        ),
    )

    private fun convertToRemoteMissingLocalCanvas(canvas: SavedCanvas): SavedCanvas = canvas.copy(
        cloud = SavedCanvasCloudState(
            syncEnabled = false,
            cloudDocumentId = null,
            cloudVersion = null,
            cloudSyncDirty = false,
            syncStatus = SavedCanvasCloudSyncStatus.LOCAL_ONLY,
            syncErrorCode = null,
            syncErrorMessage = "Cloud copy disappeared. Kept this plan locally only.",
            lastSyncAttemptAtEpochMs = canvas.cloud.lastSyncAttemptAtEpochMs,
            lastSyncSucceededAtEpochMs = canvas.cloud.lastSyncSucceededAtEpochMs,
            deleteState = SavedCanvasCloudDeleteState.REMOTE_MISSING,
            restorableCloudDocumentId = null,
            deletedAtEpochMs = nowProvider(),
        ),
    )

    private fun markClean(canvas: SavedCanvas): SavedCanvas = canvas.copy(
        cloud = canvas.cloud.copy(
            cloudSyncDirty = false,
            syncStatus = SavedCanvasCloudSyncStatus.CLEAN,
            syncErrorCode = null,
            syncErrorMessage = null,
            deleteState = SavedCanvasCloudDeleteState.NONE,
        ),
    )

    private fun markDirtyPendingSync(canvas: SavedCanvas): SavedCanvas = canvas.copy(
        cloud = canvas.cloud.copy(
            cloudSyncDirty = true,
            syncStatus = SavedCanvasCloudSyncStatus.DIRTY,
            syncErrorCode = null,
            syncErrorMessage = null,
        ),
    )

    private fun markOutOfDate(canvas: SavedCanvas): SavedCanvas = canvas.copy(
        cloud = canvas.cloud.copy(
            cloudSyncDirty = false,
            syncStatus = SavedCanvasCloudSyncStatus.OUT_OF_DATE,
            syncErrorCode = null,
            syncErrorMessage = null,
        ),
    )

    private fun markConflict(canvas: SavedCanvas): SavedCanvas = canvas.copy(
        cloud = canvas.cloud.copy(
            cloudSyncDirty = true,
            syncStatus = SavedCanvasCloudSyncStatus.CONFLICT,
            syncErrorCode = null,
            syncErrorMessage = null,
        ),
    )

    private suspend fun persistCanvas(
        canvas: SavedCanvas,
        previousCanvasId: String? = null,
    ) {
        canvasRepository.saveCanvas(canvas, previousCanvasId)
        bumpChangeToken()
    }

    private fun buildCloudGeoJson(canvas: SavedCanvas): String =
        DrawingGeoJsonExporter.buildGeoJson(
            drawings = canvas.drawings,
            metadata = ExportableCanvasMetadata(
                regionId = canvas.regionId,
                canvasName = canvas.name,
                canvasNotes = canvas.notes,
                canvasId = null,
                exportedAt = OffsetDateTime.now().toString(),
            ),
            scope = ExportScope.EntireCanvas,
        )

    private fun mutexFor(documentId: String): Mutex =
        docMutexes.getOrPut(documentId) { Mutex() }

    private fun bumpChangeToken() {
        _changeToken.value += 1L
    }
}

private fun SavedCanvasCloudState.markLocalSave(): SavedCanvasCloudState = if (!syncEnabled) {
    this
} else {
    copy(
        cloudSyncDirty = true,
        syncStatus = SavedCanvasCloudSyncStatus.DIRTY,
        syncErrorCode = null,
        syncErrorMessage = null,
    )
}

private fun Exception.toCloudErrorCode(): SavedCanvasCloudErrorCode = when (this) {
    is GeoJsonCloudException.Unauthorized -> SavedCanvasCloudErrorCode.UNAUTHORIZED
    is GeoJsonCloudException.InvalidRequest -> SavedCanvasCloudErrorCode.INVALID_REQUEST
    is GeoJsonCloudException.NotFound -> SavedCanvasCloudErrorCode.NOT_FOUND
    is GeoJsonCloudException.DocumentTooLarge -> SavedCanvasCloudErrorCode.TOO_LARGE
    is GeoJsonCloudException.ServerFailure,
    is GeoJsonCloudException.UnexpectedResponse -> SavedCanvasCloudErrorCode.SERVER_ERROR

    is GeoJsonCloudException.NetworkFailure -> SavedCanvasCloudErrorCode.NETWORK_ERROR
    else -> SavedCanvasCloudErrorCode.UNKNOWN
}

private fun SavedCanvas.deepCopy(): SavedCanvas = copy(
    drawings = drawings.map { it.deepCopy() },
    publish = publish.copy(
        publishedBbox = publish.publishedBbox.toList(),
        publishedCentroid = publish.publishedCentroid.toList(),
    ),
)

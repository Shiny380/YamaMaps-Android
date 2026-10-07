package com.dmcdev.yama.draw.cloud

import android.util.Log
import com.dmcdev.yama.cloud.CloudOnlyPlanOrigin
import com.dmcdev.yama.cloud.TransientPlan
import com.dmcdev.yama.draw.CanvasInfo
import com.dmcdev.yama.draw.CloudOnlySaveDestination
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
import com.dmcdev.yama.draw.resolveCanvasSaveMode
import com.dmcdev.yama.offline.NavRegion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.OffsetDateTime
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

private const val SYNC_TAG = "GeoJsonSync"

private fun logGeoJsonSync(message: String) {
    runCatching { Log.d(SYNC_TAG, message) }
}

class GeoJsonShareLinkUnavailableException :
    IllegalStateException("This share link has expired or been revoked.")

data class GeoJsonShareLinkAccessLostEvent(
    val canvasId: String,
    val documentId: String,
    val wasActive: Boolean,
)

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
    val remoteMissingCount: Int = 0,
    val outOfDateCount: Int = 0,
    val conflictCount: Int = 0,
    val revokedShareLinkCount: Int = 0,
) {
    val userMessage: String?
        get() {
            val parts = buildList {
                if (remoteMissingCount > 0) {
                    add(
                        "$remoteMissingCount missing cloud plan" +
                                if (remoteMissingCount == 1) " was" else "s were" +
                                        " kept locally"
                    )
                }
                if (revokedShareLinkCount == 1) {
                    add("This share link has expired or been revoked")
                } else if (revokedShareLinkCount > 1) {
                    add("$revokedShareLinkCount shared plans are no longer accessible")
                }
            }
            return parts.takeIf { it.isNotEmpty() }?.joinToString(separator = ". ", postfix = ".")
        }
}

fun SavedCanvas.toGeoJsonSyncConflictPrompt(): GeoJsonSyncConflictPrompt? =
    when (cloud.syncStatus) {
        SavedCanvasCloudSyncStatus.OUT_OF_DATE -> GeoJsonSyncConflictPrompt(
            title = "Update available",
            message = "A newer cloud version is available for this plan. Sync to update this local copy.",
            actions = listOf(
                GeoJsonSyncPromptAction(
                    action = GeoJsonSyncConflictAction.SYNC_LOCAL,
                    label = "Sync",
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
                ).takeIf { canCopyOrExportCloudDocument() },
            ).filterNotNull(),
        )

        else -> null
    }

interface GeoJsonPrivateCloudDataSource {
    suspend fun listPrivateDocuments(): GeoJsonPrivateDocumentListResponse

    suspend fun getPrivateDocument(
        documentId: String,
        shareToken: String? = null,
    ): GeoJsonPrivateDocumentDetail

    suspend fun downloadPrivateDocument(
        documentId: String,
        shareToken: String? = null,
    ): String

    suspend fun createPrivateDocument(geoJson: String): GeoJsonPrivateDocumentUpsertResponse

    suspend fun updatePrivateDocument(
        documentId: String,
        geoJson: String,
        expectedVersion: Int? = null,
        shareToken: String? = null,
    ): GeoJsonPrivateDocumentUpsertResponse

    suspend fun deletePrivateDocument(documentId: String, expectedVersion: Int? = null)
}

class GeoJsonSyncCoordinator(
    private val canvasRepository: SavedCanvasStore,
    private val cloudApi: GeoJsonPrivateCloudDataSource,
    private val drawingCanvasSession: DrawingCanvasSessionState,
    private val summaryStore: GeoJsonCloudSummaryStore? = null,
    private val backgroundScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val uuidProvider: () -> String = { UUID.randomUUID().toString() },
) {
    private val docMutexes = ConcurrentHashMap<String, Mutex>()
    private val _changeToken = MutableStateFlow(0L)
    private val _shareLinkAccessLostEvents = MutableSharedFlow<GeoJsonShareLinkAccessLostEvent>(
        extraBufferCapacity = 1,
    )

    val changeToken: StateFlow<Long> = _changeToken.asStateFlow()
    val shareLinkAccessLostEvents: SharedFlow<GeoJsonShareLinkAccessLostEvent> =
        _shareLinkAccessLostEvents.asSharedFlow()

    private data class RemoteAccessResolution(
        val canvas: SavedCanvas,
        val remote: GeoJsonPrivateDocumentListItem?,
    )

    suspend fun reconcileLibraryCanvases(
        userId: String,
        regionRoot: NavRegion? = null,
    ): GeoJsonSyncReconcileResult {
        val remoteDocuments = cloudApi.listPrivateDocuments().documents
        summaryStore?.save(userId, remoteDocuments, regionRoot)
        val remoteById = remoteDocuments.associateBy(GeoJsonPrivateDocumentListItem::documentId)
        val localCanvases = canvasRepository.loadAllCanvases(userId)
        logGeoJsonSync(
            "Library reconcile remote=${remoteDocuments.map(GeoJsonPrivateDocumentListItem::documentId)} " +
                    "local=${
                        localCanvases.map { canvas ->
                            "${canvas.id}:${canvas.cloud.cloudDocumentId}:${canvas.cloud.syncStatus}"
                        }
                    }",
        )
        var remoteMissingCount = 0
        var outOfDateCount = 0
        var conflictCount = 0
        var revokedShareLinkCount = 0
        var changed = false

        for (canvas in localCanvases) {
            val documentId = canvas.cloud.cloudDocumentId
            val shareToken = canvas.cloud.shareToken?.takeIf(String::isNotBlank)
            var reconciled: SavedCanvas? = null

            when {
                !canvas.cloud.syncEnabled -> {
                    reconciled = normalizeLocalOnlyCanvas(canvas)
                }

                documentId.isNullOrBlank() -> {
                    reconciled = normalizePendingSyncCanvas(canvas)
                }

                shareToken == null -> {
                    val remote = remoteById[documentId]
                    if (remote == null) {
                        remoteMissingCount += 1
                        reconciled = convertToRemoteMissingLocalCanvas(canvas)
                    } else {
                        reconciled = reconcileCanvasAgainstRemote(canvas, remote)
                    }
                }

                remoteById[documentId] != null -> {
                    val directRemote = requireNotNull(remoteById[documentId])
                    var accessCanvas = canvas
                    var effectiveRemote = directRemote
                    try {
                        val tokenDetail = cloudApi.getPrivateDocument(documentId, shareToken)
                        val tokenRemote = tokenDetail.toPrivateDocumentSummary()
                        val tokenAddsAccess =
                            tokenRemote.permission.accessRank() > directRemote.permission.accessRank()
                        if (tokenAddsAccess) {
                            accessCanvas = canvas.copy(
                                cloud = canvas.cloud.copy(
                                    shareToken = shareToken,
                                    directPermission = directRemote.permission,
                                ),
                            )
                            effectiveRemote = tokenRemote
                        } else {
                            accessCanvas = canvas.copy(
                                cloud = canvas.cloud.copy(
                                    shareToken = null,
                                    directPermission = null,
                                ),
                            )
                            effectiveRemote = directRemote
                        }
                    } catch (error: GeoJsonCloudException.NotFound) {
                        accessCanvas = canvas.copy(
                            cloud = canvas.cloud.copy(
                                shareToken = null,
                                directPermission = null,
                            ),
                        )
                        effectiveRemote = directRemote
                    } catch (error: GeoJsonCloudException.InvalidRequest) {
                        accessCanvas = canvas.copy(
                            cloud = canvas.cloud.copy(
                                shareToken = null,
                                directPermission = null,
                            ),
                        )
                        effectiveRemote = directRemote
                    } catch (error: GeoJsonCloudException.NetworkFailure) {
                        accessCanvas = canvas.copy(
                            cloud = canvas.cloud.copy(directPermission = directRemote.permission),
                        )
                        effectiveRemote = directRemote.copy(
                            permission = if (
                                canvas.cloud.permission.accessRank() >
                                directRemote.permission.accessRank()
                            ) {
                                canvas.cloud.permission
                            } else {
                                directRemote.permission
                            },
                        )
                    }
                    reconciled = reconcileCanvasAgainstRemote(accessCanvas, effectiveRemote)
                }

                else -> {
                    try {
                        val tokenRemote = cloudApi
                            .getPrivateDocument(documentId, shareToken)
                            .toPrivateDocumentSummary()
                        val accessCanvas = canvas.copy(
                            cloud = canvas.cloud.copy(
                                shareToken = shareToken,
                                directPermission = null,
                            ),
                        )
                        reconciled = reconcileCanvasAgainstRemote(accessCanvas, tokenRemote)
                    } catch (error: GeoJsonCloudException.NetworkFailure) {
                        reconciled = canvas
                    } catch (error: GeoJsonCloudException.NotFound) {
                        removeRevokedLinkCanvas(canvas, bumpToken = false)
                        revokedShareLinkCount += 1
                        changed = true
                    } catch (error: GeoJsonCloudException.InvalidRequest) {
                        removeRevokedLinkCanvas(canvas, bumpToken = false)
                        revokedShareLinkCount += 1
                        changed = true
                    }
                }
            }

            reconciled?.let { updated ->
                when (updated.cloud.syncStatus) {
                    SavedCanvasCloudSyncStatus.OUT_OF_DATE -> outOfDateCount += 1
                    SavedCanvasCloudSyncStatus.CONFLICT -> conflictCount += 1
                    else -> Unit
                }
                if (updated != canvas) {
                    canvasRepository.saveCanvas(updated)
                    changed = true
                }
            }
        }

        if (changed) {
            bumpChangeToken()
        }

        val reconciledCanvases = canvasRepository.loadAllCanvases(userId)
        logGeoJsonSync(
            "Library reconcile result changed=$changed missing=$remoteMissingCount " +
                    "revokedLinks=$revokedShareLinkCount local=${
                        reconciledCanvases.map { canvas ->
                            "${canvas.id}:${canvas.cloud.cloudDocumentId}:${canvas.cloud.syncStatus}"
                        }
                    }",
        )
        return GeoJsonSyncReconcileResult(
            canvases = reconciledCanvases,
            remoteMissingCount = remoteMissingCount,
            outOfDateCount = outOfDateCount,
            conflictCount = conflictCount,
            revokedShareLinkCount = revokedShareLinkCount,
        )
    }

    private fun reconcileCanvasAgainstRemote(
        canvas: SavedCanvas,
        remote: GeoJsonPrivateDocumentListItem,
    ): SavedCanvas = when {
        canvas.cloud.cloudVersion == null -> markDirtyPendingSync(canvas, remote)

        remote.version > canvas.cloud.cloudVersion -> {
            if (canvas.cloud.cloudSyncDirty) {
                markConflict(canvas, remote)
            } else {
                markOutOfDate(canvas, remote)
            }
        }

        remote.version == canvas.cloud.cloudVersion && canvas.cloud.cloudSyncDirty ->
            markDirtyPendingSync(canvas, remote)

        else -> markClean(canvas, remote)
    }.withPublishedSlug(remote.publishedSlug)

    suspend fun cloudOnlySummaries(
        userId: String,
        regionRoot: NavRegion? = null,
    ): List<GeoJsonPrivateDocumentListItem> {
        summaryStore?.refreshInferredRegions(userId, regionRoot)
        val localDocumentIds = canvasRepository.loadAllCanvases(userId)
            .mapNotNull { it.cloud.cloudDocumentId?.takeIf(String::isNotBlank) }
            .toSet()
        val remoteSummaries = summaryStore?.load(userId).orEmpty()
        val cloudOnly = remoteSummaries.filterNot { it.documentId in localDocumentIds }
        logGeoJsonSync(
            "Cloud-only plans remote=${remoteSummaries.map(GeoJsonPrivateDocumentListItem::documentId)} " +
                    "linkedLocal=$localDocumentIds result=${
                        cloudOnly.map(
                            GeoJsonPrivateDocumentListItem::documentId
                        )
                    }",
        )
        return cloudOnly
    }

    suspend fun openShareLink(
        userId: String,
        link: PendingGeoJsonShareLink,
    ): SavedCanvas {
        val existingCanvases = canvasRepository.loadAllCanvases(userId)
        val matchingCanvases = existingCanvases.filter {
            it.cloud.cloudDocumentId == link.documentId || it.id == link.documentId
        }
        val existing = matchingCanvases.maxByOrNull(SavedCanvas::updatedAtEpochMs)

        suspend fun removeMatchingCachedLinkIfDirectAccessIsConfirmedAbsent() {
            val cached = existing?.takeIf { canvas ->
                canvas.cloud.cloudDocumentId == link.documentId &&
                        canvas.cloud.shareToken == link.token
            } ?: return
            val directLookup = runCatching { cloudApi.listPrivateDocuments() }
            if (directLookup.isSuccess &&
                directLookup.getOrThrow().documents.none { it.documentId == link.documentId }
            ) {
                removeRevokedLinkCanvas(cached)
            }
        }

        val detail = try {
            cloudApi.getPrivateDocument(
                documentId = link.documentId,
                shareToken = link.token,
            )
        } catch (error: GeoJsonCloudException.NetworkFailure) {
            val cached = existing?.takeIf { canvas ->
                val alreadyUsesThisToken = canvas.cloud.shareToken == link.token
                val directPermission = canvas.cloud.directPermission
                    ?: canvas.cloud.permission.takeIf { canvas.cloud.shareToken == null }
                val directAccessAlreadySufficient =
                    (directPermission?.accessRank() ?: 0) >=
                            GeoJsonDocumentPermission.EDITOR.accessRank()
                canvas.cloud.cloudDocumentId == link.documentId &&
                        (alreadyUsesThisToken || directAccessAlreadySufficient)
            }
            if (cached != null) {
                return cached
            }
            throw error
        } catch (error: GeoJsonCloudException.NotFound) {
            removeMatchingCachedLinkIfDirectAccessIsConfirmedAbsent()
            throw error
        } catch (error: GeoJsonCloudException.InvalidRequest) {
            removeMatchingCachedLinkIfDirectAccessIsConfirmedAbsent()
            throw error
        }

        val listedDirectRemote = runCatching {
            cloudApi.listPrivateDocuments().documents
                .firstOrNull { it.documentId == link.documentId }
        }.getOrNull()
        val directPermission = when {
            detail.ownerUserId == userId ||
                    detail.permission == GeoJsonDocumentPermission.MANAGER ->
                GeoJsonDocumentPermission.MANAGER

            else -> listedDirectRemote?.permission
        }
        val keepToken = directPermission == null ||
                detail.permission.accessRank() > directPermission.accessRank()
        val effectivePermission = if (keepToken) {
            detail.permission
        } else {
            directPermission ?: detail.permission
        }
        val effectiveRestrictions = detail.restrictions
        val remoteSummary = detail.toPrivateDocumentSummary().copy(
            permission = effectivePermission,
        )
        val accessCloudState = (existing?.cloud ?: SavedCanvasCloudState()).copy(
            syncEnabled = true,
            cloudDocumentId = detail.documentId,
            cloudSizeBytes = detail.sizeBytes,
            ownerUserId = detail.owner.userId,
            owner = detail.owner,
            permission = effectivePermission,
            shareToken = link.token.takeIf { keepToken },
            restrictions = effectiveRestrictions,
            directPermission = directPermission.takeIf { keepToken },
            deleteState = SavedCanvasCloudDeleteState.NONE,
            deletedAtEpochMs = null,
        )

        val now = nowProvider()
        val opened = if (existing?.cloud?.cloudSyncDirty == true) {
            reconcileCanvasAgainstRemote(
                canvas = existing.copy(cloud = accessCloudState),
                remote = remoteSummary,
            ).withPublishedSlug(detail.publishedSlug)
        } else {
            val payload = DrawingGeoJsonImporter.parseGeoJson(
                geoJson = detail.geoJson,
                fileDisplayName = null,
            )
            val targetRegionId = payload.regionId.ifBlank { existing?.regionId.orEmpty() }
            SavedCanvas(
                id = existing?.id ?: detail.documentId,
                userId = userId,
                regionId = targetRegionId,
                info = payload.info,
                createdAtEpochMs = existing?.createdAtEpochMs ?: now,
                updatedAtEpochMs = now,
                drawings = payload.drawings.map { it.deepCopy() },
                cloud = accessCloudState.copy(
                    cloudVersion = detail.version,
                    cloudSyncDirty = false,
                    syncStatus = SavedCanvasCloudSyncStatus.CLEAN,
                    syncErrorCode = null,
                    syncErrorMessage = null,
                    lastSyncSucceededAtEpochMs = now,
                ),
                publish = existing?.publish ?: SavedCanvasPublishState(),
            ).withPublishedSlug(detail.publishedSlug)
        }

        matchingCanvases.forEach { duplicate ->
            if (duplicate.id != opened.id || duplicate.regionId != opened.regionId) {
                canvasRepository.deleteCanvas(userId, duplicate.regionId, duplicate.id)
            }
        }
        if (existing != null && existing.regionId != opened.regionId) {
            canvasRepository.deleteCanvas(userId, existing.regionId, existing.id)
        }
        canvasRepository.saveCanvas(opened)
        bumpChangeToken()
        return opened
    }

    suspend fun restoreCloudOnlyPlan(
        userId: String,
        summary: GeoJsonPrivateDocumentListItem,
    ): SavedCanvas {
        val restored = downloadMissingRemoteDocument(userId, summary)
        canvasRepository.saveCanvas(restored)
        bumpChangeToken()
        return restored
    }

    internal suspend fun loadCloudOnlyPlan(summary: GeoJsonPrivateDocumentListItem): TransientPlan {
        val payload = downloadPrivatePayload(summary.documentId)
        return TransientPlan(
            cloudDocumentId = summary.documentId,
            regionId = payload.regionId,
            title = payload.info.title.orEmpty(),
            notes = payload.info.notes,
            drawings = payload.drawings.map { it.deepCopy() },
            cloudOnlyOrigin = summary.toCloudOnlyPlanOrigin(),
        )
    }

    suspend fun createCanvasCopyAndScheduleSync(
        userId: String,
        source: SavedCanvas,
        name: String,
        enableSync: Boolean,
    ): SavedCanvas {
        if (!source.canCopyOrExportCloudDocument()) {
            throw GeoJsonCopyRestrictedException()
        }
        val now = nowProvider()
        val copied = buildNewLocalCanvas(
            userId = userId,
            regionId = source.regionId,
            name = name,
            notes = source.notes,
            drawings = source.drawings,
            now = now,
            syncEnabled = enableSync,
        )
        persistCanvas(copied)
        if (copied.cloud.syncEnabled) {
            scheduleSync(
                userId = copied.userId,
                regionId = copied.regionId,
                canvasId = copied.id,
            )
        }
        return copied
    }

    suspend fun saveCanvasAndScheduleSync(
        userId: String,
        regionId: String,
        canvasId: String?,
        name: String,
        notes: String = "",
        drawings: List<MapDrawing>,
        cloudOnlyOrigin: CloudOnlyPlanOrigin? = null,
        cloudOnlySaveDestination: CloudOnlySaveDestination =
            CloudOnlySaveDestination.UPDATE_CLOUD_PLAN,
        syncLocalCopy: Boolean = false,
    ): SavedCanvas {
        val existingCanvas = canvasId?.let { existingId ->
            canvasRepository.loadCanvas(userId, regionId, existingId)
        }
        val now = nowProvider()
        val saveMode = resolveCanvasSaveMode(
            savedCanvas = existingCanvas,
            cloudOnlyOrigin = cloudOnlyOrigin,
        )
        val effectiveSaveDestination = saveMode.resolveDestination(cloudOnlySaveDestination)
        val isCreatingCopy =
            effectiveSaveDestination == CloudOnlySaveDestination.CREATE_LOCAL_COPY
        val canCreateCopy = existingCanvas?.canCopyOrExportCloudDocument()
            ?: cloudOnlyOrigin?.let { GEOJSON_DOCUMENT_RESTRICTION_COPY !in it.restrictions }
            ?: true
        if (isCreatingCopy && !canCreateCopy) {
            throw GeoJsonCopyRestrictedException()
        }
        val savedCanvas = when {
            existingCanvas != null && !saveMode.requiresCopy -> existingCanvas.copy(
                info = CanvasInfo(
                    title = name,
                    notes = notes,
                ),
                updatedAtEpochMs = now,
                drawings = drawings.map { it.deepCopy() },
                cloud = existingCanvas.cloud.markLocalSave(),
            )

            cloudOnlyOrigin != null &&
                    effectiveSaveDestination == CloudOnlySaveDestination.UPDATE_CLOUD_PLAN ->
                buildCloudOnlyCanvas(
                    userId = userId,
                    regionId = regionId,
                    info = CanvasInfo(title = name, notes = notes),
                    drawings = drawings,
                    origin = cloudOnlyOrigin,
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                ).let { seededCanvas ->
                    seededCanvas.copy(cloud = seededCanvas.cloud.markLocalSave())
                }

            else -> buildNewLocalCanvas(
                userId = userId,
                regionId = regionId,
                name = name,
                notes = notes,
                drawings = drawings,
                now = now,
                syncEnabled = isCreatingCopy && syncLocalCopy,
            )
        }
        persistCanvas(savedCanvas)
        val copiedSourceId = if (isCreatingCopy) {
            existingCanvas?.id ?: cloudOnlyOrigin?.documentId
        } else {
            null
        }
        copiedSourceId?.let { sourceId ->
            drawingCanvasSession.replaceCanvasSourceId(
                oldCanvasId = sourceId,
                newCanvasId = savedCanvas.id,
            )
        }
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
        val wasLegacySoftDeleted =
            canvas.cloud.deleteState == SavedCanvasCloudDeleteState.SOFT_DELETED_PUBLISHED
        val updated = canvas.withCloudState {
            copy(
                syncEnabled = true,
                cloudSyncDirty = true,
                syncStatus = SavedCanvasCloudSyncStatus.DIRTY,
                syncErrorCode = null,
                syncErrorMessage = null,
                deleteState = SavedCanvasCloudDeleteState.NONE,
            )
        }.let { normalized ->
            if (wasLegacySoftDeleted) {
                normalized.copy(publish = SavedCanvasPublishState())
            } else {
                normalized
            }
        }
        persistCanvas(updated)
        return syncCanvas(userId, regionId, updated.id) ?: updated
    }

    suspend fun disableSync(
        userId: String,
        regionId: String,
        canvasId: String,
    ): SavedCanvas? {
        val canvas = canvasRepository.loadCanvas(userId, regionId, canvasId) ?: return null
        val documentId = canvas.cloud.cloudDocumentId
        if (documentId.isNullOrBlank()) {
            return persistAndReturn(normalizeLocalOnlyCanvas(canvas))
        }

        val lock = mutexFor(documentId)
        return lock.withLock {
            val latest =
                canvasRepository.loadCanvas(userId, regionId, canvasId) ?: return@withLock null
            val latestDocumentId = latest.cloud.cloudDocumentId
                ?: return@withLock persistAndReturn(normalizeLocalOnlyCanvas(latest))
            try {
                if (latest.isSharedPlan()) {
                    throw IllegalStateException("Use Leave plan to remove a shared plan.")
                }
                cloudApi.deletePrivateDocument(
                    documentId = latestDocumentId,
                    expectedVersion = latest.cloud.cloudVersion,
                )
                summaryStore?.remove(userId, latestDocumentId)
                val updated = normalizeLocalOnlyCanvas(
                    latest.withCloudState {
                        copy(deletedAtEpochMs = nowProvider())
                    },
                ).copy(publish = SavedCanvasPublishState())
                persistAndReturn(updated)
            } catch (error: Exception) {
                persistCanvas(
                    latest.withCloudState {
                        copy(
                            syncStatus = SavedCanvasCloudSyncStatus.ERROR,
                            syncErrorCode = error.toCloudErrorCode(),
                            syncErrorMessage = error.message,
                            lastSyncAttemptAtEpochMs = nowProvider(),
                        )
                    },
                )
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

    suspend fun applyAvailableUpdate(
        userId: String,
        regionId: String,
        canvasId: String,
    ): SavedCanvas? {
        val canvas = canvasRepository.loadCanvas(userId, regionId, canvasId) ?: return null
        return applyAvailableUpdate(canvas)
    }

    private suspend fun applyAvailableUpdate(canvas: SavedCanvas): SavedCanvas {
        if (!canvas.cloud.syncEnabled ||
            canvas.cloud.syncStatus != SavedCanvasCloudSyncStatus.OUT_OF_DATE
        ) {
            return canvas
        }

        val documentId = canvas.cloud.cloudDocumentId ?: return canvas
        val access = resolveCurrentRemoteAccess(canvas)
        val remote = access.remote
        if (remote == null) {
            if (!canvas.cloud.shareToken.isNullOrBlank()) {
                removeRevokedLinkCanvas(canvas)
                throw GeoJsonShareLinkUnavailableException()
            }
            return persistAndReturn(convertToRemoteMissingLocalCanvas(canvas))
        }

        val accessCanvas = access.canvas
        if (accessCanvas.cloud.cloudSyncDirty) {
            return persistAndReturn(markConflict(accessCanvas, remote))
        }

        val localVersion = accessCanvas.cloud.cloudVersion
        if (localVersion != null && remote.version <= localVersion) {
            return persistAndReturn(markClean(accessCanvas, remote))
        }

        return overwriteLocalWithRemote(
            canvas = accessCanvas,
            remote = remote,
        )
    }

    suspend fun resolveConflict(
        userId: String,
        regionId: String,
        canvasId: String,
        action: GeoJsonSyncConflictAction,
    ): SavedCanvas? {
        val canvas = canvasRepository.loadCanvas(userId, regionId, canvasId) ?: return null
        if (action == GeoJsonSyncConflictAction.SYNC_LOCAL) {
            return applyAvailableUpdate(canvas)
        }

        val documentId = canvas.cloud.cloudDocumentId ?: return canvas
        val access = resolveCurrentRemoteAccess(canvas)
        val remote = access.remote
        if (remote == null) {
            if (!canvas.cloud.shareToken.isNullOrBlank()) {
                removeRevokedLinkCanvas(canvas)
                throw GeoJsonShareLinkUnavailableException()
            }
            return persistAndReturn(convertToRemoteMissingLocalCanvas(canvas))
        }
        val accessCanvas = access.canvas
        return when (action) {
            GeoJsonSyncConflictAction.SYNC_LOCAL -> accessCanvas

            GeoJsonSyncConflictAction.OVERWRITE_LOCAL -> overwriteLocalWithRemote(
                canvas = accessCanvas,
                remote = remote,
            )

            GeoJsonSyncConflictAction.COPY_AND_SYNC -> {
                if (!accessCanvas.canCopyOrExportCloudDocument()) {
                    throw GeoJsonCopyRestrictedException()
                }
                saveLocalConflictCopy(accessCanvas)
                overwriteLocalWithRemote(canvas = accessCanvas, remote = remote)
            }

            GeoJsonSyncConflictAction.OVERWRITE_CLOUD -> {
                val updated = accessCanvas.withCloudState {
                    copy(
                        cloudSyncDirty = true,
                        syncStatus = SavedCanvasCloudSyncStatus.DIRTY,
                        syncErrorCode = null,
                        syncErrorMessage = null,
                    )
                }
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
        val lock = mutexFor(canvas.cloud.cloudDocumentId ?: canvas.id)
        return lock.withLock {
            val latestCanvas =
                canvasRepository.loadCanvas(userId, regionId, canvasId) ?: return@withLock null
            if (!latestCanvas.cloud.syncEnabled) {
                return@withLock latestCanvas
            }
            when {
                latestCanvas.cloud.cloudDocumentId.isNullOrBlank() -> syncNewCanvas(latestCanvas)
                else -> syncExistingCanvas(
                    canvas = latestCanvas,
                    ignoreRemoteVersionConflict = ignoreRemoteVersionConflict,
                )
            }
        }
    }

    private suspend fun syncNewCanvas(canvas: SavedCanvas): SavedCanvas = performCloudUpsert(
        canvas = canvas,
        executeRequest = { payload -> cloudApi.createPrivateDocument(payload) },
        updateCanvasId = true,
        persistWithPreviousCanvasId = true,
        replaceCanvasSourceId = true,
        bumpBeforeReschedule = true,
    )

    private suspend fun syncExistingCanvas(
        canvas: SavedCanvas,
        ignoreRemoteVersionConflict: Boolean,
    ): SavedCanvas {
        val documentId = requireNotNull(canvas.cloud.cloudDocumentId)
        val access = resolveCurrentRemoteAccess(canvas)
        val remote = access.remote
        if (remote == null) {
            if (!canvas.cloud.shareToken.isNullOrBlank()) {
                removeRevokedLinkCanvas(canvas)
                throw GeoJsonShareLinkUnavailableException()
            }
            return persistAndReturn(convertToRemoteMissingLocalCanvas(canvas))
        }
        val accessCanvas = access.canvas
        val localVersion = accessCanvas.cloud.cloudVersion
        if (!remote.permission.canEditDocument) {
            return if (accessCanvas.cloud.cloudSyncDirty || localVersion != remote.version) {
                overwriteLocalWithRemote(canvas = accessCanvas, remote = remote)
            } else {
                persistAndReturn(markClean(accessCanvas, remote))
            }
        }
        if (!ignoreRemoteVersionConflict && localVersion != null && remote.version > localVersion) {
            val conflicted = if (accessCanvas.cloud.cloudSyncDirty) {
                markConflict(accessCanvas, remote)
            } else {
                markOutOfDate(accessCanvas, remote)
            }
            return persistAndReturn(conflicted)
        }
        if (!accessCanvas.cloud.cloudSyncDirty && localVersion == remote.version) {
            return persistAndReturn(markClean(accessCanvas, remote))
        }

        return try {
            performCloudUpsert(
                canvas = accessCanvas,
                executeRequest = { payload ->
                    cloudApi.updatePrivateDocument(
                        documentId = documentId,
                        geoJson = payload,
                        expectedVersion = if (ignoreRemoteVersionConflict) {
                            remote.version
                        } else {
                            localVersion ?: remote.version
                        },
                        shareToken = accessCanvas.cloud.shareToken,
                    )
                },
                updateCanvasId = false,
                persistWithPreviousCanvasId = false,
                replaceCanvasSourceId = false,
                bumpBeforeReschedule = true,
                propagateConflict = true,
                propagateNotFound = !accessCanvas.cloud.shareToken.isNullOrBlank(),
            )
        } catch (error: GeoJsonCloudException.NotFound) {
            val refreshedAccess = resolveCurrentRemoteAccess(accessCanvas)
            if (refreshedAccess.remote == null) {
                removeRevokedLinkCanvas(accessCanvas)
                throw GeoJsonShareLinkUnavailableException()
            }
            return syncExistingCanvas(
                canvas = refreshedAccess.canvas,
                ignoreRemoteVersionConflict = ignoreRemoteVersionConflict,
            )
        } catch (error: GeoJsonCloudException.Conflict) {
            val refreshedAccess = resolveCurrentRemoteAccess(accessCanvas)
            val refreshedRemote = refreshedAccess.remote
            if (refreshedRemote == null) {
                if (!accessCanvas.cloud.shareToken.isNullOrBlank()) {
                    removeRevokedLinkCanvas(accessCanvas)
                    throw GeoJsonShareLinkUnavailableException()
                }
                return persistAndReturn(convertToRemoteMissingLocalCanvas(accessCanvas))
            }
            persistAndReturn(markConflict(refreshedAccess.canvas, refreshedRemote))
        }
    }

    private suspend fun performCloudUpsert(
        canvas: SavedCanvas,
        executeRequest: suspend (payload: String) -> GeoJsonPrivateDocumentUpsertResponse,
        updateCanvasId: Boolean,
        persistWithPreviousCanvasId: Boolean,
        replaceCanvasSourceId: Boolean,
        bumpBeforeReschedule: Boolean,
        propagateConflict: Boolean = false,
        propagateNotFound: Boolean = false,
    ): SavedCanvas {
        val syncingCanvas = markSyncing(canvas)
        persistCanvas(syncingCanvas)
        val payload = buildCloudGeoJson(syncingCanvas)
        return try {
            val response = executeRequest(payload)
            val latestLocal = loadCanvasByEitherId(
                userId = syncingCanvas.userId,
                regionId = syncingCanvas.regionId,
                canvasId = syncingCanvas.id,
                alternateCanvasId = response.documentId,
            ) ?: syncingCanvas
            val changedDuringUpload = latestLocal.updatedAtEpochMs != syncingCanvas.updatedAtEpochMs
            val merged = buildSuccessfulUpsertCanvas(
                latestLocal = latestLocal,
                response = response,
                changedDuringUpload = changedDuringUpload,
                updateCanvasId = updateCanvasId,
            )
            val previousCanvasId = syncingCanvas.id.takeIf {
                persistWithPreviousCanvasId
            }
            persistCanvasWithoutBump(merged, previousCanvasId = previousCanvasId)
            if (!merged.isLinkOnlyCloudAccess()) {
                summaryStore?.upsert(
                    userId = merged.userId,
                    summary = GeoJsonPrivateDocumentListItem(
                        documentId = response.documentId,
                        ownerUserId = merged.cloud.ownerUserId ?: merged.userId,
                        owner = merged.cloud.owner,
                        name = merged.name,
                        version = response.version,
                        permission = merged.cloud.directPermission ?: merged.cloud.permission,
                        sizeBytes = payload.toByteArray().size.toLong(),
                    ),
                )
            }
            if (replaceCanvasSourceId && merged.id != syncingCanvas.id) {
                drawingCanvasSession.replaceCanvasSourceId(
                    oldCanvasId = syncingCanvas.id,
                    newCanvasId = merged.id,
                )
            }
            if (bumpBeforeReschedule) {
                bumpChangeToken()
                maybeScheduleFollowUpSync(merged, changedDuringUpload)
                return merged
            }
            maybeScheduleFollowUpSync(merged, changedDuringUpload)
            bumpChangeToken()
            merged
        } catch (error: GeoJsonCloudException.Conflict) {
            if (propagateConflict) throw error
            handleSyncFailure(syncingCanvas, error)
        } catch (error: GeoJsonCloudException.NotFound) {
            if (propagateNotFound) throw error
            handleSyncFailure(syncingCanvas, error)
        } catch (error: Exception) {
            handleSyncFailure(syncingCanvas, error)
        }
    }

    private fun buildSuccessfulUpsertCanvas(
        latestLocal: SavedCanvas,
        response: GeoJsonPrivateDocumentUpsertResponse,
        changedDuringUpload: Boolean,
        updateCanvasId: Boolean,
    ): SavedCanvas = latestLocal.copy(
        id = if (updateCanvasId) response.documentId else latestLocal.id,
        cloud = latestLocal.cloud.copy(
            syncEnabled = true,
            cloudDocumentId = response.documentId,
            cloudVersion = response.version,
            cloudSizeBytes = latestLocal.cloud.cloudSizeBytes,
            ownerUserId = latestLocal.cloud.ownerUserId ?: latestLocal.userId,
            permission = latestLocal.cloud.permission,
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
            deletedAtEpochMs = null,
        ),
    )

    private fun maybeScheduleFollowUpSync(
        canvas: SavedCanvas,
        changedDuringUpload: Boolean,
    ) {
        if (changedDuringUpload) {
            scheduleSync(canvas.userId, canvas.regionId, canvas.id)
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
        return persistAndReturn(downloaded)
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
        val payload = downloadPrivatePayload(
            documentId = remote.documentId,
            shareToken = existingCanvas?.cloud?.shareToken,
        )
        val now = nowProvider()
        return buildCloudOnlyCanvas(
            userId = userId,
            regionId = payload.regionId.ifBlank { regionIdFallback.orEmpty() },
            info = payload.info,
            drawings = payload.drawings,
            origin = remote.toCloudOnlyPlanOrigin(),
            createdAtEpochMs = existingCanvas?.createdAtEpochMs ?: now,
            updatedAtEpochMs = now,
            existingCanvas = existingCanvas,
        )
    }

    private fun buildNewLocalCanvas(
        userId: String,
        regionId: String,
        name: String,
        notes: String,
        drawings: List<MapDrawing>,
        now: Long,
        syncEnabled: Boolean,
    ): SavedCanvas = SavedCanvas(
        id = uuidProvider(),
        userId = userId,
        regionId = regionId,
        info = CanvasInfo(title = name, notes = notes),
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
        drawings = drawings.map { it.deepCopy() },
        cloud = if (syncEnabled) {
            SavedCanvasCloudState(
                syncEnabled = true,
                cloudSyncDirty = true,
                syncStatus = SavedCanvasCloudSyncStatus.DIRTY,
            )
        } else {
            SavedCanvasCloudState()
        },
    )

    private fun buildCloudOnlyCanvas(
        userId: String,
        regionId: String,
        info: CanvasInfo,
        drawings: List<MapDrawing>,
        origin: CloudOnlyPlanOrigin,
        createdAtEpochMs: Long,
        updatedAtEpochMs: Long,
        existingCanvas: SavedCanvas? = null,
    ): SavedCanvas = SavedCanvas(
        id = origin.documentId,
        userId = userId,
        regionId = regionId,
        info = info,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs,
        drawings = drawings.map { it.deepCopy() },
        cloud = SavedCanvasCloudState(
            syncEnabled = true,
            cloudDocumentId = origin.documentId,
            cloudVersion = origin.version,
            cloudSizeBytes = origin.sizeBytes,
            ownerUserId = origin.ownerUserId,
            owner = origin.owner,
            permission = origin.permission,
            shareToken = existingCanvas?.cloud?.shareToken,
            restrictions = origin.restrictions,
            directPermission = existingCanvas?.cloud?.directPermission,
            cloudSyncDirty = false,
            syncStatus = SavedCanvasCloudSyncStatus.CLEAN,
            lastSyncAttemptAtEpochMs = existingCanvas?.cloud?.lastSyncAttemptAtEpochMs,
            lastSyncSucceededAtEpochMs = updatedAtEpochMs,
            deleteState = SavedCanvasCloudDeleteState.NONE,
        ),
        publish = existingCanvas?.publish ?: SavedCanvasPublishState(),
    ).withPublishedSlug(origin.publishedSlug)

    private suspend fun downloadPrivatePayload(
        documentId: String,
        shareToken: String? = null,
    ) = DrawingGeoJsonImporter.parseGeoJson(
        geoJson = cloudApi.downloadPrivateDocument(documentId, shareToken),
        fileDisplayName = null,
    )

    private suspend fun resolveCurrentRemoteAccess(
        canvas: SavedCanvas,
    ): RemoteAccessResolution {
        val documentId = requireNotNull(canvas.cloud.cloudDocumentId)
        val directRemote = cloudApi.listPrivateDocuments().documents
            .firstOrNull { it.documentId == documentId }
        val shareToken = canvas.cloud.shareToken?.takeIf(String::isNotBlank)
            ?: return RemoteAccessResolution(canvas = canvas, remote = directRemote)

        return try {
            val tokenRemote = cloudApi
                .getPrivateDocument(documentId, shareToken)
                .toPrivateDocumentSummary()
            val keepToken = directRemote == null ||
                    tokenRemote.permission.accessRank() > directRemote.permission.accessRank()
            if (keepToken) {
                RemoteAccessResolution(
                    canvas = canvas.copy(
                        cloud = canvas.cloud.copy(
                            shareToken = shareToken,
                            directPermission = directRemote?.permission,
                        ),
                    ),
                    remote = tokenRemote,
                )
            } else {
                RemoteAccessResolution(
                    canvas = canvas.copy(
                        cloud = canvas.cloud.copy(
                            shareToken = null,
                            directPermission = null,
                        ),
                    ),
                    remote = directRemote ?: tokenRemote,
                )
            }
        } catch (error: GeoJsonCloudException.NotFound) {
            if (directRemote == null) {
                RemoteAccessResolution(canvas = canvas, remote = null)
            } else {
                RemoteAccessResolution(
                    canvas = canvas.copy(
                        cloud = canvas.cloud.copy(
                            shareToken = null,
                            directPermission = null,
                        ),
                    ),
                    remote = directRemote,
                )
            }
        } catch (error: GeoJsonCloudException.InvalidRequest) {
            if (directRemote == null) {
                RemoteAccessResolution(canvas = canvas, remote = null)
            } else {
                RemoteAccessResolution(
                    canvas = canvas.copy(
                        cloud = canvas.cloud.copy(
                            shareToken = null,
                            directPermission = null,
                        ),
                    ),
                    remote = directRemote,
                )
            }
        }
    }

    private suspend fun removeRevokedLinkCanvas(
        canvas: SavedCanvas,
        bumpToken: Boolean = true,
    ) {
        canvasRepository.deleteCanvas(canvas.userId, canvas.regionId, canvas.id)
        val documentId = canvas.cloud.cloudDocumentId
        documentId?.let { summaryStore?.remove(canvas.userId, it) }

        val wasActive = drawingCanvasSession.currentCanvasSourceId == canvas.id
        drawingCanvasSession.wipCanvasesByRegion.entries.removeAll { (_, draft) ->
            draft.sourceCanvasId == canvas.id
        }
        if (wasActive) {
            drawingCanvasSession.clearActiveCanvas(resetHistory = true)
        }

        if (documentId != null) {
            _shareLinkAccessLostEvents.emit(
                GeoJsonShareLinkAccessLostEvent(
                    canvasId = canvas.id,
                    documentId = documentId,
                    wasActive = wasActive,
                ),
            )
        }
        if (bumpToken) {
            bumpChangeToken()
        }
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
        persistCanvas(
            canvas.withCloudState {
                copy(
                    cloudSyncDirty = true,
                    syncStatus = SavedCanvasCloudSyncStatus.ERROR,
                    syncErrorCode = error.toCloudErrorCode(),
                    syncErrorMessage = error.message,
                    lastSyncAttemptAtEpochMs = nowProvider(),
                )
            },
        )
        throw error
    }

    private fun markSyncing(canvas: SavedCanvas): SavedCanvas = canvas.withCloudState {
        copy(
            syncStatus = SavedCanvasCloudSyncStatus.SYNCING,
            syncErrorCode = null,
            syncErrorMessage = null,
            lastSyncAttemptAtEpochMs = nowProvider(),
        )
    }

    private fun normalizePendingSyncCanvas(canvas: SavedCanvas): SavedCanvas =
        if (canvas.cloud.syncEnabled) {
            markDirtyPendingSync(canvas)
        } else {
            normalizeLocalOnlyCanvas(canvas)
        }

    private fun normalizeLocalOnlyCanvas(canvas: SavedCanvas): SavedCanvas {
        val wasLegacySoftDeleted =
            canvas.cloud.deleteState == SavedCanvasCloudDeleteState.SOFT_DELETED_PUBLISHED
        val normalized = canvas.withCloudState {
            copy(
                syncEnabled = false,
                cloudDocumentId = null,
                cloudVersion = null,
                cloudSizeBytes = null,
                ownerUserId = null,
                owner = null,
                permission = GeoJsonDocumentPermission.MANAGER,
                shareToken = null,
                directPermission = null,
                restrictions = emptySet(),
                cloudSyncDirty = false,
                syncStatus = SavedCanvasCloudSyncStatus.LOCAL_ONLY,
                syncErrorCode = null,
                syncErrorMessage = null,
                deleteState = if (wasLegacySoftDeleted) {
                    SavedCanvasCloudDeleteState.NONE
                } else {
                    deleteState
                },
            )
        }
        return if (wasLegacySoftDeleted) {
            normalized.copy(publish = SavedCanvasPublishState())
        } else {
            normalized
        }
    }

    private fun convertToRemoteMissingLocalCanvas(canvas: SavedCanvas): SavedCanvas = canvas.copy(
        cloud = buildRemoteMissingCloudState(canvas),
    )

    private fun markClean(
        canvas: SavedCanvas,
        remote: GeoJsonPrivateDocumentListItem? = null,
    ): SavedCanvas = canvas.withCloudState {
        copy(
            cloudSizeBytes = remote?.sizeBytes ?: cloudSizeBytes,
            ownerUserId = remote?.ownerUserId ?: ownerUserId,
            owner = remote?.owner ?: owner,
            permission = remote?.permission ?: permission,
            restrictions = remote?.restrictions ?: restrictions,
            cloudSyncDirty = false,
            syncStatus = SavedCanvasCloudSyncStatus.CLEAN,
            syncErrorCode = null,
            syncErrorMessage = null,
            deleteState = SavedCanvasCloudDeleteState.NONE,
        )
    }

    private fun markDirtyPendingSync(
        canvas: SavedCanvas,
        remote: GeoJsonPrivateDocumentListItem? = null,
    ): SavedCanvas = canvas.withCloudState {
        copy(
            cloudSizeBytes = remote?.sizeBytes ?: cloudSizeBytes,
            ownerUserId = remote?.ownerUserId ?: ownerUserId,
            owner = remote?.owner ?: owner,
            permission = remote?.permission ?: permission,
            restrictions = remote?.restrictions ?: restrictions,
            cloudSyncDirty = true,
            syncStatus = SavedCanvasCloudSyncStatus.DIRTY,
            syncErrorCode = null,
            syncErrorMessage = null,
        )
    }

    private fun markOutOfDate(
        canvas: SavedCanvas,
        remote: GeoJsonPrivateDocumentListItem,
    ): SavedCanvas = canvas.withCloudState {
        copy(
            cloudSizeBytes = remote.sizeBytes,
            ownerUserId = remote.ownerUserId,
            owner = remote.owner ?: owner,
            permission = remote.permission,
            restrictions = remote.restrictions,
            cloudSyncDirty = false,
            syncStatus = SavedCanvasCloudSyncStatus.OUT_OF_DATE,
            syncErrorCode = null,
            syncErrorMessage = null,
        )
    }

    private fun markConflict(
        canvas: SavedCanvas,
        remote: GeoJsonPrivateDocumentListItem,
    ): SavedCanvas = canvas.withCloudState {
        copy(
            cloudSizeBytes = remote.sizeBytes,
            ownerUserId = remote.ownerUserId,
            owner = remote.owner ?: owner,
            permission = remote.permission,
            restrictions = remote.restrictions,
            cloudSyncDirty = true,
            syncStatus = SavedCanvasCloudSyncStatus.CONFLICT,
            syncErrorCode = null,
            syncErrorMessage = null,
        )
    }

    private fun buildRemoteMissingCloudState(canvas: SavedCanvas): SavedCanvasCloudState =
        SavedCanvasCloudState(
            syncEnabled = false,
            cloudDocumentId = null,
            cloudVersion = null,
            cloudSizeBytes = null,
            ownerUserId = null,
            owner = null,
            permission = GeoJsonDocumentPermission.MANAGER,
            cloudSyncDirty = false,
            syncStatus = SavedCanvasCloudSyncStatus.LOCAL_ONLY,
            syncErrorCode = null,
            syncErrorMessage = "Cloud copy disappeared. Kept this plan locally only.",
            lastSyncAttemptAtEpochMs = canvas.cloud.lastSyncAttemptAtEpochMs,
            lastSyncSucceededAtEpochMs = canvas.cloud.lastSyncSucceededAtEpochMs,
            deleteState = SavedCanvasCloudDeleteState.REMOTE_MISSING,
            deletedAtEpochMs = nowProvider(),
        )

    private suspend fun persistAndReturn(
        canvas: SavedCanvas,
        previousCanvasId: String? = null,
    ): SavedCanvas {
        persistCanvas(canvas, previousCanvasId)
        return canvas
    }

    private suspend fun persistCanvasWithoutBump(
        canvas: SavedCanvas,
        previousCanvasId: String? = null,
    ) {
        canvasRepository.saveCanvas(canvas, previousCanvasId)
    }

    private suspend fun persistCanvas(
        canvas: SavedCanvas,
        previousCanvasId: String? = null,
    ) {
        persistCanvasWithoutBump(canvas, previousCanvasId)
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

private fun SavedCanvas.withCloudState(
    transform: SavedCanvasCloudState.() -> SavedCanvasCloudState,
): SavedCanvas = copy(cloud = cloud.transform())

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
    is GeoJsonCloudException.Conflict -> SavedCanvasCloudErrorCode.CONFLICT
    is GeoJsonCloudException.DocumentTooLarge -> SavedCanvasCloudErrorCode.TOO_LARGE
    is GeoJsonCloudException.ServerFailure,
    is GeoJsonCloudException.UnexpectedResponse -> SavedCanvasCloudErrorCode.SERVER_ERROR

    is GeoJsonCloudException.NetworkFailure -> SavedCanvasCloudErrorCode.NETWORK_ERROR
    else -> SavedCanvasCloudErrorCode.UNKNOWN
}

private fun GeoJsonPrivateDocumentListItem.toCloudOnlyPlanOrigin(): CloudOnlyPlanOrigin =
    CloudOnlyPlanOrigin(
        documentId = documentId,
        version = version,
        sizeBytes = sizeBytes,
        publishedSlug = publishedSlug,
        ownerUserId = ownerUserId,
        owner = owner,
        permission = permission,
        restrictions = restrictions,
    )

internal class GeoJsonCopyRestrictedException :
    IllegalStateException("Copying and exporting are disabled for this shared plan.")

private fun SavedCanvas.deepCopy(): SavedCanvas = copy(
    drawings = drawings.map { it.deepCopy() },
    publish = publish.copy(
        publishedBbox = publish.publishedBbox.toList(),
        publishedCentroid = publish.publishedCentroid.toList(),
    ),
)

private fun SavedCanvas.withPublishedSlug(publishedSlug: String?): SavedCanvas = copy(
    publish = when {
        publishedSlug.isNullOrBlank() -> SavedCanvasPublishState()
        publish.publishedSlug == publishedSlug -> publish
        else -> publish.copy(publishedSlug = publishedSlug)
    },
)

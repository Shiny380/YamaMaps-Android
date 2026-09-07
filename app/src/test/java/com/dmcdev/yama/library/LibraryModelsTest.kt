@file:Suppress("SameParameterValue")

package com.dmcdev.yama.library

import com.dmcdev.yama.draw.CanvasInfo
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.SavedCanvasCloudDeleteState
import com.dmcdev.yama.draw.SavedCanvasCloudErrorCode
import com.dmcdev.yama.draw.SavedCanvasCloudState
import com.dmcdev.yama.draw.SavedCanvasCloudSyncStatus
import com.dmcdev.yama.draw.SavedCanvasPublishState
import com.dmcdev.yama.draw.cloud.GeoJsonPrivateDocumentListItem
import com.dmcdev.yama.draw.savedplan.LibraryCanvasSyncBadge
import com.dmcdev.yama.draw.savedplan.buildLibraryCanvasSyncDetailMessage
import com.dmcdev.yama.draw.savedplan.buildLibraryCanvasSyncUiState
import com.dmcdev.yama.draw.savedplan.buildLibraryDeleteCanvasDialogCopy
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.record.ActivityCloudSyncAction
import com.dmcdev.yama.record.RecordingRegionMetadata
import com.dmcdev.yama.record.SavedRouteRecording
import com.dmcdev.yama.record.buildActivityCloudSyncUiState
import com.dmcdev.yama.record.cloud.ActivityCloudState
import com.dmcdev.yama.record.cloud.ActivityCloudSummary
import com.dmcdev.yama.record.cloud.ActivityCloudSyncStatus
import com.dmcdev.yama.record.disableActivitySyncConfirmationCopy
import com.dmcdev.yama.ui.LibrarySyncStatusChipStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LibraryModelsTest {
    @Test
    fun buildLibraryRegionLabels_usesOnlineNamesThenOfflineMetadataThenRawId() {
        val labels = buildLibraryRegionLabels(
            availableRegionsRoot = NavRegion(
                id = "root",
                name = "Root",
                bounds = null,
                subRegions = listOf(
                    NavRegion(
                        id = "alpha",
                        name = "Alpha Range",
                        bounds = null,
                    ),
                ),
            ),
            offlineSources = listOf(
                LibraryOfflineRegionSource(
                    regionId = "offline-download-1",
                    sourceRegionId = "beta",
                    sourceRegionName = "Beta Plateau",
                ),
                LibraryOfflineRegionSource(
                    regionId = "offline-download-2",
                    sourceRegionId = "alpha",
                    sourceRegionName = "Stale Alpha Name",
                ),
            ),
        )

        assertEquals("Alpha Range", labels["alpha"])
        assertEquals("Beta Plateau", labels["beta"])
        assertEquals("Beta Plateau", labels["offline-download-1"])
        assertEquals("raw-id", resolveLibraryRegionDisplayLabel("raw-id", labels))
    }

    @Test
    fun buildCanvasLibraryGroups_sortsGroupsByRegionAndItemsByUpdatedAt() {
        val olderAlpha = savedCanvas(
            id = "canvas-1",
            regionId = "alpha",
            updatedAtEpochMs = 100,
        )
        val newerAlpha = savedCanvas(
            id = "canvas-2",
            regionId = "alpha",
            updatedAtEpochMs = 300,
        )
        val beta = savedCanvas(
            id = "canvas-3",
            regionId = "beta",
            updatedAtEpochMs = 200,
        )

        val groups = buildCanvasLibraryGroups(
            canvases = listOf(beta, olderAlpha, newerAlpha),
            regionLabelsById = mapOf(
                "alpha" to "Alpha Range",
                "beta" to "Beta Plateau",
            ),
        )

        assertEquals(
            listOf("Alpha Range", "Beta Plateau"),
            groups.map(LibraryRegionGroup<LibraryCanvasRow>::regionDisplayLabel)
        )
        assertEquals(listOf("canvas-2", "canvas-1"), groups.first().items.map { it.canvas.id })
        assertSame(newerAlpha, groups.first().items.first().canvas)
    }

    @Test
    fun buildPlanLibraryGroups_interleavesLocalAndCloudPlansByUpdatedTime() {
        val local =
            savedCanvas(id = "local", regionId = "region-default-alpha", updatedAtEpochMs = 200)
        val localRows = buildCanvasLibraryGroups(
            canvases = listOf(local),
            regionLabelsById = mapOf("alpha" to "Alpha Range"),
            canonicalRegionIds = mapOf("region-default-alpha" to "alpha"),
        ).single().items
        val groups = buildPlanLibraryGroups(
            localRows = localRows,
            cloudOnlyPlans = listOf(
                GeoJsonPrivateDocumentListItem(
                    documentId = "cloud-old",
                    name = "Cloud old",
                    version = 1,
                    sizeBytes = 1,
                    updatedAt = "1970-01-01T00:00:00.100Z",
                    inferredRegionId = "alpha",
                    inferredRegionLabel = "Alpha Range",
                ),
                GeoJsonPrivateDocumentListItem(
                    documentId = "cloud-new",
                    name = "Cloud new",
                    version = 1,
                    sizeBytes = 1,
                    updatedAt = "1970-01-01T00:00:00.300Z",
                    inferredRegionId = "alpha",
                    inferredRegionLabel = "Alpha Range",
                ),
                GeoJsonPrivateDocumentListItem(
                    documentId = "cloud-unknown",
                    name = "Cloud unknown",
                    version = 1,
                    sizeBytes = 1,
                    inferredRegionId = "alpha",
                    inferredRegionLabel = "Alpha Range",
                ),
            ),
        )

        assertEquals(1, groups.size)
        assertEquals("Alpha Range", groups.single().regionDisplayLabel)
        assertEquals(
            listOf("cloud-new", "local", "cloud-old", "cloud-unknown"),
            groups.single().items.map(LibraryPlanRow::stableId),
        )
    }

    @Test
    fun buildCanvasLibraryGroups_usesSourceRegionIdForOfflineDownload() {
        val groups = buildCanvasLibraryGroups(
            canvases = listOf(savedCanvas("local", "region-default-alpha", 200)),
            regionLabelsById = mapOf("alpha" to "Alpha Range"),
            canonicalRegionIds = buildLibraryCanonicalRegionIds(
                listOf(
                    LibraryOfflineRegionSource(
                        offlineRegionId = "region-default-alpha",
                        sourceRegionId = "alpha",
                    ),
                ),
            ),
        )

        assertEquals("alpha", groups.single().regionId)
        assertEquals("Alpha Range", groups.single().regionDisplayLabel)
    }

    @Test
    fun buildPlanLibraryGroups_placesUnmatchedCloudPlansInFallbackRegion() {
        val groups = buildPlanLibraryGroups(
            localRows = emptyList(),
            cloudOnlyPlans = listOf(
                GeoJsonPrivateDocumentListItem(
                    documentId = "cloud-unmatched",
                    name = "Cloud unmatched",
                    version = 1,
                    sizeBytes = 1,
                ),
            ),
        )

        assertEquals("cloud-plans", groups.single().regionId)
        assertEquals("Cloud plans", groups.single().regionDisplayLabel)
    }

    @Test
    fun buildLibraryCanvasSyncUiState_exposesRetryAndConflictPrompt() {
        val dirtyState = buildLibraryCanvasSyncUiState(
            savedCanvas(
                id = "dirty-1",
                regionId = "alpha",
                updatedAtEpochMs = 100,
                cloud = SavedCanvasCloudState(
                    syncEnabled = true,
                    cloudDocumentId = "dirty-1",
                    cloudVersion = 1,
                    cloudSyncDirty = true,
                    syncStatus = SavedCanvasCloudSyncStatus.DIRTY,
                ),
            ),
        )
        val remoteMissingState = buildLibraryCanvasSyncUiState(
            savedCanvas(
                id = "missing-1",
                regionId = "alpha",
                updatedAtEpochMs = 100,
                cloud = SavedCanvasCloudState(
                    deleteState = SavedCanvasCloudDeleteState.REMOTE_MISSING,
                    syncStatus = SavedCanvasCloudSyncStatus.LOCAL_ONLY,
                ),
            ),
        )
        val conflictState = buildLibraryCanvasSyncUiState(
            savedCanvas(
                id = "conflict-1",
                regionId = "alpha",
                updatedAtEpochMs = 100,
                cloud = SavedCanvasCloudState(
                    syncEnabled = true,
                    cloudDocumentId = "conflict-1",
                    cloudVersion = 1,
                    cloudSyncDirty = true,
                    syncStatus = SavedCanvasCloudSyncStatus.CONFLICT,
                ),
            ),
        )

        assertEquals(LibraryCanvasSyncBadge.DIRTY, dirtyState.badge)
        assertEquals("Sync pending", dirtyState.label)
        assertEquals(true, dirtyState.retryAvailable)
        assertEquals(LibraryCanvasSyncBadge.REMOTE_MISSING, remoteMissingState.badge)
        assertEquals("Cloud copy removed", remoteMissingState.label)
        assertEquals(LibraryCanvasSyncBadge.CONFLICT, conflictState.badge)
        assertEquals("Sync conflict", conflictState.conflictPrompt?.title)
        assertEquals(3, conflictState.conflictPrompt?.actions?.size)
    }

    @Test
    fun buildLibraryCanvasSyncDetailMessage_handlesRemoteMissingAndTooLarge() {
        val remoteMissing = buildLibraryCanvasSyncDetailMessage(
            savedCanvas(
                id = "missing-1",
                regionId = "alpha",
                updatedAtEpochMs = 100,
                cloud = SavedCanvasCloudState(
                    deleteState = SavedCanvasCloudDeleteState.REMOTE_MISSING,
                    syncStatus = SavedCanvasCloudSyncStatus.LOCAL_ONLY,
                    syncErrorMessage = "Cloud copy disappeared. Kept this plan locally only.",
                ),
            ),
        )
        val tooLarge = buildLibraryCanvasSyncDetailMessage(
            savedCanvas(
                id = "large-1",
                regionId = "alpha",
                updatedAtEpochMs = 100,
                cloud = SavedCanvasCloudState(
                    syncEnabled = true,
                    cloudDocumentId = "large-1",
                    cloudSyncDirty = true,
                    syncStatus = SavedCanvasCloudSyncStatus.ERROR,
                    syncErrorCode = SavedCanvasCloudErrorCode.TOO_LARGE,
                ),
            ),
        )

        assertEquals("Cloud copy disappeared. Kept this plan locally only.", remoteMissing)
        assertEquals("This plan is too large for cloud sync. Reduce it, then retry.", tooLarge)
    }

    @Test
    fun buildLibraryDeleteCanvasDialogCopy_statesPublishedListingIsDeleted() {
        val dialogCopy = buildLibraryDeleteCanvasDialogCopy(
            savedCanvas(
                id = "published-1",
                regionId = "alpha",
                updatedAtEpochMs = 100,
                cloud = SavedCanvasCloudState(
                    syncEnabled = true,
                    cloudDocumentId = "published-1",
                    cloudVersion = 3,
                    syncStatus = SavedCanvasCloudSyncStatus.CLEAN,
                ),
                publish = SavedCanvasPublishState(
                    publishedDocumentId = "pub-1",
                ),
            ),
        )

        assertEquals("Delete synced plan?", dialogCopy.title)
        assertEquals(true, dialogCopy.message.contains("published listing"))
        assertEquals("Delete plan", dialogCopy.confirmLabel)
    }

    @Test
    fun canDeletePrivateCloudCopy_requiresActiveLinkedCloudState() {
        listOf(
            SavedCanvasCloudSyncStatus.CLEAN,
            SavedCanvasCloudSyncStatus.DIRTY,
            SavedCanvasCloudSyncStatus.SYNCING,
            SavedCanvasCloudSyncStatus.ERROR,
            SavedCanvasCloudSyncStatus.OUT_OF_DATE,
            SavedCanvasCloudSyncStatus.CONFLICT,
        ).forEach { syncStatus ->
            assertEquals(
                true,
                SavedCanvasCloudState(
                    syncEnabled = true,
                    cloudDocumentId = "cloud-1",
                    syncStatus = syncStatus,
                ).canDeletePrivateCloudCopy,
            )
        }

        listOf(
            SavedCanvasCloudState(),
            SavedCanvasCloudState(
                syncEnabled = false,
                cloudDocumentId = "stale-cloud-link",
                syncStatus = SavedCanvasCloudSyncStatus.CLEAN,
            ),
            SavedCanvasCloudState(
                syncEnabled = true,
                syncStatus = SavedCanvasCloudSyncStatus.DIRTY,
            ),
            SavedCanvasCloudState(
                syncEnabled = true,
                cloudDocumentId = "local-only-link",
                syncStatus = SavedCanvasCloudSyncStatus.LOCAL_ONLY,
            ),
            SavedCanvasCloudState(
                syncEnabled = true,
                cloudDocumentId = "missing-cloud-link",
                syncStatus = SavedCanvasCloudSyncStatus.LOCAL_ONLY,
                deleteState = SavedCanvasCloudDeleteState.REMOTE_MISSING,
            ),
            SavedCanvasCloudState(
                syncEnabled = true,
                cloudDocumentId = "legacy-cloud-link",
                syncStatus = SavedCanvasCloudSyncStatus.CLEAN,
                deleteState = SavedCanvasCloudDeleteState.SOFT_DELETED_PUBLISHED,
            ),
        ).forEach { cloudState ->
            assertEquals(false, cloudState.canDeletePrivateCloudCopy)
        }
    }

    @Test
    fun disableActivitySyncConfirmationCopy_explainsCloudDeletion() {
        val copy = disableActivitySyncConfirmationCopy()

        assertEquals("Disable sync?", copy.title)
        assertEquals(
            "This deletes the cloud copy for this activity. Local copy stays on this device.",
            copy.message
        )
        assertEquals("Disable sync", copy.confirmLabel)
    }

    @Test
    fun buildActivityCloudSyncUiState_mapsCloudStatesToChipsAndActions() {
        val cases = listOf(
            null to Triple(
                "Local only",
                LibrarySyncStatusChipStyle.LOCAL_ONLY,
                ActivityCloudSyncAction.ENABLE
            ),
            ActivityCloudSyncStatus.WAITING to Triple(
                "Sync pending",
                LibrarySyncStatusChipStyle.PENDING,
                ActivityCloudSyncAction.RETRY
            ),
            ActivityCloudSyncStatus.SYNCING to Triple(
                "Syncing",
                LibrarySyncStatusChipStyle.SYNCING,
                null
            ),
            ActivityCloudSyncStatus.SYNCED to Triple(
                "Synced",
                LibrarySyncStatusChipStyle.SYNCED,
                ActivityCloudSyncAction.DISABLE
            ),
            ActivityCloudSyncStatus.REMOTE_MISSING to Triple(
                "Cloud copy removed",
                LibrarySyncStatusChipStyle.ERROR,
                ActivityCloudSyncAction.ENABLE
            ),
            ActivityCloudSyncStatus.PAUSED_PRO to Triple(
                "Sync paused",
                LibrarySyncStatusChipStyle.PAUSED,
                ActivityCloudSyncAction.RETRY
            ),
            ActivityCloudSyncStatus.FAILED to Triple(
                "Sync failed",
                LibrarySyncStatusChipStyle.ERROR,
                ActivityCloudSyncAction.RETRY
            ),
            ActivityCloudSyncStatus.DELETING to Triple(
                "Removing",
                LibrarySyncStatusChipStyle.REMOVING,
                null
            ),
        )

        cases.forEach { (status, expected) ->
            val state = status?.let { ActivityCloudState("activity", "path", "hash", status = it) }
            val uiState = buildActivityCloudSyncUiState(state)

            assertEquals(expected.first, uiState.label)
            assertEquals(expected.second, uiState.chipStyle)
            assertEquals(expected.third, uiState.action)
        }

        assertFalse(buildActivityCloudSyncUiState(null).canDeleteCloudCopy)
        assertFalse(
            buildActivityCloudSyncUiState(
                ActivityCloudState(
                    "activity",
                    "path",
                    "hash",
                    status = ActivityCloudSyncStatus.LOCAL_ONLY
                ),
            ).canDeleteCloudCopy,
        )
        assertTrue(
            buildActivityCloudSyncUiState(
                ActivityCloudState(
                    "activity",
                    "path",
                    "hash",
                    serverVersion = 1,
                    status = ActivityCloudSyncStatus.FAILED,
                ),
            ).canDeleteCloudCopy,
        )
    }

    @Test
    fun buildRecordingLibraryGroups_sortsByCreationTimeWithinRegion() {
        val older = savedRecording(
            id = "recording-1",
            regionId = "gamma",
            updatedAtEpochMs = 400,
        ).copy(savedAtEpochMs = 50)
        val newer = savedRecording(
            id = "recording-2",
            regionId = "gamma",
            updatedAtEpochMs = 100,
        ).copy(savedAtEpochMs = 300)

        val groups = buildRecordingLibraryGroups(
            recordings = listOf(older, newer),
            regionLabelsById = mapOf("gamma" to "Gamma Basin"),
        )

        assertEquals(1, groups.size)
        assertEquals("Gamma Basin", groups.single().regionDisplayLabel)
        assertEquals(
            listOf("recording-2", "recording-1"),
            groups.single().items.map { it.recording.id })
        assertSame(newer, groups.single().items.first().recording)
        assertEquals("Local only", groups.single().items.first().sync.label)
    }

    @Test
    fun buildActivityLibraryGroups_mergesLocalAndCloudRowsByRegionAndCreationTime() {
        val localRows = buildRecordingLibraryGroups(
            recordings = listOf(
                savedRecording("local-new", "kosciuszko", 400).copy(savedAtEpochMs = 200),
                savedRecording("local-old", "kosciuszko", 200).copy(savedAtEpochMs = 100),
            ),
            regionLabelsById = mapOf("kosciuszko" to "Kosciuszko"),
        ).single().items

        val groups = buildActivityLibraryGroups(
            localRows = localRows,
            cloudOnlyActivities = listOf(
                ActivityCloudSummary(
                    activityId = "cloud-middle",
                    name = "Cloud middle",
                    version = 1,
                    sizeBytes = 1,
                    createdAt = "1970-01-01T00:00:00.150Z",
                    updatedAt = "",
                    inferredRegionId = "kosciuszko",
                    inferredRegionLabel = "Kosciuszko",
                ),
            ),
        )

        assertEquals(1, groups.size)
        assertEquals("Kosciuszko", groups.single().regionDisplayLabel)
        assertEquals(
            listOf("local-new", "cloud-middle", "local-old"),
            groups.single().items.map(LibraryActivityRow::stableId),
        )
    }

    private fun savedCanvas(
        id: String,
        regionId: String,
        updatedAtEpochMs: Long,
        cloud: SavedCanvasCloudState = SavedCanvasCloudState(),
        publish: SavedCanvasPublishState = SavedCanvasPublishState(),
    ): SavedCanvas = SavedCanvas(
        id = id,
        userId = "user-1",
        regionId = regionId,
        info = CanvasInfo(title = id),
        createdAtEpochMs = updatedAtEpochMs - 10,
        updatedAtEpochMs = updatedAtEpochMs,
        drawings = emptyList(),
        cloud = cloud,
        publish = publish,
    )

    private fun savedRecording(
        id: String,
        regionId: String,
        updatedAtEpochMs: Long,
    ): SavedRouteRecording = SavedRouteRecording(
        id = id,
        name = id,
        savedAtEpochMs = updatedAtEpochMs - 10,
        updatedAtEpochMs = updatedAtEpochMs,
        backingFile = File(id),
        regionMetadata = RecordingRegionMetadata(
            regionId = regionId,
            regionName = regionId,
            regionSlug = regionId,
            source = "online",
        ),
        notes = "",
    )
}

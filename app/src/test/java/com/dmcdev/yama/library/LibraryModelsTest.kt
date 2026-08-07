@file:Suppress("SameParameterValue")

package com.dmcdev.yama.library

import com.dmcdev.yama.draw.CanvasInfo
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.SavedCanvasCloudDeleteState
import com.dmcdev.yama.draw.SavedCanvasCloudErrorCode
import com.dmcdev.yama.draw.SavedCanvasCloudState
import com.dmcdev.yama.draw.SavedCanvasCloudSyncStatus
import com.dmcdev.yama.draw.SavedCanvasPublishState
import com.dmcdev.yama.draw.savedplan.LibraryCanvasSyncBadge
import com.dmcdev.yama.draw.savedplan.buildLibraryCanvasSyncDetailMessage
import com.dmcdev.yama.draw.savedplan.buildLibraryCanvasSyncUiState
import com.dmcdev.yama.draw.savedplan.buildLibraryDeleteCanvasDialogCopy
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.record.RecordingRegionMetadata
import com.dmcdev.yama.record.SavedRouteRecording
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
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
    fun buildLibraryDeleteCanvasDialogCopy_warnsWhenPublishedCopyMayRemain() {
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
        assertEquals(true, dialogCopy.message.contains("published copy may still stay live"))
        assertEquals("Delete plan", dialogCopy.confirmLabel)
    }

    @Test
    fun buildRecordingLibraryGroups_usesRecordingRegionMetadataForGrouping() {
        val newest = savedRecording(
            id = "recording-1",
            regionId = "gamma",
            updatedAtEpochMs = 400,
        )
        val older = savedRecording(
            id = "recording-2",
            regionId = "gamma",
            updatedAtEpochMs = 100,
        )

        val groups = buildRecordingLibraryGroups(
            recordings = listOf(older, newest),
            regionLabelsById = mapOf("gamma" to "Gamma Basin"),
        )

        assertEquals(1, groups.size)
        assertEquals("Gamma Basin", groups.single().regionDisplayLabel)
        assertEquals(
            listOf("recording-1", "recording-2"),
            groups.single().items.map { it.recording.id })
        assertSame(newest, groups.single().items.first().recording)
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

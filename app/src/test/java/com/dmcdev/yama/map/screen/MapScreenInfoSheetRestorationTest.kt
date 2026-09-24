@file:Suppress("SameParameterValue")

package com.dmcdev.yama.map.screen

import com.dmcdev.yama.draw.CanvasInfo
import com.dmcdev.yama.draw.DrawingFeatureType
import com.dmcdev.yama.draw.GeoPoint
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.SavedCanvasCloudState
import com.dmcdev.yama.draw.SavedCanvasCloudSyncStatus
import com.dmcdev.yama.draw.replaceManagedSavedCanvas
import com.dmcdev.yama.draw.cloud.GeoJsonDocumentPermission
import com.dmcdev.yama.draw.cloud.GeoJsonPrivateDocumentListItem
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedAuthor
import com.dmcdev.yama.record.RecordingRegionMetadata
import com.dmcdev.yama.record.SavedRouteRecording
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class MapScreenInfoSheetRestorationTest {
    @Test
    fun restoreCanvasInfoEditor_restoresSavedCanvasTargetByIds() {
        val savedCanvas = savedCanvas(id = "canvas-1", regionId = "region-a")

        val restored = restoreCanvasInfoEditor(
            restoreState = CanvasInfoEditorRestoreState(
                target = CanvasInfoEditorTarget.SavedCanvas,
                savedCanvasId = savedCanvas.id,
                savedCanvasRegionId = savedCanvas.regionId,
            ),
            savedCanvases = listOf(savedCanvas),
        )

        assertNotNull(restored)
        assertEquals(savedCanvas.id, restored?.savedCanvas?.id)
        assertEquals(savedCanvas.regionId, restored?.savedCanvas?.regionId)
    }

    @Test
    fun restoreCanvasInfoEditor_restoresDraftManagedCanvasForLocalAndSyncedPlans() {
        val localCanvas = savedCanvas(id = "local", regionId = "region-a")
        val syncedCanvas = savedCanvas(id = "synced", regionId = "region-a").copy(
            cloud = SavedCanvasCloudState(
                syncEnabled = true,
                cloudDocumentId = "synced",
                syncStatus = SavedCanvasCloudSyncStatus.CLEAN,
            ),
        )

        listOf(localCanvas, syncedCanvas).forEach { savedCanvas ->
            val restored = restoreCanvasInfoEditor(
                restoreState = CanvasInfoEditorRestoreState(
                    target = CanvasInfoEditorTarget.Draft,
                    savedCanvasId = savedCanvas.id,
                    savedCanvasRegionId = savedCanvas.regionId,
                ),
                savedCanvases = listOf(localCanvas, syncedCanvas),
            )

            assertEquals(CanvasInfoEditorTarget.Draft, restored?.target)
            assertEquals(savedCanvas, restored?.savedCanvas)
        }
    }

    @Test
    fun restoreCanvasInfoEditor_returnsNullWhenSavedCanvasMissing() {
        val restored = restoreCanvasInfoEditor(
            restoreState = CanvasInfoEditorRestoreState(
                target = CanvasInfoEditorTarget.SavedCanvas,
                savedCanvasId = "missing",
                savedCanvasRegionId = "region-a",
            ),
            savedCanvases = listOf(savedCanvas(id = "canvas-1", regionId = "region-a")),
        )

        assertNull(restored)
    }

    @Test
    fun restoreCanvasInfoEditor_restoresCommunityAuthor() {
        val author = GeoJsonPublishedAuthor(
            userId = "user-1",
            username = "dan",
            displayName = "Daniel",
            avatarPath = "user-1/avatar.webp",
        )
        val editor = CanvasInfoEditorSession(
            target = CanvasInfoEditorTarget.Draft,
            isCommunityPublished = true,
            communityPublishedAuthor = author,
        )

        val restored = restoreCanvasInfoEditor(
            restoreState = editor.toRestoreState(),
            savedCanvases = emptyList(),
        )

        assertEquals(true, restored?.isCommunityPublished)
        assertEquals(author, restored?.communityPublishedAuthor)
    }

    @Test
    fun restoreCanvasInfoEditor_preservesCloudOnlySharingAccess() {
        val editor = CanvasInfoEditorSession(
            target = CanvasInfoEditorTarget.Draft,
            isEditable = false,
            cloudOnlyPlan = GeoJsonPrivateDocumentListItem(
                documentId = "shared-doc",
                ownerUserId = "owner-user",
                name = "Shared plan",
                version = 7,
                permission = GeoJsonDocumentPermission.VIEWER,
                sizeBytes = 123L,
            ),
        )

        val restored = restoreCanvasInfoEditor(editor.toRestoreState(), emptyList())

        assertEquals(false, restored?.isEditable)
        assertEquals("owner-user", restored?.cloudOnlyPlan?.ownerUserId)
        assertEquals(GeoJsonDocumentPermission.VIEWER, restored?.cloudOnlyPlan?.permission)
    }

    @Test
    fun replaceManagedSavedCanvas_replacesLocalIdWithCloudId() {
        val localCanvas = savedCanvas(id = "local-id", regionId = "region-a")
        val syncedCanvas = savedCanvas(id = "cloud-id", regionId = "region-a")

        val updatedCanvases = listOf(localCanvas).replaceManagedSavedCanvas(
            previousCanvas = localCanvas,
            updatedCanvas = syncedCanvas,
        )

        assertEquals(listOf(syncedCanvas), updatedCanvases)
    }

    @Test
    fun restoreRecordingInfoEditor_prefersDisplayedRouteRecording() {
        val recording = savedRecording(id = "recording-1", name = "Shown")
        val displayedSavedRoute = displayedSavedRoute(recording)

        val restored = restoreRecordingInfoEditor(
            restoreState = RecordingInfoEditorRestoreState(recording.id),
            displayedSavedRoute = displayedSavedRoute,
            savedRecordings = emptyList(),
        )

        assertNotNull(restored)
        assertEquals(recording.id, restored?.savedRecording?.id)
    }

    @Test
    fun restoreDrawingStatsSheet_restoresEditedValuesForCurrentDrawing() {
        val drawing = lineDrawing(id = "drawing-1", name = "Old", notes = "Old notes")

        val restored = restoreDrawingStatsSheet(
            restoreState = DrawingStatsSheetRestoreState(
                drawingId = drawing.id,
                title = "Edited",
                notes = "Edited notes",
            ),
            drawings = listOf(
                drawing.copy(
                    info = CanvasInfo(
                        title = "New base",
                        notes = "New base"
                    )
                )
            ),
        )

        assertNotNull(restored)
        assertEquals("Edited", restored?.title)
        assertEquals("Edited notes", restored?.notes)
        assertEquals(drawing.id, restored?.drawing?.id)
    }

    @Test
    fun restoreDrawingStatsSheet_returnsNullWhenDrawingMissing() {
        val restored = restoreDrawingStatsSheet(
            restoreState = DrawingStatsSheetRestoreState(
                drawingId = "missing",
                title = "Edited",
                notes = "Edited notes",
            ),
            drawings = listOf(lineDrawing(id = "drawing-1")),
        )

        assertNull(restored)
    }

    private fun savedCanvas(
        id: String,
        regionId: String,
    ) = SavedCanvas(
        id = id,
        userId = "user",
        regionId = regionId,
        info = CanvasInfo(title = "Plan", notes = "Notes"),
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 2L,
        drawings = listOf(lineDrawing(id = "drawing-for-$id")),
    )

    private fun savedRecording(
        id: String,
        name: String = "Activity",
    ) = SavedRouteRecording(
        id = id,
        name = name,
        savedAtEpochMs = 1L,
        updatedAtEpochMs = 2L,
        backingFile = File("/tmp/$id.gpx"),
        regionMetadata = RecordingRegionMetadata(
            regionId = "region-a",
            regionName = "Region A",
            regionSlug = "region-a",
            source = "test",
        ),
        notes = "Notes",
    )

    private fun displayedSavedRoute(recording: SavedRouteRecording) =
        com.dmcdev.yama.map.screen.route.DisplayedSavedRoute(
            recording = recording,
            recordingId = recording.id,
            regionId = recording.regionMetadata.regionId,
            name = recording.name,
            notes = recording.notes,
            recordedDurationMillis = null,
            stats = com.dmcdev.yama.record.RecordedRouteStats(
                totalDistanceMeters = 0.0,
                totalAscentMeters = 0.0,
                totalDescentMeters = 0.0,
                averagePaceMillisPerKm = null,
            ),
            points = emptyList(),
        )

    private fun lineDrawing(
        id: String,
        name: String = "Line",
        notes: String = "Notes",
    ) = MapDrawing(
        id = id,
        featureType = DrawingFeatureType.LINE,
        points = listOf(
            GeoPoint(0.0, 0.0),
            GeoPoint(0.0, 0.001),
        ),
        info = CanvasInfo(title = name, notes = notes),
    )
}

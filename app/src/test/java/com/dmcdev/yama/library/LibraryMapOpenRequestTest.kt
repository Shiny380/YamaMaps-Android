package com.dmcdev.yama.library

import com.dmcdev.yama.draw.CanvasInfo
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.record.RecordingRegionMetadata
import com.dmcdev.yama.record.SavedRouteRecording
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LibraryMapOpenRequestTest {
    @Test
    fun resolvePendingLibraryMapOpenAction_waitsForCanvasRegion() {
        val canvas = savedCanvas()
        val request = PendingLibraryMapOpenRequest(
            requestToken = 7,
            regionId = "region-1",
            target = LibraryMapOpenTarget.Canvas(canvas),
        )

        val action = resolvePendingLibraryMapOpenAction(
            request = request,
            activeCanvasRegionId = "region-2",
            activeRecordingRegionId = null,
        )

        assertNull(action)
    }

    @Test
    fun resolvePendingLibraryMapOpenAction_opensCanvasWhenRegionReady() {
        val canvas = savedCanvas()
        val request = PendingLibraryMapOpenRequest(
            requestToken = 7,
            regionId = "region-1",
            target = LibraryMapOpenTarget.Canvas(canvas),
        )

        val action = resolvePendingLibraryMapOpenAction(
            request = request,
            activeCanvasRegionId = "region-1",
            activeRecordingRegionId = null,
        )

        assertEquals(
            PendingLibraryMapOpenAction.OpenCanvas(
                requestToken = 7,
                regionId = "region-1",
                canvas = canvas,
            ),
            action,
        )
    }

    @Test
    fun resolvePendingLibraryMapOpenAction_opensRecordingWhenRegionReady() {
        val recording = savedRecording()
        val request = PendingLibraryMapOpenRequest(
            requestToken = 9,
            regionId = "region-3",
            target = LibraryMapOpenTarget.Recording(
                recording = recording,
                startTrackingOnDisplay = true,
            ),
        )

        val action = resolvePendingLibraryMapOpenAction(
            request = request,
            activeCanvasRegionId = null,
            activeRecordingRegionId = "region-3",
        )

        assertTrue(
            action == PendingLibraryMapOpenAction.OpenRecording(
                requestToken = 9,
                regionId = "region-3",
                recording = recording,
                startTrackingOnDisplay = true,
            ),
        )
    }

    private fun savedCanvas() = SavedCanvas(
        id = "canvas-1",
        userId = "user-1",
        regionId = "region-1",
        info = CanvasInfo(title = "Ridge", notes = ""),
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 2L,
        drawings = emptyList(),
    )

    private fun savedRecording() = SavedRouteRecording(
        id = "recording-1",
        name = "Morning route",
        savedAtEpochMs = 1L,
        updatedAtEpochMs = 2L,
        backingFile = File("recording-1.gpx"),
        regionMetadata = RecordingRegionMetadata(
            regionId = "region-3",
            regionName = "Region 3",
            regionSlug = "region_3",
            source = "online",
        ),
        notes = "",
    )
}

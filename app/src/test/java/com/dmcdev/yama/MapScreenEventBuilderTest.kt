package com.dmcdev.yama.map.screen

import com.dmcdev.yama.draw.DrawMode
import com.dmcdev.yama.draw.DrawingCanvasState
import com.dmcdev.yama.draw.GeoPoint
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.record.RecordedRouteStats
import com.dmcdev.yama.record.RouteRecordingSessionSnapshot
import com.dmcdev.yama.record.RouteRecordingStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapScreenEventBuilderTest {
    @Test
    fun overlayVisibilityClick_hidesDisplayedSavedRouteWithoutClearingSelection() {
        var cleared = false
        var nextVisibility: Boolean? = null
        val state = baseState(
            displayedSavedRoute = DisplayedSavedRoute(
                recordingId = "route-1",
                regionId = "region-1",
                name = "Route 1",
                recordedDurationMillis = 90_000L,
                stats = RecordedRouteStats(
                    totalDistanceMeters = 1250.0,
                    totalAscentMeters = 42.0,
                    totalDescentMeters = 35.0,
                    averagePaceMillisPerKm = 72_000L,
                ),
                points = emptyList(),
            ),
            isDisplayedSavedRouteVisible = true,
        )

        val events = buildMapScreenEvents(
            onStyleLoaded = {},
            onDownloadRegionSave = {},
            state = state,
            callbacks = baseCallbacks(
                setOverlayVisibility = { nextVisibility = it },
                clearDisplayedSavedRoute = { cleared = true },
            ),
        )

        events.onOverlayVisibilityClick()

        assertFalse(nextVisibility!!)
        assertFalse(cleared)
    }

    @Test
    fun closeSavedRoute_clearsSelection() {
        var cleared = false
        var stopped = false
        val events = buildMapScreenEvents(
            onStyleLoaded = {},
            onDownloadRegionSave = {},
            state = baseState(),
            callbacks = baseCallbacks(
                clearDisplayedSavedRoute = { cleared = true },
                stopLineTracking = { stopped = true },
            ),
        )

        events.onCloseSavedRoute()

        assertTrue(cleared)
        assertFalse(stopped)
    }

    @Test
    fun startLineTracking_callsCallbackForSelectedDrawing() {
        val drawing = lineDrawing(id = 42L)
        var trackedDrawing: MapDrawing? = null
        val events = buildMapScreenEvents(
            onStyleLoaded = {},
            onDownloadRegionSave = {},
            state = baseState(selectedDrawingForSheet = drawing),
            callbacks = baseCallbacks(startLineTracking = { trackedDrawing = it }),
        )

        events.onStartLineTracking()

        assertEquals(drawing, trackedDrawing)
    }

    @Test
    fun startLineTracking_ignoresWhenNoSelectedDrawing() {
        var called = false
        val events = buildMapScreenEvents(
            onStyleLoaded = {},
            onDownloadRegionSave = {},
            state = baseState(),
            callbacks = baseCallbacks(startLineTracking = { called = true }),
        )

        events.onStartLineTracking()

        assertFalse(called)
    }

    @Test
    fun stopLineTracking_callsCallback() {
        var called = false
        val events = buildMapScreenEvents(
            onStyleLoaded = {},
            onDownloadRegionSave = {},
            state = baseState(),
            callbacks = baseCallbacks(stopLineTracking = { called = true }),
        )

        events.onStopLineTracking()

        assertTrue(called)
    }

    private fun baseState(
        displayedSavedRoute: DisplayedSavedRoute? = null,
        isDisplayedSavedRouteVisible: Boolean = false,
        selectedDrawingForSheet: MapDrawing? = null,
    ) = MapScreenEventBuilderState(
        onlineRegion = null,
        isDrawingCanvasVisible = false,
        displayedSavedRoute = displayedSavedRoute,
        isDisplayedSavedRouteVisible = isDisplayedSavedRouteVisible,
        recordingSnapshot = RouteRecordingSessionSnapshot(
            status = RouteRecordingStatus.IDLE,
            points = emptyList(),
        ),
        activeCanvasRegionId = null,
        currentCanvasName = null,
        currentCanvasNotes = "",
        currentCanvasSourceId = null,
        selectedDrawingForSheet = selectedDrawingForSheet,
        drawingCanvasState = DrawingCanvasState(),
        baseMapSelectionEnabled = false,
        baseMapStyles = emptyList(),
    )

    private fun baseCallbacks(
        setOverlayVisibility: (Boolean) -> Unit = {},
        clearDisplayedSavedRoute: () -> Unit = {},
        startLineTracking: (MapDrawing) -> Unit = {},
        stopLineTracking: () -> Unit = {},
    ) = MapScreenEventBuilderCallbacks(
        setActionDockExpanded = {},
        navigateBackToMainMenu = {},
        openCanvasPicker = {},
        openDraftCanvasInfoEditor = {},
        openRecordingPicker = {},
        beginDrawingForActiveRegion = {},
        beginRouteRecordingForActiveRegion = {},
        setDownloadRegionActivity = {},
        setOverlayVisibility = setOverlayVisibility,
        openLayers = {},
        handleLocationButtonClick = {},
        startOrResumeRouteRecording = {},
        pauseRouteRecording = {},
        discardRecordedRoute = {},
        showSaveRouteDialog = {},
        exitRouteRecordingMode = {},
        showSaveDrawingDialog = {},
        openExportDialog = { _, _, _, _, _, _ -> },
        cacheCurrentDraft = {},
        setDefaultActivity = {},
        closeLayersAndApply = {},
        updateLayerVisibility = { _, _ -> },
        updateExclusiveLayerVisibility = { _, _ -> },
        updateLayerOpacity = { _, _ -> },
        updateAllowLayering = {},
        requestOnlineBaseMap = {},
        toggleBearingBoxExpanded = {},
        showRecordingCancelDialog = {},
        clearDisplayedSavedRoute = clearDisplayedSavedRoute,
        startLineTracking = startLineTracking,
        stopLineTracking = stopLineTracking,
        startSavedRouteTracking = {},
    )

    private fun lineDrawing(id: Long) = MapDrawing(
        id = id,
        mode = DrawMode.LINE,
        points = listOf(
            GeoPoint(latitude = 0.0, longitude = 0.0),
            GeoPoint(latitude = 0.0, longitude = 1.0),
        ),
    )
}

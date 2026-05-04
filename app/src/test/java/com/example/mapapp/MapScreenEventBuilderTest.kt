package com.example.mapapp

import com.example.mapapp.draw.DrawingCanvasState
import com.example.mapapp.record.RecordedRouteStats
import com.example.mapapp.record.RouteRecordingSessionSnapshot
import com.example.mapapp.record.RouteRecordingStatus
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
        val events = buildMapScreenEvents(
            onStyleLoaded = {},
            onDownloadRegionSave = {},
            state = baseState(),
            callbacks = baseCallbacks(clearDisplayedSavedRoute = { cleared = true }),
        )

        events.onCloseSavedRoute()

        assertTrue(cleared)
    }

    private fun baseState(
        displayedSavedRoute: DisplayedSavedRoute? = null,
        isDisplayedSavedRouteVisible: Boolean = false,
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
        currentCanvasSourceId = null,
        selectedDrawingForSheet = null,
        drawingCanvasState = DrawingCanvasState(),
        baseMapSelectionEnabled = false,
        baseMapStyles = emptyList(),
    )

    private fun baseCallbacks(
        setOverlayVisibility: (Boolean) -> Unit = {},
        clearDisplayedSavedRoute: () -> Unit = {},
    ) = MapScreenEventBuilderCallbacks(
        setActionDockExpanded = {},
        navigateBackToMainMenu = {},
        openCanvasPicker = {},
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
        updateLayerOpacity = { _, _ -> },
        requestOnlineBaseMap = {},
        toggleBearingBoxExpanded = {},
        showRecordingCancelDialog = {},
        clearDisplayedSavedRoute = clearDisplayedSavedRoute,
    )
}

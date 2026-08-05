package com.dmcdev.yama.map.screen

import com.dmcdev.yama.LayerGroup
import com.dmcdev.yama.draw.DrawingCanvasState
import com.dmcdev.yama.draw.DrawingFeatureType
import com.dmcdev.yama.draw.GeoPoint
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.record.RecordedRouteStats
import com.dmcdev.yama.record.RecordingRegionMetadata
import com.dmcdev.yama.record.RouteRecordingSessionSnapshot
import com.dmcdev.yama.record.RouteRecordingStatus
import com.dmcdev.yama.record.SavedRouteRecording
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
                recording = SavedRouteRecording(
                    id = "route-1",
                    name = "Route 1",
                    savedAtEpochMs = 1L,
                    updatedAtEpochMs = 2L,
                    backingFile = java.io.File("/tmp/route-1.gpx"),
                    regionMetadata = RecordingRegionMetadata(
                        regionId = "region-1",
                        regionName = "Region 1",
                        regionSlug = "region-1",
                        source = "online",
                    ),
                ),
                recordingId = "route-1",
                regionId = "region-1",
                name = "Route 1",
                notes = "Notes",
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
    fun lockedLayerClick_forwardsSelectedGroup() {
        var selectedGroup: LayerGroup? = null
        val events = buildMapScreenEvents(
            onStyleLoaded = {},
            onDownloadRegionSave = {},
            state = baseState(),
            callbacks = baseCallbacks(onLockedLayerClick = { selectedGroup = it }),
        )
        val group = LayerGroup(id = "satellite", label = "Satellite", layers = mutableListOf())

        events.onLockedLayerClick(group)

        assertEquals(group, selectedGroup)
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
    fun mainMenuClick_requestsNavigationCallback() {
        var requested = false
        val events = buildMapScreenEvents(
            onStyleLoaded = {},
            onDownloadRegionSave = {},
            state = baseState(),
            callbacks = baseCallbacks(
                requestNavigateBackToMainMenu = { requested = true },
            ),
        )

        events.onMainMenuClick()

        assertTrue(requested)
    }

    @Test
    fun savedRouteInfoClick_callsCallback() {
        var opened = false
        val events = buildMapScreenEvents(
            onStyleLoaded = {},
            onDownloadRegionSave = {},
            state = baseState(),
            callbacks = baseCallbacks(
                openDisplayedSavedRouteInfoEditor = { opened = true },
            ),
        )

        events.onSavedRouteInfoClick()

        assertTrue(opened)
    }

    @Test
    fun startLineTracking_callsCallbackForSelectedDrawing() {
        val drawing = lineDrawing(id = "42")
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
    fun showSelectedDrawingStats_callsCallbackForSelectedDrawing() {
        val drawing = lineDrawing(id = "7")
        var openedDrawing: MapDrawing? = null
        val events = buildMapScreenEvents(
            onStyleLoaded = {},
            onDownloadRegionSave = {},
            state = baseState(selectedDrawingForSheet = drawing),
            callbacks = baseCallbacks(openSelectedDrawingStats = { drawing, _ ->
                openedDrawing = drawing
            }),
        )

        events.onShowSelectedDrawingStats()

        assertEquals(drawing, openedDrawing)
    }

    @Test
    fun editSelectedDrawingTitle_opensEditableSheetWithTitleFocus() {
        val drawing = lineDrawing(id = "8")
        var openedDrawing: MapDrawing? = null
        var focusTitleOnOpen = false
        val events = buildMapScreenEvents(
            onStyleLoaded = {},
            onDownloadRegionSave = {},
            state = baseState(selectedDrawingForSheet = drawing),
            callbacks = baseCallbacks(openSelectedDrawingStats = { selectedDrawing, focusTitle ->
                openedDrawing = selectedDrawing
                focusTitleOnOpen = focusTitle
            }),
        )

        events.onEditSelectedDrawingTitle()

        assertEquals(drawing, openedDrawing)
        assertTrue(focusTitleOnOpen)
    }

    @Test
    fun showSelectedDrawingStats_ignoresWhenNoSelectedDrawing() {
        var called = false
        val events = buildMapScreenEvents(
            onStyleLoaded = {},
            onDownloadRegionSave = {},
            state = baseState(),
            callbacks = baseCallbacks(openSelectedDrawingStats = { _, _ -> called = true }),
        )

        events.onShowSelectedDrawingStats()

        assertFalse(called)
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
        requestNavigateBackToMainMenu: () -> Unit = {},
        setOverlayVisibility: (Boolean) -> Unit = {},
        clearDisplayedSavedRoute: () -> Unit = {},
        openDisplayedSavedRouteInfoEditor: () -> Unit = {},
        openSelectedDrawingStats: (MapDrawing, Boolean) -> Unit = { _, _ -> },
        startLineTracking: (MapDrawing) -> Unit = {},
        stopLineTracking: () -> Unit = {},
        onLockedLayerClick: (LayerGroup) -> Unit = {},
    ) = MapScreenEventBuilderCallbacks(
        setActionDockExpanded = {},
        requestNavigateBackToMainMenu = requestNavigateBackToMainMenu,
        openCanvasPicker = {},
        openDraftCanvasInfoEditor = {},
        openRecordingPicker = {},
        beginDrawingForActiveRegion = {},
        openCollabPlanDialog = {},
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
        onLockedLayerClick = onLockedLayerClick,
        requestOnlineBaseMap = {},
        toggleBearingBoxExpanded = {},
        showRecordingCancelDialog = {},
        clearDisplayedSavedRoute = clearDisplayedSavedRoute,
        openDisplayedSavedRouteInfoEditor = openDisplayedSavedRouteInfoEditor,
        openSelectedDrawingStats = openSelectedDrawingStats,
        startLineTracking = startLineTracking,
        stopLineTracking = stopLineTracking,
        startSavedRouteTracking = {},
    )

    private fun lineDrawing(id: String) = MapDrawing(
        id = id,
        featureType = DrawingFeatureType.LINE,
        points = listOf(
            GeoPoint(latitude = 0.0, longitude = 0.0),
            GeoPoint(latitude = 0.0, longitude = 1.0),
        ),
    )
}

@file:Suppress("SameParameterValue")

package com.dmcdev.yama.map.screen

import com.dmcdev.yama.draw.CanvasInfo
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.elevation.ElevationProfile
import com.dmcdev.yama.map.featureTypel.MapMode
import com.dmcdev.yama.map.screen.route.DisplayedSavedRoute
import com.dmcdev.yama.map.screen.route.OfflineSavedRouteCandidate
import com.dmcdev.yama.map.screen.route.RouteDisplayDecision
import com.dmcdev.yama.map.screen.route.SavedRouteDisplaySelectionCallbacks
import com.dmcdev.yama.map.screen.route.SavedRouteDisplaySelectionState
import com.dmcdev.yama.map.screen.route.applyUpdatedRecordingInfoToDisplayedSavedRoute
import com.dmcdev.yama.map.screen.route.resolveSavedRecordingDisplayDecision
import com.dmcdev.yama.record.RecordedRoute
import com.dmcdev.yama.record.RecordedRouteStats
import com.dmcdev.yama.record.RecordedTrackPoint
import com.dmcdev.yama.record.RecordingRegionMetadata
import com.dmcdev.yama.record.SavedRouteRecording
import com.dmcdev.yama.record.deriveRecordedRouteElevationProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MapScreenDialogEventBuilderTest {
    @Test
    fun canvasInfoEditorConfigs_preserveDraftAndSavedCanvasRules() {
        val draftEditor = CanvasInfoEditorSession(CanvasInfoEditorTarget.Draft)
        val savedEditor = CanvasInfoEditorSession(
            target = CanvasInfoEditorTarget.SavedCanvas,
            savedCanvas = savedCanvas(),
        )

        assertEquals("Close", draftEditor.editorConfig.confirmLabel)
        assertFalse(draftEditor.editorConfig.requiresNonBlankTitle)
        assertEquals("Apply", savedEditor.editorConfig.confirmLabel)
        assertTrue(savedEditor.editorConfig.requiresNonBlankTitle)
    }

    @Test
    fun recordingInfoEditorConfig_requiresNonBlankTitleAndUsesApply() {
        val editor = RecordingInfoEditorSession(savedRouteRecording(regionId = "region-1"))

        assertEquals("Apply", editor.editorConfig.confirmLabel)
        assertTrue(editor.editorConfig.requiresNonBlankTitle)
    }

    @Test
    fun canConfirmCanvasInfo_allowsBlankDraftTitle() {
        assertTrue(
            canConfirmCanvasInfo(
                editor = CanvasInfoEditorSession(CanvasInfoEditorTarget.Draft),
                title = "   ",
            ),
        )
    }

    @Test
    fun openDrawingStatsSheet_prefillsDrawingNameAndNotes() {
        val drawing = sampleDrawing().copy(
            info = CanvasInfo(
                title = "Lookout",
                notes = "great view",
            ),
        )

        val sheetState = openDrawingStatsSheet(drawing)

        assertEquals(drawing, sheetState.drawing)
        assertEquals("Lookout", sheetState.title)
        assertEquals("great view", sheetState.notes)
        assertEquals(drawing, sheetState.editor.originalDrawing)
    }

    @Test
    fun dismissDrawingInfoSheet_closesSheetWithoutPendingSaveFlow() {
        val drawingCanvasState = com.dmcdev.yama.draw.DrawingCanvasState().apply {
            loadCanvas(
                listOf(
                    sampleDrawing().copy(
                        info = CanvasInfo(
                            title = "Lookout",
                            notes = "great view",
                        ),
                    ),
                ),
            )
        }
        var sheetState: DrawingStatsSheetState? = openDrawingStatsSheet(
            sampleDrawing().copy(
                info = CanvasInfo(
                    title = "Lookout",
                    notes = "great view",
                ),
            ),
        ).copy(
            title = "Changed title",
            notes = "Changed notes",
        )

        dismissDrawingInfoSheet(
            sheetState = sheetState,
            drawingCanvasState = drawingCanvasState,
            callbacks = dialogCallbacks(
                setDrawingStatsSheetState = { sheetState = it },
            ),
        )

        assertEquals(null, sheetState)
        assertEquals("Changed title", drawingCanvasState.drawings.single().name)
        assertEquals("Changed notes", drawingCanvasState.drawings.single().notes)
    }


    @Test
    fun canConfirmCanvasInfo_blocksBlankSavedCanvasTitle() {
        assertFalse(
            canConfirmCanvasInfo(
                editor = CanvasInfoEditorSession(
                    target = CanvasInfoEditorTarget.SavedCanvas,
                    savedCanvas = savedCanvas(),
                ),
                title = "   ",
            ),
        )
    }

    @Test
    fun canConfirmCanvasInfo_allowsNonBlankSavedCanvasTitle() {
        assertTrue(
            canConfirmCanvasInfo(
                editor = CanvasInfoEditorSession(
                    target = CanvasInfoEditorTarget.SavedCanvas,
                    savedCanvas = savedCanvas(),
                ),
                title = " Ridge line ",
            ),
        )
    }

    @Test
    fun canConfirmRecordingInfo_blocksBlankTitle() {
        assertFalse(
            canConfirmRecordingInfo(
                editor = RecordingInfoEditorSession(savedRouteRecording(regionId = "region-1")),
                title = "   ",
            ),
        )
    }

    @Test
    fun canConfirmRecordingInfo_allowsNonBlankTitle() {
        assertTrue(
            canConfirmRecordingInfo(
                editor = RecordingInfoEditorSession(savedRouteRecording(regionId = "region-1")),
                title = " Scenic route ",
            ),
        )
    }

    @Test
    fun canvasInfoConfirmLabel_usesCloseWhenSavedCanvasUnchanged() {
        val editor = CanvasInfoEditorSession(
            target = CanvasInfoEditorTarget.SavedCanvas,
            savedCanvas = savedCanvas().copy(
                info = CanvasInfo(title = "Ridge line", notes = "Steep climb"),
            ),
        )

        assertEquals(
            "Close",
            canvasInfoConfirmLabel(
                editor = editor,
                title = " Ridge line ",
                notes = "Steep climb",
            ),
        )
    }

    @Test
    fun canvasInfoConfirmLabel_usesApplyWhenSavedCanvasChanged() {
        val editor = CanvasInfoEditorSession(
            target = CanvasInfoEditorTarget.SavedCanvas,
            savedCanvas = savedCanvas().copy(
                info = CanvasInfo(title = "Ridge line", notes = "Steep climb"),
            ),
        )

        assertEquals(
            "Apply",
            canvasInfoConfirmLabel(
                editor = editor,
                title = "Ridge line revised",
                notes = "Steep climb",
            ),
        )
    }

    @Test
    fun recordingInfoConfirmLabel_usesCloseWhenSavedRecordingUnchanged() {
        val editor = RecordingInfoEditorSession(
            savedRouteRecording(regionId = "region-1").copy(
                name = "Morning run",
                notes = "",
            ),
        )

        assertEquals(
            "Close",
            recordingInfoConfirmLabel(
                editor = editor,
                title = " Morning run ",
                notes = "   ",
            ),
        )
    }

    @Test
    fun recordingInfoConfirmLabel_usesApplyWhenSavedRecordingChanged() {
        val editor = RecordingInfoEditorSession(
            savedRouteRecording(regionId = "region-1").copy(
                name = "Morning run",
                notes = "",
            ),
        )

        assertEquals(
            "Apply",
            recordingInfoConfirmLabel(
                editor = editor,
                title = "Morning run revised",
                notes = "",
            ),
        )
    }

    @Test
    fun openSavedRecordingInfoEditor_populatesEditorTitleAndNotes() {
        var editor: RecordingInfoEditorSession? = null
        var statsState: RecordingInfoStatsState = RecordingInfoStatsState.Loading
        var title = ""
        var notes = ""
        val savedRecording = savedRouteRecording(regionId = "region-1")

        openSavedRecordingInfoEditor(
            savedRecording = savedRecording,
            displayedSavedRoute = null,
            setRecordingInfoEditor = { editor = it },
            setRecordingInfoTitle = { title = it },
            setRecordingInfoNotes = { notes = it },
            setRecordingInfoStatsState = { statsState = it },
        )

        assertEquals(savedRecording, editor?.savedRecording)
        assertEquals(savedRecording.name, title)
        assertEquals(savedRecording.notes, notes)
        assertEquals(RecordingInfoStatsState.Unloaded, statsState)
    }

    @Test
    fun openSavedRecordingInfoEditor_prefillsStatsWhenSameRouteAlreadyDisplayed() {
        var statsState: RecordingInfoStatsState = RecordingInfoStatsState.Unloaded
        val savedRecording = savedRouteRecording(regionId = "region-1")
        val displayedSavedRoute = DisplayedSavedRoute(
            recording = savedRecording,
            recordingId = savedRecording.id,
            regionId = "region-1",
            name = savedRecording.name,
            notes = savedRecording.notes,
            recordedDurationMillis = 120_000L,
            stats = routeStats(),
            points = routePoints(),
        )

        openSavedRecordingInfoEditor(
            savedRecording = savedRecording,
            displayedSavedRoute = displayedSavedRoute,
            setRecordingInfoEditor = {},
            setRecordingInfoTitle = {},
            setRecordingInfoNotes = {},
            setRecordingInfoStatsState = { statsState = it },
        )

        assertEquals(
            RecordingInfoStatsState.Loaded(
                recordedDurationMillis = 120_000L,
                stats = routeStats(),
                elevationProfile = routeProfile(),
            ),
            statsState,
        )
    }

    @Test
    fun dismissRecordingInfoEditor_clearsEditorTitleAndNotes() {
        var editor: RecordingInfoEditorSession? = RecordingInfoEditorSession(
            savedRouteRecording(regionId = "region-1")
        )
        var statsState: RecordingInfoStatsState = RecordingInfoStatsState.Loaded(
            recordedDurationMillis = 1_000L,
            stats = routeStats(),
            elevationProfile = routeProfile(),
        )
        var title = "Route 1"
        var notes = "Route notes"

        dismissRecordingInfoEditor(
            setRecordingInfoEditor = { editor = it },
            setRecordingInfoTitle = { title = it },
            setRecordingInfoNotes = { notes = it },
            setRecordingInfoStatsState = { statsState = it },
        )

        assertEquals(null, editor)
        assertEquals("", title)
        assertEquals("", notes)
        assertEquals(RecordingInfoStatsState.Unloaded, statsState)
    }

    @Test
    fun resolveSavedRecordingDisplayDecision_trackRequestShowsRouteWithTrackingFlag() {
        val action = resolveSavedRecordingDisplayDecision(
            savedRecording = savedRouteRecording(regionId = "region-1"),
            loadedRoute = loadedRoute(),
            routeStats = routeStats(),
            loadedPoints = routePoints(),
            state = SavedRouteDisplaySelectionState(
                mapMode = MapMode.ONLINE,
                currentOfflineRegionId = null,
                currentOfflineRegionBounds = null,
                currentOfflineSourceRegionId = null,
                offlineRouteCandidates = emptyList(),
            ),
            startTrackingOnDisplay = true,
        )

        assertTrue(action is RouteDisplayDecision.ShowNow)
        action as RouteDisplayDecision.ShowNow
        assertEquals("route-1", action.payload.recordingId)
        assertEquals("region-1", action.payload.regionId)
        assertEquals("Loaded notes", action.payload.notes)
        assertTrue(action.payload.startTrackingOnDisplay)
    }

    @Test
    fun resolveSavedRecordingDisplayDecision_offlineFallbackQueuesDeferredTracking() {
        val action = resolveSavedRecordingDisplayDecision(
            savedRecording = savedRouteRecording(regionId = "region-1"),
            loadedRoute = loadedRoute(),
            routeStats = routeStats(),
            loadedPoints = routePoints(),
            state = SavedRouteDisplaySelectionState(
                mapMode = MapMode.OFFLINE,
                currentOfflineRegionId = 1L,
                currentOfflineRegionBounds = org.maplibre.android.geometry.LatLngBounds.from(
                    10.0,
                    10.0,
                    9.0,
                    9.0,
                ),
                currentOfflineSourceRegionId = "region-1",
                offlineRouteCandidates = emptyList(),
            ),
            startTrackingOnDisplay = true,
        )

        assertTrue(action is RouteDisplayDecision.ShowError)
        val fallbackAction = resolveSavedRecordingDisplayDecision(
            savedRecording = savedRouteRecording(regionId = "region-1"),
            loadedRoute = loadedRoute(),
            routeStats = routeStats(),
            loadedPoints = routePoints(),
            state = SavedRouteDisplaySelectionState(
                mapMode = MapMode.OFFLINE,
                currentOfflineRegionId = 1L,
                currentOfflineRegionBounds = org.maplibre.android.geometry.LatLngBounds.from(
                    10.0,
                    10.0,
                    9.0,
                    9.0,
                ),
                currentOfflineSourceRegionId = "region-1",
                offlineRouteCandidates = listOf(
                    offlineRouteCandidate(
                        offlineRegionId = 2L,
                        north = 1.0,
                        east = 1.0,
                        south = -1.0,
                        west = -1.0,
                        sourceRegionId = "region-1",
                    ),
                ),
            ),
            startTrackingOnDisplay = true,
        )

        assertTrue(fallbackAction is RouteDisplayDecision.Defer)
        fallbackAction as RouteDisplayDecision.Defer
        val request =
            fallbackAction.request as com.dmcdev.yama.map.screen.route.PendingRouteDisplayRequest.AwaitOfflineRegion
        assertEquals(2L, request.targetOfflineRegionId)
        assertTrue(request.payload.startTrackingOnDisplay)
    }

    @Test
    fun applyUpdatedRecordingInfoToDisplayedSavedRoute_updatesMatchingDisplayedRoute() {
        val displayedRoute = displayedSavedRoute(recordingId = "route-1")
        val updatedRecording = savedRouteRecording(regionId = "region-9").copy(
            id = "route-1-renamed",
            name = "Summit Push",
            notes = "Water near creek",
        )

        val updated = applyUpdatedRecordingInfoToDisplayedSavedRoute(
            displayedSavedRoute = displayedRoute,
            originalRecordingId = "route-1",
            updatedRecording = updatedRecording,
        )

        assertEquals(updatedRecording, updated?.recording)
        assertEquals("route-1-renamed", updated?.recordingId)
        assertEquals("region-9", updated?.regionId)
        assertEquals("Summit Push", updated?.name)
        assertEquals("Water near creek", updated?.notes)
        assertEquals(displayedRoute.recordedDurationMillis, updated?.recordedDurationMillis)
        assertEquals(displayedRoute.stats, updated?.stats)
        assertEquals(displayedRoute.points, updated?.points)
    }

    @Test
    fun applyUpdatedRecordingInfoToDisplayedSavedRoute_ignoresDifferentDisplayedRoute() {
        val displayedRoute = displayedSavedRoute(recordingId = "other-route")
        val updatedRecording = savedRouteRecording(regionId = "region-9").copy(
            id = "route-1-renamed",
            name = "Summit Push",
            notes = "Water near creek",
        )

        val updated = applyUpdatedRecordingInfoToDisplayedSavedRoute(
            displayedSavedRoute = displayedRoute,
            originalRecordingId = "route-1",
            updatedRecording = updatedRecording,
        )

        assertEquals(displayedRoute, updated)
    }

    private fun savedCanvas() = SavedCanvas(
        id = "canvas-1",
        userId = "user-1",
        regionId = "region-1",
        info = CanvasInfo(title = "Original", notes = "Original notes"),
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 2L,
        drawings = emptyList(),
    )

    private fun sampleDrawing() = com.dmcdev.yama.draw.MapDrawing(
        id = "3",
        featureType = com.dmcdev.yama.draw.DrawingFeatureType.LINE,
        points = listOf(
            com.dmcdev.yama.draw.GeoPoint(latitude = -35.0, longitude = 149.0),
            com.dmcdev.yama.draw.GeoPoint(latitude = -35.001, longitude = 149.001),
        ),
    )

    private fun savedRouteRecording(regionId: String?) = SavedRouteRecording(
        id = "route-1",
        name = "Route 1",
        savedAtEpochMs = 1L,
        updatedAtEpochMs = 2L,
        backingFile = File("/tmp/route-1.gpx"),
        regionMetadata = RecordingRegionMetadata(
            regionId = regionId,
            regionName = "Region 1",
            regionSlug = "region_1",
            source = "online",
        ),
        notes = "Route notes",
    )

    private fun displayedSavedRoute(recordingId: String) = DisplayedSavedRoute(
        recording = savedRouteRecording(regionId = "region-1"),
        recordingId = recordingId,
        regionId = "region-1",
        name = "Displayed Route",
        notes = "Displayed notes",
        recordedDurationMillis = 90_000L,
        stats = routeStats(),
        points = routePoints(),
    )

    private fun loadedRoute() = RecordedRoute(
        name = "Loaded Route",
        exportedAtEpochMillis = 1L,
        recordedDurationMillis = 90_000L,
        points = routePoints(),
        notes = "Loaded notes",
    )

    private fun routeStats() = RecordedRouteStats(
        totalDistanceMeters = 1000.0,
        totalAscentMeters = 50.0,
        totalDescentMeters = 40.0,
        averagePaceMillisPerKm = 300_000L,
    )

    private fun routePoints() = listOf(
        RecordedTrackPoint(
            latitude = 0.0,
            longitude = 0.0,
            timeEpochMillis = 1L,
            elevationMeters = 100.0,
        ),
        RecordedTrackPoint(
            latitude = 0.5,
            longitude = 0.5,
            timeEpochMillis = 2L,
            elevationMeters = 120.0,
        ),
    )

    private fun routeProfile(): ElevationProfile =
        requireNotNull(deriveRecordedRouteElevationProfile(routePoints()))

    private fun offlineRouteCandidate(
        offlineRegionId: Long,
        north: Double,
        east: Double,
        south: Double,
        west: Double,
        sourceRegionId: String?,
    ) = OfflineSavedRouteCandidate(
        offlineRegionId = offlineRegionId,
        bounds = org.maplibre.android.geometry.LatLngBounds.from(north, east, south, west),
        sourceRegionId = sourceRegionId,
    )

    private fun dialogCallbacks(
        setDrawingStatsSheetState: (DrawingStatsSheetState?) -> Unit = {},
    ) = MapScreenDialogEventBuilderCallbacks(
        enterDrawSession = {},
        enterReadOnlyCanvasSession = {},
        beginPlanningForActiveRegion = {},
        requestCanvasCloseIfDirty = {},
        continuePendingCanvasClose = {},
        cancelPendingCanvasClose = {},
        clearTrackedLine = {},
        openExportDialog = { _, _, _, _, _, _, _ -> },
        detachDeletedCanvasFromDrafts = { _, _ -> },
        dismissRecordingPicker = {},
        resolveCurrentRecordingRegionId = { null },
        refreshSavedCanvases = { },
        refreshSavedRecordings = { },
        onOfflineRegionSelected = { _ -> },
        syncSavedCanvasToDrafts = { _, _ -> },
        snapshotCurrentDraft = { _, _ -> com.dmcdev.yama.draw.CanvasDraft() },
        openSavedCanvasInfoEditor = { _ -> },
        dismissCanvasInfoEditor = {},
        openSavedRecordingInfoEditor = { _ -> },
        dismissRecordingInfoEditor = {},
        applyRouteRecordingExit = { _ -> },
        savedRouteSelectionCallbacks = SavedRouteDisplaySelectionCallbacks(
            resolveCurrentRecordingRegionId = { null },
            resolveCurrentSavedRouteSelectionRequestToken = { 0 },
            nextSavedRouteSelectionRequestToken = { 1 },
            resolveCurrentRegionNavigationNonce = { 0 },
            isRecordingPickerVisible = { false },
            dismissRecordingPicker = {},
            resolveOfflineRegionItem = { null },
            onOfflineRegionSelected = { _ -> },
            setPendingRouteDisplayRequest = { _ -> },
            showRoute = { _ -> },
        ),
        setShowCanvasPicker = { _ -> },
        setShowCollabPlanDialog = { _ -> },
        setCanvasInfoTitle = { _ -> },
        setCanvasInfoNotes = { _ -> },
        updateCanvasInfoSavedCanvas = { _, _ -> },
        setRecordingInfoTitle = { _ -> },
        setRecordingInfoNotes = { _ -> },
        setRecordingInfoStatsState = { _ -> },
        setPendingInfoDismissTarget = {},
        setShowUnsavedCanvasChangesDialog = { _ -> },
        setShowSaveCanvasDialog = { _ -> },
        setSaveCanvasName = { _ -> },
        setDisplayedSavedRoute = { _ -> },
        showRoute = { _ -> },
        setPendingRouteDisplayRequest = { _ -> },
        setShowSaveRouteDialog = { _ -> },
        setRecordingTitle = { _ -> },
        setShowRecordingCancelDialog = { _ -> },
        setDrawingStatsSheetState = setDrawingStatsSheetState,
        setExportScope = { _ -> },
        setExportFormat = { _ -> },
        setExportFileName = { _ -> },
        setExportDialogContext = { _ -> },
        setPendingExportRequest = { _ -> },
        setPendingRecordingExportRequest = { _ -> },
    )
}

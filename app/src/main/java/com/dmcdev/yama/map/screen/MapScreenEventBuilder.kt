package com.dmcdev.yama.map.screen

import android.util.Log
import com.dmcdev.yama.MAP_SCREEN_TAG
import com.dmcdev.yama.MapStyle
import com.dmcdev.yama.ResolvedStyleSelection
import com.dmcdev.yama.TileSource
import com.dmcdev.yama.draw.DrawingCanvasState
import com.dmcdev.yama.draw.ExportScope
import com.dmcdev.yama.draw.ExportableCanvasMetadata
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.draw.drawingSessionExportScopes
import com.dmcdev.yama.map.screen.route.DisplayedSavedRoute
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.record.RouteRecordingSessionSnapshot
import com.dmcdev.yama.resolveOnlineStyleSelection
import org.maplibre.android.maps.Style
import java.time.OffsetDateTime

internal data class MapScreenEventBuilderState(
    val onlineRegion: NavRegion?,
    val isDrawingCanvasVisible: Boolean,
    val displayedSavedRoute: DisplayedSavedRoute?,
    val isDisplayedSavedRouteVisible: Boolean,
    val recordingSnapshot: RouteRecordingSessionSnapshot,
    val activeCanvasRegionId: String?,
    val currentCanvasName: String?,
    val currentCanvasNotes: String,
    val currentCanvasSourceId: String?,
    val selectedDrawingForSheet: MapDrawing?,
    val drawingCanvasState: DrawingCanvasState,
    val baseMapSelectionEnabled: Boolean,
    val baseMapStyles: List<MapStyle>,
    val canCopyOrExportCurrentCanvas: Boolean = true,
)

internal data class MapScreenEventBuilderCallbacks(
    val setActionDockExpanded: (Boolean) -> Unit,
    val requestNavigateBackToMainMenu: () -> Unit,
    val openCanvasPicker: () -> Unit,
    val openCanvasInfoEditor: () -> Unit,
    val openRecordingPicker: () -> Unit,
    val beginDrawingForActiveRegion: () -> Unit,
    val openCollabPlanDialog: () -> Unit,
    val beginRouteRecordingForActiveRegion: () -> Unit,
    val setDownloadRegionActivity: () -> Unit,
    val setOverlayVisibility: (Boolean) -> Unit,
    val openLayers: () -> Unit,
    val handleLocationButtonClick: () -> Unit,
    val startOrResumeRouteRecording: () -> Unit,
    val pauseRouteRecording: () -> Unit,
    val discardRecordedRoute: () -> Unit,
    val showSaveRouteDialog: () -> Unit,
    val exitRouteRecordingMode: () -> Unit,
    val showSaveDrawingDialog: () -> Unit,
    val openExportDialog: (
        drawings: List<MapDrawing>,
        metadata: ExportableCanvasMetadata,
        selectedDrawingId: String?,
        availableScopes: List<ExportScope>,
        hasSelectedDrawing: Boolean,
        hasActiveStroke: Boolean,
    ) -> Unit,
    val cacheCurrentDraft: () -> Unit,
    val setDefaultActivity: () -> Unit,
    val closeLayersAndApply: () -> Unit,
    val updateLayerVisibility: (String, Boolean) -> Unit,
    val updateExclusiveLayerVisibility: (String, Boolean) -> Unit,
    val updateLayerOpacity: (String, Float) -> Unit,
    val updateAllowLayering: (Boolean) -> Unit,
    val onLockedLayerClick: (com.dmcdev.yama.LayerGroup) -> Unit,
    val requestOnlineBaseMap: (ResolvedStyleSelection) -> Unit,
    val toggleBearingBoxExpanded: () -> Unit,
    val showRecordingCancelDialog: () -> Unit,
    val clearDisplayedSavedRoute: () -> Unit,
    val openDisplayedSavedRouteInfoEditor: () -> Unit,
    val openSelectedDrawingStats: (MapDrawing, Boolean) -> Unit,
    val startLineTracking: (MapDrawing) -> Unit,
    val stopLineTracking: () -> Unit,
    val startSavedRouteTracking: () -> Unit,
)

internal fun buildMapScreenEvents(
    onStyleLoaded: (Style) -> Unit,
    onDownloadRegionSave: (List<TileSource>) -> Unit,
    state: MapScreenEventBuilderState,
    callbacks: MapScreenEventBuilderCallbacks,
): MapScreenEvents = MapScreenEvents(
    onStyleLoaded = onStyleLoaded,
    onDownloadRegionSave = onDownloadRegionSave,
    onDismissDownloadRegion = callbacks.setDefaultActivity,
    onActionDockExpandedChange = callbacks.setActionDockExpanded,
    onMainMenuClick = callbacks.requestNavigateBackToMainMenu,
    onCanvasPickerClick = callbacks.openCanvasPicker,
    onCanvasInfoClick = callbacks.openCanvasInfoEditor,
    onRecordingsClick = callbacks.openRecordingPicker,
    onDrawClick = callbacks.beginDrawingForActiveRegion,
    onCollabPlanClick = callbacks.openCollabPlanDialog,
    onRecordClick = callbacks.beginRouteRecordingForActiveRegion,
    onDownloadRegionClick = buildDownloadRegionClick(
        state.onlineRegion,
        callbacks.setDownloadRegionActivity
    ),
    onOverlayVisibilityClick = buildOverlayVisibilityClick(
        isDrawingCanvasVisible = state.isDrawingCanvasVisible,
        displayedSavedRoute = state.displayedSavedRoute,
        isDisplayedSavedRouteVisible = state.isDisplayedSavedRouteVisible,
        setOverlayVisibility = callbacks.setOverlayVisibility,
    ),
    onLayersClick = callbacks.openLayers,
    onLocationClick = callbacks.handleLocationButtonClick,
    onStartOrResumeRecording = callbacks.startOrResumeRouteRecording,
    onPauseRecording = callbacks.pauseRouteRecording,
    onCancelRecording = buildCancelRecordingClick(
        recordingSnapshot = state.recordingSnapshot,
        showRecordingCancelDialog = callbacks.showRecordingCancelDialog,
        discardRecordedRoute = callbacks.discardRecordedRoute,
    ),
    onSaveRecording = callbacks.showSaveRouteDialog,
    onCloseRecording = callbacks.exitRouteRecordingMode,
    onCloseSavedRoute = callbacks.clearDisplayedSavedRoute,
    onSavedRouteInfoClick = callbacks.openDisplayedSavedRouteInfoEditor,
    onDrawingModeSelected = state.drawingCanvasState::setTool,
    onDrawingColorSelected = state.drawingCanvasState::setColor,
    onSaveDrawing = callbacks.showSaveDrawingDialog,
    onExportDrawing = buildExportDrawingClick(state, callbacks.openExportDialog),
    onUndoDrawing = state.drawingCanvasState::undo,
    onRedoDrawing = state.drawingCanvasState::redo,
    onDeleteSelectedDrawing = state.drawingCanvasState::deleteSelectedDrawing,
    onCancelActiveShape = state.drawingCanvasState::cancelActiveStroke,
    onCompleteActiveShape = state.drawingCanvasState::finishStroke,
    onDeselectSelectedDrawing = state.drawingCanvasState::clearSelectionState,
    onCloseDrawing = {
        callbacks.cacheCurrentDraft()
        callbacks.setDefaultActivity()
    },
    onLayersDismiss = callbacks.closeLayersAndApply,
    onLayerVisibilityChanged = callbacks.updateLayerVisibility,
    onExclusiveLayerVisibilityChanged = callbacks.updateExclusiveLayerVisibility,
    onLayerOpacityChanged = callbacks.updateLayerOpacity,
    onAllowLayeringChanged = callbacks.updateAllowLayering,
    onLockedLayerClick = callbacks.onLockedLayerClick,
    onBaseMapSelected = buildBaseMapSelectionClick(
        onlineRegion = state.onlineRegion,
        baseMapSelectionEnabled = state.baseMapSelectionEnabled,
        baseMapStyles = state.baseMapStyles,
        requestOnlineBaseMap = callbacks.requestOnlineBaseMap,
    ),
    onBearingBoxExpandedChange = callbacks.toggleBearingBoxExpanded,
    onStatusIndicatorClick = callbacks.beginRouteRecordingForActiveRegion,
    onEditSelectedDrawingTitle = {
        state.selectedDrawingForSheet?.let { drawing ->
            callbacks.openSelectedDrawingStats(drawing, true)
        }
    },
    onShowSelectedDrawingStats = {
        state.selectedDrawingForSheet?.let { drawing ->
            callbacks.openSelectedDrawingStats(drawing, false)
        }
    },
    onStartLineTracking = {
        state.selectedDrawingForSheet?.let(callbacks.startLineTracking)
    },
    onStopLineTracking = callbacks.stopLineTracking,
    onTrackSavedRoute = callbacks.startSavedRouteTracking,
)

private fun buildDownloadRegionClick(
    onlineRegion: NavRegion?,
    setDownloadRegionActivity: () -> Unit,
): () -> Unit = {
    if (onlineRegion != null) {
        setDownloadRegionActivity()
    } else {
        Log.w(MAP_SCREEN_TAG, "Download region is only available for online regions")
    }
}

private fun buildOverlayVisibilityClick(
    isDrawingCanvasVisible: Boolean,
    displayedSavedRoute: DisplayedSavedRoute?,
    isDisplayedSavedRouteVisible: Boolean,
    setOverlayVisibility: (Boolean) -> Unit,
): () -> Unit = {
    val nextVisibility = !(isDrawingCanvasVisible ||
            (displayedSavedRoute != null && isDisplayedSavedRouteVisible))
    setOverlayVisibility(nextVisibility)
}

private fun buildCancelRecordingClick(
    recordingSnapshot: RouteRecordingSessionSnapshot,
    showRecordingCancelDialog: () -> Unit,
    discardRecordedRoute: () -> Unit,
): () -> Unit = {
    if (recordingSnapshot.shouldConfirmCancel) {
        showRecordingCancelDialog()
    } else {
        discardRecordedRoute()
    }
}

private fun buildExportDrawingClick(
    state: MapScreenEventBuilderState,
    openExportDialog: (
        drawings: List<MapDrawing>,
        metadata: ExportableCanvasMetadata,
        selectedDrawingId: String?,
        availableScopes: List<ExportScope>,
        hasSelectedDrawing: Boolean,
        hasActiveStroke: Boolean,
    ) -> Unit,
): () -> Unit = {
    if (state.canCopyOrExportCurrentCanvas) {
        openExportDialog(
            state.drawingCanvasState.snapshotDrawings(),
            ExportableCanvasMetadata(
                regionId = state.activeCanvasRegionId,
                canvasName = state.currentCanvasName,
                canvasNotes = state.currentCanvasNotes,
                canvasId = state.currentCanvasSourceId,
                exportedAt = OffsetDateTime.now().toString(),
            ),
            state.selectedDrawingForSheet?.id,
            drawingSessionExportScopes(),
            state.selectedDrawingForSheet != null,
            state.drawingCanvasState.hasActiveStroke,
        )
    }
}

private fun buildBaseMapSelectionClick(
    onlineRegion: NavRegion?,
    baseMapSelectionEnabled: Boolean,
    baseMapStyles: List<MapStyle>,
    requestOnlineBaseMap: (ResolvedStyleSelection) -> Unit,
): (MapStyle) -> Unit = { newStyle ->
    if (baseMapSelectionEnabled) {
        val selection = resolveOnlineStyleSelection(
            baseMapStyles = baseMapStyles,
            onlineRegion = onlineRegion,
            preferredStyleId = newStyle.id,
        )
        if (selection != null) {
            requestOnlineBaseMap(selection)
        }
    }
}

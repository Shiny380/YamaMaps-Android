package com.dmcdev.yama.map.screen

import android.location.Location
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetState
import androidx.compose.material3.Slider
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.dmcdev.yama.ConnectionStatusBanner
import com.dmcdev.yama.LayerGroup
import com.dmcdev.yama.MapStyle
import com.dmcdev.yama.R
import com.dmcdev.yama.StyleStateBucket
import com.dmcdev.yama.TileSource
import com.dmcdev.yama.draw.BrowseSelectedDrawingPalette
import com.dmcdev.yama.draw.DrawingCanvasOverlay
import com.dmcdev.yama.draw.DrawingCanvasState
import com.dmcdev.yama.draw.DrawingColor
import com.dmcdev.yama.draw.DrawingGestureOverlay
import com.dmcdev.yama.draw.DrawingPalette
import com.dmcdev.yama.draw.DrawingToolMode
import com.dmcdev.yama.draw.DrawingVisibleHandleSnapshot
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.draw.canExportCommittedDrawings
import com.dmcdev.yama.map.chrome.BearingBox
import com.dmcdev.yama.map.chrome.CenterMapTargetIndicator
import com.dmcdev.yama.map.chrome.FreehandStatusIndicator
import com.dmcdev.yama.map.chrome.LayerSelectButton
import com.dmcdev.yama.map.chrome.MapActionDock
import com.dmcdev.yama.map.chrome.OverlayVisibilityButton
import com.dmcdev.yama.map.chrome.RouteRecordingStatusIndicator
import com.dmcdev.yama.map.chrome.StopLineTrackingButton
import com.dmcdev.yama.map.chrome.UserLocationButton
import com.dmcdev.yama.map.featureTypel.CameraModeCustom
import com.dmcdev.yama.map.featureTypel.MapActivityState
import com.dmcdev.yama.map.featureTypel.MapUiPreferences
import com.dmcdev.yama.map.layer.LayerGroupItem
import com.dmcdev.yama.map.layer.LayerSelection
import com.dmcdev.yama.map.layer.VisibleLegendOverlay
import com.dmcdev.yama.map.screen.route.DisplayedSavedRoute
import com.dmcdev.yama.offline.DownloadRegionGestureOverlay
import com.dmcdev.yama.offline.DownloadRegionSelector
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.offline.RegionSelectionFAB
import com.dmcdev.yama.offline.RememberRegionSelection
import com.dmcdev.yama.orderedLayerGroups
import com.dmcdev.yama.record.RecordedRouteStats
import com.dmcdev.yama.record.RecordingPalette
import com.dmcdev.yama.record.RouteRecordingOverlay
import com.dmcdev.yama.record.RouteRecordingSessionSnapshot
import com.dmcdev.yama.record.RouteRecordingStatus
import com.dmcdev.yama.record.SavedRoutePalette
import com.dmcdev.yama.record.shouldShowRouteRecordingStatusIndicator
import com.dmcdev.yama.resolveVisibleSourceLegends
import com.dmcdev.yama.subscriptions.EntitlementPolicy
import com.dmcdev.yama.subscriptions.UserEntitlements
import com.dmcdev.yama.tutorial.LocalTutorialStep
import com.dmcdev.yama.tutorial.MapTutorials
import com.dmcdev.yama.tutorial.TutorialTargetId
import com.dmcdev.yama.tutorial.tutorialTarget
import okhttp3.OkHttpClient
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.ramani.compose.CameraPosition
import org.ramani.compose.CameraPositionState
import org.ramani.compose.LocationRequestProperties
import org.ramani.compose.LocationStyling
import org.ramani.compose.MapLibre
import org.ramani.compose.UiSettings
import org.ramani.compose.MapStyle as RamaniMapStyle

internal data class MapScreenSceneState(
    val styleBuilder: RamaniMapStyle?,
    val styleReloadToken: Int,
    val mapView: MapView,
    val mapLibreMap: MapLibreMap?,
    val cameraPosition: CameraPositionState,
    val locationRequestProperties: LocationRequestProperties,
    val locationStyling: LocationStyling,
    val cameraMode: MutableIntState,
    val renderMode: Int,
    val drawUiSettings: UiSettings,
    val httpClient: OkHttpClient,
    val currentStyleUri: String?,
    val activeStyleState: StyleStateBucket,
    val drawingCanvasState: DrawingCanvasState,
    val drawingHandleSnapshot: DrawingVisibleHandleSnapshot,
    val trackedLineDrawingId: String?,
    val trackedSavedRouteRecordingId: String?,
    val isDrawingCanvasVisible: Boolean,
    val canEditCurrentCanvas: Boolean,
    val displayedSavedRoute: DisplayedSavedRoute?,
    val isDisplayedSavedRouteVisible: Boolean,
    val recordingSnapshot: RouteRecordingSessionSnapshot,
    val activityState: MapActivityState,
    val downloadRegionSelection: MutableState<RememberRegionSelection>,
    val onlineRegion: NavRegion?,
    val mapUiPreferences: MapUiPreferences,
    val tileSettings: Map<String, TileSource>,
    val layerGroups: Map<String, LayerGroup>,
    val showMapboxLogo: Boolean,
)

internal data class MapScreenActionState(
    val dockOnLeft: Boolean,
    val isActionDockExpanded: Boolean,
    val activeRegionId: String?,
    val onlineRegion: NavRegion?,
    val activityState: MapActivityState,
    val activityStateState: MutableState<MapActivityState>,
    val downloadRegionSelection: MutableState<RememberRegionSelection>,
    val isDrawingCanvasVisible: Boolean,
    val canEditCurrentCanvas: Boolean,
    val displayedSavedRoute: DisplayedSavedRoute?,
    val isDisplayedSavedRouteVisible: Boolean,
    val recordingSnapshot: RouteRecordingSessionSnapshot,
    val recordedDurationMillis: Long?,
    val recordingStats: RecordedRouteStats?,
    val currentCanvasName: String?,
    val selectedDrawingForSheet: MapDrawing?,
    val selectedPoiDistanceDisplay: String?,
    val drawingCanvasState: DrawingCanvasState,
    val shouldShowConnectionBanner: Boolean,
    val bearingBoxCameraPosition: CameraPosition,
    val rasterDemElevationMeters: Double?,
    val compassBearing: Double,
    val userLocation: Location,
    val hasUserLocationFix: Boolean,
    val isBearingBoxExpanded: Boolean,
    val cameraModeCustom: CameraModeCustom,
    val isLineTrackingActive: Boolean,
    val lineTrackingDisplay: String?,
    val canTrackSelectedLine: Boolean,
    val isTrackingSelectedLine: Boolean,
    val canTrackDisplayedSavedRoute: Boolean,
    val isTrackingDisplayedSavedRoute: Boolean,
    val canCopyOrExportCurrentCanvas: Boolean = true,
)

@OptIn(ExperimentalMaterial3Api::class)
internal data class MapScreenLayerState(
    val showLayersSheet: Boolean,
    val sheetState: SheetState,
    val layerGroups: Map<String, LayerGroup>,
    val allowLayering: Boolean,
    val entitlements: UserEntitlements,
    val baseMaps: List<MapStyle>,
    val selectedBaseMap: MapStyle?,
    val baseMapSelectionEnabled: Boolean,
)

internal data class MapScreenEvents(
    val onStyleLoaded: (Style) -> Unit,
    val onDownloadRegionSave: (List<TileSource>) -> Unit,
    val onDismissDownloadRegion: () -> Unit,
    val onActionDockExpandedChange: (Boolean) -> Unit,
    val onMainMenuClick: () -> Unit,
    val onCanvasPickerClick: () -> Unit,
    val onRecordingsClick: () -> Unit,
    val onDrawClick: () -> Unit,
    val onCollabPlanClick: () -> Unit,
    val onRecordClick: () -> Unit,
    val onDownloadRegionClick: () -> Unit,
    val onOverlayVisibilityClick: () -> Unit,
    val onLayersClick: () -> Unit,
    val onLocationClick: () -> Unit,
    val onStartOrResumeRecording: () -> Unit,
    val onPauseRecording: () -> Unit,
    val onCancelRecording: () -> Unit,
    val onSaveRecording: () -> Unit,
    val onCloseRecording: () -> Unit,
    val onCloseSavedRoute: () -> Unit,
    val onSavedRouteInfoClick: () -> Unit,
    val onCanvasInfoClick: () -> Unit,
    val onDrawingModeSelected: (DrawingToolMode) -> Unit,
    val onDrawingColorSelected: (DrawingColor) -> Unit,
    val onSaveDrawing: () -> Unit,
    val onExportDrawing: () -> Unit,
    val onUndoDrawing: () -> Unit,
    val onRedoDrawing: () -> Unit,
    val onDeleteSelectedDrawing: () -> Unit,
    val onCancelActiveShape: () -> Unit,
    val onCompleteActiveShape: () -> Unit,
    val onDeselectSelectedDrawing: () -> Unit,
    val onCloseDrawing: () -> Unit,
    val onLayersDismiss: () -> Unit,
    val onLayerVisibilityChanged: (String, Boolean) -> Unit,
    val onExclusiveLayerVisibilityChanged: (String, Boolean) -> Unit,
    val onLayerOpacityChanged: (String, Float) -> Unit,
    val onAllowLayeringChanged: (Boolean) -> Unit,
    val onLockedLayerClick: (LayerGroup) -> Unit,
    val onBaseMapSelected: (MapStyle) -> Unit,
    val onBearingBoxExpandedChange: () -> Unit,
    val onStatusIndicatorClick: () -> Unit,
    val onEditSelectedDrawingTitle: () -> Unit,
    val onShowSelectedDrawingStats: () -> Unit,
    val onStartLineTracking: () -> Unit,
    val onStopLineTracking: () -> Unit,
    val onTrackSavedRoute: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MapScreenContent(
    sceneState: MapScreenSceneState,
    actionState: MapScreenActionState,
    layerState: MapScreenLayerState,
    events: MapScreenEvents,
    modifier: Modifier = Modifier,
) {
    val tutorialStep = LocalTutorialStep.current
    var previousTutorialTargetId by remember { mutableStateOf<TutorialTargetId?>(null) }
    LaunchedEffect(tutorialStep?.targetId) {
        if (previousTutorialTargetId == MapTutorials.expandedBearingBoxTarget &&
            tutorialStep?.targetId == MapTutorials.bearingBoxTarget &&
            actionState.isBearingBoxExpanded
        ) {
            events.onBearingBoxExpandedChange()
        }
        previousTutorialTargetId = tutorialStep?.targetId
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (sceneState.styleBuilder == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.CircularProgressIndicator()
            }
        } else {
            androidx.compose.runtime.key(sceneState.styleReloadToken) {
                MapLibre(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (actionState.activityState == MapActivityState.DRAW) {
                                Modifier.tutorialTarget(MapTutorials.planCanvasTarget)
                            } else {
                                Modifier
                            },
                        ),
                    mapView = sceneState.mapView,
                    style = sceneState.styleBuilder,
                    cameraPositionState = sceneState.cameraPosition,
                    locationRequestProperties = sceneState.locationRequestProperties,
                    locationStyling = sceneState.locationStyling,
                    cameraMode = sceneState.cameraMode,
                    renderMode = sceneState.renderMode,
                    uiSettings = sceneState.drawUiSettings,
                    httpClient = sceneState.httpClient,
                    onStyleLoaded = events.onStyleLoaded,
                ) {
                    if (sceneState.isDrawingCanvasVisible &&
                        sceneState.activeStyleState.loadedStyleUri == sceneState.currentStyleUri
                    ) {
                        DrawingCanvasOverlay(
                            canvasState = sceneState.drawingCanvasState,
                            handleSnapshot = sceneState.drawingHandleSnapshot,
                            trackedLineDrawingId = sceneState.trackedLineDrawingId,
                            editingEnabled = sceneState.activityState == MapActivityState.DRAW &&
                                    sceneState.canEditCurrentCanvas,
                        )
                    }
                    if (sceneState.isDisplayedSavedRouteVisible) {
                        sceneState.displayedSavedRoute?.let { savedRoute ->
                            RouteRecordingOverlay(
                                points = savedRoute.points,
                                isTracked = sceneState.trackedSavedRouteRecordingId == savedRoute.recordingId,
                                showEndPoint = true,
                            )
                        }
                    }
                    if (sceneState.activityState == MapActivityState.RECORD) {
                        RouteRecordingOverlay(points = sceneState.recordingSnapshot.points)
                    }
                    if (sceneState.onlineRegion != null &&
                        sceneState.activityState == MapActivityState.CREATE_REGION
                    ) {
                        val startZoom by remember {
                            mutableStateOf(actionState.bearingBoxCameraPosition.zoom?.toInt() ?: 10)
                        }
                        DownloadRegionSelector(
                            sceneState.downloadRegionSelection,
                            startZoom,
                            sceneState.mapUiPreferences.activeColorPreset.color.toRamaniColorString(),
                            sceneState.tileSettings,
                            sceneState.layerGroups,
                            onSave = events.onDownloadRegionSave,
                            onDismiss = events.onDismissDownloadRegion,
                        )
                    }
                }
            }
        }
        if (actionState.activityState == MapActivityState.DRAW &&
            actionState.isDrawingCanvasVisible &&
            sceneState.activeStyleState.loadedStyleUri == sceneState.currentStyleUri
        ) {
            DrawingGestureOverlay(
                mapView = sceneState.mapView,
                map = sceneState.mapLibreMap,
                layerGroups = sceneState.layerGroups,
                canvasState = actionState.drawingCanvasState,
                enabled = actionState.canEditCurrentCanvas,
            )
        }
        if (sceneState.onlineRegion != null &&
            actionState.activityState == MapActivityState.CREATE_REGION
        ) {
            DownloadRegionGestureOverlay(
                mapView = sceneState.mapView,
                map = sceneState.mapLibreMap,
                regionSelection = sceneState.downloadRegionSelection.value,
                enabled = sceneState.activeStyleState.loadedStyleUri == sceneState.currentStyleUri,
            )
        }
        if (sceneState.activeStyleState.loadedStyleUri == sceneState.currentStyleUri) {
            VisibleLegendOverlay(
                visibleSourceLegends = resolveVisibleSourceLegends(
                    sceneState.tileSettings,
                    sceneState.layerGroups,
                )
            )
        }
        if (sceneState.showMapboxLogo) {
            Image(
                painter = painterResource(id = R.drawable.mapbox_logo_white),
                contentDescription = "Mapbox logo",
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 100.dp, bottom = 2.dp)
                    .height(18.dp),
            )
        }
        CenterMapTargetIndicator()
        BearingBox(
            modifier = Modifier
                .tutorialTarget(
                    if (actionState.isBearingBoxExpanded) {
                        MapTutorials.expandedBearingBoxTarget
                    } else {
                        MapTutorials.bearingBoxTarget
                    },
                )
                .padding(
                    top = if (actionState.shouldShowConnectionBanner) 36.dp else 8.dp,
                    start = 8.dp,
                    end = 8.dp,
                    bottom = 8.dp,
                )
                .align(Alignment.TopCenter),
            compassBearing = actionState.compassBearing,
            cameraPosition = actionState.bearingBoxCameraPosition,
            elevationMeters = actionState.rasterDemElevationMeters,
            userLocation = actionState.userLocation,
            hasUserLocationFix = actionState.hasUserLocationFix,
            currentCanvasName = if (actionState.isDrawingCanvasVisible) {
                actionState.currentCanvasName
                    ?: if (actionState.activityState == MapActivityState.DRAW) {
                        "New / unsaved canvas"
                    } else {
                        null
                    }
            } else {
                null
            },
            lineTrackingDisplay = actionState.lineTrackingDisplay,
            expanded = actionState.isBearingBoxExpanded,
            onExpandedChange = { events.onBearingBoxExpandedChange() },
        )
        if (shouldShowRouteRecordingStatusIndicator(actionState.recordingSnapshot)) {
            RouteRecordingStatusIndicator(
                isPaused = actionState.recordingSnapshot.status == RouteRecordingStatus.PAUSED,
                onClick = events.onStatusIndicatorClick,
                modifier = Modifier
                    .padding(
                        start = 16.dp,
                        top = if (actionState.shouldShowConnectionBanner) 36.dp else 8.dp,
                    )
                    .align(Alignment.TopStart),
            )
        }
        if (actionState.drawingCanvasState.isFreehandContinuationActive) {
            FreehandStatusIndicator(
                modifier = Modifier
                    .padding(
                        end = 16.dp,
                        top = if (actionState.shouldShowConnectionBanner) 36.dp else 8.dp,
                    )
                    .align(Alignment.TopEnd),
            )
        }
        if (actionState.shouldShowConnectionBanner) {
            ConnectionStatusBanner(
                translucent = true,
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .align(Alignment.TopCenter),
            )
        }
        MapScreenActionArea(actionState = actionState, events = events)
        if (layerState.showLayersSheet) {
            LayerSelection(
                sheetState = layerState.sheetState,
                onDismiss = events.onLayersDismiss,
                allowLayering = layerState.allowLayering,
                onAllowLayeringChange = events.onAllowLayeringChanged,
                items = orderedLayerGroups(layerState.layerGroups).map { group ->
                    LayerGroupItem(source = group) {
                        val currentGroup = layerState.layerGroups[group.id] ?: group
                        val isEnabled = EntitlementPolicy.canAccess(
                            currentGroup,
                            layerState.entitlements,
                        )
                        val isLocked = EntitlementPolicy.isLayerGroupLocked(
                            currentGroup,
                            layerState.entitlements,
                        )
                        MapScreenLayerGroupItem(
                            group = group,
                            currentGroup = currentGroup,
                            useRadioButton = group.avoidOverlap && !layerState.allowLayering,
                            isEnabled = isEnabled,
                            isLocked = isLocked,
                            onVisibilityChange = { visible ->
                                if (isEnabled) {
                                    if (group.avoidOverlap && !layerState.allowLayering) {
                                        events.onExclusiveLayerVisibilityChanged(group.id, visible)
                                    } else {
                                        events.onLayerVisibilityChanged(group.id, visible)
                                    }
                                }
                            },
                            onOpacityChange = { opacity ->
                                if (isEnabled) {
                                    events.onLayerOpacityChanged(group.id, opacity)
                                }
                            },
                            onLockedClick = { events.onLockedLayerClick(currentGroup) },
                        )
                    }
                },
                baseMaps = layerState.baseMaps,
                selectedBaseMap = layerState.selectedBaseMap,
                baseMapSelectionEnabled = layerState.baseMapSelectionEnabled,
                onBaseMapSelected = events.onBaseMapSelected,
            )
        }
    }
}

@Composable
private fun MapScreenActionArea(
    actionState: MapScreenActionState,
    events: MapScreenEvents,
) {
    val actionDockAlignment =
        if (actionState.dockOnLeft) Alignment.BottomStart else Alignment.BottomEnd
    Box(modifier = Modifier.fillMaxSize()) {
        if (actionState.isActionDockExpanded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures {
                            events.onActionDockExpandedChange(false)
                        }
                    },
            )
        }

        Box(
            modifier = Modifier
                .align(actionDockAlignment)
                .padding(16.dp)
        ) {
            val mapActionDock: @Composable () -> Unit = {
                MapActionDock(
                    dockOnLeft = actionState.dockOnLeft,
                    expanded = actionState.isActionDockExpanded,
                    canDraw = actionState.activeRegionId != null &&
                            (actionState.canEditCurrentCanvas ||
                                    !actionState.canCopyOrExportCurrentCanvas),
                    canRecord = actionState.activeRegionId != null,
                    canDownloadRegion = actionState.onlineRegion != null,
                    onExpandedChange = events.onActionDockExpandedChange,
                    onMainMenuClick = events.onMainMenuClick,
                    onCanvasPickerClick = events.onCanvasPickerClick,
                    onRecordingsClick = events.onRecordingsClick,
                    onDrawClick = events.onDrawClick,
                    onCollabPlanClick = events.onCollabPlanClick,
                    onRecordClick = events.onRecordClick,
                    onDownloadRegionClick = events.onDownloadRegionClick,
                    utilityButtons = {
                        val isAnyOverlayVisible = actionState.isDrawingCanvasVisible ||
                                (actionState.displayedSavedRoute != null &&
                                        actionState.isDisplayedSavedRouteVisible)
                        if (actionState.isLineTrackingActive) {
                            StopLineTrackingButton(onClick = events.onStopLineTracking)
                        }
                        OverlayVisibilityButton(
                            isVisible = isAnyOverlayVisible,
                            onClick = events.onOverlayVisibilityClick,
                        )
                        LayerSelectButton(onClick = events.onLayersClick)
                        UserLocationButton(
                            cameraModeCustom = actionState.cameraModeCustom,
                            onClick = events.onLocationClick,
                        )
                    },
                )
            }
            val recordingPalette: @Composable () -> Unit = {
                RecordingPalette(
                    snapshot = actionState.recordingSnapshot,
                    recordedDurationMillis = actionState.recordedDurationMillis,
                    stats = actionState.recordingStats,
                    onStartOrResume = events.onStartOrResumeRecording,
                    onPause = events.onPauseRecording,
                    onCancel = events.onCancelRecording,
                    onSave = events.onSaveRecording,
                    onClose = events.onCloseRecording,
                )
            }
            val drawingPalette: @Composable (Modifier) -> Unit = { paletteModifier ->
                DrawingPalette(
                    selectedTool = actionState.drawingCanvasState.selectedTool,
                    selectedColor = actionState.drawingCanvasState.selectedColor,
                    selectedDrawing = actionState.selectedDrawingForSheet,
                    selectedPoiDistanceDisplay = actionState.selectedPoiDistanceDisplay,
                    canTrackSelectedLine = actionState.canTrackSelectedLine,
                    isTrackingSelectedLine = actionState.isTrackingSelectedLine,
                    hasCanvasContent = actionState.drawingCanvasState.hasCanvasContent,
                    canExport = actionState.canCopyOrExportCurrentCanvas &&
                            canExportCommittedDrawings(
                                hasCommittedDrawings = actionState.drawingCanvasState.hasDrawings,
                                hasActiveStroke = actionState.drawingCanvasState.hasActiveStroke,
                            ),
                    canUndo = actionState.drawingCanvasState.canUndo,
                    canRedo = actionState.drawingCanvasState.canRedo,
                    canCompleteActiveShape = actionState.drawingCanvasState.canCompleteActiveShape,
                    canCancelActiveShape = actionState.drawingCanvasState.canCancelActiveShape,
                    isPathSnapEnabled = actionState.drawingCanvasState.isPathSnapEnabled,
                    onToolSelected = events.onDrawingModeSelected,
                    onColorSelected = events.onDrawingColorSelected,
                    onOpenCanvasPicker = events.onCanvasPickerClick,
                    onOpenCanvasInfo = events.onCanvasInfoClick,
                    onSave = events.onSaveDrawing,
                    onExport = events.onExportDrawing,
                    onUndo = events.onUndoDrawing,
                    onRedo = events.onRedoDrawing,
                    onDeleteSelectedDrawing = events.onDeleteSelectedDrawing,
                    onCancelActiveShape = events.onCancelActiveShape,
                    onCompleteActiveShape = events.onCompleteActiveShape,
                    onPathSnapEnabledChange = actionState.drawingCanvasState::updatePathSnapEnabled,
                    onDeselectSelectedDrawing = events.onDeselectSelectedDrawing,
                    onEditSelectedDrawingTitle = events.onEditSelectedDrawingTitle,
                    onShowSelectedDrawingStats = events.onShowSelectedDrawingStats,
                    onTrackSelectedLine = events.onStartLineTracking,
                    onClose = events.onCloseDrawing,
                    modifier = paletteModifier,
                    canSave = actionState.canEditCurrentCanvas ||
                            actionState.canCopyOrExportCurrentCanvas,
                )
            }
            val savedRoutePalette: @Composable () -> Unit = {
                actionState.displayedSavedRoute?.let { savedRoute ->
                    SavedRoutePalette(
                        routeName = savedRoute.name,
                        recordedDurationMillis = savedRoute.recordedDurationMillis,
                        stats = savedRoute.stats,
                        canTrackRoute = actionState.canTrackDisplayedSavedRoute,
                        isTrackingRoute = actionState.isTrackingDisplayedSavedRoute,
                        showInfo = savedRoute.recording != null || savedRoute.cloudOnlyActivity != null,
                        onInfo = events.onSavedRouteInfoClick,
                        onTrackRoute = events.onTrackSavedRoute,
                        onClose = events.onCloseSavedRoute,
                    )
                }
            }
            val browseDrawingPalette: @Composable () -> Unit = {
                actionState.selectedDrawingForSheet?.let { selectedDrawing ->
                    BrowseSelectedDrawingPalette(
                        selectedDrawing = selectedDrawing,
                        selectedPoiDistanceDisplay = actionState.selectedPoiDistanceDisplay,
                        canTrackSelectedLine = actionState.canTrackSelectedLine,
                        isTrackingSelectedLine = actionState.isTrackingSelectedLine,
                        onShowStats = events.onShowSelectedDrawingStats,
                        onTrackSelectedLine = events.onStartLineTracking,
                    )
                }
            }
            val normalModeCanvasInfoPalette: @Composable () -> Unit = {
                NormalModeCanvasInfoPalette(onInfo = events.onCanvasInfoClick)
            }

            when (actionState.activityState) {
                MapActivityState.DEFAULT -> {
                    val hasBrowseDrawingSelection =
                        actionState.isDrawingCanvasVisible && actionState.selectedDrawingForSheet != null
                    val shouldShowNormalModeCanvasInfo =
                        actionState.isDrawingCanvasVisible &&
                                actionState.drawingCanvasState.hasCanvasContent &&
                                actionState.selectedDrawingForSheet == null
                    if (actionState.isActionDockExpanded ||
                        (!hasBrowseDrawingSelection && !shouldShowNormalModeCanvasInfo && actionState.displayedSavedRoute == null)
                    ) {
                        mapActionDock()
                    } else {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            val secondaryPalette: @Composable () -> Unit = {
                                when {
                                    hasBrowseDrawingSelection -> browseDrawingPalette()
                                    shouldShowNormalModeCanvasInfo -> normalModeCanvasInfoPalette()
                                    actionState.displayedSavedRoute != null -> savedRoutePalette()
                                }
                            }
                            if (actionState.dockOnLeft) {
                                mapActionDock()
                                secondaryPalette()
                            } else {
                                secondaryPalette()
                                mapActionDock()
                            }
                        }
                    }
                }

                MapActivityState.RECORD -> {
                    if (actionState.isActionDockExpanded) {
                        mapActionDock()
                    } else {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            if (actionState.dockOnLeft) {
                                mapActionDock()
                                recordingPalette()
                            } else {
                                recordingPalette()
                                mapActionDock()
                            }
                        }
                    }
                }

                MapActivityState.CREATE_REGION -> RegionSelectionFAB(
                    actionState.activityStateState,
                    actionState.downloadRegionSelection,
                )

                MapActivityState.DRAW -> {
                    if (actionState.isActionDockExpanded) {
                        mapActionDock()
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            if (actionState.dockOnLeft) {
                                mapActionDock()
                                drawingPalette(Modifier.weight(1f))
                            } else {
                                drawingPalette(Modifier.weight(1f))
                                mapActionDock()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NormalModeCanvasInfoPalette(
    onInfo: () -> Unit,
) {
    SmallFloatingActionButton(
        onClick = onInfo,
        containerColor = MaterialTheme.colorScheme.secondary,
        contentColor = MaterialTheme.colorScheme.onSecondary,
    ) {
        Icon(
            imageVector = Icons.Default.Info,
            contentDescription = "Canvas info",
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun MapScreenLayerGroupItem(
    group: LayerGroup,
    currentGroup: LayerGroup,
    useRadioButton: Boolean,
    isEnabled: Boolean,
    isLocked: Boolean,
    onVisibilityChange: (Boolean) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onLockedClick: () -> Unit,
) {
    var isExpanded by remember(group.id) { mutableStateOf(false) }
    val isVisible = isEnabled && currentGroup.visible
    val onSelectionToggle = { onVisibilityChange(!isVisible) }
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    if (isEnabled) {
                        onSelectionToggle()
                    } else {
                        onLockedClick()
                    }
                }
                .padding(vertical = 4.dp)
                .alpha(if (isEnabled) 1f else 0.6f),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {
                    if (isEnabled) {
                        isExpanded = !isExpanded
                    } else {
                        onLockedClick()
                    }
                },
            ) {
                Icon(
                    imageVector = if (isExpanded && isEnabled) {
                        Icons.Default.KeyboardArrowDown
                    } else {
                        Icons.AutoMirrored.Filled.KeyboardArrowRight
                    },
                    contentDescription = "Expand/Collapse",
                    modifier = Modifier.size(24.dp),
                )
            }
            Text(
                text = group.label,
                color = if (isEnabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Spacer(Modifier.weight(1f))
            if (isLocked) {
                Text(
                    text = "Pro",
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
            if (useRadioButton) {
                RadioButton(
                    selected = isVisible,
                    onClick = if (isEnabled) onSelectionToggle else onLockedClick,
                )
            } else {
                Checkbox(
                    checked = isVisible,
                    onCheckedChange = { isChecked ->
                        if (isEnabled) {
                            onVisibilityChange(isChecked)
                        } else {
                            onLockedClick()
                        }
                    },
                )
            }
        }
        if (isExpanded && isEnabled) {
            Column {
                Text("Opacity")
                Slider(
                    value = currentGroup.opacity,
                    onValueChange = onOpacityChange,
                    valueRange = 0.0f..1.0f,
                    steps = 20,
                    enabled = isEnabled,
                )
            }
        }
    }
}

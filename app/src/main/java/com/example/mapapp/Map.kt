package com.example.mapapp

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.net.Uri
import android.os.Parcelable
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetState
import androidx.compose.material3.Slider
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.mapapp.auth.User
import com.example.mapapp.auth.UserManager
import com.example.mapapp.draw.CanvasDraft
import com.example.mapapp.draw.CanvasExportDialog
import com.example.mapapp.draw.CanvasPickerSheet
import com.example.mapapp.draw.CanvasRenameDialog
import com.example.mapapp.draw.CanvasRepository
import com.example.mapapp.draw.CanvasSaveDialog
import com.example.mapapp.draw.DocumentUriIo
import com.example.mapapp.draw.DrawingCanvasOverlay
import com.example.mapapp.draw.DrawingExportFormat
import com.example.mapapp.draw.DrawingGeoJsonExporter
import com.example.mapapp.draw.DrawingGeoJsonImporter
import com.example.mapapp.draw.DrawingGestureOverlay
import com.example.mapapp.draw.DrawingGpxExporter
import com.example.mapapp.draw.DrawingPalette
import com.example.mapapp.draw.DrawingVisibleHandleSnapshot
import com.example.mapapp.draw.ExportScope
import com.example.mapapp.draw.ExportableCanvasMetadata
import com.example.mapapp.draw.GeoJsonImportException
import com.example.mapapp.draw.ImportedCanvasPayload
import com.example.mapapp.draw.MapDrawing
import com.example.mapapp.draw.SavedCanvas
import com.example.mapapp.draw.buildDrawingExportFileName
import com.example.mapapp.draw.buildDrawingVisibleHandleSnapshot
import com.example.mapapp.draw.buildDrawingVisibleHandleSnapshotRebuildRequest
import com.example.mapapp.draw.canExportCommittedDrawings
import com.example.mapapp.draw.drawingSessionExportScopes
import com.example.mapapp.draw.normalizeDrawingExportFileName
import com.example.mapapp.draw.resolveCanvasIdForSave
import com.example.mapapp.draw.resolveInitialExportScope
import com.example.mapapp.draw.savedCanvasExportScopes
import com.example.mapapp.draw.stripDrawingExportFileExtension
import com.example.mapapp.record.GpxImportException
import com.example.mapapp.record.ImportedRouteSaveResult
import com.example.mapapp.record.RecordedTrackPoint
import com.example.mapapp.record.RecordingCancelDialog
import com.example.mapapp.record.RecordingPalette
import com.example.mapapp.record.RecordingPickerSheet
import com.example.mapapp.record.RecordingRegionMetadata
import com.example.mapapp.record.RecordingRenameDialog
import com.example.mapapp.record.RecordingSaveDialog
import com.example.mapapp.record.RegionBoundsSnapshot
import com.example.mapapp.record.RouteGpxRepository
import com.example.mapapp.record.RouteRecordingExitTrigger
import com.example.mapapp.record.RouteRecordingInterruptionReason
import com.example.mapapp.record.RouteRecordingOverlay
import com.example.mapapp.record.RouteRecordingServiceController
import com.example.mapapp.record.RouteRecordingStatus
import com.example.mapapp.record.SavedRouteRecording
import com.example.mapapp.record.canConfirmSaveRecordedRoute
import com.example.mapapp.record.formatRecordedDurationMillis
import com.example.mapapp.record.hasRouteRecordingNotificationPermission
import com.example.mapapp.record.requiresRouteRecordingNotificationPermission
import com.example.mapapp.record.resolveRouteRecordingExit
import com.example.mapapp.record.shouldShowRouteRecordingStatusIndicator
import com.example.mapapp.ui.theme.ActiveColorPreset
import com.example.mapapp.ui.theme.AppDarkGray
import com.example.mapapp.ui.theme.DefaultActiveColorPreset
import com.example.mapapp.ui.theme.MaplibreComposeTheme
import com.example.mapapp.utils.MapLibreFusedLocationProviderImplCustom
import com.example.mapapp.utils.MapUiPreferencesStore
import com.example.mapapp.utils.calculateTileCount
import com.example.mapapp.utils.checkLocationPermissions
import com.example.mapapp.utils.createNewPolygon
import com.example.mapapp.utils.getFilteredStyleURL
import com.example.mapapp.utils.getStyleIdFromURL
import com.example.mapapp.utils.getStyleURL
import com.example.mapapp.utils.isCoordinateInsideBounds
import com.example.mapapp.utils.locationPermissions
import com.example.mapapp.utils.rememberLocationPermissionLauncher
import com.example.mapapp.utils.rotatePolygon
import com.example.mapapp.utils.stripOptionalFileExtension
import com.example.mapapp.utils.verticesToBounds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.parcelize.Parcelize
import org.json.JSONException
import org.json.JSONObject
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.engine.LocationEngineCallback
import org.maplibre.android.location.engine.LocationEngineResult
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.style.layers.PropertyFactory
import org.ramani.compose.CameraMotionType
import org.ramani.compose.CameraPosition
import org.ramani.compose.Circle
import org.ramani.compose.LocationPriority
import org.ramani.compose.LocationRequestProperties
import org.ramani.compose.LocationStyling
import org.ramani.compose.MapLibre
import org.ramani.compose.Polygon
import org.ramani.compose.UiSettings
import org.ramani.compose.rememberMapViewWithLifecycle
import kotlin.coroutines.resume


enum class MapActivityState {
    DEFAULT, CREATE_REGION, DRAW, RECORD
}

enum class CameraModeCustom {
    NONE, TRACKING, TRACKING_COMPASS
}

enum class ActionDockPosition {
    BOTTOM_RIGHT, BOTTOM_LEFT
}

data class MapUiPreferences(
    val actionDockPosition: ActionDockPosition = ActionDockPosition.BOTTOM_RIGHT,
    val activeColorPreset: ActiveColorPreset = DefaultActiveColorPreset,
)

val MapUiPreferencesSaver = listSaver<MapUiPreferences, String>(
    save = { preferences ->
        listOf(
            preferences.actionDockPosition.name,
            preferences.activeColorPreset.name,
        )
    },
    restore = { values ->
        MapUiPreferences(
            actionDockPosition = values.firstOrNull()?.let { value ->
                ActionDockPosition.entries.firstOrNull { it.name == value }
            } ?: ActionDockPosition.BOTTOM_RIGHT,
            activeColorPreset = values.getOrNull(1)?.let { value ->
                ActiveColorPreset.entries.firstOrNull { it.name == value }
            } ?: DefaultActiveColorPreset,
        )
    },
)

@Parcelize
data class MapStyle(
    val id: String, val label: String
) : Parcelable

@Parcelize
data class TileSource(
    val id: String,
    val label: String,
    val isRaster: Boolean = false,
    val layers: MutableList<LayerProps>,
    val legend: SourceLegend? = null,
) : Parcelable

@Parcelize
data class LayerGroup(
    val id: String,
    val label: String,
    var isRaster: Boolean = false,
    val layers: MutableList<LayerProps>,
    var visible: Boolean = true,
    var opacity: Float = 0.6f
) : Parcelable

@Parcelize
data class LayerProps(
    val id: String,
) : Parcelable

data class TilesetEnabled(val tileSource: TileSource, var enabled: Boolean)

private suspend fun awaitPostedMapViewTask(mapView: MapView) {
    suspendCancellableCoroutine { continuation ->
        mapView.post {
            if (continuation.isActive) {
                continuation.resume(Unit)
            }
        }
    }
}

const val MAP_LAYER_NAME_BASE = "base"
const val DEFAULT_MAP_STYLE = "asset://defaultstyle.json"
private const val MAP_SCREEN_TAG = "MapScreen"

enum class MapMode {
    ONLINE,
    OFFLINE,
}

data class ResolvedStyleSelection(
    val styleId: String?,
    val styleUri: String,
)

data class OfflineRegionMetadata(
    val regionId: String? = null,
    val sourceRegionId: String? = null,
    val sourceRegionName: String? = null,
    val userLabel: String? = null,
    val styleId: String? = null,
)

data class StyleStateBucket(
    val selectedStyleId: String? = null,
    val requestedStyleUri: String? = null,
    val loadedStyleUri: String? = null,
    val loadedStyleJson: String? = null,
    val tileSettings: Map<String, TileSource> = emptyMap(),
    val layerGroups: Map<String, LayerGroup> = emptyMap(),
)

private data class PendingDrawingExportRequest(
    val drawings: List<MapDrawing>,
    val metadata: ExportableCanvasMetadata,
    val format: DrawingExportFormat,
    val scope: ExportScope,
    val selectedDrawingId: Long?,
    val fileName: String,
)

private data class PendingRecordingExportRequest(
    val recording: SavedRouteRecording,
    val fileName: String,
)

private data class DisplayedSavedRoute(
    val recordingId: String,
    val regionId: String?,
    val name: String,
    val points: List<RecordedTrackPoint>,
)

private data class ExportDialogContext(
    val drawings: List<MapDrawing>,
    val metadata: ExportableCanvasMetadata,
    val selectedDrawingId: Long?,
    val availableScopes: List<ExportScope>,
    val hasSelectedDrawing: Boolean,
    val selectedDrawingSupportsGpx: Boolean,
    val hasActiveStroke: Boolean,
)

private fun buildGeoJsonImportToast(
    payload: ImportedCanvasPayload,
    activeRegionId: String,
): String {
    val importSummary = if (payload.regionId == activeRegionId) {
        "Imported ${payload.canvasName}."
    } else {
        "Imported ${payload.canvasName} into region ${payload.regionId}."
    }
    return if (payload.skippedFeatureCount > 0) {
        "$importSummary Skipped ${payload.skippedFeatureCount} feature${
            if (payload.skippedFeatureCount == 1) "" else "s"
        }."
    } else {
        importSummary
    }
}

private fun Throwable.geoJsonImportMessage(): String = when (this) {
    is GeoJsonImportException -> message ?: "GeoJSON import failed."
    else -> "GeoJSON import failed."
}

private fun buildGpxImportToast(
    result: ImportedRouteSaveResult,
    activeRegionId: String?,
): String {
    val recording = result.recording
    val importSummary = if (recording.regionMetadata.regionId == activeRegionId) {
        "Imported ${recording.name}."
    } else {
        "Imported ${recording.name} into region ${recording.regionMetadata.regionId}."
    }
    return if (result.usedFallbackRegionMetadata) {
        "$importSummary Region inferred from available regions."
    } else {
        importSummary
    }
}

private fun Throwable.gpxImportMessage(): String = when (this) {
    is GpxImportException -> message ?: "GPX import failed."
    else -> "GPX import failed."
}

fun parseOfflineRegionMetadata(metadataJson: String?): OfflineRegionMetadata {
    if (metadataJson.isNullOrBlank()) return OfflineRegionMetadata()

    fun extractString(key: String): String? {
        val pattern = Regex("""\"$key\"\s*:\s*\"([^\"]*)\"""")
        return pattern.find(metadataJson)?.groupValues?.getOrNull(1)?.ifBlank { null }
    }

    return OfflineRegionMetadata(
        regionId = extractString("region_id"),
        sourceRegionId = extractString("source_region_id"),
        sourceRegionName = extractString("source_region_name"),
        userLabel = extractString("user_label"),
        styleId = extractString("style_id"),
    )
}

fun resolveOfflineRegionDisplayLabel(
    offlineMetadata: OfflineRegionMetadata?,
    activeRegionId: String?,
    offlineRegion: OfflineRegion?,
): String? = offlineMetadata?.sourceRegionName
    ?: offlineMetadata?.sourceRegionId
    ?: activeRegionId?.takeIf { it.isNotBlank() }
    ?: offlineMetadata?.regionId?.takeIf { it.isNotBlank() }
    ?: offlineRegion?.id?.toString()?.takeIf { it.isNotBlank() }

fun resolveCanvasRegionId(
    onlineRegion: NavRegion?,
    offlineMetadata: OfflineRegionMetadata?,
): String? = onlineRegion?.id ?: offlineMetadata?.sourceRegionId

fun resolveRecordingRegionId(
    onlineRegion: NavRegion?,
    offlineMetadata: OfflineRegionMetadata?,
    activeRegionId: String?,
    offlineRegion: OfflineRegion?,
): String? = resolveCanvasRegionId(
    onlineRegion = onlineRegion,
    offlineMetadata = offlineMetadata,
) ?: activeRegionId?.takeIf { it.isNotBlank() }
?: onlineRegion?.id?.takeIf { it.isNotBlank() }
?: offlineRegion?.id?.toString()?.takeIf { it.isNotBlank() }

fun resolveOnlineMapOpenKey(region: NavRegion?): String? =
    region?.id?.takeIf { it.isNotBlank() }?.let { "online:$it" }

fun resolveOfflineMapOpenKey(
    offlineRegion: OfflineRegion?,
    offlineMetadata: OfflineRegionMetadata?,
): String? = (offlineMetadata?.regionId ?: offlineRegion?.id?.toString())
    ?.takeIf { it.isNotBlank() }
    ?.let { "offline:$it" }

fun shouldDiscardWipForRegionOpen(
    previousMapOpenKey: String?,
    nextMapOpenKey: String?,
): Boolean = previousMapOpenKey != null &&
        nextMapOpenKey != null &&
        previousMapOpenKey != nextMapOpenKey

internal enum class RouteRecordingEntryGuardResult {
    NO_ACTIVE_REGION,
    ALLOW_EXISTING_DRAFT,
    REQUIRES_LOCATION_CHECK,
}

internal fun resolveRouteRecordingEntryGuard(
    hasActiveRegion: Boolean,
    hasRecordingDraft: Boolean,
): RouteRecordingEntryGuardResult = when {
    !hasActiveRegion -> RouteRecordingEntryGuardResult.NO_ACTIVE_REGION
    hasRecordingDraft -> RouteRecordingEntryGuardResult.ALLOW_EXISTING_DRAFT
    else -> RouteRecordingEntryGuardResult.REQUIRES_LOCATION_CHECK
}

internal enum class ActiveRegionLocationValidationResult {
    CONTINUE,
    CANCEL_OUTSIDE_ACTIVE_REGION,
    LOCATION_UNAVAILABLE,
}

internal fun resolveActiveRegionLocationValidationResult(
    hasResolvedLocation: Boolean,
    isUserInsideActiveRegion: Boolean,
): ActiveRegionLocationValidationResult = when {
    !hasResolvedLocation -> ActiveRegionLocationValidationResult.LOCATION_UNAVAILABLE
    !isUserInsideActiveRegion -> ActiveRegionLocationValidationResult.CANCEL_OUTSIDE_ACTIVE_REGION
    else -> ActiveRegionLocationValidationResult.CONTINUE
}

fun resolveOnlineStyleSelection(
    baseMapStyles: List<MapStyle>,
    preferredStyleId: String?,
): ResolvedStyleSelection? {
    val resolvedStyleId = when {
        preferredStyleId != null && baseMapStyles.isEmpty() -> preferredStyleId
        preferredStyleId != null && baseMapStyles.any { style -> style.id == preferredStyleId } -> preferredStyleId
        else -> baseMapStyles.firstOrNull()?.id
    } ?: return null

    return ResolvedStyleSelection(
        styleId = resolvedStyleId,
        styleUri = getStyleURL(resolvedStyleId),
    )
}

fun resolveOfflineStyleSelection(
    styleUri: String?,
    metadataJson: String?,
): ResolvedStyleSelection {
    val resolvedStyleUri = styleUri?.takeIf { it.isNotBlank() } ?: DEFAULT_MAP_STYLE
    val metadata = parseOfflineRegionMetadata(metadataJson)
    return ResolvedStyleSelection(
        styleId = metadata.styleId ?: getStyleIdFromURL(resolvedStyleUri),
        styleUri = resolvedStyleUri,
    )
}

fun resolveDefaultStyleSelection(): ResolvedStyleSelection = ResolvedStyleSelection(
    styleId = null,
    styleUri = DEFAULT_MAP_STYLE,
)

private fun Color.toRamaniColorString(): String {
    val rgb = toArgb() and 0x00FFFFFF
    return String.format("#%06X", rgb)
}

fun emptyOnlineStyleBucket(): StyleStateBucket = StyleStateBucket(
    requestedStyleUri = null,
)

fun StyleStateBucket.withRequestedStyle(selection: ResolvedStyleSelection): StyleStateBucket {
    if (requestedStyleUri == selection.styleUri) {
        return if (selectedStyleId == selection.styleId) {
            this
        } else {
            copy(selectedStyleId = selection.styleId)
        }
    }

    return copy(
        selectedStyleId = selection.styleId,
        requestedStyleUri = selection.styleUri,
        loadedStyleUri = null,
        loadedStyleJson = null,
        tileSettings = emptyMap(),
        layerGroups = emptyMap(),
    )
}

fun StyleStateBucket.clearRequestedStyle(): StyleStateBucket = copy(
    requestedStyleUri = null,
    loadedStyleUri = null,
    loadedStyleJson = null,
    tileSettings = emptyMap(),
    layerGroups = emptyMap(),
)

fun StyleStateBucket.withLoadedStyle(
    styleUri: String,
    styleJson: String?,
    styleId: String?,
    parsedTileSettings: Map<String, TileSource>,
    parsedLayerGroups: Map<String, LayerGroup>,
): StyleStateBucket = copy(
    selectedStyleId = styleId,
    loadedStyleUri = styleUri,
    loadedStyleJson = styleJson,
    tileSettings = parsedTileSettings,
    layerGroups = parsedLayerGroups,
)

fun resolveBaseMapChoice(
    baseMapStyles: List<MapStyle>,
    styleId: String?,
): MapStyle? = styleId?.let { resolvedId ->
    baseMapStyles.firstOrNull { it.id == resolvedId } ?: MapStyle(
        id = resolvedId,
        label = resolvedId,
    )
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(user: User?, onSignOut: () -> Unit) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var mapUiPreferences by rememberSaveable(stateSaver = MapUiPreferencesSaver) {
        mutableStateOf(MapUiPreferences())
    }
    val mapViewModel: MapViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val uiState by mapViewModel.uiState.collectAsState()
    val navController = rememberNavController()
    val startDestination = Destination.MAIN_MENU

    LaunchedEffect(context) {
        MapUiPreferencesStore.preferencesFlow(context).collect { persistedPreferences ->
            mapUiPreferences = persistedPreferences
        }
    }

    LaunchedEffect(Unit) {
        mapViewModel.loadServerDataIfNeeded()
    }

    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentBackStackEntry?.destination?.route

    val currentRegion = uiState.regionHistory.lastOrNull() ?: uiState.rootNavRegion
    val selectedOnlineRegion = mapViewModel.resolveSelectedOnlineRegion()
    val selectedOfflineRegion = mapViewModel.resolveSelectedOfflineRegion()

    MaplibreComposeTheme(activeColorPreset = mapUiPreferences.activeColorPreset) {
        Scaffold { contentPadding ->
            if (currentRoute == Destination.MAP.route) {
                MapScreen(
                    mapViewModel = mapViewModel,
                    onlineRegion = selectedOnlineRegion,
                    offlineRegion = selectedOfflineRegion,
                    baseMapStyles = uiState.baseMapStyles,
                    hasServerConnectionIssue = uiState.hasServerConnectionIssue,
                    regionNavigationNonce = uiState.regionNavigationNonce,
                    user = user,
                    onSignOut = onSignOut,
                    onBackToMainMenu = {
                        mapViewModel.onSelectedMainTabChange(uiState.mapReturnTab)
                        navController.navigate(Destination.MAIN_MENU.route) {
                            popUpTo(Destination.MAP.route) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    backNavigationEnabled = true,
                    mapUiPreferences = mapUiPreferences,
                    modifier = Modifier.padding(contentPadding),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(contentPadding)
                        .background(AppDarkGray)
                )
            }
            NavHost(navController = navController, startDestination = startDestination.route) {
                composable(Destination.MAP.route) {}
                composable(Destination.MAIN_MENU.route) {
                    MainMenuScreen(
                        modifier = Modifier.padding(contentPadding),
                        selectedTab = uiState.selectedMainMenuTab,
                        onSelectedTabChange = mapViewModel::onSelectedMainTabChange,
                        currentRegion = currentRegion,
                        regionHistoryCount = uiState.regionHistoryNames.size,
                        rootNavRegion = uiState.rootNavRegion,
                        offlineRegions = uiState.offlineRegions,
                        hasServerConnectionIssue = uiState.hasServerConnectionIssue,
                        isLoadingInitial = uiState.isLoadingInitial,
                        isRefreshingRegions = uiState.isRefreshingRegions,
                        onRefreshPulled = { mapViewModel.refreshServerData() },
                        onOnlineRegionClicked = { region ->
                            mapViewModel.onOnlineRegionClicked(region)
                            if (region.subRegions.isEmpty()) {
                                mapViewModel.onMapReturnTabChange(MainMenuTab.REGIONS.name)
                                navController.navigate(Destination.MAP.route) {
                                    launchSingleTop = true
                                }
                            }
                        },
                        onOfflineRegionClicked = { region ->
                            mapViewModel.onOfflineRegionClicked(region)
                            mapViewModel.onMapReturnTabChange(MainMenuTab.DOWNLOADED.name)
                            navController.navigate(Destination.MAP.route) { launchSingleTop = true }
                        },
                        onDeleteOfflineRegion = mapViewModel::deleteOfflineRegion,
                        onBackClick = mapViewModel::onRegionBackClick,
                        actionDockPosition = mapUiPreferences.actionDockPosition,
                        onActionDockPositionChange = { newPosition ->
                            val updatedPreferences =
                                mapUiPreferences.copy(actionDockPosition = newPosition)
                            mapUiPreferences = updatedPreferences
                            coroutineScope.launch {
                                try {
                                    MapUiPreferencesStore.persistPreferences(
                                        context,
                                        updatedPreferences
                                    )
                                } catch (exception: Exception) {
                                    Log.e(
                                        "MapScreen",
                                        "Failed to persist action dock preference",
                                        exception
                                    )
                                }
                            }
                        },
                        activeColorPreset = mapUiPreferences.activeColorPreset,
                        onActiveColorPresetChange = { newColorPreset ->
                            val updatedPreferences =
                                mapUiPreferences.copy(activeColorPreset = newColorPreset)
                            mapUiPreferences = updatedPreferences
                            coroutineScope.launch {
                                try {
                                    MapUiPreferencesStore.persistPreferences(
                                        context,
                                        updatedPreferences
                                    )
                                } catch (exception: Exception) {
                                    Log.e(
                                        "MapScreen",
                                        "Failed to persist active color preference",
                                        exception
                                    )
                                }
                            }
                        },
                        userId = user?.id,
                        userEmail = user?.email,
                        onSubmitFeedback = { userId, name, email, feedback ->
                            submitFeedback(
                                httpClient = mapViewModel.getHttpClient(),
                                userId = userId,
                                name = name,
                                email = email,
                                feedback = feedback,
                            )
                        },
                        onSignOut = onSignOut,
                    )
                }
            }
        }
    }
}

private enum class MainMenuTab(val label: String) {
    REGIONS("Regions"),
    DOWNLOADED("Downloaded"),
    SETTINGS("Settings"),
}

@Composable
private fun MainMenuScreen(
    modifier: Modifier = Modifier,
    selectedTab: String,
    onSelectedTabChange: (String) -> Unit,
    currentRegion: NavRegion?,
    regionHistoryCount: Int,
    rootNavRegion: NavRegion?,
    offlineRegions: List<OfflineRegionItem>,
    hasServerConnectionIssue: Boolean,
    isLoadingInitial: Boolean,
    isRefreshingRegions: Boolean,
    onRefreshPulled: suspend () -> Unit,
    onOnlineRegionClicked: (NavRegion) -> Unit,
    onOfflineRegionClicked: (OfflineRegionItem) -> Unit,
    onDeleteOfflineRegion: (OfflineRegionItem) -> Unit,
    onBackClick: () -> Unit,
    actionDockPosition: ActionDockPosition,
    onActionDockPositionChange: (ActionDockPosition) -> Unit,
    activeColorPreset: ActiveColorPreset,
    onActiveColorPresetChange: (ActiveColorPreset) -> Unit,
    userId: String?,
    userEmail: String?,
    onSubmitFeedback: suspend (userId: String, name: String?, email: String?, feedback: String) -> Unit,
    onSignOut: () -> Unit,
) {
    val currentTab = MainMenuTab.entries.firstOrNull { it.name == selectedTab }
        ?: MainMenuTab.REGIONS

    Scaffold(
        modifier = modifier,
        bottomBar = {
            NavigationBar {
                MainMenuTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { onSelectedTabChange(tab.name) },
                        icon = {},
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
            }
        },
    ) { innerPadding ->
        when (currentTab) {
            MainMenuTab.REGIONS -> {
                RegionNavigationList(
                    modifier = Modifier.padding(innerPadding),
                    currentRegion = currentRegion,
                    regionHistoryCount = regionHistoryCount,
                    hasServerConnectionIssue = hasServerConnectionIssue,
                    isLoadingInitial = isLoadingInitial,
                    isRefreshing = isRefreshingRegions,
                    rootNavRegion = rootNavRegion,
                    onRefreshPulled = onRefreshPulled,
                    onRegionClick = onOnlineRegionClicked,
                    onOpenInMap = {},
                    onBackClick = onBackClick,
                )
            }

            MainMenuTab.DOWNLOADED -> {
                SavedRegionsScreen(
                    regions = offlineRegions,
                    modifier = Modifier.padding(innerPadding),
                    onRegionClicked = onOfflineRegionClicked,
                    onRegionDeleted = onDeleteOfflineRegion,
                )
            }

            MainMenuTab.SETTINGS -> {
                SettingsScreen(
                    userId = userId,
                    userEmail = userEmail,
                    onSubmitFeedback = onSubmitFeedback,
                    actionDockPosition = actionDockPosition,
                    onActionDockPositionChange = onActionDockPositionChange,
                    activeColorPreset = activeColorPreset,
                    onActiveColorPresetChange = onActiveColorPresetChange,
                    onSignOut = onSignOut,
                    modifier = Modifier.padding(innerPadding),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("MissingPermission")
@Composable
fun MapScreen(
    mapViewModel: MapViewModel,
    onlineRegion: NavRegion?,
    offlineRegion: OfflineRegion?,
    baseMapStyles: List<MapStyle>?,
    hasServerConnectionIssue: Boolean,
    regionNavigationNonce: Int,
    user: User?,
    onSignOut: () -> Unit,
    onBackToMainMenu: () -> Unit,
    backNavigationEnabled: Boolean = true,
    mapUiPreferences: MapUiPreferences = MapUiPreferences(),
    modifier: Modifier = Modifier
) {
    val thisContext = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(onSignOut) {
        UserManager.addUnauthorizedListener(onSignOut)
        onDispose {
            UserManager.removeUnauthorizedListener(onSignOut)
        }
    }

    val uiState by mapViewModel.uiState.collectAsState()
    val routeRecordingSession = mapViewModel.routeRecordingSession
    val recordingSnapshot by routeRecordingSession.state.collectAsState()
    val offlineMetadataJson = remember(offlineRegion?.id) {
        offlineRegion?.let { region ->
            runCatching { String(region.metadata) }.getOrNull()
        }
    }
    val offlineMetadata = offlineMetadataJson?.let(::parseOfflineRegionMetadata)

    var onlineStyleState by remember {
        mutableStateOf(
            if (onlineRegion != null) {
                resolveOnlineStyleSelection(
                    baseMapStyles = baseMapStyles.orEmpty(),
                    preferredStyleId = uiState.mapSessionState.onlineStyleId,
                )?.let { emptyOnlineStyleBucket().withRequestedStyle(it) }
                    ?: emptyOnlineStyleBucket()
            } else {
                StyleStateBucket()
            }
        )
    }
    var offlineStyleState by remember { mutableStateOf(StyleStateBucket()) }
    val activeMode = if (offlineRegion != null) MapMode.OFFLINE else MapMode.ONLINE
    val shouldShowConnectionBanner = hasServerConnectionIssue && onlineRegion != null
    val activeStyleState = when (activeMode) {
        MapMode.ONLINE -> onlineStyleState
        MapMode.OFFLINE -> offlineStyleState
    }
    val currentMapOpenKey = when (activeMode) {
        MapMode.ONLINE -> resolveOnlineMapOpenKey(onlineRegion)
        MapMode.OFFLINE -> resolveOfflineMapOpenKey(offlineRegion, offlineMetadata)
    }
    val currentStyleUri = activeStyleState.requestedStyleUri
    val activeLayerOverrideKey = resolveLayerOverrideKey(
        mapOpenKey = currentMapOpenKey,
        styleId = activeStyleState.selectedStyleId,
        styleUri = currentStyleUri,
    )
    val styleBuilder =
        remember(activeMode, currentStyleUri) {
            currentStyleUri?.let { Style.Builder().fromUri(it) }
        }
    val currentMapStyle = resolveBaseMapChoice(
        baseMapStyles = baseMapStyles.orEmpty(),
        styleId = activeStyleState.selectedStyleId,
    )
    val tileSettings = activeStyleState.tileSettings
    val layerGroups = activeStyleState.layerGroups
    val visibleSourceLegends = resolveVisibleSourceLegends(tileSettings, layerGroups)
    val savedCameraForCurrentMap = mapViewModel.getSavedCameraForMap(currentMapOpenKey)

    val mapView: MapView = rememberMapViewWithLifecycle()
    val mapLibreMap = remember { mutableStateOf<MapLibreMap?>(null) }
    val drawingHandleViewportVersion = remember { mutableIntStateOf(0) }
    val dockOnLeft = mapUiPreferences.actionDockPosition == ActionDockPosition.BOTTOM_LEFT
    val actionDockAlignment =
        if (dockOnLeft) Alignment.BottomStart else Alignment.BottomEnd
    var isActionDockExpanded by rememberSaveable { mutableStateOf(false) }
    val userLocation = rememberSaveable { mutableStateOf(Location(null)) }
    val locationEngine = remember { MapLibreFusedLocationProviderImplCustom(thisContext) }
    val locationRequestProperties = rememberSaveable {
        mutableStateOf(
            LocationRequestProperties(
                priority = LocationPriority.PRIORITY_HIGH_ACCURACY,
                interval = 750,
            )
        )
    }
    val locationStyling = LocationStyling(
        enablePulse = true,
        pulseColor = Color.Yellow.value.toInt(),
    )
    val compassBearing by rememberCompassBearing()

    var locationEnabled by rememberSaveable { mutableStateOf(false) }
    val defaultCameraPosition = savedCameraForCurrentMap?.toRamaniCameraPosition()
        ?: CameraPosition(
            target = LatLng(
                uiState.mapSessionState.cameraLat ?: -36.4560494,
                uiState.mapSessionState.cameraLng ?: 148.2636783
            ),
            zoom = uiState.mapSessionState.cameraZoom ?: 9.0,
            bearing = uiState.mapSessionState.cameraBearing ?: 0.0,
            tilt = uiState.mapSessionState.cameraTilt ?: 0.0,
        )
    val cameraPosition = rememberSaveable { mutableStateOf(defaultCameraPosition) }
    var bearingBoxCameraPosition by remember { mutableStateOf(cameraPosition.value) }
    var isBearingBoxExpanded by rememberSaveable { mutableStateOf(false) }
    val cameraModeCustom = rememberSaveable { mutableStateOf(CameraModeCustom.NONE) }
    val cameraMode = rememberSaveable { mutableIntStateOf(CameraMode.NONE) }
    val renderMode = rememberSaveable { mutableIntStateOf(RenderMode.COMPASS) }
    fun resetLocationTrackingState() {
        cameraModeCustom.value = CameraModeCustom.NONE
        cameraMode.intValue = CameraMode.NONE
        locationEnabled = false
    }

    fun getActiveRegionBounds(): LatLngBounds? =
        onlineRegion?.bounds ?: offlineRegion?.definition?.bounds

    fun isUserLocationInsideActiveRegion(location: Location): Boolean {
        val bounds = getActiveRegionBounds() ?: return true
        return isCoordinateInsideBounds(location.latitude, location.longitude, bounds)
    }

    fun notifyLocationOutsideRegion() {
        Toast.makeText(
            thisContext,
            thisContext.getString(R.string.location_outside_region_tracking_disabled),
            Toast.LENGTH_SHORT
        ).show()
    }

    fun resolveCurrentLocationForActiveRegion(
        onResolvedInsideRegion: (Location) -> Unit,
        onResolvedOutsideRegion: () -> Unit = { notifyLocationOutsideRegion() },
        onLocationUnavailable: () -> Unit = {
            Toast.makeText(
                thisContext,
                thisContext.getString(R.string.location_unavailable),
                Toast.LENGTH_SHORT
            ).show()
        },
    ) {
        locationEngine.getLastLocation(object : LocationEngineCallback<LocationEngineResult?> {
            override fun onSuccess(result: LocationEngineResult?) {
                val newLocation = result?.lastLocation
                if (newLocation != null) {
                    Log.d("MapScreen", "Last location: $newLocation")
                    userLocation.value = newLocation
                }

                when (
                    resolveActiveRegionLocationValidationResult(
                        hasResolvedLocation = newLocation != null,
                        isUserInsideActiveRegion = newLocation?.let(::isUserLocationInsideActiveRegion) == true,
                    )
                ) {
                    ActiveRegionLocationValidationResult.CONTINUE -> onResolvedInsideRegion(
                        requireNotNull(newLocation)
                    )

                    ActiveRegionLocationValidationResult.CANCEL_OUTSIDE_ACTIVE_REGION ->
                        onResolvedOutsideRegion()

                    ActiveRegionLocationValidationResult.LOCATION_UNAVAILABLE ->
                        onLocationUnavailable()
                }
            }

            override fun onFailure(exception: Exception) {
                Log.d("MapScreen", "Last location error: ${exception.message}")
                onLocationUnavailable()
            }
        })
    }

    DisposableEffect(mapView, currentMapOpenKey) {
        var attachedMap: MapLibreMap? = null
        val cameraIdleListener = object : MapLibreMap.OnCameraIdleListener {
            override fun onCameraIdle() {
                val map = attachedMap ?: return
                val canvasState = mapViewModel.drawingCanvasSession.canvasState
                drawingHandleViewportVersion.intValue += 1
                val target = map.cameraPosition.target ?: return
                val syncedCamera = SavedMapCamera(
                    latitude = target.latitude,
                    longitude = target.longitude,
                    zoom = map.cameraPosition.zoom,
                    bearing = map.cameraPosition.bearing,
                    tilt = map.cameraPosition.tilt,
                )
                cameraPosition.value = syncedCamera.toRamaniCameraPosition()
                bearingBoxCameraPosition = cameraPosition.value
                currentMapOpenKey?.let { mapOpenKey ->
                    mapViewModel.updateCameraForMap(mapOpenKey, syncedCamera)
                }
                if (cameraModeCustom.value == CameraModeCustom.TRACKING &&
                    target.latitude != userLocation.value.latitude
                ) {
                    cameraModeCustom.value = CameraModeCustom.NONE
                }
            }
        }
        val cameraMoveListener = object : MapLibreMap.OnCameraMoveListener {
            override fun onCameraMove() {
                val map = attachedMap ?: return
                bearingBoxCameraPosition = CameraPosition(
                    map.cameraPosition.target,
                    map.cameraPosition.zoom,
                    map.cameraPosition.tilt,
                    map.cameraPosition.bearing
                )
            }
        }
        mapView.getMapAsync { map ->
            attachedMap = map
            mapLibreMap.value = map
            map.addOnCameraIdleListener(cameraIdleListener)
            map.addOnCameraMoveListener(cameraMoveListener)
        }
        onDispose {
            attachedMap?.removeOnCameraIdleListener(cameraIdleListener)
            attachedMap?.removeOnCameraMoveListener(cameraMoveListener)
            if (mapLibreMap.value === attachedMap) {
                mapLibreMap.value = null
            }
        }
    }

    val permissionLauncher = rememberLocationPermissionLauncher(onAccess = {
        resolveCurrentLocationForActiveRegion(
            onResolvedInsideRegion = {
                locationEnabled = true
                setNextCameraMode(
                    cameraModeCustom,
                    cameraMode,
                    cameraPosition,
                    userLocation.value,
                )

                mapView.getMapAsync { map ->
                    Log.d("MapScreen", "Checking Location Cmp Activated")
                    if (map.style == null) return@getMapAsync

                    map.getStyle { style ->
                        val locationComponent = map.locationComponent
                        if (!locationComponent.isLocationComponentActivated) {
                            val options = LocationComponentActivationOptions.builder(
                                thisContext, style
                            ).build()
                            locationComponent.activateLocationComponent(options)
                            Log.d("MapScreen", "Setting Location Cmp Activated")
                        }

                        Log.d("MapScreen", "End Location Cmp Activated")
                        locationComponent.isLocationComponentEnabled = true
                        locationComponent.cameraMode = CameraMode.TRACKING
                    }
                }
            },
            onResolvedOutsideRegion = {
                notifyLocationOutsideRegion()
                resetLocationTrackingState()
            },
            onLocationUnavailable = {
                resetLocationTrackingState()
                Toast.makeText(
                    thisContext,
                    thisContext.getString(R.string.location_unavailable),
                    Toast.LENGTH_SHORT
                ).show()
            },
        )
        Log.i("MapScreen", "Location permission allowed")
    }, onFailed = { Log.w("MapScreen", "Location permission denied") })
    val downloadRegionSelection = remember { mutableStateOf(RememberRegionSelection()) }
    val canvasRepository = remember(thisContext) {
        CanvasRepository(thisContext.applicationContext)
    }
    val routeGpxRepository = remember(thisContext) {
        RouteGpxRepository(thisContext.applicationContext)
    }
    val coroutineScope = rememberCoroutineScope()
    val currentUserId = user?.id
    // Active line/eraser strokes can grow without bound, so keep them in the ViewModel rather than the Bundle.
    val drawingCanvasSession = mapViewModel.drawingCanvasSession
    val drawingCanvasState = drawingCanvasSession.canvasState
    val drawingHandleSnapshotRebuildRequest = remember(
        drawingHandleViewportVersion.intValue,
        drawingCanvasState.drawings,
        drawingCanvasState.selectedDrawingId,
        drawingCanvasState.selectedMode,
        drawingCanvasState.activeStroke,
    ) {
        buildDrawingVisibleHandleSnapshotRebuildRequest(
            canvasState = drawingCanvasState,
            viewportVersion = drawingHandleViewportVersion.intValue,
        )
    }
    // This snapshot is used by the canvas overlay for rendering visible edit handles.
    // Gesture hit-testing reprojects from the current camera at touch time instead.
    var drawingHandleSnapshot by remember { mutableStateOf(DrawingVisibleHandleSnapshot()) }
    val selectedDrawingForSheet = drawingCanvasState.selectedDrawingId?.let { selectedId ->
        drawingCanvasState.drawings.firstOrNull { it.id == selectedId }
    }
    var savedCanvases by remember { mutableStateOf<List<SavedCanvas>>(emptyList()) }
    var savedRecordings by remember { mutableStateOf<List<SavedRouteRecording>>(emptyList()) }
    var activeRegionId by rememberSaveable { mutableStateOf<String?>(null) }
    var activeCanvasRegionId by rememberSaveable { mutableStateOf<String?>(null) }
    var activeRegionName by rememberSaveable { mutableStateOf<String?>(null) }
    var showCanvasPicker by rememberSaveable { mutableStateOf(false) }
    var showRecordingPicker by rememberSaveable { mutableStateOf(false) }
    var showSaveCanvasDialog by rememberSaveable { mutableStateOf(false) }
    var saveCanvasName by rememberSaveable { mutableStateOf("") }
    var pendingCanvasRename by remember { mutableStateOf<SavedCanvas?>(null) }
    var renameCanvasName by rememberSaveable { mutableStateOf("") }
    var exportFormat by rememberSaveable { mutableStateOf(DrawingExportFormat.GeoJson) }
    var exportScope by rememberSaveable { mutableStateOf(ExportScope.EntireCanvas) }
    var exportFileName by rememberSaveable { mutableStateOf("") }
    var pendingDiscardedCanvasRegionId by rememberSaveable { mutableStateOf<String?>(null) }
    var skipDraftRestoreForNextRegionLoad by rememberSaveable { mutableStateOf(false) }
    var exportDialogContext by remember { mutableStateOf<ExportDialogContext?>(null) }
    var pendingExportRequest by remember { mutableStateOf<PendingDrawingExportRequest?>(null) }
    var pendingRecordingExportRequest by remember {
        mutableStateOf<PendingRecordingExportRequest?>(null)
    }
    var showSaveRouteDialog by rememberSaveable { mutableStateOf(false) }
    var routeFileName by rememberSaveable { mutableStateOf("") }
    var pendingRecordingRename by remember { mutableStateOf<SavedRouteRecording?>(null) }
    var renameRouteFileName by rememberSaveable { mutableStateOf("") }
    var showRecordingCancelDialog by rememberSaveable { mutableStateOf(false) }
    var pendingRouteRecordingPrimaryAction by rememberSaveable { mutableStateOf<String?>(null) }
    var recordingClockElapsedRealtime by remember { mutableStateOf(SystemClock.elapsedRealtime()) }
    val activityState = rememberSaveable {
        mutableStateOf(persistedMapActivityState(uiState.mapSessionState.activityState))
    }
    val layersSheetState = rememberModalBottomSheetState()
    var showLayersSheet by rememberSaveable { mutableStateOf(false) }
    var isDrawingCanvasVisible by rememberSaveable { mutableStateOf(uiState.mapSessionState.isDrawingCanvasVisible) }
    var displayedSavedRoute by remember { mutableStateOf<DisplayedSavedRoute?>(null) }
    var isDisplayedSavedRouteVisible by rememberSaveable { mutableStateOf(false) }
    var savedRouteSelectionRequestToken by remember { mutableStateOf(0) }

    fun slugifyForRecording(value: String?): String? = value
        ?.trim()
        ?.lowercase()
        ?.replace(Regex("[^a-z0-9_-]+"), "_")
        ?.replace(Regex("_+"), "_")
        ?.trim('_')
        ?.takeIf { it.isNotBlank() }

    fun resolveCurrentRecordingRegionId(): String? = resolveRecordingRegionId(
        onlineRegion = onlineRegion,
        offlineMetadata = offlineMetadata,
        activeRegionId = activeRegionId,
        offlineRegion = offlineRegion,
    )

    fun resolveRecordingPickerRegionLabel(): String? =
        if (onlineRegion != null) {
            activeRegionName ?: onlineRegion?.name ?: resolveCurrentRecordingRegionId()
        } else {
            resolveOfflineRegionDisplayLabel(
                offlineMetadata = offlineMetadata,
                activeRegionId = activeRegionId,
                offlineRegion = offlineRegion,
            ) ?: resolveCurrentRecordingRegionId()
        }

    fun resolveCurrentRecordingRegionMetadata(): RecordingRegionMetadata? {
        val regionName = if (onlineRegion != null) {
            activeRegionName ?: onlineRegion?.name
        } else {
            resolveOfflineRegionDisplayLabel(
                offlineMetadata = offlineMetadata,
                activeRegionId = activeRegionId,
                offlineRegion = offlineRegion,
            )
        }
        val regionId = resolveCurrentRecordingRegionId()
        if (regionName == null && regionId == null) {
            return null
        }
        val bounds = getActiveRegionBounds()?.let { activeBounds ->
            RegionBoundsSnapshot(
                north = activeBounds.latitudeNorth,
                east = activeBounds.longitudeEast,
                south = activeBounds.latitudeSouth,
                west = activeBounds.longitudeWest,
            )
        }
        return RecordingRegionMetadata(
            regionId = regionId,
            regionName = regionName,
            regionSlug = slugifyForRecording(regionName ?: regionId),
            source = if (onlineRegion != null) "online" else "offline",
            mapOpenKey = currentMapOpenKey,
            bounds = bounds,
        )
    }

    fun clearDisplayedSavedRoute() {
        savedRouteSelectionRequestToken += 1
        displayedSavedRoute = null
        isDisplayedSavedRouteVisible = false
    }

    fun dismissRecordingPicker() {
        savedRouteSelectionRequestToken += 1
        showRecordingPicker = false
    }

    fun continuePendingRouteRecordingAction() {
        routeRecordingSession.ensureDraft(resolveCurrentRecordingRegionMetadata())
        when (pendingRouteRecordingPrimaryAction) {
            "start" -> RouteRecordingServiceController.start(thisContext)
            "resume" -> RouteRecordingServiceController.resume(thisContext)
        }
        pendingRouteRecordingPrimaryAction = null
    }

    val recordingPermissionLauncher = rememberLocationPermissionLauncher(
        onAccess = {
            continuePendingRouteRecordingAction()
        },
        onFailed = {
            pendingRouteRecordingPrimaryAction = null
            routeRecordingSession.pause(
                nowElapsedRealtimeMillis = SystemClock.elapsedRealtime(),
                interruptionReason = RouteRecordingInterruptionReason.PERMISSION_LOST,
                interruptionMessageRes = R.string.route_recording_interruption_location_permission_required_to_record,
            )
        },
    )
    val recordingNotificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (!checkLocationPermissions(thisContext)) {
                recordingPermissionLauncher.launch(locationPermissions)
            } else {
                continuePendingRouteRecordingAction()
            }
        } else {
            pendingRouteRecordingPrimaryAction = null
            routeRecordingSession.pause(
                nowElapsedRealtimeMillis = SystemClock.elapsedRealtime(),
                interruptionReason = RouteRecordingInterruptionReason.NOTIFICATION_PERMISSION_REQUIRED,
                interruptionMessageRes = R.string.route_recording_interruption_notification_permission_required,
            )
            Toast.makeText(
                thisContext,
                thisContext.getString(R.string.route_recording_notification_permission_required_toast),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
    val exportGeoJsonDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(DrawingExportFormat.GeoJson.mimeType)
    ) { destinationUri: Uri? ->
        val request = pendingExportRequest
        pendingExportRequest = null
        if (destinationUri == null || request == null || request.format != DrawingExportFormat.GeoJson) {
            return@rememberLauncherForActivityResult
        }

        coroutineScope.launch {
            val exportResult = runCatching {
                withContext(Dispatchers.IO) {
                    val geoJson = DrawingGeoJsonExporter.buildGeoJson(
                        drawings = request.drawings,
                        metadata = request.metadata,
                        scope = request.scope,
                        selectedDrawingId = request.selectedDrawingId,
                    )
                    DocumentUriIo.writeTextToUri(
                        contentResolver = thisContext.contentResolver,
                        destinationUri = destinationUri,
                        text = geoJson,
                    )
                }
            }

            exportResult.onSuccess {
                Toast.makeText(
                    thisContext,
                    "Exported ${request.fileName}.",
                    Toast.LENGTH_SHORT,
                ).show()
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to export GeoJSON.", error)
                Toast.makeText(
                    thisContext,
                    "GeoJSON export failed.",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    val exportDrawingGpxDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(DrawingExportFormat.Gpx.mimeType)
    ) { destinationUri: Uri? ->
        val request = pendingExportRequest
        pendingExportRequest = null
        if (destinationUri == null || request == null || request.format != DrawingExportFormat.Gpx) {
            return@rememberLauncherForActivityResult
        }

        coroutineScope.launch {
            val exportResult = runCatching {
                withContext(Dispatchers.IO) {
                    val route = DrawingGpxExporter.buildRoute(
                        drawings = request.drawings,
                        metadata = request.metadata,
                        scope = request.scope,
                        selectedDrawingId = request.selectedDrawingId,
                        routeName = stripOptionalFileExtension(request.fileName, ".gpx"),
                        exportedAtEpochMillis = System.currentTimeMillis(),
                    )
                    DocumentUriIo.writeTextToUri(
                        contentResolver = thisContext.contentResolver,
                        destinationUri = destinationUri,
                        text = routeGpxRepository.serializeRoute(route),
                    )
                }
            }

            exportResult.onSuccess {
                Toast.makeText(
                    thisContext,
                    "Exported ${request.fileName}.",
                    Toast.LENGTH_SHORT,
                ).show()
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to export drawing GPX.", error)
                Toast.makeText(
                    thisContext,
                    "GPX export failed.",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    val exportRecordingDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/gpx+xml")
    ) { destinationUri: Uri? ->
        val request = pendingRecordingExportRequest
        pendingRecordingExportRequest = null
        if (destinationUri == null || request == null) {
            return@rememberLauncherForActivityResult
        }

        coroutineScope.launch {
            val exportResult = runCatching {
                withContext(Dispatchers.IO) {
                    DocumentUriIo.copyFileToUri(
                        contentResolver = thisContext.contentResolver,
                        sourceFile = request.recording.backingFile,
                        destinationUri = destinationUri,
                    )
                }
            }

            exportResult.onSuccess {
                Toast.makeText(
                    thisContext,
                    "Exported ${request.fileName}.",
                    Toast.LENGTH_SHORT,
                ).show()
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to export GPX file.", error)
                Toast.makeText(
                    thisContext,
                    "GPX export failed.",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    val importDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { sourceUri: Uri? ->
        if (sourceUri == null) {
            return@rememberLauncherForActivityResult
        }

        val userId = currentUserId
        val activeRegionIdSnapshot = activeCanvasRegionId
        if (userId == null || activeRegionIdSnapshot == null) {
            Toast.makeText(
                thisContext,
                "GeoJSON import is unavailable right now.",
                Toast.LENGTH_SHORT,
            ).show()
            return@rememberLauncherForActivityResult
        }

        coroutineScope.launch {
            val importResult = runCatching {
                withContext(Dispatchers.IO) {
                    DrawingGeoJsonImporter.importFromUri(
                        contentResolver = thisContext.contentResolver,
                        sourceUri = sourceUri,
                    )
                }
            }

            importResult.onSuccess { payload ->
                val savedCanvas = canvasRepository.saveCanvas(
                    userId = userId,
                    regionId = payload.regionId,
                    canvasId = null,
                    name = payload.canvasName,
                    drawings = payload.drawings,
                )
                if (payload.regionId == activeRegionIdSnapshot) {
                    savedCanvases = canvasRepository.loadCanvases(userId, activeRegionIdSnapshot)
                }
                Toast.makeText(
                    thisContext,
                    buildGeoJsonImportToast(
                        payload = payload.copy(canvasName = savedCanvas.name),
                        activeRegionId = activeRegionIdSnapshot,
                    ),
                    Toast.LENGTH_LONG,
                ).show()
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to import GeoJSON.", error)
                Toast.makeText(
                    thisContext,
                    error.geoJsonImportMessage(),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    val importRecordingDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { sourceUri: Uri? ->
        if (sourceUri == null) {
            return@rememberLauncherForActivityResult
        }

        val activeRegionIdSnapshot = resolveCurrentRecordingRegionId()
        val availableRegionsRoot = uiState.rootNavRegion

        coroutineScope.launch {
            val importResult = runCatching {
                withContext(Dispatchers.IO) {
                    routeGpxRepository.importRouteFromUri(
                        contentResolver = thisContext.contentResolver,
                        sourceUri = sourceUri,
                        availableRegionsRoot = availableRegionsRoot,
                    )
                }
            }

            importResult.onSuccess { result ->
                if (
                    activeRegionIdSnapshot != null &&
                    result.recording.regionMetadata.regionId == activeRegionIdSnapshot
                ) {
                    savedRecordings = withContext(Dispatchers.IO) {
                        routeGpxRepository.listSavedRecordings(activeRegionIdSnapshot)
                    }
                }
                Toast.makeText(
                    thisContext,
                    buildGpxImportToast(
                        result = result,
                        activeRegionId = activeRegionIdSnapshot,
                    ),
                    Toast.LENGTH_LONG,
                ).show()
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to import GPX.", error)
                Toast.makeText(
                    thisContext,
                    error.gpxImportMessage(),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    LaunchedEffect(activityState.value, isDrawingCanvasVisible) {
        mapViewModel.updateMapSession { session ->
            session.copy(
                activityState = persistedMapActivityState(activityState.value),
                isDrawingCanvasVisible = isDrawingCanvasVisible,
            )
        }
    }

    LaunchedEffect(recordingSnapshot.status) {
        if (recordingSnapshot.status == RouteRecordingStatus.RECORDING) {
            while (routeRecordingSession.currentState().status == RouteRecordingStatus.RECORDING) {
                recordingClockElapsedRealtime = SystemClock.elapsedRealtime()
                delay(1_000L)
            }
        } else {
            recordingClockElapsedRealtime = SystemClock.elapsedRealtime()
        }
    }

    LaunchedEffect(
        activeRegionId,
        activeRegionName,
        currentMapOpenKey,
        onlineRegion?.id,
        offlineRegion?.id,
    ) {
        routeRecordingSession.updateRegionMetadata(resolveCurrentRecordingRegionMetadata())
    }

    val currentRecordingStatus by rememberUpdatedState(recordingSnapshot.status)

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME &&
                currentRecordingStatus != RouteRecordingStatus.IDLE &&
                !checkLocationPermissions(thisContext)
            ) {
                routeRecordingSession.pause(
                    nowElapsedRealtimeMillis = SystemClock.elapsedRealtime(),
                    interruptionReason = RouteRecordingInterruptionReason.PERMISSION_LOST,
                    interruptionMessageRes = R.string.route_recording_interruption_location_permission_revoked,
                )
                RouteRecordingServiceController.stop(thisContext)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(mapLibreMap.value, drawingHandleSnapshotRebuildRequest) {
        withFrameNanos { }
        awaitPostedMapViewTask(mapView)
        drawingHandleSnapshot = buildDrawingVisibleHandleSnapshot(
            inputs = drawingHandleSnapshotRebuildRequest.inputs,
            map = mapLibreMap.value,
        )
    }

    LaunchedEffect(baseMapStyles, uiState.mapSessionState.onlineStyleId, onlineRegion?.id) {
        if (onlineRegion == null) {
            onlineStyleState = onlineStyleState.clearRequestedStyle()
            return@LaunchedEffect
        }

        val resolvedOnlineSelection = resolveOnlineStyleSelection(
            baseMapStyles = baseMapStyles.orEmpty(),
            preferredStyleId = uiState.mapSessionState.onlineStyleId,
        )
        onlineStyleState = resolvedOnlineSelection?.let(onlineStyleState::withRequestedStyle)
            ?: onlineStyleState.clearRequestedStyle()
    }

    fun cacheCurrentDraft(regionId: String? = activeCanvasRegionId) {
        regionId ?: return
        drawingCanvasSession.cacheCurrentDraft(regionId)
    }

    fun snapshotCurrentDraft(
        sourceCanvasId: String? = drawingCanvasSession.currentCanvasSourceId,
        name: String? = drawingCanvasSession.currentCanvasName,
    ): CanvasDraft = drawingCanvasSession.snapshotCurrentDraft(
        sourceCanvasId = sourceCanvasId,
        name = name,
    )

    fun loadDraftForRegion(regionId: String) {
        drawingCanvasSession.loadDraftForRegion(regionId)
    }

    fun enterDrawSession() {
        if (displayedSavedRoute != null && !isDisplayedSavedRouteVisible) {
            isDisplayedSavedRouteVisible = true
        }
        isDrawingCanvasVisible = true
        activityState.value = MapActivityState.DRAW
    }

    fun enterRecordSession() {
        routeRecordingSession.ensureDraft(resolveCurrentRecordingRegionMetadata())
        activityState.value = MapActivityState.RECORD
    }

    val recordEntryPermissionLauncher = rememberLocationPermissionLauncher(
        onAccess = {
            resolveCurrentLocationForActiveRegion(
                onResolvedInsideRegion = { enterRecordSession() },
            )
        },
        onFailed = {
            Log.w("MapScreen", "Location permission denied for record entry")
        },
    )

    fun beginDrawingForActiveRegion() {
        val regionId = activeCanvasRegionId ?: return
        loadDraftForRegion(regionId)
        enterDrawSession()
    }

    fun beginRouteRecordingForActiveRegion() {
        when (
            resolveRouteRecordingEntryGuard(
                hasActiveRegion = activeRegionId != null || onlineRegion != null || offlineRegion != null,
                hasRecordingDraft = recordingSnapshot.hasDraft,
            )
        ) {
            RouteRecordingEntryGuardResult.NO_ACTIVE_REGION -> return
            RouteRecordingEntryGuardResult.ALLOW_EXISTING_DRAFT -> {
                enterRecordSession()
                return
            }

            RouteRecordingEntryGuardResult.REQUIRES_LOCATION_CHECK -> Unit
        }
        if (!checkLocationPermissions(thisContext)) {
            recordEntryPermissionLauncher.launch(locationPermissions)
            return
        }
        resolveCurrentLocationForActiveRegion(
            onResolvedInsideRegion = { enterRecordSession() },
        )
    }

    fun startRouteRecording() {
        routeRecordingSession.ensureDraft(resolveCurrentRecordingRegionMetadata())
        pendingRouteRecordingPrimaryAction = "start"
        if (requiresRouteRecordingNotificationPermission() &&
            !hasRouteRecordingNotificationPermission(thisContext)
        ) {
            recordingNotificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        if (!checkLocationPermissions(thisContext)) {
            recordingPermissionLauncher.launch(locationPermissions)
            return
        }
        continuePendingRouteRecordingAction()
    }

    fun resumeRouteRecording() {
        routeRecordingSession.ensureDraft(resolveCurrentRecordingRegionMetadata())
        pendingRouteRecordingPrimaryAction = "resume"
        if (requiresRouteRecordingNotificationPermission() &&
            !hasRouteRecordingNotificationPermission(thisContext)
        ) {
            recordingNotificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        if (!checkLocationPermissions(thisContext)) {
            recordingPermissionLauncher.launch(locationPermissions)
            return
        }
        continuePendingRouteRecordingAction()
    }

    fun startOrResumeRouteRecording() {
        if (recordingSnapshot.points.isEmpty()) startRouteRecording() else resumeRouteRecording()
    }

    fun pauseRouteRecording() {
        RouteRecordingServiceController.pause(thisContext)
    }

    fun navigateBackToMainMenu() {
        onBackToMainMenu()
    }

    fun applyRouteRecordingExit(trigger: RouteRecordingExitTrigger) {
        val resolution = resolveRouteRecordingExit(trigger)
        pendingRouteRecordingPrimaryAction = null
        showRecordingCancelDialog = false
        showSaveRouteDialog = false
        if (resolution.shouldClearDraft) {
            routeRecordingSession.clearDraft()
        }
        if (resolution.shouldStopBackgroundCapture) {
            RouteRecordingServiceController.stop(thisContext)
        }
        activityState.value = resolution.nextActivityState
    }

    fun discardRecordedRoute() {
        applyRouteRecordingExit(RouteRecordingExitTrigger.DISCARD)
    }

    fun exitRouteRecordingMode() {
        applyRouteRecordingExit(RouteRecordingExitTrigger.CLOSE)
    }

    BackHandler(enabled = backNavigationEnabled) {
        navigateBackToMainMenu()
    }

    fun resetDrawingSessionForRegionOpen(discardCurrentDraft: Boolean) {
        val loadedRegionId = drawingCanvasSession.loadedCanvasRegionId
        if (discardCurrentDraft) {
            loadedRegionId?.let {
                drawingCanvasSession.wipCanvasesByRegion.remove(it)
                pendingDiscardedCanvasRegionId = it
            }
        } else {
            cacheCurrentDraft(loadedRegionId)
            pendingDiscardedCanvasRegionId = null
        }
        drawingCanvasState.cancelActiveStroke()
        drawingCanvasSession.clearActiveCanvas(resetHistory = true)
        drawingCanvasSession.loadedCanvasRegionId = null
        drawingCanvasState.resetToDefaults(resetHistory = true)
        activityState.value = MapActivityState.DEFAULT
        isDrawingCanvasVisible = uiState.mapSessionState.isDrawingCanvasVisible
        showCanvasPicker = false
        dismissRecordingPicker()
        showSaveCanvasDialog = false
        exportDialogContext = null
        pendingExportRequest = null
        pendingRecordingExportRequest = null
        skipDraftRestoreForNextRegionLoad = true
    }

    fun openCanvasPicker() {
        val regionId = activeCanvasRegionId ?: return
        if (activityState.value == MapActivityState.DRAW) {
            cacheCurrentDraft()
        } else {
            drawingCanvasSession.wipCanvasesByRegion.putIfAbsent(regionId, CanvasDraft())
        }
        showCanvasPicker = true
    }

    fun openRecordingPicker() {
        if (resolveCurrentRecordingRegionId() == null) {
            return
        }
        showRecordingPicker = true
    }

    fun openExportDialog(
        drawings: List<MapDrawing>,
        metadata: ExportableCanvasMetadata,
        selectedDrawingId: Long? = null,
        availableScopes: List<ExportScope> = drawingSessionExportScopes(),
        hasSelectedDrawing: Boolean = false,
        hasActiveStroke: Boolean = false,
        initialScope: ExportScope = if (hasSelectedDrawing) {
            ExportScope.SelectedDrawing
        } else {
            ExportScope.EntireCanvas
        },
    ) {
        if (!canExportCommittedDrawings(drawings.isNotEmpty(), hasActiveStroke)) {
            return
        }
        if (availableScopes.isEmpty()) {
            return
        }

        val resolvedInitialScope = resolveInitialExportScope(
            availableScopes = availableScopes,
            preferredScope = initialScope,
            hasSelectedDrawing = hasSelectedDrawing,
        )
        exportDialogContext = ExportDialogContext(
            drawings = drawings,
            metadata = metadata,
            selectedDrawingId = selectedDrawingId,
            availableScopes = availableScopes,
            hasSelectedDrawing = hasSelectedDrawing,
            selectedDrawingSupportsGpx = DrawingGpxExporter.canExportSelectedDrawingAsGpx(
                drawings = drawings,
                scope = ExportScope.SelectedDrawing,
                selectedDrawingId = selectedDrawingId,
            ),
            hasActiveStroke = hasActiveStroke,
        )
        exportFormat = DrawingExportFormat.GeoJson
        exportScope = resolvedInitialScope
        exportFileName = stripDrawingExportFileExtension(
            buildDrawingExportFileName(
                regionId = metadata.regionId,
                canvasName = metadata.canvasName,
                selectedDrawingId = selectedDrawingId,
                scope = resolvedInitialScope,
                format = exportFormat,
            )
        )
    }

    suspend fun refreshSavedCanvases(regionId: String?) {
        val userId = currentUserId
        if (regionId == null || userId == null) {
            savedCanvases = emptyList()
            return
        }
        savedCanvases = canvasRepository.loadCanvases(userId, regionId)
    }

    suspend fun refreshSavedRecordings(regionId: String?) {
        if (regionId == null) {
            savedRecordings = emptyList()
            clearDisplayedSavedRoute()
            return
        }
        savedRecordings = withContext(Dispatchers.IO) {
            routeGpxRepository.listSavedRecordings(regionId)
        }
        if (displayedSavedRoute?.recordingId !in savedRecordings.map(SavedRouteRecording::id)
                .toSet()
        ) {
            clearDisplayedSavedRoute()
        }
    }

    fun detachDeletedCanvasFromDrafts(
        regionId: String,
        deletedCanvasId: String,
    ) {
        val existingDraft = drawingCanvasSession.wipCanvasesByRegion[regionId]
        if (existingDraft?.sourceCanvasId == deletedCanvasId) {
            drawingCanvasSession.wipCanvasesByRegion[regionId] =
                existingDraft.copy(sourceCanvasId = null)
        }

        if (activeCanvasRegionId == regionId && drawingCanvasSession.currentCanvasSourceId == deletedCanvasId) {
            drawingCanvasSession.currentCanvasSourceId = null
            val activeDraft = drawingCanvasSession.wipCanvasesByRegion[regionId]
            drawingCanvasSession.currentCanvasName =
                activeDraft?.name ?: drawingCanvasSession.currentCanvasName
        }
    }

    fun applyRenamedCanvasToDrafts(
        regionId: String,
        renamedCanvas: SavedCanvas,
    ) {
        val existingDraft = drawingCanvasSession.wipCanvasesByRegion[regionId]
        if (existingDraft?.sourceCanvasId == renamedCanvas.id) {
            drawingCanvasSession.wipCanvasesByRegion[regionId] =
                existingDraft.copy(name = renamedCanvas.name)
        }

        if (activeCanvasRegionId == regionId && drawingCanvasSession.currentCanvasSourceId == renamedCanvas.id) {
            drawingCanvasSession.currentCanvasName = renamedCanvas.name
        }
    }

    DisposableEffect(activeCanvasRegionId) {
        onDispose {
            cacheCurrentDraft(activeCanvasRegionId)
        }
    }

    LaunchedEffect(onlineRegion?.id, regionNavigationNonce) {
        onlineRegion?.let {
            val nextMapOpenKey = resolveOnlineMapOpenKey(it)
            val savedCamera = mapViewModel.getSavedCameraForMap(nextMapOpenKey)
            if (shouldDiscardWipForRegionOpen(
                    previousMapOpenKey = drawingCanvasSession.lastOpenedMapRegionKey,
                    nextMapOpenKey = nextMapOpenKey,
                )
            ) {
                resetDrawingSessionForRegionOpen(
                    discardCurrentDraft = true,
                )
            }
            drawingCanvasSession.lastOpenedMapRegionKey = nextMapOpenKey
            org.maplibre.android.MapLibre.setConnected(true)
            activeRegionId = it.id
            activeCanvasRegionId = resolveCanvasRegionId(
                onlineRegion = it,
                offlineMetadata = null,
            )
            activeRegionName = it.name
            if (shouldRestoreSavedCamera(
                    previousMapOpenKey = uiState.mapSessionState.lastMapOpenKey,
                    nextMapOpenKey = nextMapOpenKey,
                    savedCamera = savedCamera,
                )
            ) {
                savedCamera?.let { resolvedSavedCamera ->
                    restoreSavedCamera(
                        mapView = mapView,
                        savedCamera = resolvedSavedCamera,
                        cameraPosition = cameraPosition,
                    )
                }
            } else {
                setMapToRegion(
                    mapView = mapView,
                    bounds = onlineRegion.bounds,
                    cameraPosition = cameraPosition,
                )
            }
            mapViewModel.setLastMapOpenKey(nextMapOpenKey)
        }
    }

    LaunchedEffect(offlineRegion?.id, regionNavigationNonce) {
        offlineRegion?.let {
            val metadataJson = offlineMetadataJson
            val metadata = offlineMetadata ?: OfflineRegionMetadata()
            val nextMapOpenKey = resolveOfflineMapOpenKey(
                offlineRegion = it,
                offlineMetadata = metadata,
            )
            val savedCamera = mapViewModel.getSavedCameraForMap(nextMapOpenKey)
            if (shouldDiscardWipForRegionOpen(
                    previousMapOpenKey = drawingCanvasSession.lastOpenedMapRegionKey,
                    nextMapOpenKey = nextMapOpenKey,
                )
            ) {
                resetDrawingSessionForRegionOpen(
                    discardCurrentDraft = true,
                )
            }
            drawingCanvasSession.lastOpenedMapRegionKey = nextMapOpenKey
            org.maplibre.android.MapLibre.setConnected(false)
            Log.d(
                "MapScreen",
                "Switching to offline region id=${it.id}, styleUrl=${it.definition.styleURL}, bounds=${it.definition.bounds}"
            )
            activeRegionId = metadata.regionId ?: it.id.toString()
            activeCanvasRegionId = resolveCanvasRegionId(
                onlineRegion = null,
                offlineMetadata = metadata,
            )
            activeRegionName = resolveOfflineRegionDisplayLabel(
                offlineMetadata = metadata,
                activeRegionId = activeRegionId,
                offlineRegion = it,
            ) ?: "Offline region"
            offlineStyleState = StyleStateBucket().withRequestedStyle(
                resolveOfflineStyleSelection(
                    styleUri = offlineRegion.definition.styleURL,
                    metadataJson = metadataJson,
                )
            )
            mapView.getMapAsync { map ->
                map.setOfflineRegionDefinition(offlineRegion.definition)
                offlineRegion.definition.bounds?.let {
                    if (shouldRestoreSavedCamera(
                            previousMapOpenKey = uiState.mapSessionState.lastMapOpenKey,
                            nextMapOpenKey = nextMapOpenKey,
                            savedCamera = savedCamera,
                        )
                    ) {
                        savedCamera?.let { resolvedSavedCamera ->
                            restoreSavedCamera(
                                mapView = mapView,
                                savedCamera = resolvedSavedCamera,
                                cameraPosition = cameraPosition,
                            )
                        }
                    } else {
                        setMapToRegion(
                            mapView = mapView,
                            bounds = it,
                            cameraPosition = cameraPosition,
                        )
                    }
                }
            }
            mapViewModel.setLastMapOpenKey(nextMapOpenKey)
        }
    }

    LaunchedEffect(activeCanvasRegionId, regionNavigationNonce) {
        val regionId = activeCanvasRegionId
        if (regionId != null && pendingDiscardedCanvasRegionId == regionId) {
            drawingCanvasSession.wipCanvasesByRegion.remove(regionId)
        }
        val didRegionChange = drawingCanvasSession.loadedCanvasRegionId != activeCanvasRegionId
        val shouldSkipDraftRestore = skipDraftRestoreForNextRegionLoad
        if (didRegionChange) {
            cacheCurrentDraft(drawingCanvasSession.loadedCanvasRegionId)
            drawingCanvasState.cancelActiveStroke()
        }
        refreshSavedCanvases(regionId)
        if (regionId == null) {
            drawingCanvasSession.clearActiveCanvas(resetHistory = true)
        } else if (didRegionChange) {
            if (!shouldSkipDraftRestore) {
                loadDraftForRegion(regionId)
            }
        }
        drawingCanvasSession.loadedCanvasRegionId = regionId
        if (shouldSkipDraftRestore) {
            skipDraftRestoreForNextRegionLoad = false
        }
        if (pendingDiscardedCanvasRegionId == regionId) {
            pendingDiscardedCanvasRegionId = null
        }
    }

    LaunchedEffect(resolveCurrentRecordingRegionId(), regionNavigationNonce) {
        val regionId = resolveCurrentRecordingRegionId()
        savedRouteSelectionRequestToken += 1
        if (displayedSavedRoute?.regionId != regionId) {
            clearDisplayedSavedRoute()
        }
        refreshSavedRecordings(regionId)
    }

    val drawUiSettings = remember {
        UiSettings(
            scrollGesturesEnabled = true,
            horizontalScrollGesturesEnabled = true,
            zoomGesturesEnabled = true,
            rotateGesturesEnabled = true,
            quickZoomGesturesEnabled = true,
            tiltGesturesEnabled = true,
            doubleTapGesturesEnabled = true,
        )
    }

    LaunchedEffect(activityState.value) {
        if (activityState.value == MapActivityState.DRAW || activityState.value == MapActivityState.RECORD) {
            showLayersSheet = false
            downloadRegionSelection.value.clear()
        }
        if (activityState.value != MapActivityState.DRAW) {
            cacheCurrentDraft()
            drawingCanvasState.cancelActiveStroke()
            drawingCanvasState.clearSelectionState()
        }
    }

    fun updateRenderedLayerGroup(
        groupId: String,
        transform: (LayerGroup) -> LayerGroup,
    ): Map<String, LayerGroup> {
        val currentGroups = when (activeMode) {
            MapMode.ONLINE -> onlineStyleState.layerGroups
            MapMode.OFFLINE -> offlineStyleState.layerGroups
        }
        val currentGroup = currentGroups[groupId] ?: return currentGroups
        val updatedGroup = transform(
            currentGroup.copy(
                layers = currentGroup.layers.toMutableList(),
            )
        )
        val updatedGroups = currentGroups + (groupId to updatedGroup)
        when (activeMode) {
            MapMode.ONLINE -> onlineStyleState = onlineStyleState.copy(layerGroups = updatedGroups)
            MapMode.OFFLINE -> offlineStyleState =
                offlineStyleState.copy(layerGroups = updatedGroups)
        }
        return updatedGroups
    }

    fun persistLayerGroupOverride(
        groupId: String,
        visible: Boolean? = null,
        opacity: Float? = null,
    ) {
        activeLayerOverrideKey?.let { overrideKey ->
            mapViewModel.updateLayerGroupOverride(
                layerOverrideKey = overrideKey,
                groupId = groupId,
                visible = visible,
                opacity = opacity,
            )
        }
    }

    Box(
        modifier = modifier.fillMaxSize()
    ) {
        if (styleBuilder != null) {
            MapLibre(
                modifier = Modifier.fillMaxSize(),
                mapView = mapView,
                styleBuilder = styleBuilder,
                cameraPosition = cameraPosition.value,
                locationRequestProperties = locationRequestProperties.value,
                locationStyling = locationStyling,
                userLocation = userLocation,
                cameraMode = cameraMode,
                renderMode = renderMode.intValue,
                uiSettings = drawUiSettings,
                httpClient = mapViewModel.getHttpClient(),
                onStyleLoaded = { loadedStyle ->
                    val styleUri = runCatching { loadedStyle.uri }
                        .onFailure { exception ->
                            Log.w(
                                MAP_SCREEN_TAG,
                                "Ignoring stale style callback while current request=$currentStyleUri",
                                exception,
                            )
                        }
                        .getOrNull() ?: return@MapLibre

                    if (styleUri != currentStyleUri) {
                        Log.d(
                            MAP_SCREEN_TAG,
                            "Ignoring outdated style callback for $styleUri while current request=$currentStyleUri"
                        )
                        return@MapLibre
                    }

                    val styleJson = runCatching { loadedStyle.json }
                        .onFailure { exception ->
                            Log.w(
                                MAP_SCREEN_TAG,
                                "Failed to read style json for $styleUri; treating callback as stale",
                                exception,
                            )
                        }
                        .getOrNull()

                    Log.d(
                        MAP_SCREEN_TAG,
                        "onStyleLoaded: style.uri=$styleUri, isDefault=${styleUri == DEFAULT_MAP_STYLE}"
                    )
                    var parsedTileSettings = emptyMap<String, TileSource>()
                    var parsedLayerGroups = emptyMap<String, LayerGroup>()
                    if (styleUri != DEFAULT_MAP_STYLE) {
                        runCatching { parseStyleJson(loadedStyle) }
                            .onSuccess { pair ->
                                parsedTileSettings = pair.first
                                parsedLayerGroups = pair.second
                            }
                            .onFailure { exception ->
                                Log.w(
                                    MAP_SCREEN_TAG,
                                    "Failed to parse loaded style for $styleUri; ignoring stale callback",
                                    exception,
                                )
                            }
                    }

                    val resolvedStyleId = when (activeMode) {
                        MapMode.ONLINE -> getStyleIdFromURL(styleUri)
                            ?: onlineStyleState.selectedStyleId

                        MapMode.OFFLINE -> offlineStyleState.selectedStyleId ?: getStyleIdFromURL(
                            styleUri
                        )
                    }
                    val layerOverrideKey = resolveLayerOverrideKey(
                        mapOpenKey = currentMapOpenKey,
                        styleId = resolvedStyleId,
                        styleUri = styleUri,
                    )
                    val mergedLayerGroups = mergeLayerGroupOverrides(
                        parsedLayerGroups = parsedLayerGroups,
                        overrides = mapViewModel.getLayerOverridesForKey(layerOverrideKey),
                    )

                    when (activeMode) {
                        MapMode.ONLINE -> {
                            onlineStyleState = onlineStyleState.withLoadedStyle(
                                styleUri = styleUri,
                                styleJson = styleJson,
                                styleId = resolvedStyleId,
                                parsedTileSettings = parsedTileSettings,
                                parsedLayerGroups = mergedLayerGroups,
                            )
                            if (onlineRegion != null && uiState.mapSessionState.onlineStyleId != resolvedStyleId) {
                                mapViewModel.setOnlineStyleId(resolvedStyleId)
                            }
                        }

                        MapMode.OFFLINE -> {
                            offlineStyleState = offlineStyleState.withLoadedStyle(
                                styleUri = styleUri,
                                styleJson = styleJson,
                                styleId = resolvedStyleId,
                                parsedTileSettings = parsedTileSettings,
                                parsedLayerGroups = mergedLayerGroups,
                            )
                        }
                    }
                    if (mergedLayerGroups.isNotEmpty()) {
                        applyLayerSettings(mergedLayerGroups, mapView)
                    }
                }) {
                if (isDrawingCanvasVisible && activeStyleState.loadedStyleUri == currentStyleUri) {
                    DrawingCanvasOverlay(
                        canvasState = drawingCanvasState,
                        handleSnapshot = drawingHandleSnapshot,
                    )
                }
                if (isDisplayedSavedRouteVisible) {
                    displayedSavedRoute?.let { savedRoute ->
                        RouteRecordingOverlay(points = savedRoute.points)
                    }
                }
                if (activityState.value == MapActivityState.RECORD) {
                    RouteRecordingOverlay(points = recordingSnapshot.points)
                }
                if (onlineRegion != null && activityState.value == MapActivityState.CREATE_REGION) {
                    if (downloadRegionSelection.value.isEmpty()) {
                        val zoom = cameraPosition.value.zoom
                        val center = cameraPosition.value.target
                        downloadRegionSelection.value.vertices.value =
                            createNewPolygon(center!!, zoom!!)
                    }
                    val startZoom by remember {
                        mutableIntStateOf(
                            cameraPosition.value.zoom?.toInt() ?: 10
                        )
                    }
                    DownloadRegionSelector(
                        downloadRegionSelection,
                        startZoom,
                        mapUiPreferences.activeColorPreset.color.toRamaniColorString(),
                        tileSettings,
                        layerGroups,
                        onSave = { selectedTilesets ->
                            val savedDownloadRegion = RegionSelection(downloadRegionSelection.value)
                            val selectedSourceIds = selectedTilesets.map { it.id }
                            Log.d(
                                "MapScreen",
                                "Selected tilesets for offline region: $selectedSourceIds"
                            )
                            val styleIdForOffline = onlineStyleState.selectedStyleId
                                ?: getStyleIdFromURL(onlineStyleState.loadedStyleUri)
                                ?: getStyleIdFromURL(onlineStyleState.requestedStyleUri)
                                ?: error("Online style ID unavailable for offline region ${onlineRegion.id}")
                            val styleUriForOffline = getFilteredStyleURL(
                                styleId = styleIdForOffline,
                                selectedSourceIds = selectedSourceIds,
                            )
                            Log.d(
                                "MapScreen",
                                "Offline region style URI: $styleUriForOffline"
                            )
                            val onlineStyleUriForDefaultRegion =
                                onlineStyleState.selectedStyleId?.let { getStyleURL(it) }
                                    ?: onlineStyleState.loadedStyleUri
                                    ?: onlineStyleState.requestedStyleUri
                                    ?: error("Online style URI unavailable for default region ${onlineRegion.id}")
                            val defaultRegionMinZoom = estimateFirstTileZoomForBounds(
                                map = mapLibreMap.value,
                                bounds = onlineRegion.bounds,
                            )
                            mapViewModel.createOfflineRegion(
                                region = savedDownloadRegion,
                                regionId = onlineRegion.id,
                                sourceRegionName = onlineRegion.name,
                                styleUri = styleUriForOffline,
                                onlineStyleUri = onlineStyleUriForDefaultRegion,
                                sourceRegionBounds = onlineRegion.bounds,
                                defaultRegionMinZoom = defaultRegionMinZoom,
                                styleId = styleIdForOffline,
                                selectedSourceIds = selectedSourceIds
                            )
                        },
                        onDismiss = { activityState.value = MapActivityState.DEFAULT })
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize())
        }
        if (activityState.value == MapActivityState.DRAW && isDrawingCanvasVisible && activeStyleState.loadedStyleUri == currentStyleUri) {
            DrawingGestureOverlay(
                mapView = mapView,
                map = mapLibreMap.value,
                canvasState = drawingCanvasState,
                enabled = true,
            )
        }
        if (activeStyleState.loadedStyleUri == currentStyleUri) {
            VisibleLegendOverlay(visibleSourceLegends = visibleSourceLegends)
        }
        CenterMapTargetIndicator()
        Box(
            modifier = Modifier
                .align(actionDockAlignment)
                .padding(16.dp)
        ) {
            val mapActionDock: @Composable () -> Unit = {
                MapActionDock(
                    dockOnLeft = dockOnLeft,
                    expanded = isActionDockExpanded,
                    canDraw = activeRegionId != null,
                    canRecord = activeRegionId != null,
                    canDownloadRegion = onlineRegion != null,
                    onExpandedChange = { isActionDockExpanded = it },
                    onMainMenuClick = ::navigateBackToMainMenu,
                    onCanvasPickerClick = { openCanvasPicker() },
                    onRecordingsClick = { openRecordingPicker() },
                    onDrawClick = { beginDrawingForActiveRegion() },
                    onRecordClick = { beginRouteRecordingForActiveRegion() },
                    onDownloadRegionClick = {
                        if (onlineRegion != null) {
                            activityState.value = MapActivityState.CREATE_REGION
                        } else {
                            Log.w(
                                "MapScreen",
                                "Download region is only available for online regions"
                            )
                        }
                    },
                    utilityButtons = {
                        val isAnyOverlayVisible = isDrawingCanvasVisible || (
                                displayedSavedRoute != null && isDisplayedSavedRouteVisible
                                )
                        OverlayVisibilityButton(
                            isVisible = isAnyOverlayVisible,
                            onClick = {
                                val nextVisibility = !isAnyOverlayVisible
                                isDrawingCanvasVisible = nextVisibility
                                if (displayedSavedRoute != null) {
                                    isDisplayedSavedRouteVisible = nextVisibility
                                }
                            },
                        )
                        LayerSelectButton(
                            onClick = { showLayersSheet = true }
                        )
                        UserLocationButton(
                            cameraModeCustom = cameraModeCustom.value,
                            onClick = {
                                if (!locationEnabled || !checkLocationPermissions(thisContext)) {
                                    permissionLauncher.launch(locationPermissions)
                                    return@UserLocationButton
                                }

                                if (!isUserLocationInsideActiveRegion(userLocation.value)) {
                                    notifyLocationOutsideRegion()
                                    resetLocationTrackingState()
                                    return@UserLocationButton
                                }
                                setNextCameraMode(
                                    cameraModeCustom,
                                    cameraMode,
                                    cameraPosition,
                                    userLocation.value,
                                )
                            }
                        )
                    },
                )
            }
            val recordingPalette: @Composable () -> Unit = {
                RecordingPalette(
                    snapshot = recordingSnapshot,
                    recordedDurationText = if (recordingSnapshot.hasDraft) {
                        formatRecordedDurationMillis(
                            routeRecordingSession.recordedDurationMillis(
                                recordingClockElapsedRealtime,
                            )
                        )
                    } else {
                        null
                    },
                    onStartOrResume = { startOrResumeRouteRecording() },
                    onPause = { pauseRouteRecording() },
                    onCancel = {
                        if (recordingSnapshot.shouldConfirmCancel) {
                            showRecordingCancelDialog = true
                        } else {
                            discardRecordedRoute()
                        }
                    },
                    onSave = {
                        routeFileName = routeGpxRepository.buildDefaultFileName(
                            exportedAtEpochMillis = System.currentTimeMillis(),
                            regionSlug = recordingSnapshot.regionMetadata?.regionSlug,
                        )
                        showSaveRouteDialog = true
                    },
                    onClose = {
                        exitRouteRecordingMode()
                    },
                )
            }
            val drawingPalette: @Composable (Modifier) -> Unit = { modifier ->
                DrawingPalette(
                    selectedMode = drawingCanvasState.selectedMode,
                    selectedColor = drawingCanvasState.selectedColor,
                    selectedDrawing = selectedDrawingForSheet,
                    hasCanvasContent = drawingCanvasState.hasCanvasContent,
                    canExport = canExportCommittedDrawings(
                        hasCommittedDrawings = drawingCanvasState.hasDrawings,
                        hasActiveStroke = drawingCanvasState.hasActiveStroke,
                    ),
                    canUndo = drawingCanvasState.canUndo,
                    canRedo = drawingCanvasState.canRedo,
                    canCompleteActiveShape = drawingCanvasState.canCompleteActiveShape,
                    canCancelActiveShape = drawingCanvasState.canCancelActiveShape,
                    onModeSelected = drawingCanvasState::setMode,
                    onColorSelected = drawingCanvasState::setColor,
                    onOpenCanvasPicker = { openCanvasPicker() },
                    onSave = {
                        saveCanvasName = drawingCanvasSession.currentCanvasName.orEmpty()
                        showSaveCanvasDialog = true
                    },
                    onExport = {
                        openExportDialog(
                            drawings = drawingCanvasState.snapshotDrawings(),
                            metadata = ExportableCanvasMetadata(
                                regionId = activeCanvasRegionId,
                                canvasName = drawingCanvasSession.currentCanvasName,
                                canvasId = drawingCanvasSession.currentCanvasSourceId,
                                exportedAt = java.time.OffsetDateTime.now().toString(),
                            ),
                            selectedDrawingId = selectedDrawingForSheet?.id,
                            availableScopes = drawingSessionExportScopes(),
                            hasSelectedDrawing = selectedDrawingForSheet != null,
                            hasActiveStroke = drawingCanvasState.hasActiveStroke,
                        )
                    },
                    onUndo = drawingCanvasState::undo,
                    onRedo = drawingCanvasState::redo,
                    onClear = drawingCanvasState::clear,
                    onCancelActiveShape = drawingCanvasState::cancelActiveStroke,
                    onCompleteActiveShape = drawingCanvasState::finishStroke,
                    onDeselectSelectedDrawing = drawingCanvasState::clearSelectionState,
                    onClose = {
                        cacheCurrentDraft()
                        activityState.value = MapActivityState.DEFAULT
                    },
                    modifier = modifier,
                )
            }

            when (activityState.value) {
                MapActivityState.DEFAULT -> mapActionDock()

                MapActivityState.RECORD -> {
                    if (isActionDockExpanded) {
                        mapActionDock()
                    } else {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            if (dockOnLeft) {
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
                    activityState, downloadRegionSelection
                )

                MapActivityState.DRAW -> {
                    if (isActionDockExpanded) {
                        mapActionDock()
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            if (dockOnLeft) {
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
        BearingBox(
            modifier = Modifier
                .padding(
                    top = if (shouldShowConnectionBanner) 36.dp else 8.dp,
                    start = 8.dp,
                    end = 8.dp,
                    bottom = 8.dp
                )
                .align(Alignment.TopCenter),
            compassBearing = compassBearing,
            cameraPosition = bearingBoxCameraPosition,
            userLocation = userLocation.value,
            locationEnabled = locationEnabled,
            currentCanvasName = if (activityState.value == MapActivityState.DRAW) {
                drawingCanvasSession.currentCanvasName ?: "New / unsaved canvas"
            } else {
                null
            },
            expanded = isBearingBoxExpanded,
            onExpandedChange = { isBearingBoxExpanded = !isBearingBoxExpanded },
        )
        if (shouldShowRouteRecordingStatusIndicator(recordingSnapshot)) {
            RouteRecordingStatusIndicator(
                isPaused = recordingSnapshot.status == RouteRecordingStatus.PAUSED,
                onClick = { beginRouteRecordingForActiveRegion() },
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(
                        start = 16.dp,
                        top = if (shouldShowConnectionBanner) 36.dp else 8.dp,
                    )
                    .align(Alignment.TopStart),
            )
        }
        if (shouldShowConnectionBanner) {
            ConnectionStatusBanner(
                translucent = true,
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .align(Alignment.TopCenter),
            )
        }

        if (showLayersSheet) {
            val baseMapSelectionEnabled = activeMode == MapMode.ONLINE
            val availableBaseMaps = if (baseMapSelectionEnabled) {
                baseMapStyles.orEmpty()
            } else {
                currentMapStyle?.let(::listOf).orEmpty()
            }
            LayerSelection(
                sheetState = layersSheetState,
                onDismiss = {
                    showLayersSheet = false
                    applyLayerSettings(layerGroups, mapView)
                },
                items = layerGroups.map { groupEntry ->
                    LayerGroupItem(source = groupEntry.value) {
                        val group = groupEntry.value
                        val currentGroup = layerGroups[group.id] ?: group
                        var isExpanded by remember(group.id) { mutableStateOf(false) }
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Start,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { isExpanded = !isExpanded }) {
                                    Icon(
                                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = "Expand/Collapse",
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Text(group.label)
                                Spacer(Modifier.weight(1f))
                                Checkbox(
                                    checked = currentGroup.visible,
                                    onCheckedChange = { isVisible ->
                                        val updatedGroups =
                                            updateRenderedLayerGroup(currentGroup.id) {
                                                it.copy(visible = isVisible)
                                            }
                                        persistLayerGroupOverride(
                                            groupId = currentGroup.id,
                                            visible = isVisible,
                                        )
                                        applyLayerSettings(updatedGroups, mapView)
                                    })
                            }
                            if (isExpanded) {
                                Column {
                                    Text("Opacity")
                                    Slider(
                                        value = currentGroup.opacity,
                                        onValueChange = { opacity ->
                                            val updatedGroups =
                                                updateRenderedLayerGroup(currentGroup.id) {
                                                    it.copy(opacity = opacity)
                                                }
                                            persistLayerGroupOverride(
                                                groupId = currentGroup.id,
                                                opacity = opacity,
                                            )
                                            applyLayerSettings(updatedGroups, mapView)
                                        },
                                        valueRange = 0.0f..1.0f,
                                        steps = 20
                                    )
                                }
                            }
                        }
                    }
                },
                baseMaps = availableBaseMaps,
                selectedBaseMap = currentMapStyle,
                baseMapSelectionEnabled = baseMapSelectionEnabled,
                onBaseMapSelected = { newStyle ->
                    if (baseMapSelectionEnabled) {
                        val selection = resolveOnlineStyleSelection(
                            baseMapStyles = baseMapStyles.orEmpty(),
                            preferredStyleId = newStyle.id,
                        )
                        if (selection != null) {
                            onlineStyleState = onlineStyleState.withRequestedStyle(selection)
                            mapViewModel.setOnlineStyleId(selection.styleId)
                        }
                    }
                },
            )
        }
        if (showCanvasPicker) {
            CanvasPickerSheet(
                canvases = savedCanvases,
                currentCanvasId = drawingCanvasSession.currentCanvasSourceId,
                regionName = if (onlineRegion != null) {
                    activeRegionName ?: onlineRegion?.name
                } else {
                    resolveOfflineRegionDisplayLabel(
                        offlineMetadata = offlineMetadata,
                        activeRegionId = activeRegionId,
                        offlineRegion = offlineRegion,
                    )
                },
                hasWipCanvas = activeCanvasRegionId?.let { regionId ->
                    val draft = drawingCanvasSession.wipCanvasesByRegion[regionId]
                    draft?.drawings?.isNotEmpty() == true || draft?.sourceCanvasId != null
                } == true,
                onDismiss = { showCanvasPicker = false },
                onNewCanvas = {
                    val regionId = activeCanvasRegionId
                    if (regionId != null) {
                        drawingCanvasSession.clearActiveCanvas(resetHistory = true)
                        drawingCanvasSession.wipCanvasesByRegion[regionId] = CanvasDraft()
                        showCanvasPicker = false
                        enterDrawSession()
                    }
                },
                onOpenWipCanvas = {
                    val regionId = activeCanvasRegionId
                    if (regionId != null) {
                        loadDraftForRegion(regionId)
                        showCanvasPicker = false
                        enterDrawSession()
                    }
                },
                onCanvasImportRequested = {
                    showCanvasPicker = false
                    importDocumentLauncher.launch(
                        arrayOf(
                            "application/geo+json",
                            "application/json",
                            "*/*",
                        ),
                    )
                },
                onCanvasSelected = { savedCanvas ->
                    val regionId = activeCanvasRegionId
                    if (regionId != null) {
                        drawingCanvasState.loadCanvas(savedCanvas.drawings)
                        drawingCanvasSession.currentCanvasSourceId = savedCanvas.id
                        drawingCanvasSession.currentCanvasName = savedCanvas.name
                        drawingCanvasSession.wipCanvasesByRegion[regionId] = CanvasDraft(
                            sourceCanvasId = savedCanvas.id,
                            name = savedCanvas.name,
                            drawings = savedCanvas.drawings,
                        )
                        showCanvasPicker = false
                        enterDrawSession()
                    }
                },
                onCanvasExportRequested = { savedCanvas ->
                    showCanvasPicker = false
                    openExportDialog(
                        drawings = savedCanvas.drawings,
                        metadata = ExportableCanvasMetadata(
                            regionId = activeCanvasRegionId,
                            canvasName = savedCanvas.name,
                            canvasId = savedCanvas.id,
                            exportedAt = java.time.OffsetDateTime.now().toString(),
                        ),
                        availableScopes = savedCanvasExportScopes(),
                        initialScope = ExportScope.EntireCanvas,
                    )
                },
                onCanvasRenameRequested = { savedCanvas ->
                    pendingCanvasRename = savedCanvas
                    renameCanvasName = savedCanvas.name
                },
                onCanvasDeleteRequested = { savedCanvas ->
                    val regionId = activeCanvasRegionId
                    val userId = currentUserId
                    if (regionId != null && userId != null) {
                        coroutineScope.launch {
                            canvasRepository.deleteCanvas(
                                userId = userId,
                                regionId = regionId,
                                canvasId = savedCanvas.id,
                            )
                            detachDeletedCanvasFromDrafts(
                                regionId = regionId,
                                deletedCanvasId = savedCanvas.id,
                            )
                            refreshSavedCanvases(regionId)
                        }
                    }
                },
            )
        }
        if (showRecordingPicker) {
            RecordingPickerSheet(
                recordings = savedRecordings,
                regionName = resolveRecordingPickerRegionLabel(),
                onDismiss = ::dismissRecordingPicker,
                onRecordingImportRequested = {
                    importRecordingDocumentLauncher.launch(
                        arrayOf(
                            "application/gpx+xml",
                            "application/xml",
                            "text/xml",
                            "*/*",
                        )
                    )
                },
                onRecordingSelected = { savedRecording ->
                    coroutineScope.launch {
                        val selectionRegionId = resolveCurrentRecordingRegionId()
                        val selectionNavigationNonce = regionNavigationNonce
                        val requestToken = savedRouteSelectionRequestToken + 1
                        savedRouteSelectionRequestToken = requestToken
                        val selectionStartElapsed = SystemClock.elapsedRealtime()
                        Log.d(
                            MAP_SCREEN_TAG,
                            "Saved route selection started recordingId=${savedRecording.id} file=${savedRecording.backingFile.absolutePath} requestToken=$requestToken regionId=$selectionRegionId regionNavigationNonce=$selectionNavigationNonce"
                        )
                        val loadedRoute = withContext(Dispatchers.IO) {
                            routeGpxRepository.loadSavedRoute(savedRecording)
                        }
                        val isStaleSelection =
                            requestToken != savedRouteSelectionRequestToken ||
                                    selectionRegionId != resolveCurrentRecordingRegionId() ||
                                    selectionNavigationNonce != regionNavigationNonce ||
                                    !showRecordingPicker
                        if (isStaleSelection) {
                            Log.d(
                                MAP_SCREEN_TAG,
                                "Saved route selection ignored as stale recordingId=${savedRecording.id} requestToken=$requestToken activeRequestToken=$savedRouteSelectionRequestToken"
                            )
                            return@launch
                        }
                        val loadedPoints = loadedRoute?.points.orEmpty()
                        Log.d(
                            MAP_SCREEN_TAG,
                            "Saved route selection parsed recordingId=${savedRecording.id} pointCount=${loadedPoints.size} routeName=${loadedRoute?.name} elapsedMs=${SystemClock.elapsedRealtime() - selectionStartElapsed}"
                        )
                        if (loadedPoints.isEmpty()) {
                            Log.e(
                                MAP_SCREEN_TAG,
                                "Saved route load failed or returned no points for recordingId=${savedRecording.id} file=${savedRecording.backingFile.absolutePath}"
                            )
                            Toast.makeText(
                                thisContext,
                                "Could not load route.",
                                Toast.LENGTH_SHORT,
                            ).show()
                            return@launch
                        }
                        Log.d(
                            MAP_SCREEN_TAG,
                            "Saved route selection applying overlay recordingId=${savedRecording.id}"
                        )
                        displayedSavedRoute = DisplayedSavedRoute(
                            recordingId = savedRecording.id,
                            regionId = savedRecording.regionMetadata.regionId,
                            name = loadedRoute?.name ?: savedRecording.name,
                            points = loadedPoints,
                        )
                        isDisplayedSavedRouteVisible = true
                        showRecordingPicker = false
                        Log.d(
                            MAP_SCREEN_TAG,
                            "Saved route selection centering map recordingId=${savedRecording.id}"
                        )
                        centerMapOnRecordedRoute(
                            mapView = mapView,
                            routePoints = loadedPoints,
                            cameraPosition = cameraPosition,
                        )
                        Log.d(
                            MAP_SCREEN_TAG,
                            "Saved route selection finished recordingId=${savedRecording.id} totalElapsedMs=${SystemClock.elapsedRealtime() - selectionStartElapsed}"
                        )
                    }
                },
                onRecordingExportRequested = { savedRecording ->
                    val suggestedFileName = savedRecording.backingFile.name
                        .takeIf { it.isNotBlank() }
                        ?: "${savedRecording.name}.gpx"
                    pendingRecordingExportRequest = PendingRecordingExportRequest(
                        recording = savedRecording,
                        fileName = suggestedFileName,
                    )
                    exportRecordingDocumentLauncher.launch(suggestedFileName)
                },
                onRecordingRenameRequested = { savedRecording ->
                    pendingRecordingRename = savedRecording
                    renameRouteFileName = savedRecording.backingFile.nameWithoutExtension
                },
                onRecordingDeleteRequested = { savedRecording ->
                    val regionId = resolveCurrentRecordingRegionId()
                    if (regionId != null) {
                        coroutineScope.launch {
                            withContext(Dispatchers.IO) {
                                routeGpxRepository.deleteSavedRecording(savedRecording)
                            }
                            refreshSavedRecordings(regionId)
                        }
                    }
                },
            )
        }
        pendingCanvasRename?.let { savedCanvas ->
            CanvasRenameDialog(
                canvasName = renameCanvasName,
                onCanvasNameChange = { renameCanvasName = it },
                onDismiss = {
                    pendingCanvasRename = null
                    renameCanvasName = ""
                },
                onConfirm = {
                    val regionId = activeCanvasRegionId
                    val userId = currentUserId
                    val requestedName = renameCanvasName.trim()
                    if (regionId != null && userId != null && requestedName.isNotEmpty()) {
                        coroutineScope.launch {
                            val renamedCanvas = canvasRepository.saveCanvas(
                                userId = userId,
                                regionId = regionId,
                                canvasId = savedCanvas.id,
                                name = requestedName,
                                drawings = savedCanvas.drawings,
                            )
                            applyRenamedCanvasToDrafts(
                                regionId = regionId,
                                renamedCanvas = renamedCanvas,
                            )
                            refreshSavedCanvases(regionId)
                            pendingCanvasRename = null
                            renameCanvasName = ""
                        }
                    }
                },
            )
        }
        if (showSaveCanvasDialog) {
            CanvasSaveDialog(
                canvasName = saveCanvasName,
                onCanvasNameChange = { saveCanvasName = it },
                onDismiss = { showSaveCanvasDialog = false },
                onConfirm = {
                    val regionId = activeCanvasRegionId
                    val userId = currentUserId
                    val requestedName = saveCanvasName.trim()
                    if (regionId != null && userId != null && requestedName.isNotEmpty()) {
                        val drawingsToSave = drawingCanvasState.snapshotDrawings()
                        coroutineScope.launch {
                            val savedCanvas = canvasRepository.saveCanvas(
                                userId = userId,
                                regionId = regionId,
                                canvasId = resolveCanvasIdForSave(
                                    currentCanvasId = drawingCanvasSession.currentCanvasSourceId,
                                    currentCanvasName = drawingCanvasSession.currentCanvasName,
                                    requestedName = requestedName,
                                ),
                                name = requestedName,
                                drawings = drawingsToSave,
                            )
                            drawingCanvasSession.currentCanvasSourceId = savedCanvas.id
                            drawingCanvasSession.currentCanvasName = savedCanvas.name
                            drawingCanvasSession.wipCanvasesByRegion[regionId] =
                                snapshotCurrentDraft(
                                    sourceCanvasId = savedCanvas.id,
                                    name = savedCanvas.name,
                                )
                            refreshSavedCanvases(regionId)
                            showSaveCanvasDialog = false
                        }
                    }
                },
            )
        }
        pendingRecordingRename?.let { savedRecording ->
            RecordingRenameDialog(
                routeFileName = renameRouteFileName,
                onRouteFileNameChange = { renameRouteFileName = it },
                onDismiss = {
                    pendingRecordingRename = null
                    renameRouteFileName = ""
                },
                onConfirm = {
                    val regionId = resolveCurrentRecordingRegionId()
                    val requestedFileName = renameRouteFileName.trim()
                    if (regionId != null && requestedFileName.isNotEmpty()) {
                        coroutineScope.launch {
                            val renamedRecording = withContext(Dispatchers.IO) {
                                routeGpxRepository.renameSavedRecording(
                                    recording = savedRecording,
                                    requestedName = requestedFileName,
                                )
                            }
                            if (displayedSavedRoute?.recordingId == savedRecording.id) {
                                displayedSavedRoute = displayedSavedRoute?.copy(
                                    recordingId = renamedRecording.id,
                                    regionId = renamedRecording.regionMetadata.regionId,
                                    name = renamedRecording.name,
                                )
                            }
                            refreshSavedRecordings(regionId)
                            pendingRecordingRename = null
                            renameRouteFileName = ""
                        }
                    }
                },
            )
        }
        if (showSaveRouteDialog) {
            RecordingSaveDialog(
                routeFileName = routeFileName,
                onRouteFileNameChange = { routeFileName = it },
                onDismiss = { showSaveRouteDialog = false },
                onConfirm = {
                    val requestedFileName = routeFileName.trim()
                    val currentSnapshot = routeRecordingSession.currentState()
                    if (!canConfirmSaveRecordedRoute(currentSnapshot, requestedFileName)) {
                        Toast.makeText(
                            thisContext,
                            thisContext.getString(R.string.route_recording_pause_before_saving),
                            Toast.LENGTH_SHORT,
                        ).show()
                    } else {
                        coroutineScope.launch {
                            val sanitizedFileName =
                                routeGpxRepository.sanitizeRouteFileName(requestedFileName)
                            val saveResult = runCatching {
                                withContext(Dispatchers.IO) {
                                    routeGpxRepository.saveRoute(
                                        route = routeRecordingSession.snapshotRoute(
                                            name = stripOptionalFileExtension(
                                                sanitizedFileName,
                                                ".gpx",
                                            ),
                                            exportedAtEpochMillis = System.currentTimeMillis(),
                                            nowElapsedRealtimeMillis = SystemClock.elapsedRealtime(),
                                        ),
                                        requestedFileName = requestedFileName,
                                    )
                                }
                            }
                            saveResult.onSuccess { savedFile ->
                                refreshSavedRecordings(resolveCurrentRecordingRegionId())
                                Toast.makeText(
                                    thisContext,
                                    thisContext.getString(
                                        R.string.route_recording_save_success,
                                        savedFile.name,
                                    ),
                                    Toast.LENGTH_SHORT,
                                ).show()
                                applyRouteRecordingExit(RouteRecordingExitTrigger.SAVE_SUCCESS)
                            }.onFailure { error ->
                                Log.e(MAP_SCREEN_TAG, "Failed to export GPX.", error)
                                Toast.makeText(
                                    thisContext,
                                    thisContext.getString(R.string.route_recording_save_failed),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    }
                },
            )
        }
        if (showRecordingCancelDialog) {
            RecordingCancelDialog(
                onDismiss = { showRecordingCancelDialog = false },
                onConfirm = { discardRecordedRoute() },
            )
        }
        val exportDialogContextValue = exportDialogContext
        if (exportDialogContextValue != null) {
            val canExportSelectedDrawingAsGpx =
                exportDialogContextValue.selectedDrawingSupportsGpx &&
                        exportScope == ExportScope.SelectedDrawing
            CanvasExportDialog(
                exportScope = exportScope,
                availableScopes = exportDialogContextValue.availableScopes,
                hasSelectedDrawing = exportDialogContextValue.hasSelectedDrawing,
                showFormatOptions = canExportSelectedDrawingAsGpx,
                hasActiveStroke = exportDialogContextValue.hasActiveStroke,
                exportFormat = exportFormat,
                exportFileName = exportFileName,
                onExportScopeChange = { nextScope ->
                    if (nextScope in exportDialogContextValue.availableScopes) {
                        exportScope = nextScope
                        if (nextScope != ExportScope.SelectedDrawing) {
                            exportFormat = DrawingExportFormat.GeoJson
                        }
                        exportFileName = stripDrawingExportFileExtension(
                            buildDrawingExportFileName(
                                regionId = exportDialogContextValue.metadata.regionId,
                                canvasName = exportDialogContextValue.metadata.canvasName,
                                selectedDrawingId = exportDialogContextValue.selectedDrawingId,
                                scope = nextScope,
                                format = exportFormat,
                            )
                        )
                    }
                },
                onExportFormatChange = { nextFormat ->
                    exportFormat = nextFormat
                },
                onExportFileNameChange = { exportFileName = stripDrawingExportFileExtension(it) },
                onDismiss = { exportDialogContext = null },
                onConfirm = {
                    val requestFileName = exportFileName.trim()
                    if (requestFileName.isNotEmpty()) {
                        val resolvedFileName = normalizeDrawingExportFileName(
                            fileName = requestFileName,
                            format = exportFormat,
                        )
                        pendingExportRequest = PendingDrawingExportRequest(
                            drawings = exportDialogContextValue.drawings,
                            metadata = exportDialogContextValue.metadata.copy(
                                exportedAt = java.time.OffsetDateTime.now().toString(),
                            ),
                            format = exportFormat,
                            scope = exportScope,
                            selectedDrawingId = exportDialogContextValue.selectedDrawingId,
                            fileName = resolvedFileName,
                        )
                        exportDialogContext = null
                        when (exportFormat) {
                            DrawingExportFormat.GeoJson -> exportGeoJsonDocumentLauncher.launch(
                                resolvedFileName
                            )

                            DrawingExportFormat.Gpx -> exportDrawingGpxDocumentLauncher.launch(
                                resolvedFileName
                            )
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun CenterMapTargetIndicator() {
    Box(
        modifier = Modifier
            .fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val crossColor = Color.Black.copy(alpha = 0.88f)
        val armLength = 18.dp
        val armThickness = 2.dp

        CenterCrossArm(
            modifier = Modifier
                .size(width = armLength, height = armThickness)
                .background(crossColor)
        )
        CenterCrossArm(
            modifier = Modifier
                .size(width = armThickness, height = armLength)
                .background(crossColor)
        )
    }
}

@Composable
private fun CenterCrossArm(modifier: Modifier) {
    Box(modifier = modifier)
}

fun parseStyleJson(
    style: Style
): Pair<Map<String, TileSource>, Map<String, LayerGroup>> {
    val styleJson = style.json
    val parsedSources = mutableMapOf<String, TileSource>()
    val parsedGroups = mutableMapOf<String, LayerGroup>()
    val parsedGroupsTmp = mutableMapOf<String, List<String>>()

    fun String.toHumanReadable() = this.replace(Regex("[_-]"), " ").split(" ")
        .joinToString(" ") { it.replaceFirstChar(Char::uppercase) }

    try {
        val rootObject = JSONObject(styleJson)

        val jsonSources = rootObject.getJSONObject("sources")
        for (key in jsonSources.keys()) {
            val source = jsonSources.getJSONObject(key)
            val isRaster = source.getString("type") == "raster"
            parsedSources[key] = TileSource(
                id = key,
                label = key.toHumanReadable(),
                isRaster = isRaster,
                layers = mutableListOf(),
                legend = parseSourceLegend(source),
            )
            val a = parsedSources[key]!!.legend
        }

        if (!rootObject.has("layer-groups")) {
            return Pair(parsedSources, parsedGroups)
        }
        val jsonLayerGroups = rootObject.getJSONObject("layer-groups")
        for (key in jsonLayerGroups.keys()) {
            val group = jsonLayerGroups.getJSONObject(key)
            val label = group.getString("label")
            val jsonLayers = group.getJSONArray("layers")
            parsedGroupsTmp[key] = buildList {
                for (i in 0 until jsonLayers.length()) {
                    add(jsonLayers.getString(i))
                }
            }
            parsedGroups[key] = LayerGroup(key, label, false, mutableListOf())
        }

        // parse layers
        val jsonLayers = rootObject.getJSONArray("layers")
        for (i in 0 until jsonLayers.length()) {
            val layer = jsonLayers.getJSONObject(i)

            val sourceName = layer.optString("source")
            if (sourceName.isEmpty()) {
                continue
            }
            val layerSource = parsedSources[sourceName]!!

            val id = layer.getString("id")
            val layerGroupTmp = parsedGroupsTmp.filter { it.value.contains(id) }
            if (layerGroupTmp.isEmpty()) {
                continue
            }
            val layerGroup = parsedGroups[layerGroupTmp.keys.first()]!!

            val layout = layer.optJSONObject("layout")
            val visibility = layout?.optString("visibility", "visible") ?: "visible"
            val isVisible = visibility == "visible"
            layerGroup.visible = isVisible // apply every time cause can't hurt...

            var opacity = 0.6f // Default opacity
            val paint = layer.optJSONObject("paint")
            val rasterOpacityJson = paint?.opt("raster-opacity")

            if (rasterOpacityJson is Number) {
                opacity = rasterOpacityJson.toFloat()
            } else if (rasterOpacityJson is JSONObject) {
                rasterOpacityJson.optJSONArray("stops")?.let { stops ->
                    if (stops.length() > 0) {
                        val lastStop = stops.optJSONArray(stops.length() - 1)
                        lastStop?.let {
                            if (it.length() == 2) {
                                // The opacity is the second value in the stop array
                                opacity = it.optDouble(
                                    1, opacity.toDouble()
                                ).toFloat()
                            }
                        }
                    }
                }
            }
            layerGroup.opacity = opacity // apply every time cause can't hurt...

            if (layerSource.isRaster && layerSource.layers.isNotEmpty()) {
                throw Exception("more than one layer for a raster source")
            } else if (layerSource.isRaster) {
                layerGroup.isRaster = true
            }

            layerSource.layers.add(
                LayerProps(
                    id
                )
            )
            layerGroup.layers.add(
                LayerProps(
                    id
                )
            )
        }
    } catch (e: JSONException) {
        Log.e("MapScreen", "Error parsing server style JSON", e)
    }
    val tileSources = parsedSources.filter { it.value.layers.isNotEmpty() }
    val layerGroups = parsedGroups.filter { it.value.layers.isNotEmpty() }
    return Pair(tileSources, layerGroups)
}

fun resolveDefaultSelectedSourcesForOfflineDownload(
    tileSources: Map<String, TileSource>,
    layerGroups: Map<String, LayerGroup>,
): Set<String> {
    if (tileSources.isEmpty() || layerGroups.isEmpty()) return emptySet()

    val sourceByLayerId = buildMap {
        tileSources.forEach { (sourceId, source) ->
            source.layers.forEach { layer -> put(layer.id, sourceId) }
        }
    }
    val visibleGroups = layerGroups.values.filter { it.visible }
    if (visibleGroups.isEmpty()) return emptySet()

    val selectedSources = mutableSetOf<String>()
    visibleGroups.forEach { group ->
        group.layers.forEach { layer ->
            sourceByLayerId[layer.id]?.let(selectedSources::add)
        }
    }

    if (selectedSources.isNotEmpty()) return selectedSources

    val normalizedSources = tileSources.mapValues { (_, source) ->
        normalizeSelectionTokens(source.id, source.label)
    }
    visibleGroups.forEach { group ->
        val groupTokens = normalizeSelectionTokens(group.id, group.label)
        normalizedSources.forEach { (sourceId, sourceTokens) ->
            val hasMatch = groupTokens.any { token ->
                sourceTokens.any { sourceToken ->
                    token == sourceToken ||
                            token.contains(sourceToken) ||
                            sourceToken.contains(token)
                }
            }
            if (hasMatch) selectedSources.add(sourceId)
        }
    }

    return selectedSources
}

private fun normalizeSelectionTokens(vararg values: String): Set<String> = values
    .flatMap { value ->
        value.lowercase()
            .replace(Regex("[^a-z0-9]+"), " ")
            .split(" ")
            .filter { it.length > 2 }
    }
    .toSet()

data class LayerGroupItem(
    val source: LayerGroup, val content: @Composable () -> Unit
)

@Composable
fun VisibleLegendOverlay(visibleSourceLegends: List<TileSource>) {
    val colorScaleLegend = selectFirstVisibleColorScaleLegend(visibleSourceLegends) ?: return

    Box(modifier = Modifier.fillMaxSize()) {
        ColorScaleLegendOverlay(
            legend = colorScaleLegend,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 16.dp, top = 16.dp),
        )
    }
}

@Composable
private fun ColorScaleLegendOverlay(
    legend: ColorScaleLegend,
    modifier: Modifier = Modifier,
) {
    ColorScaleLegendColumn(
        items = legend.items,
        modifier = modifier,
    )
}

@Composable
private fun ColorScaleLegendColumn(
    items: List<ColorScaleLegendItem>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(6.dp)),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        items.forEach { item ->
            ColorScaleLegendSwatch(item = item)
        }
    }
}

@Composable
private fun ColorScaleLegendSwatch(item: ColorScaleLegendItem, modifier: Modifier = Modifier) {
    val fallbackColor = MaterialTheme.colorScheme.surfaceVariant
    val backgroundColor = remember(item.color, fallbackColor) {
        parseLegendColor(item.color) ?: fallbackColor
    }
    val contentColor = remember(backgroundColor) {
        legendTextColor(backgroundColor)
    }

    Box(
        modifier = modifier
            .size(30.dp)
            .background(color = backgroundColor),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = item.label,
            color = contentColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            lineHeight = 11.sp,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayerSelection(
    items: List<LayerGroupItem>,
    sheetState: SheetState,
    onDismiss: () -> Unit = {},
    baseMaps: List<MapStyle>,
    selectedBaseMap: MapStyle?,
    baseMapSelectionEnabled: Boolean,
    onBaseMapSelected: (MapStyle) -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Text("Base Maps", style = MaterialTheme.typography.titleMedium)
            }
            items(baseMaps) { mapStyle ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = baseMapSelectionEnabled) {
                            onBaseMapSelected(mapStyle)
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = (mapStyle.id == selectedBaseMap?.id),
                        onClick = if (baseMapSelectionEnabled) {
                            { onBaseMapSelected(mapStyle) }
                        } else {
                            null
                        })
                    Text(text = mapStyle.label, modifier = Modifier.padding(start = 8.dp))
                }
            }
            item {
                Text("Layers", style = MaterialTheme.typography.titleMedium)
            }
            itemsIndexed(items) { _, item ->
                item.content()
            }
        }
    }
}

@Composable
fun MapActionDock(
    dockOnLeft: Boolean,
    expanded: Boolean,
    canDraw: Boolean,
    canRecord: Boolean,
    canDownloadRegion: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onMainMenuClick: () -> Unit,
    onCanvasPickerClick: () -> Unit,
    onRecordingsClick: () -> Unit,
    onDrawClick: () -> Unit,
    onRecordClick: () -> Unit,
    onDownloadRegionClick: () -> Unit,
    utilityButtons: @Composable ColumnScope.() -> Unit,
) {
    Column(
        horizontalAlignment = if (dockOnLeft) Alignment.Start else Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (expanded) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                ),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Menus",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    DockActionButton(
                        icon = R.drawable.iconsearchlist,
                        label = "Main menu",
                        onClick = {
                            onMainMenuClick()
                            onExpandedChange(false)
                        },
                    )
                    DockActionButton(
                        icon = R.drawable.iconcanvasfolder,
                        label = "Canvases",
                        enabled = canDraw,
                        onClick = {
                            onCanvasPickerClick()
                            onExpandedChange(false)
                        },
                    )
                    DockActionButton(
                        icon = R.drawable.iconrecord,
                        label = stringResource(R.string.route_recordings_dock_label),
                        enabled = canRecord,
                        onClick = {
                            if (canRecord) {
                                onRecordingsClick()
                            }
                            onExpandedChange(false)
                        },
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tools",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    DockActionButton(
                        icon = R.drawable.iconrecord,
                        label = stringResource(R.string.route_recording_dock_label),
                        enabled = canRecord,
                        onClick = {
                            if (canRecord) {
                                onRecordClick()
                            }
                            onExpandedChange(false)
                        },
                    )
                    DockActionButton(
                        iconVector = Icons.Default.Edit,
                        label = "Draw",
                        enabled = canDraw,
                        onClick = {
                            if (canDraw) {
                                onDrawClick()
                            }
                            onExpandedChange(false)
                        },
                    )
                    DockActionButton(
                        icon = R.drawable.icondownload,
                        label = "Download region",
                        enabled = canDownloadRegion,
                        onClick = {
                            onDownloadRegionClick()
                            onExpandedChange(false)
                        },
                    )
                }
            }
        }

        if (!expanded) {
            Column(
                horizontalAlignment = if (dockOnLeft) Alignment.Start else Alignment.End,
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                utilityButtons()
            }
        }

        FloatingActionButton(
            onClick = { onExpandedChange(!expanded) },
            containerColor = MaterialTheme.colorScheme.secondary,
            contentColor = Color.White,
        ) {
            Icon(
                imageVector = if (expanded) Icons.Default.Close else Icons.Default.Menu,
                contentDescription = if (expanded) "Close action dock" else "Open action dock",
            )
        }
    }
}

@Composable
private fun DockActionButton(
    label: String,
    icon: Int? = null,
    iconVector: androidx.compose.ui.graphics.vector.ImageVector? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    FloatingActionButton(
        onClick = { if (enabled) onClick() },
        modifier = Modifier.size(width = 180.dp, height = 44.dp),
        containerColor = MaterialTheme.colorScheme.secondary,
        contentColor = if (enabled) Color.White else Color.LightGray,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (iconVector != null) {
                Icon(
                    imageVector = iconVector,
                    contentDescription = label,
                    modifier = Modifier.requiredSize(18.dp),
                )
            } else if (icon != null) {
                Icon(
                    painter = painterResource(id = icon),
                    contentDescription = label,
                    modifier = Modifier.requiredSize(18.dp),
                )
            }
            Text(text = label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
fun OverlayVisibilityButton(
    isVisible: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SmallFloatingActionButton(
        onClick = { if (enabled) onClick() },
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.secondary,
        contentColor = if (enabled && isVisible) Color.White else Color.LightGray,
    ) {
        Icon(
            imageVector = if (isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
            contentDescription = if (isVisible) "Hide map overlays" else "Show map overlays",
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
fun UserLocationButton(
    cameraModeCustom: CameraModeCustom, onClick: () -> Unit, modifier: Modifier = Modifier
) {
    val image =
        if (cameraModeCustom == CameraModeCustom.TRACKING_COMPASS) painterResource(id = R.drawable.iconlocationlocked) else painterResource(
            id = R.drawable.iconlocation
        )
    SmallFloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        containerColor =
            if (cameraModeCustom == CameraModeCustom.NONE) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.primary
            },
        contentColor = if (cameraModeCustom == CameraModeCustom.NONE) Color.LightGray else Color.White,
    ) {
        Icon(
            painter = image,
            contentDescription = "Center on user location",
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
fun LayerSelectButton(
    onClick: () -> Unit, modifier: Modifier = Modifier
) {
    SmallFloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.secondary,
        contentColor = Color.White,
    ) {
        Icon(
            painter = painterResource(id = R.drawable.iconlayers),
            contentDescription = "Center on user location",
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
fun RegionSelectionFAB(
    activityState: MutableState<MapActivityState>,
    regionSelection: MutableState<RememberRegionSelection>
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FloatingActionButton(
                onClick = {
                    regionSelection.value.pendingAccept.value = true
                },
                containerColor = Color.Green,
                contentColor = Color.Black,
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Accept region selection"
                )
            }
            FloatingActionButton(
                onClick = {
                    activityState.value = MapActivityState.DEFAULT
                    regionSelection.value.clear()
                },
                containerColor = Color.Red,
                contentColor = Color.Black,
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Cancel region selection"
                )
            }
        }
    }
}

@Composable
fun DownloadRegionSelector(
    region: MutableState<RememberRegionSelection>,
    startZoom: Int,
    selectionColor: String,
    tilesets: Map<String, TileSource>,
    layerGroups: Map<String, LayerGroup>,
    onSave: (List<TileSource>) -> Unit,
    onDismiss: () -> Unit
) {
    region.value.vertices.value.forEachIndexed { index, vertex ->
        Circle(
            center = vertex,
            radius = 10.0F,
            color = selectionColor,
            zIndex = 1,
            isDraggable = true,
            onCenterDragged = { newCenter ->
                region.value.vertices.value =
                    region.value.vertices.value.toMutableList().apply { this[index] = newCenter }
            })
    }
    Polygon(
        vertices = region.value.vertices.value,
        azimuth = 1.9f,
        isDraggable = true,
        draggerImageId = R.drawable.icondrag_bitmap,
        fillColor = selectionColor,
        borderColor = selectionColor,
        opacity = 0.2f,
        onCenterChanged = { newCenter -> region.value.center.value = newCenter },
        onVerticesChanged = { newVertices -> region.value.vertices.value = newVertices },
        onAzimuthChanged = { newAzimuth ->
            val azimuthDelta = newAzimuth - region.value.azimuth.floatValue
            region.value.vertices.value =
                rotatePolygon(region.value.vertices.value, region.value.center.value, azimuthDelta)
            region.value.azimuth.floatValue = newAzimuth
        })
    if (region.value.pendingAccept.value) {
        SaveDialog(
            region.value,
            startZoom,
            tilesets,
            layerGroups,
            onSave = { name, minZoom, maxZoom, selectedTilesets ->
                region.value.userLabel = name
                region.value.minZoom.value = minZoom
                region.value.maxZoom.value = maxZoom
                onSave(selectedTilesets)
            },
            onDismiss = {
                region.value.clear()
                onDismiss()
            },
        )
    }
}

@Composable
fun SaveDialog(
    region: RememberRegionSelection,
    startZoom: Int,
    tileSets: Map<String, TileSource>,
    layerGroups: Map<String, LayerGroup>,
    onSave: (String, Double, Double, List<TileSource>) -> Unit,
    onBack: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var zoom by remember { mutableStateOf(startZoom.toFloat()..16f) }

    val defaultSelectedSourceIds = remember(tileSets, layerGroups) {
        resolveDefaultSelectedSourcesForOfflineDownload(tileSets, layerGroups)
    }

    var tilesetsSelected by remember {
        mutableStateOf(
            tileSets.map { tileset ->
                TilesetEnabled(
                    tileSource = tileset.value,
                    enabled = defaultSelectedSourceIds.contains(tileset.key),
                )
            })
    }

    var tileCount by remember {
        mutableIntStateOf(
            calculateTileCount(
                verticesToBounds(region.vertices.value),
                zoom.start.toInt(),
                zoom.endInclusive.toInt(),
                tilesetsSelected
            )
        )
    }

    Dialog(onDismissRequest = { onDismiss() }) {
        // Draw a rectangle shape with rounded corners inside the dialog
        Card(
            modifier = Modifier.padding(8.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.Start,
            ) {
                var isExpanded by remember { mutableStateOf(false) }
                TextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Region Name") },
                    modifier = Modifier.padding(4.dp),
                    singleLine = true
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { isExpanded = !isExpanded }) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Expand/Collapse",
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Text("Layers")
                }
                if (isExpanded) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 32.dp),
//                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(tilesetsSelected) { tileset ->
                            var enabled by remember { mutableStateOf(tileset.enabled) }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Start,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(tileset.tileSource.label)
                                Spacer(Modifier.weight(1f))
                                Checkbox(
                                    checked = enabled, onCheckedChange = {
                                        tileset.enabled = it
                                        enabled = it
                                        tileCount = calculateTileCount(
                                            verticesToBounds(region.vertices.value),
                                            zoom.start.toInt(),
                                            zoom.endInclusive.toInt(),
                                            tilesetsSelected
                                        )
                                    })
                            }
                        }
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                ) {
                    Text("Zoom:")
                    RangeSlider(
                        value = zoom, onValueChange = { range ->
                            zoom = range
                        }, onValueChangeFinished = {
                            tileCount = calculateTileCount(
                                verticesToBounds(region.vertices.value),
                                zoom.start.toInt(),
                                zoom.endInclusive.toInt(),
                                tilesetsSelected
                            )
                        }, valueRange = 0f..16f, steps = 16
                    )
                }
                Text("Tile count: ~$tileCount")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = { onBack(); onDismiss() },
                        modifier = Modifier.padding(end = 16.dp),
                    ) {
                        Text("Dismiss")
                    }
                    TextButton(
                        onClick = {
                            val finalTilesets =
                                tilesetsSelected.filter { it.enabled }.map { it.tileSource }
                            onSave(
                                name,
                                zoom.start.toDouble(),
                                zoom.endInclusive.toDouble(),
                                finalTilesets
                            ); onDismiss()
                        },
                    ) {
                        Text("Confirm")
                    }
                }
            }
        }
    }
}

enum class Destination(
    val route: String, val label: String, val icon: Int, val contentDescription: String
) {
    MAIN_MENU(
        "main_menu", "Menu", R.drawable.iconsearchlist, "Main menu"
    ),
    MAP("map", "Map", R.drawable.iconmap, "Map"),
}

private fun estimateFirstTileZoomForBounds(
    map: MapLibreMap?,
    bounds: LatLngBounds,
    paddingPx: Int = 64,
): Double {
    val activeMap = map ?: return 1.0
    val previousCamera = activeMap.cameraPosition
    return try {
        activeMap.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, paddingPx))
        activeMap.cameraPosition.zoom
    } catch (e: Exception) {
        Log.w(MAP_SCREEN_TAG, "Failed to estimate default zoom from bounds", e)
        1.0
    } finally {
        try {
            activeMap.moveCamera(CameraUpdateFactory.newCameraPosition(previousCamera))
        } catch (restoreError: Exception) {
            Log.w(
                MAP_SCREEN_TAG,
                "Failed to restore camera after estimating bounds zoom",
                restoreError
            )
        }
    }
}

fun setMapToRegion(
    mapView: MapView,
    bounds: LatLngBounds,
    cameraPosition: MutableState<CameraPosition>,
) {
    mapView.getMapAsync { map ->
        map.setLatLngBoundsForCameraTarget(bounds)
        map.setMinZoomPreference(1.0)
        map.moveCamera(
            CameraUpdateFactory.newLatLngBounds(
                bounds, 64 // Padding in pixels
            )
        )
        map.setMinZoomPreference(map.cameraPosition.zoom)
        cameraPosition.value = CameraPosition(
            target = map.cameraPosition.target,
            zoom = map.cameraPosition.zoom,
            tilt = map.cameraPosition.tilt,
            bearing = map.cameraPosition.bearing,
            motionType = CameraMotionType.INSTANT,
            animationDurationMs = 0,
        )
    }
}

fun centerMapOnRecordedRoute(
    mapView: MapView,
    routePoints: List<RecordedTrackPoint>,
    cameraPosition: MutableState<CameraPosition>,
    paddingPx: Int = 64,
) {
    val mapPoints = routePoints.map { point -> LatLng(point.latitude, point.longitude) }
    val firstPoint = mapPoints.firstOrNull() ?: return
    val bounds = mapPoints.takeIf { it.size >= 2 }?.let(::verticesToBounds)
    val shouldFitBounds = bounds != null &&
            (bounds.latitudeNorth != bounds.latitudeSouth || bounds.longitudeEast != bounds.longitudeWest)
    Log.d(
        MAP_SCREEN_TAG,
        "centerMapOnRecordedRoute start pointCount=${routePoints.size} shouldFitBounds=$shouldFitBounds firstPoint=${firstPoint.latitude},${firstPoint.longitude}"
    )
    if (bounds != null) {
        Log.d(
            MAP_SCREEN_TAG,
            "centerMapOnRecordedRoute bounds north=${bounds.latitudeNorth} east=${bounds.longitudeEast} south=${bounds.latitudeSouth} west=${bounds.longitudeWest}"
        )
    }

    mapView.getMapAsync { map ->
        try {
            if (shouldFitBounds) {
                Log.d(
                    MAP_SCREEN_TAG,
                    "centerMapOnRecordedRoute fitting bounds with paddingPx=$paddingPx"
                )
                map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds!!, paddingPx))
            } else {
                Log.d(MAP_SCREEN_TAG, "centerMapOnRecordedRoute centering on first point")
                map.moveCamera(CameraUpdateFactory.newLatLng(firstPoint))
            }
            Log.d(
                MAP_SCREEN_TAG,
                "centerMapOnRecordedRoute camera moved target=${map.cameraPosition.target} zoom=${map.cameraPosition.zoom}"
            )
        } catch (error: Exception) {
            Log.e(MAP_SCREEN_TAG, "centerMapOnRecordedRoute failed to move camera", error)
        }
        cameraPosition.value = CameraPosition(
            target = map.cameraPosition.target,
            zoom = map.cameraPosition.zoom,
            tilt = map.cameraPosition.tilt,
            bearing = map.cameraPosition.bearing,
            motionType = CameraMotionType.INSTANT,
            animationDurationMs = 0,
        )
        Log.d(
            MAP_SCREEN_TAG,
            "centerMapOnRecordedRoute state synced target=${cameraPosition.value.target} zoom=${cameraPosition.value.zoom}"
        )
    }
}

fun SavedMapCamera.toRamaniCameraPosition(): CameraPosition = CameraPosition(
    target = LatLng(latitude, longitude),
    zoom = zoom,
    tilt = tilt,
    bearing = bearing,
    motionType = CameraMotionType.INSTANT,
    animationDurationMs = 0,
)

fun restoreSavedCamera(
    mapView: MapView,
    savedCamera: SavedMapCamera,
    cameraPosition: MutableState<CameraPosition>,
) {
    val restoredCameraPosition = savedCamera.toRamaniCameraPosition()
    cameraPosition.value = restoredCameraPosition
    mapView.getMapAsync { map ->
        map.moveCamera(
            CameraUpdateFactory.newCameraPosition(
                org.maplibre.android.camera.CameraPosition.Builder()
                    .target(LatLng(savedCamera.latitude, savedCamera.longitude))
                    .zoom(savedCamera.zoom)
                    .bearing(savedCamera.bearing)
                    .tilt(savedCamera.tilt)
                    .build()
            )
        )
    }
}

fun setNextCameraMode(
    cameraModeCustom: MutableState<CameraModeCustom>,
    cameraMode: MutableIntState,
    cameraPosition: MutableState<CameraPosition>,
    userLocation: Location
) {
    when (cameraModeCustom.value) {
        CameraModeCustom.NONE -> {
            cameraModeCustom.value = CameraModeCustom.TRACKING
            val newCam = CameraPosition(cameraPosition.value)
            newCam.target = LatLng(userLocation.latitude, userLocation.longitude)
            cameraPosition.value = newCam
        }

        CameraModeCustom.TRACKING -> {
            cameraModeCustom.value = CameraModeCustom.TRACKING_COMPASS
            cameraMode.intValue = CameraMode.TRACKING_COMPASS
        }

        else -> {
            cameraModeCustom.value = CameraModeCustom.NONE
            cameraMode.intValue = CameraMode.NONE
            val newCam = CameraPosition(cameraPosition.value)
            newCam.bearing = 0.0
            newCam.target = LatLng(userLocation.latitude, userLocation.longitude)
            cameraPosition.value = newCam
        }
    }
}

@Composable
private fun BearingBox(
    compassBearing: Double,
    cameraPosition: CameraPosition,
    userLocation: Location,
    locationEnabled: Boolean,
    currentCanvasName: String?,
    expanded: Boolean,
    onExpandedChange: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val clipboardManager = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    }
    val mapLine = formatMapLine(cameraPosition)
    val locationLine = formatLocationLine(locationEnabled, userLocation)

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.92f),
        ),
    ) {
        Column(
            modifier = Modifier
                .width(IntrinsicSize.Max)
                .widthIn(min = 150.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onExpandedChange),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = formatBearingLine(compassBearing),
                    color = Color.White,
                    fontSize = 12.sp,
                )
                Icon(
                    imageVector = if (expanded) {
                        Icons.Filled.KeyboardArrowUp
                    } else {
                        Icons.Filled.KeyboardArrowDown
                    },
                    contentDescription = if (expanded) "Collapse bearing box" else "Expand bearing box",
                    tint = Color.White,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(16.dp),
                )
            }
            currentCanvasName?.let { canvasName ->
                Text(
                    text = canvasName,
                    color = Color.White,
                    fontSize = 12.sp,
                )
            }
            if (expanded) {
                Text(
                    text = mapLine.annotatedText,
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier.clickable(enabled = mapLine.copyText != null) {
                        mapLine.copyText?.let { copyText ->
                            clipboardManager.setPrimaryClip(
                                ClipData.newPlainText("map_coordinates", copyText)
                            )
                            Toast.makeText(context, "Copied map coordinates", Toast.LENGTH_SHORT)
                                .show()
                        }
                    },
                )
                Text(
                    text = locationLine.annotatedText,
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier.clickable(enabled = locationLine.copyText != null) {
                        locationLine.copyText?.let { copyText ->
                            clipboardManager.setPrimaryClip(
                                ClipData.newPlainText("location_coordinates", copyText)
                            )
                            Toast.makeText(
                                context,
                                "Copied location coordinates",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun RouteRecordingStatusIndicator(
    isPaused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
    ) {
        Box(
            modifier = Modifier.padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(id = R.drawable.iconrecord),
                contentDescription = if (isPaused) "Recording paused" else "Recording in progress",
                tint = if (isPaused) Color.Gray else Color.Red,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

private fun bearingToCardinal(bearing: Double): String {
    val normalizedBearing = ((bearing % 360.0) + 360.0) % 360.0
    val cardinalDirections = listOf(
        "N", "NNE", "NE", "ENE",
        "E", "ESE", "SE", "SSE",
        "S", "SSW", "SW", "WSW",
        "W", "WNW", "NW", "NNW"
    )
    val index = ((normalizedBearing + 11.25) / 22.5).toInt() % cardinalDirections.size
    return cardinalDirections[index]
}

private fun formatBearingLine(bearing: Double): String {
    return "${bearingToCardinal(bearing)} | %.1f°".format(bearing)
}

private data class BearingBoxLine(
    val annotatedText: AnnotatedString,
    val copyText: String? = null,
)

private fun formatMapLine(cameraPosition: CameraPosition): BearingBoxLine {
    val target = cameraPosition.target
    val zoom = cameraPosition.zoom
    val mapValue = if (target == null || zoom == null) {
        BearingBoxLine(annotatedText = AnnotatedString("map: --"))
    } else {
        val copyText = "%.5f, %.5f".format(
            target.latitude,
            target.longitude,
        )
        BearingBoxLine(
            annotatedText = buildAnnotatedString {
                append("map: ")
                withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) {
                    append(copyText)
                }
                append(" (z:%.2f)".format(zoom))
            },
            copyText = copyText,
        )
    }
    return mapValue
}

private fun formatLocationLine(locationEnabled: Boolean, userLocation: Location): BearingBoxLine {
    if (!locationEnabled || userLocation.provider == null) {
        return BearingBoxLine(annotatedText = AnnotatedString("loc: --"))
    }

    val altitude = if (userLocation.hasAltitude()) {
        "%.1f".format(userLocation.altitude)
    } else {
        "--"
    }
    val copyText = "%.5f, %.5f".format(
        userLocation.latitude,
        userLocation.longitude,
    )

    return BearingBoxLine(
        annotatedText = buildAnnotatedString {
            append("loc: ")
            withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) {
                append(copyText)
            }
            append(", $altitude")
        },
        copyText = copyText,
    )
}

@Composable
private fun rememberCompassBearing(): MutableState<Double> {
    val context = LocalContext.current
    val compassBearing = remember { mutableStateOf(0.0) }

    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (sensorManager == null || rotationSensor == null) {
            onDispose { }
        } else {
            val rotationMatrix = FloatArray(9)
            val orientationAngles = FloatArray(3)
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent?) {
                    val values = event?.values ?: return
                    SensorManager.getRotationMatrixFromVector(rotationMatrix, values)
                    SensorManager.getOrientation(rotationMatrix, orientationAngles)
                    val azimuthDeg = Math.toDegrees(orientationAngles[0].toDouble())
                    val normalized = (azimuthDeg + 360.0) % 360.0
                    compassBearing.value = normalized
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }

            sensorManager.registerListener(
                listener,
                rotationSensor,
                SensorManager.SENSOR_DELAY_UI
            )

            onDispose {
                sensorManager.unregisterListener(listener)
            }
        }
    }

    return compassBearing
}

fun applyLayerSettings(
    settings: Map<String, LayerGroup>, mapView: MapView
) {
    mapView.getMapAsync { map ->
        map.getStyle { style ->
            for (it in settings) {
                val layerGroup = it.value
                for (layer in layerGroup.layers) {
                    val currLayer = style.getLayer(layer.id)
                    var visible = "visible"
                    if (!layerGroup.visible) {
                        visible = "none"
                    }
                    currLayer!!.setProperties(
                        PropertyFactory.rasterOpacity(layerGroup.opacity),
                        PropertyFactory.visibility(visible)
                    )
                }
            }
        }
    }
}

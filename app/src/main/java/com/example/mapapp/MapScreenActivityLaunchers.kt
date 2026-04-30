package com.example.mapapp

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import com.example.mapapp.draw.CanvasRepository
import com.example.mapapp.draw.DocumentUriIo
import com.example.mapapp.draw.DrawingExportFormat
import com.example.mapapp.draw.DrawingGeoJsonExporter
import com.example.mapapp.draw.DrawingGeoJsonImporter
import com.example.mapapp.record.RouteGpxRepository
import com.example.mapapp.record.RouteRecordingInterruptionReason
import com.example.mapapp.record.RouteRecordingSessionState
import com.example.mapapp.utils.checkLocationPermissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class MapScreenActivityLaunchers(
    val requestRecordingNotificationPermission: () -> Unit,
    val exportGeoJsonDocument: (String) -> Unit,
    val exportDrawingGpxDocument: (String) -> Unit,
    val exportRecordingDocument: (String) -> Unit,
    val importCanvasDocument: () -> Unit,
    val importRecordingDocument: () -> Unit,
)

@Composable
internal fun rememberMapScreenActivityLaunchers(
    context: Context,
    routeRecordingSession: RouteRecordingSessionState,
    routeGpxRepository: RouteGpxRepository,
    canvasRepository: CanvasRepository,
    currentUserId: String?,
    activeCanvasRegionId: String?,
    rootNavRegion: NavRegion?,
    consumePendingExportRequest: () -> PendingDrawingExportRequest?,
    consumePendingRecordingExportRequest: () -> PendingRecordingExportRequest?,
    resolveCurrentRecordingRegionId: () -> String?,
    continuePendingRouteRecordingAction: () -> Unit,
    launchRecordingPermissionRequest: () -> Unit,
    onPendingRouteRecordingPrimaryActionCleared: () -> Unit,
    onCanvasImportSavedCanvasesLoaded: (List<com.example.mapapp.draw.SavedCanvas>) -> Unit,
    onRecordingImportSavedRecordingsLoaded: (List<com.example.mapapp.record.SavedRouteRecording>) -> Unit,
): MapScreenActivityLaunchers {
    val coroutineScope = rememberCoroutineScope()

    val recordingNotificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (!checkLocationPermissions(context)) {
                launchRecordingPermissionRequest()
            } else {
                continuePendingRouteRecordingAction()
            }
        } else {
            onPendingRouteRecordingPrimaryActionCleared()
            routeRecordingSession.pause(
                nowElapsedRealtimeMillis = SystemClock.elapsedRealtime(),
                interruptionReason = RouteRecordingInterruptionReason.NOTIFICATION_PERMISSION_REQUIRED,
                interruptionMessageRes = R.string.route_recording_interruption_notification_permission_required,
            )
            Toast.makeText(
                context,
                context.getString(R.string.route_recording_notification_permission_required_toast),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
    val exportGeoJsonDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(DrawingExportFormat.GeoJson.mimeType)
    ) { destinationUri: Uri? ->
        val request = consumePendingExportRequest()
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
                        contentResolver = context.contentResolver,
                        destinationUri = destinationUri,
                        text = geoJson,
                    )
                }
            }

            exportResult.onSuccess {
                Toast.makeText(
                    context,
                    "Exported ${request.fileName}.",
                    Toast.LENGTH_SHORT,
                ).show()
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to export GeoJSON.", error)
                Toast.makeText(
                    context,
                    "GeoJSON export failed.",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    val exportDrawingGpxDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(DrawingExportFormat.Gpx.mimeType)
    ) { destinationUri: Uri? ->
        val request = consumePendingExportRequest()
        if (destinationUri == null || request == null || request.format != DrawingExportFormat.Gpx) {
            return@rememberLauncherForActivityResult
        }

        coroutineScope.launch {
            val exportResult = runCatching {
                withContext(Dispatchers.IO) {
                    val route = com.example.mapapp.draw.DrawingGpxExporter.buildRoute(
                        drawings = request.drawings,
                        metadata = request.metadata,
                        scope = request.scope,
                        selectedDrawingId = request.selectedDrawingId,
                        routeName = com.example.mapapp.utils.stripOptionalFileExtension(
                            request.fileName,
                            ".gpx"
                        ),
                        exportedAtEpochMillis = System.currentTimeMillis(),
                    )
                    DocumentUriIo.writeTextToUri(
                        contentResolver = context.contentResolver,
                        destinationUri = destinationUri,
                        text = routeGpxRepository.serializeRoute(route),
                    )
                }
            }

            exportResult.onSuccess {
                Toast.makeText(
                    context,
                    "Exported ${request.fileName}.",
                    Toast.LENGTH_SHORT,
                ).show()
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to export drawing GPX.", error)
                Toast.makeText(
                    context,
                    "GPX export failed.",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    val exportRecordingDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/gpx+xml")
    ) { destinationUri: Uri? ->
        val request = consumePendingRecordingExportRequest()
        if (destinationUri == null || request == null) {
            return@rememberLauncherForActivityResult
        }

        coroutineScope.launch {
            val exportResult = runCatching {
                withContext(Dispatchers.IO) {
                    DocumentUriIo.copyFileToUri(
                        contentResolver = context.contentResolver,
                        sourceFile = request.recording.backingFile,
                        destinationUri = destinationUri,
                    )
                }
            }

            exportResult.onSuccess {
                Toast.makeText(
                    context,
                    "Exported ${request.fileName}.",
                    Toast.LENGTH_SHORT,
                ).show()
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to export GPX file.", error)
                Toast.makeText(
                    context,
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
                context,
                "GeoJSON import is unavailable right now.",
                Toast.LENGTH_SHORT,
            ).show()
            return@rememberLauncherForActivityResult
        }

        coroutineScope.launch {
            val importResult = runCatching {
                withContext(Dispatchers.IO) {
                    DrawingGeoJsonImporter.importFromUri(
                        contentResolver = context.contentResolver,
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
                    onCanvasImportSavedCanvasesLoaded(
                        canvasRepository.loadCanvases(userId, activeRegionIdSnapshot)
                    )
                }
                Toast.makeText(
                    context,
                    buildGeoJsonImportToast(
                        payload = payload.copy(canvasName = savedCanvas.name),
                        activeRegionId = activeRegionIdSnapshot,
                    ),
                    Toast.LENGTH_LONG,
                ).show()
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to import GeoJSON.", error)
                Toast.makeText(
                    context,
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

        coroutineScope.launch {
            val importResult = runCatching {
                withContext(Dispatchers.IO) {
                    routeGpxRepository.importRouteFromUri(
                        contentResolver = context.contentResolver,
                        sourceUri = sourceUri,
                        availableRegionsRoot = rootNavRegion,
                    )
                }
            }

            importResult.onSuccess { result ->
                if (
                    activeRegionIdSnapshot != null &&
                    result.recording.regionMetadata.regionId == activeRegionIdSnapshot
                ) {
                    onRecordingImportSavedRecordingsLoaded(
                        withContext(Dispatchers.IO) {
                            routeGpxRepository.listSavedRecordings(activeRegionIdSnapshot)
                        }
                    )
                }
                Toast.makeText(
                    context,
                    buildGpxImportToast(
                        result = result,
                        activeRegionId = activeRegionIdSnapshot,
                    ),
                    Toast.LENGTH_LONG,
                ).show()
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to import GPX.", error)
                Toast.makeText(
                    context,
                    error.gpxImportMessage(),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    return MapScreenActivityLaunchers(
        requestRecordingNotificationPermission = {
            recordingNotificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        },
        exportGeoJsonDocument = { exportGeoJsonDocumentLauncher.launch(it) },
        exportDrawingGpxDocument = { exportDrawingGpxDocumentLauncher.launch(it) },
        exportRecordingDocument = { exportRecordingDocumentLauncher.launch(it) },
        importCanvasDocument = {
            importDocumentLauncher.launch(
                arrayOf("application/geo+json", "application/json", "*/*")
            )
        },
        importRecordingDocument = {
            importRecordingDocumentLauncher.launch(
                arrayOf("application/gpx+xml", "application/xml", "text/xml", "*/*")
            )
        },
    )
}

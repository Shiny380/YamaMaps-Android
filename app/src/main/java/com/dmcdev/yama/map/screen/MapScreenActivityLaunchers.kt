package com.dmcdev.yama.map.screen

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import com.dmcdev.yama.MAP_SCREEN_TAG
import com.dmcdev.yama.PlanRegionResolver
import com.dmcdev.yama.R
import com.dmcdev.yama.draw.CanvasRepository
import com.dmcdev.yama.draw.DocumentUriIo
import com.dmcdev.yama.draw.DrawingExportFormat
import com.dmcdev.yama.draw.DrawingGeoJsonExporter
import com.dmcdev.yama.files.ExternalFileOpenKind
import com.dmcdev.yama.files.ExternalFileOpenRequest
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.record.RouteGpxRepository
import com.dmcdev.yama.record.RouteRecordingInterruptionReason
import com.dmcdev.yama.record.RouteRecordingSessionState
import com.dmcdev.yama.utils.checkLocationPermissions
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

internal val GEOJSON_IMPORT_DOCUMENT_MIME_TYPES =
    arrayOf("application/geo+json", "application/json", "*/*")
internal val GPX_IMPORT_DOCUMENT_MIME_TYPES =
    arrayOf("application/gpx+xml", "application/xml", "text/xml", "*/*")

@Composable
internal fun rememberMapScreenActivityLaunchers(
    context: Context,
    routeRecordingSession: RouteRecordingSessionState,
    routeGpxRepository: RouteGpxRepository,
    canvasRepository: CanvasRepository,
    currentUserId: String?,
    activeCanvasRegionId: String?,
    rootNavRegion: NavRegion?,
    planRegionResolver: PlanRegionResolver,
    consumePendingExportRequest: () -> PendingDrawingExportRequest?,
    consumePendingRecordingExportRequest: () -> PendingRecordingExportRequest?,
    resolveCurrentRecordingRegionId: () -> String?,
    continuePendingRouteRecordingAction: () -> Unit,
    launchRecordingPermissionRequest: () -> Unit,
    onPendingRouteRecordingPrimaryActionCleared: () -> Unit,
    onCanvasImportSavedCanvasesLoaded: (List<com.dmcdev.yama.draw.SavedCanvas>) -> Unit,
    onRecordingImportSavedRecordingsLoaded: (List<com.dmcdev.yama.record.SavedRouteRecording>) -> Unit,
    pendingExternalFileOpenRequest: ExternalFileOpenRequest? = null,
    onPendingExternalFileOpenRequestSucceeded: () -> Unit = {},
    onPendingExternalFileOpenRequestConsumed: (String) -> Unit = {},
    onExternalGeoJsonImported: (SharedGeoJsonImportResult) -> Unit = {},
    onExternalGpxImported: (SharedGpxImportResult) -> Unit = {},
): MapScreenActivityLaunchers {
    val coroutineScope = rememberCoroutineScope()

    suspend fun importGeoJsonFromUri(
        sourceUri: Uri,
        onSuccess: (SharedGeoJsonImportResult) -> Unit = {},
    ) {
        val activeRegionIdSnapshot = activeCanvasRegionId
        val importResult = runCatching {
            importGeoJsonFile(
                contentResolver = context.contentResolver,
                sourceUri = sourceUri,
                canvasRepository = canvasRepository,
                currentUserId = currentUserId,
                activeCanvasRegionId = activeCanvasRegionId,
                planRegionResolver = planRegionResolver,
            )
        }

        importResult.onSuccess { result ->
            result.refreshedSavedCanvases?.let(onCanvasImportSavedCanvasesLoaded)
            Toast.makeText(
                context,
                result.successMessage(activeRegionIdSnapshot),
                Toast.LENGTH_LONG,
            ).show()
            onSuccess(result)
        }.onFailure { error ->
            Log.e(MAP_SCREEN_TAG, "Failed to import GeoJSON.", error)
            Toast.makeText(
                context,
                error.sharedMapImportErrorMessage(ExternalFileOpenKind.GEOJSON),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    suspend fun importRecordingFromUri(
        sourceUri: Uri,
        onSuccess: (SharedGpxImportResult) -> Unit = {},
    ) {
        val activeRegionIdSnapshot = resolveCurrentRecordingRegionId()

        val importResult = runCatching {
            importGpxFile(
                contentResolver = context.contentResolver,
                sourceUri = sourceUri,
                routeGpxRepository = routeGpxRepository,
                currentUserId = currentUserId,
                rootNavRegion = rootNavRegion,
                activeRecordingRegionId = activeRegionIdSnapshot,
            )
        }

        importResult.onSuccess { result ->
            result.refreshedSavedRecordings?.let(onRecordingImportSavedRecordingsLoaded)
            Toast.makeText(
                context,
                result.successMessage(activeRegionIdSnapshot),
                Toast.LENGTH_LONG,
            ).show()
            onSuccess(result)
        }.onFailure { error ->
            Log.e(MAP_SCREEN_TAG, "Failed to import GPX.", error)
            Toast.makeText(
                context,
                error.sharedMapImportErrorMessage(ExternalFileOpenKind.GPX),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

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
                    val route = com.dmcdev.yama.draw.DrawingGpxExporter.buildRoute(
                        drawings = request.drawings,
                        metadata = request.metadata,
                        scope = request.scope,
                        selectedDrawingId = request.selectedDrawingId,
                        routeName = com.dmcdev.yama.utils.stripOptionalFileExtension(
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

        coroutineScope.launch { importGeoJsonFromUri(sourceUri) }
    }
    val importRecordingDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { sourceUri: Uri? ->
        if (sourceUri == null) {
            return@rememberLauncherForActivityResult
        }

        coroutineScope.launch { importRecordingFromUri(sourceUri) }
    }

    LaunchedEffect(pendingExternalFileOpenRequest?.requestToken) {
        val request = pendingExternalFileOpenRequest ?: return@LaunchedEffect
        when (request.kind) {
            ExternalFileOpenKind.GEOJSON -> importGeoJsonFromUri(request.uri) { result ->
                onExternalGeoJsonImported(result)
                onPendingExternalFileOpenRequestSucceeded()
            }

            ExternalFileOpenKind.GPX -> importRecordingFromUri(request.uri) { result ->
                onExternalGpxImported(result)
                onPendingExternalFileOpenRequestSucceeded()
            }
        }
        onPendingExternalFileOpenRequestConsumed(request.requestToken)
    }

    return MapScreenActivityLaunchers(
        requestRecordingNotificationPermission = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                recordingNotificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            } else if (!checkLocationPermissions(context)) {
                launchRecordingPermissionRequest()
            } else {
                continuePendingRouteRecordingAction()
            }
        },
        exportGeoJsonDocument = { exportGeoJsonDocumentLauncher.launch(it) },
        exportDrawingGpxDocument = { exportDrawingGpxDocumentLauncher.launch(it) },
        exportRecordingDocument = { exportRecordingDocumentLauncher.launch(it) },
        importCanvasDocument = {
            importDocumentLauncher.launch(GEOJSON_IMPORT_DOCUMENT_MIME_TYPES)
        },
        importRecordingDocument = {
            importRecordingDocumentLauncher.launch(GPX_IMPORT_DOCUMENT_MIME_TYPES)
        },
    )
}

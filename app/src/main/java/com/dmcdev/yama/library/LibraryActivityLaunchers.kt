package com.dmcdev.yama.library

import android.content.Context
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import com.dmcdev.yama.MAP_SCREEN_TAG
import com.dmcdev.yama.PlanRegionResolver
import com.dmcdev.yama.draw.CanvasRepository
import com.dmcdev.yama.draw.DocumentUriIo
import com.dmcdev.yama.draw.DrawingExportFormat
import com.dmcdev.yama.draw.DrawingGeoJsonExporter
import com.dmcdev.yama.map.screen.PendingDrawingExportRequest
import com.dmcdev.yama.map.screen.SharedGeoJsonImportResult
import com.dmcdev.yama.map.screen.SharedGpxImportResult
import com.dmcdev.yama.map.screen.importGeoJsonFile
import com.dmcdev.yama.map.screen.importGpxFile
import com.dmcdev.yama.map.screen.sharedMapImportErrorMessage
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.record.RouteGpxRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class LibraryPendingRecordingExportRequest(
    val fileName: String,
    val recordingRow: LibraryRecordingRow,
)

internal data class LibraryActivityLaunchers(
    val exportGeoJsonDocument: (String) -> Unit,
    val exportDrawingGpxDocument: (String) -> Unit,
    val exportRecordingDocument: (String) -> Unit,
    val importDocument: () -> Unit,
)

@Composable
internal fun rememberLibraryActivityLaunchers(
    context: Context,
    canvasRepository: CanvasRepository,
    routeGpxRepository: RouteGpxRepository,
    currentUserId: String?,
    availableRegionsRoot: NavRegion?,
    planRegionResolver: PlanRegionResolver,
    consumePendingCanvasExportRequest: () -> PendingDrawingExportRequest?,
    consumePendingRecordingExportRequest: () -> LibraryPendingRecordingExportRequest?,
    onCanvasImported: (SharedGeoJsonImportResult) -> Unit,
    onRecordingImported: (SharedGpxImportResult) -> Unit,
): LibraryActivityLaunchers {
    val coroutineScope = rememberCoroutineScope()

    suspend fun importCanvasFromUri(sourceUri: Uri) {
        val importResult = runCatching {
            importGeoJsonFile(
                contentResolver = context.contentResolver,
                sourceUri = sourceUri,
                canvasRepository = canvasRepository,
                currentUserId = currentUserId,
                activeCanvasRegionId = null,
                planRegionResolver = planRegionResolver,
            )
        }

        importResult.onSuccess { result ->
            Toast.makeText(
                context,
                result.successMessage(activeRegionId = null),
                Toast.LENGTH_LONG,
            ).show()
            onCanvasImported(result)
        }.onFailure { error ->
            Log.e(MAP_SCREEN_TAG, "Failed to import GeoJSON from library.", error)
            Toast.makeText(
                context,
                error.sharedMapImportErrorMessage(com.dmcdev.yama.files.ExternalFileOpenKind.GEOJSON),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    suspend fun importRecordingFromUri(sourceUri: Uri) {
        val importResult = runCatching {
            importGpxFile(
                contentResolver = context.contentResolver,
                sourceUri = sourceUri,
                routeGpxRepository = routeGpxRepository,
                currentUserId = currentUserId,
                rootNavRegion = availableRegionsRoot,
                activeRecordingRegionId = null,
            )
        }

        importResult.onSuccess { result ->
            Toast.makeText(
                context,
                result.successMessage(activeRegionId = null),
                Toast.LENGTH_LONG,
            ).show()
            onRecordingImported(result)
        }.onFailure { error ->
            Log.e(MAP_SCREEN_TAG, "Failed to import GPX from library.", error)
            Toast.makeText(
                context,
                error.sharedMapImportErrorMessage(com.dmcdev.yama.files.ExternalFileOpenKind.GPX),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val exportGeoJsonDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(DrawingExportFormat.GeoJson.mimeType)
    ) { destinationUri: Uri? ->
        val request = consumePendingCanvasExportRequest()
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
                Log.e(MAP_SCREEN_TAG, "Failed to export library GeoJSON.", error)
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
        val request = consumePendingCanvasExportRequest()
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
                            ".gpx",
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
                Log.e(MAP_SCREEN_TAG, "Failed to export library drawing GPX.", error)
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
                        sourceFile = request.recordingRow.recording.backingFile,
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
                Log.e(MAP_SCREEN_TAG, "Failed to export library GPX file.", error)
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
        if (sourceUri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            val displayName = withContext(Dispatchers.IO) {
                DocumentUriIo.resolveDisplayName(
                    contentResolver = context.contentResolver,
                    sourceUri = sourceUri,
                )
            }
            when (
                resolveLibraryImportRoute(
                    mimeType = context.contentResolver.getType(sourceUri),
                    displayName = displayName,
                    lastPathSegment = sourceUri.lastPathSegment,
                )?.kind
            ) {
                com.dmcdev.yama.files.ExternalFileOpenKind.GEOJSON -> {
                    importCanvasFromUri(sourceUri)
                }

                com.dmcdev.yama.files.ExternalFileOpenKind.GPX -> {
                    importRecordingFromUri(sourceUri)
                }

                null -> {
                    Toast.makeText(
                        context,
                        "Unsupported file type. Import .gpx or .geojson.",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    return LibraryActivityLaunchers(
        exportGeoJsonDocument = { exportGeoJsonDocumentLauncher.launch(it) },
        exportDrawingGpxDocument = { exportDrawingGpxDocumentLauncher.launch(it) },
        exportRecordingDocument = { exportRecordingDocumentLauncher.launch(it) },
        importDocument = {
            importDocumentLauncher.launch(LIBRARY_IMPORT_DOCUMENT_MIME_TYPES)
        },
    )
}

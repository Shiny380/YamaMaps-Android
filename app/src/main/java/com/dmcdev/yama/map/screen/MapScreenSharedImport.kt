package com.dmcdev.yama.map.screen

import android.content.ContentResolver
import android.net.Uri
import com.dmcdev.yama.PlanRegionResolver
import com.dmcdev.yama.draw.CanvasRepository
import com.dmcdev.yama.draw.DrawingGeoJsonImporter
import com.dmcdev.yama.draw.GeoJsonImportException
import com.dmcdev.yama.draw.ImportedCanvasPayload
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.files.ExternalFileOpenKind
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.record.GpxImportException
import com.dmcdev.yama.record.ImportedRouteSaveResult
import com.dmcdev.yama.record.RecordedRoute
import com.dmcdev.yama.record.RecordedRouteStats
import com.dmcdev.yama.record.RouteGpxRepository
import com.dmcdev.yama.record.SavedRouteRecording
import com.dmcdev.yama.record.calculateRecordedRouteStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal sealed interface SharedMapImportResult {
    val kind: ExternalFileOpenKind

    fun successMessage(activeRegionId: String?): String
}

internal data class SharedGeoJsonImportResult(
    val payload: ImportedCanvasPayload,
    val savedCanvas: SavedCanvas,
    val refreshedSavedCanvases: List<SavedCanvas>?,
) : SharedMapImportResult {
    override val kind: ExternalFileOpenKind = ExternalFileOpenKind.GEOJSON

    override fun successMessage(activeRegionId: String?): String {
        val importSummary = if (payload.regionId == activeRegionId) {
            "Imported ${savedCanvas.name}."
        } else {
            "Imported ${savedCanvas.name} into region ${payload.regionId}."
        }
        return if (payload.skippedFeatureCount > 0) {
            "$importSummary Skipped ${payload.skippedFeatureCount} feature${
                if (payload.skippedFeatureCount == 1) "" else "s"
            }."
        } else {
            importSummary
        }
    }
}

internal data class SharedGpxImportResult(
    val result: ImportedRouteSaveResult,
    val loadedRoute: RecordedRoute,
    val routeStats: RecordedRouteStats,
    val refreshedSavedRecordings: List<SavedRouteRecording>?,
) : SharedMapImportResult {
    override val kind: ExternalFileOpenKind = ExternalFileOpenKind.GPX

    override fun successMessage(activeRegionId: String?): String {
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
}

internal fun resolveImportedCanvasPayloadRegion(
    payload: ImportedCanvasPayload,
    planRegionResolver: PlanRegionResolver,
): ImportedCanvasPayload = payload.copy(
    regionId = planRegionResolver.resolve(payload.regionId, payload.drawings)
        ?: throw GeoJsonImportException("Imported GeoJSON region not available in app."),
)

internal fun Throwable.sharedMapImportErrorMessage(kind: ExternalFileOpenKind): String =
    when (kind) {
        ExternalFileOpenKind.GEOJSON -> when (this) {
            is GeoJsonImportException -> message ?: "GeoJSON import failed."
            else -> "GeoJSON import failed."
        }

        ExternalFileOpenKind.GPX -> when (this) {
            is GpxImportException -> message ?: "GPX import failed."
            else -> "GPX import failed."
        }
    }

internal suspend fun importGeoJsonFile(
    contentResolver: ContentResolver,
    sourceUri: Uri,
    canvasRepository: CanvasRepository,
    currentUserId: String?,
    activeCanvasRegionId: String?,
    planRegionResolver: PlanRegionResolver,
): SharedGeoJsonImportResult {
    val userId =
        currentUserId ?: throw IllegalStateException("GeoJSON import is unavailable right now.")
    return withContext(Dispatchers.IO) {
        val payload = DrawingGeoJsonImporter.importFromUri(
            contentResolver = contentResolver,
            sourceUri = sourceUri,
        )
        val resolvedPayload = resolveImportedCanvasPayloadRegion(
            payload = payload,
            planRegionResolver = planRegionResolver,
        )
        val savedCanvas = canvasRepository.saveCanvas(
            userId = userId,
            regionId = resolvedPayload.regionId,
            canvasId = null,
            name = resolvedPayload.canvasName,
            notes = resolvedPayload.canvasNotes,
            drawings = resolvedPayload.drawings,
        )
        val refreshedSavedCanvases = if (resolvedPayload.regionId == activeCanvasRegionId) {
            canvasRepository.loadCanvases(userId, resolvedPayload.regionId)
        } else {
            null
        }
        SharedGeoJsonImportResult(
            payload = resolvedPayload,
            savedCanvas = savedCanvas,
            refreshedSavedCanvases = refreshedSavedCanvases,
        )
    }
}

internal suspend fun importGpxFile(
    contentResolver: ContentResolver,
    sourceUri: Uri,
    routeGpxRepository: RouteGpxRepository,
    currentUserId: String?,
    rootNavRegion: NavRegion?,
    activeRecordingRegionId: String?,
): SharedGpxImportResult {
    val userId =
        currentUserId ?: throw IllegalStateException("GPX import is unavailable right now.")
    return withContext(Dispatchers.IO) {
        val result = routeGpxRepository.importRouteFromUri(
            userId = userId,
            contentResolver = contentResolver,
            sourceUri = sourceUri,
            availableRegionsRoot = rootNavRegion,
        )
        val loadedRoute = routeGpxRepository.loadSavedRoute(result.recording)
            ?: throw GpxImportException("Could not load imported route.")
        val routeStats = calculateRecordedRouteStats(loadedRoute)
        val refreshedSavedRecordings = activeRecordingRegionId
            ?.takeIf { result.recording.regionMetadata.regionId == it }
            ?.let { regionId -> routeGpxRepository.listSavedRecordings(userId, regionId) }
        SharedGpxImportResult(
            result = result,
            loadedRoute = loadedRoute,
            routeStats = routeStats,
            refreshedSavedRecordings = refreshedSavedRecordings,
        )
    }
}

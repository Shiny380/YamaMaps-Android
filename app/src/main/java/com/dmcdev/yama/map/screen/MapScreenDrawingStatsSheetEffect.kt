package com.dmcdev.yama.map.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.dmcdev.yama.draw.DrawingFeatureType
import com.dmcdev.yama.draw.DrawingLineElevationFailureReason
import com.dmcdev.yama.draw.DrawingLineElevationSamplingConfig
import com.dmcdev.yama.draw.GeoPoint
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.draw.buildDrawingLineElevationProfile
import org.maplibre.android.maps.MapLibreMap

@Composable
internal fun MapScreenDrawingStatsSheetEffect(
    drawingStatsSheetState: DrawingStatsSheetState?,
    mapLibreMap: MapLibreMap?,
    rasterDemSourceId: String?,
    currentDrawingStatsSheetState: () -> DrawingStatsSheetState?,
    onDrawingStatsSheetStateChange: (DrawingStatsSheetState?) -> Unit,
) {
    LaunchedEffect(
        drawingStatsSheetState?.drawing,
        drawingStatsSheetState?.lineElevationState,
        mapLibreMap,
        rasterDemSourceId,
    ) {
        val sheetState = drawingStatsSheetState ?: return@LaunchedEffect
        if (!shouldLoadDrawingStatsLineElevation(sheetState)) {
            return@LaunchedEffect
        }

        val map = mapLibreMap ?: run {
            updateDrawingStatsSheetFailure(
                currentState = currentDrawingStatsSheetState(),
                originalDrawing = sheetState.drawing,
                failureReason = DrawingLineElevationFailureReason.MissingMap,
                onDrawingStatsSheetStateChange = onDrawingStatsSheetStateChange,
            )
            return@LaunchedEffect
        }
        val sourceId = rasterDemSourceId ?: run {
            updateDrawingStatsSheetFailure(
                currentState = currentDrawingStatsSheetState(),
                originalDrawing = sheetState.drawing,
                failureReason = DrawingLineElevationFailureReason.MissingRasterDemSource,
                onDrawingStatsSheetStateChange = onDrawingStatsSheetStateChange,
            )
            return@LaunchedEffect
        }

        val originalDrawing = sheetState.drawing
        onDrawingStatsSheetStateChange(
            sheetState.copy(lineElevationState = DrawingStatsLineElevationState.Loading)
        )

        val result = buildDrawingLineElevationProfile(
            drawing = originalDrawing,
            samplingConfig = DrawingLineElevationSamplingConfig(),
            queryElevationMeters = { samplePoint ->
                queryDrawingElevationMeters(
                    mapLibreMap = map,
                    rasterDemSourceId = sourceId,
                    point = samplePoint,
                )
            },
        )

        val currentState = currentDrawingStatsSheetState()
        if (!currentState.matchesDrawingSnapshot(originalDrawing)) {
            return@LaunchedEffect
        }

        val nextLineElevationState = when (result.failureReason) {
            null -> {
                val profile = result.profile ?: return@LaunchedEffect
                DrawingStatsLineElevationState.Loaded(
                    profile = profile,
                    stats = result.stats,
                    partialFailureCount = result.partialFailureCount,
                )
            }

            DrawingLineElevationFailureReason.MajorityQueryFailure ->
                DrawingStatsLineElevationState.Failed(
                    DrawingLineElevationFailureReason.MajorityQueryFailure
                )

            DrawingLineElevationFailureReason.NoData ->
                DrawingStatsLineElevationState.Failed(
                    DrawingLineElevationFailureReason.NoData
                )

            DrawingLineElevationFailureReason.MissingMap,
            DrawingLineElevationFailureReason.MissingRasterDemSource -> return@LaunchedEffect
        }

        onDrawingStatsSheetStateChangeIfCurrent(
            currentState = currentDrawingStatsSheetState(),
            originalDrawing = originalDrawing,
            updatedLineElevationState = nextLineElevationState,
            onDrawingStatsSheetStateChange = onDrawingStatsSheetStateChange,
        )
    }
}

private fun queryDrawingElevationMeters(
    mapLibreMap: MapLibreMap,
    rasterDemSourceId: String,
    point: GeoPoint,
): Double? = runCatching {
    mapLibreMap.queryRasterDEMElevation(rasterDemSourceId, point.toLatLng())
}.getOrNull()?.takeIf(Double::isFinite)

private fun updateDrawingStatsSheetFailure(
    currentState: DrawingStatsSheetState?,
    originalDrawing: MapDrawing,
    failureReason: DrawingLineElevationFailureReason,
    onDrawingStatsSheetStateChange: (DrawingStatsSheetState?) -> Unit,
) {
    onDrawingStatsSheetStateChangeIfCurrent(
        currentState = currentState,
        originalDrawing = originalDrawing,
        updatedLineElevationState = DrawingStatsLineElevationState.Failed(failureReason),
        onDrawingStatsSheetStateChange = onDrawingStatsSheetStateChange,
    )
}

private fun onDrawingStatsSheetStateChangeIfCurrent(
    currentState: DrawingStatsSheetState?,
    originalDrawing: MapDrawing,
    updatedLineElevationState: DrawingStatsLineElevationState,
    onDrawingStatsSheetStateChange: (DrawingStatsSheetState?) -> Unit,
) {
    if (!currentState.matchesDrawingSnapshot(originalDrawing)) {
        return
    }
    onDrawingStatsSheetStateChange(
        currentState?.copy(lineElevationState = updatedLineElevationState)
    )
}

private fun DrawingStatsSheetState?.matchesDrawingSnapshot(
    originalDrawing: MapDrawing,
): Boolean = this != null && drawing == originalDrawing

internal fun shouldLoadDrawingStatsLineElevation(
    sheetState: DrawingStatsSheetState?,
): Boolean = sheetState != null &&
        sheetState.drawing.featureType == DrawingFeatureType.LINE &&
        sheetState.lineElevationState == DrawingStatsLineElevationState.Idle

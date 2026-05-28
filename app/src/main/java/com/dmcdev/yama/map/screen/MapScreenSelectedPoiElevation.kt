package com.dmcdev.yama.map.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.dmcdev.yama.draw.DrawMode
import com.dmcdev.yama.draw.MapDrawing
import org.maplibre.android.maps.MapLibreMap

@Composable
internal fun MapScreenSelectedPoiElevationEffect(
    selectedDrawing: MapDrawing?,
    mapLibreMap: MapLibreMap?,
    rasterDemSourceId: String?,
    onPoiElevationResolved: (Long, Double?) -> Unit,
) {
    val drawingId = selectedDrawing?.id
    val selectedPoiPoint = selectedDrawing
        ?.takeIf { it.mode == DrawMode.POI }
        ?.points
        ?.firstOrNull()
    LaunchedEffect(
        drawingId,
        selectedPoiPoint,
        mapLibreMap,
        rasterDemSourceId,
    ) {
        if (drawingId == null || selectedPoiPoint == null) {
            return@LaunchedEffect
        }

        val elevationMeters = if (mapLibreMap == null || rasterDemSourceId == null) {
            null
        } else {
            runCatching {
                mapLibreMap.queryRasterDEMElevation(
                    rasterDemSourceId,
                    selectedPoiPoint.toLatLng(),
                )
            }.getOrNull()?.takeIf(Double::isFinite)
        }
        onPoiElevationResolved(drawingId, elevationMeters)
    }
}

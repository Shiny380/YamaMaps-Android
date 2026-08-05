package com.dmcdev.yama

import com.dmcdev.yama.draw.GeoPoint
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.utils.isCoordinateInsideBounds
import org.maplibre.android.geometry.LatLngBounds
import kotlin.math.abs

internal data class MapRegionBoundsCandidate(
    val regionId: String,
    val bounds: LatLngBounds,
)

internal data class PlanRegionResolver(
    private val exactRegionIds: Map<String, String>,
    private val candidates: List<MapRegionBoundsCandidate>,
) {
    fun resolve(
        storedRegionId: String,
        drawings: List<MapDrawing>,
    ): String? = resolvePlanRegionId(
        exactRegionId = exactRegionIds[storedRegionId.trim()],
        points = drawings.flatMap(MapDrawing::points),
        candidates = candidates,
    )
}

internal fun resolvePlanRegionId(
    exactRegionId: String?,
    points: List<GeoPoint>,
    candidates: List<MapRegionBoundsCandidate>,
): String? {
    if (exactRegionId != null) return exactRegionId
    if (points.isEmpty()) return null

    val matches = candidates.filter { candidate ->
        points.all { point ->
            isCoordinateInsideBounds(point.latitude, point.longitude, candidate.bounds)
        }
    }
    val smallestMatch = matches.minByOrNull { it.bounds.areaInDegrees() } ?: return null
    val smallestArea = smallestMatch.bounds.areaInDegrees()
    if (matches.count { it.bounds.areaInDegrees() == smallestArea } != 1) return null

    return smallestMatch.regionId
}

private fun LatLngBounds.areaInDegrees(): Double {
    val longitudeSpan = abs(longitudeEast - longitudeWest)
        .let { span -> if (span > 180.0) 360.0 - span else span }
    return (latitudeNorth - latitudeSouth) * longitudeSpan
}

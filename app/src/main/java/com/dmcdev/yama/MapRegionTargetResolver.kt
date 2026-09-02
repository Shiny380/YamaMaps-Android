package com.dmcdev.yama

import com.dmcdev.yama.draw.GeoPoint
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.offline.NavRegionBoundsCandidate
import com.dmcdev.yama.offline.NavRegionContentResolver
import com.dmcdev.yama.offline.NavRegionCoordinate

internal data class PlanRegionResolver(
    private val exactRegionIds: Map<String, String>,
    private val candidates: List<NavRegionBoundsCandidate>,
) {
    fun resolve(
        storedRegionId: String,
        drawings: List<MapDrawing>,
    ): String? = NavRegionContentResolver(candidates).resolve(
        storedRegionId = storedRegionId,
        exactRegionIds = exactRegionIds,
        points = drawings.flatMap(MapDrawing::points).map(GeoPoint::toNavRegionCoordinate),
    )
}

internal fun resolvePlanRegionId(
    exactRegionId: String?,
    points: List<GeoPoint>,
    candidates: List<NavRegionBoundsCandidate>,
): String? = NavRegionContentResolver(candidates).resolve(
    storedRegionId = exactRegionId,
    exactRegionIds = exactRegionId?.let { mapOf(it to it) }.orEmpty(),
    points = points.map(GeoPoint::toNavRegionCoordinate),
)

private fun GeoPoint.toNavRegionCoordinate(): NavRegionCoordinate = NavRegionCoordinate(
    latitude = latitude,
    longitude = longitude,
)

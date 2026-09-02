package com.dmcdev.yama.offline

import com.dmcdev.yama.utils.isCoordinateInsideBounds
import org.maplibre.android.geometry.LatLngBounds
import java.security.MessageDigest
import kotlin.math.abs

internal data class NavRegionCoordinate(
    val latitude: Double,
    val longitude: Double,
)

internal data class NavRegionBoundsCandidate(
    val regionId: String,
    val regionName: String,
    val bounds: LatLngBounds,
)

/**
 * Resolves content geometry to one canonical leaf [NavRegion] ID.
 *
 * Content belongs to smallest leaf whose bounds contain every supplied point. Equal-area matches
 * are ambiguous and deliberately unresolved; catalog traversal order must never choose region.
 */
internal class NavRegionContentResolver(
    private val candidates: List<NavRegionBoundsCandidate>,
) {
    constructor(root: NavRegion?) : this(
        root?.let(::flattenRegions)
            .orEmpty()
            .asSequence()
            .filter { region ->
                region.subRegions.isEmpty() && region.id.isNotBlank() && region.bounds != null
            }
            .map { region ->
                NavRegionBoundsCandidate(
                    regionId = region.id,
                    regionName = region.name,
                    bounds = requireNotNull(region.bounds),
                )
            }
            .toList(),
    )

    val fingerprint: String = hash(
        "content-region-resolver-v2|" +
                candidates.sortedBy(NavRegionBoundsCandidate::regionId)
                    .joinToString("|") { candidate ->
                        "${candidate.regionId}:${boundsFingerprint(candidate)}"
                    },
    )

    fun regionFingerprint(regionId: String): String? = candidates
        .firstOrNull { it.regionId == regionId }
        ?.let(::boundsFingerprint)

    fun resolve(points: List<NavRegionCoordinate>): NavRegionBoundsCandidate? {
        if (points.isEmpty()) return null
        val matches = candidates.filter { candidate ->
            points.all { point ->
                isCoordinateInsideBounds(point.latitude, point.longitude, candidate.bounds)
            }
        }
        val smallest = matches.minByOrNull { it.bounds.areaInDegrees() } ?: return null
        val smallestArea = smallest.bounds.areaInDegrees()
        return smallest.takeIf {
            matches.count { it.bounds.areaInDegrees() == smallestArea } == 1
        }
    }

    fun resolve(
        storedRegionId: String?,
        exactRegionIds: Map<String, String> = emptyMap(),
        points: List<NavRegionCoordinate>,
    ): String? = storedRegionId
        ?.trim()
        ?.let(exactRegionIds::get)
        ?: resolve(points)?.regionId

    private fun boundsFingerprint(candidate: NavRegionBoundsCandidate): String = hash(
        "${candidate.regionId}:${candidate.regionName}:${candidate.bounds.latitudeNorth}:" +
                "${candidate.bounds.longitudeEast}:${candidate.bounds.latitudeSouth}:" +
                candidate.bounds.longitudeWest,
    )

    private fun hash(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray())
        .joinToString("") { "%02x".format(it) }
}

private fun LatLngBounds.areaInDegrees(): Double {
    val longitudeSpan = abs(longitudeEast - longitudeWest)
        .let { span -> if (span > 180.0) 360.0 - span else span }
    return (latitudeNorth - latitudeSouth) * longitudeSpan
}

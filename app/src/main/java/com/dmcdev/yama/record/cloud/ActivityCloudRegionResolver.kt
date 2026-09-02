package com.dmcdev.yama.record.cloud

import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.offline.NavRegionContentResolver
import com.dmcdev.yama.offline.NavRegionCoordinate
import com.dmcdev.yama.record.RecordingRegionMetadata
import com.dmcdev.yama.record.RegionBoundsSnapshot

/** Cloud-summary adapter for shared NavRegion content matching. */
internal class CloudRegionCatalog(root: NavRegion?) {
    private val resolver = NavRegionContentResolver(root)

    val fingerprint: String
        get() = resolver.fingerprint

    fun regionFingerprint(regionId: String): String? = resolver.regionFingerprint(regionId)

    fun resolve(geometry: CloudRegionGeometry): CloudRegionInference? {
        val coordinate = geometry.centroid?.takeIf { it.size == 2 }
            ?.let { point -> NavRegionCoordinate(latitude = point[1], longitude = point[0]) }
            ?: geometry.bbox?.takeIf { it.size == 4 }?.let { bbox ->
                NavRegionCoordinate(
                    latitude = (bbox[1] + bbox[3]) / 2,
                    longitude = (bbox[0] + bbox[2]) / 2,
                )
            }
            ?: return null
        val region = resolver.resolve(listOf(coordinate)) ?: return null
        return CloudRegionInference(
            metadata = RecordingRegionMetadata(
                regionId = region.regionId,
                regionName = region.regionName,
                regionSlug = region.regionName.lowercase()
                    .replace(Regex("[^a-z0-9]+"), "_")
                    .trim('_'),
                source = "cloud_inferred_region",
                bounds = RegionBoundsSnapshot(
                    north = region.bounds.latitudeNorth,
                    east = region.bounds.longitudeEast,
                    south = region.bounds.latitudeSouth,
                    west = region.bounds.longitudeWest,
                ),
            ),
            boundsFingerprint = requireNotNull(resolver.regionFingerprint(region.regionId)),
        )
    }
}

internal data class CloudRegionGeometry(
    val bbox: List<Double>? = null,
    val centroid: List<Double>? = null,
)

internal data class CloudRegionInference(
    val metadata: RecordingRegionMetadata,
    val boundsFingerprint: String,
)

internal fun resolveCloudActivityRegion(
    summary: ActivityCloudSummary,
    root: NavRegion?,
): RecordingRegionMetadata? = CloudRegionCatalog(root).resolve(
    CloudRegionGeometry(summary.bbox, summary.centroid),
)?.metadata

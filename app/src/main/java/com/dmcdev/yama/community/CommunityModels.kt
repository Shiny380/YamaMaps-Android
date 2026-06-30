package com.dmcdev.yama.community

import com.dmcdev.yama.draw.DrawingGeoJsonImporter
import com.dmcdev.yama.draw.ImportedCanvasPayload
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.cloud.GeoJsonBoundingBox
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedDocumentDetail
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedDocumentListItem
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.offline.OfflineRegionItem

internal data class CommunityRegionFilter(
    val regionId: String,
    val label: String,
    val bbox: GeoJsonBoundingBox,
)

internal data class CommunityListItem(
    val slug: String,
    val title: String,
    val description: String,
    val updatedAt: String,
    val bbox: GeoJsonBoundingBox?,
)

internal fun resolveCommunityRegionFilter(
    onlineRegion: NavRegion?,
    offlineRegion: OfflineRegionItem?,
): CommunityRegionFilter? = when {
    onlineRegion?.bounds != null -> CommunityRegionFilter(
        regionId = onlineRegion.id,
        label = onlineRegion.name,
        bbox = onlineRegion.bounds.toGeoJsonBoundingBox(),
    )

    offlineRegion != null -> CommunityRegionFilter(
        regionId = offlineRegion.sourceRegionId ?: offlineRegion.id,
        label = offlineRegion.userLabel,
        bbox = offlineRegion.bounds.toGeoJsonBoundingBox(),
    )

    else -> null
}

internal fun GeoJsonPublishedDocumentListItem.toCommunityListItem(): CommunityListItem =
    CommunityListItem(
        slug = slug,
        title = title,
        description = description,
        updatedAt = updatedAt,
        bbox = bbox,
    )

internal fun parsePublishedCanvasPayload(
    detail: GeoJsonPublishedDocumentDetail,
): ImportedCanvasPayload {
    val payload = DrawingGeoJsonImporter.parseGeoJson(
        geoJson = detail.geoJson,
        fileDisplayName = null,
    )
    return payload.copy(
        canvasName = detail.title.ifBlank { payload.canvasName },
        canvasNotes = detail.description.ifBlank { payload.canvasNotes },
    )
}

internal fun findOwnedPublishedSlugs(canvases: List<SavedCanvas>): Set<String> = canvases
    .mapNotNull { canvas ->
        canvas.publish.publishedSlug
            ?.trim()
            ?.takeIf(String::isNotEmpty)
    }
    .toSet()

internal fun canSavePublishedDocumentToLocal(
    slug: String,
    ownedPublishedSlugs: Set<String>,
): Boolean = slug !in ownedPublishedSlugs

private fun org.maplibre.android.geometry.LatLngBounds.toGeoJsonBoundingBox(): GeoJsonBoundingBox =
    GeoJsonBoundingBox(
        minLongitude = longitudeWest,
        minLatitude = latitudeSouth,
        maxLongitude = longitudeEast,
        maxLatitude = latitudeNorth,
    )

package com.dmcdev.yama.community

import com.dmcdev.yama.draw.DrawingGeoJsonImporter
import com.dmcdev.yama.draw.ImportedCanvasPayload
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.cloud.GeoJsonBoundingBox
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedAuthor
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedDocumentDetail
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedDocumentListItem
import com.dmcdev.yama.offline.NavRegion
import com.dmcdev.yama.offline.OfflineRegionItem
import com.dmcdev.yama.ui.publishedAuthorDisplayName
import com.dmcdev.yama.ui.publishedAuthorFallbackText
import com.dmcdev.yama.ui.publishedAuthorUsername

internal data class CommunityRegionFilter(
    val regionId: String,
    val label: String,
    val bbox: GeoJsonBoundingBox,
)

internal data class CommunityAuthor(
    val userId: String,
    val username: String?,
    val displayName: String?,
    val avatarPath: String?,
)

internal data class CommunityListItem(
    val slug: String,
    val title: String,
    val description: String,
    val updatedAt: String,
    val bbox: GeoJsonBoundingBox?,
    val author: CommunityAuthor? = null,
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
        author = author?.toCommunityAuthor(),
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

internal fun findOwnedPublishedSlugs(
    canvases: List<SavedCanvas>,
    currentUserId: String,
): Set<String> {
    val normalizedUserId = currentUserId.trim().takeIf(String::isNotEmpty) ?: return emptySet()
    return canvases
        .asSequence()
        .filter { canvas ->
            val ownerUserId = canvas.cloud.ownerUserId
                ?.trim()
                ?.takeIf(String::isNotEmpty)
                ?: canvas.cloud.owner?.userId
                    ?.trim()
                    ?.takeIf(String::isNotEmpty)
            ownerUserId == normalizedUserId
        }
        .mapNotNull { canvas ->
            canvas.publish.publishedSlug
                ?.trim()
                ?.takeIf(String::isNotEmpty)
        }
        .toSet()
}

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


private fun GeoJsonPublishedAuthor.toCommunityAuthor(): CommunityAuthor =
    CommunityAuthor(
        userId = userId,
        username = username,
        displayName = displayName,
        avatarPath = avatarPath,
    )

internal fun communityAuthorDisplayName(author: CommunityAuthor?): String =
    publishedAuthorDisplayName(author?.displayName, author?.username)

internal fun communityAuthorUsername(author: CommunityAuthor?): String? =
    publishedAuthorUsername(author?.username)

internal fun communityAuthorFallbackText(author: CommunityAuthor?): String =
    publishedAuthorFallbackText(author?.displayName, author?.username)

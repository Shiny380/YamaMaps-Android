package com.dmcdev.yama.utils

import com.dmcdev.yama.BuildConfig
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object RuntimeServerUrlOverride {
    @Volatile
    private var debugServerBaseUrlOverride: String? = null

    fun getCurrentServerBaseUrl(): String {
        return normalizeServerBaseUrl(debugServerBaseUrlOverride ?: BuildConfig.SERVER_URL)
    }

    fun setDebugServerBaseUrlOverride(baseUrl: String?) {
        if (!BuildConfig.DEBUG_BUILD) return
        debugServerBaseUrlOverride = baseUrl
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let(::normalizeServerBaseUrl)
    }

    fun resetDebugServerBaseUrlOverride() {
        debugServerBaseUrlOverride = null
    }
}

fun getCurrentServerBaseUrl(): String = RuntimeServerUrlOverride.getCurrentServerBaseUrl()

fun setDebugServerBaseUrlOverride(baseUrl: String?) {
    RuntimeServerUrlOverride.setDebugServerBaseUrlOverride(baseUrl)
}

fun resetDebugServerBaseUrlOverride() {
    RuntimeServerUrlOverride.resetDebugServerBaseUrlOverride()
}

fun isValidServerBaseUrl(baseUrl: String): Boolean {
    val parsedUrl = normalizeServerBaseUrl(baseUrl).toHttpUrlOrNull() ?: return false
    return parsedUrl.query == null && parsedUrl.fragment == null
}

fun getOnlineURL(): String {
    return getCurrentServerBaseUrl() + "/v1"
}

fun getAvailableRegionsURL(): String {
    return getOnlineURL() + "/available_regions"
}

fun getMapApiPrefix(): String {
    return "/tiles"
}

fun getBaseStylesURL(): String {
    return getOnlineURL() + getMapApiPrefix() + "/styles.json"
}

fun getStyleURL(id: String): String {
    return getOnlineURL() + "/be/styles/$id/style.json"
}

fun getFilteredStyleURL(
    styleId: String,
    selectedSourceIds: List<String>
): String {
    val baseUrl = getOnlineURL() + "/be/filteredstyle/$styleId"
    if (selectedSourceIds.isEmpty()) return baseUrl

    val query = selectedSourceIds.joinToString("&") { sourceId ->
        "source=" + URLEncoder.encode(sourceId, StandardCharsets.UTF_8.name())
    }
    return "$baseUrl?$query"
}

fun getEntitlementsURL(): String = buildBackendUrl(
    pathSegments = listOf("me", "entitlements"),
)

fun getGoogleSubscriptionSyncURL(): String = buildBackendUrl(
    pathSegments = listOf("billing", "google", "sync"),
)

fun getGeoJsonPrivateListURL(): String = buildBackendUrl(
    pathSegments = listOf("geojson", "list"),
)

fun getActivityUploadUrl(activityId: String): String = buildBackendUrl(
    pathSegments = listOf("activities", activityId),
)

fun getActivityDeleteUrl(activityId: String): String = getActivityUploadUrl(activityId)

fun getActivityListUrl(): String = buildBackendUrl(
    pathSegments = listOf("activities", "list"),
)

fun getActivityGpxDownloadUrl(activityId: String): String = buildBackendUrl(
    pathSegments = listOf("activities", activityId, "gpx"),
)

fun getGeoJsonPrivateCreateURL(): String = buildBackendUrl(
    pathSegments = listOf("geojson"),
)

fun getGeoJsonPrivateDocumentURL(documentId: String): String = buildBackendUrl(
    pathSegments = listOf("geojson", documentId),
)

fun getGeoJsonPrivateDocumentDownloadURL(documentId: String): String = buildBackendUrl(
    pathSegments = listOf("geojson", documentId, "geojson"),
)

fun getGeoJsonDocumentMembersURL(documentId: String): String = buildBackendUrl(
    pathSegments = listOf("geojson", documentId, "members"),
)

fun getGeoJsonDocumentMemberURL(documentId: String, userId: String): String = buildBackendUrl(
    pathSegments = listOf("geojson", documentId, "members", userId),
)

fun getGeoJsonDocumentShareLinksURL(documentId: String): String = buildBackendUrl(
    pathSegments = listOf("geojson", documentId, "share-links"),
)

fun getGeoJsonDocumentShareLinkURL(documentId: String, linkId: String): String = buildBackendUrl(
    pathSegments = listOf("geojson", documentId, "share-links", linkId),
)

fun getUserSearchURL(query: String): String = buildBackendUrl(
    pathSegments = listOf("users", "search"),
    queryParameters = listOf("q" to query),
)

fun getGeoJsonPublishURL(documentId: String): String = buildBackendUrl(
    pathSegments = listOf("geojson", documentId, "publish"),
)

fun getPublishedGeoJsonListURL(
    title: String? = null,
    bbox: String? = null,
    limit: Int? = null,
    offset: Int? = null,
): String = buildBackendUrl(
    pathSegments = listOf("published", "geojson"),
    queryParameters = listOf(
        "title" to title,
        "bbox" to bbox,
        "limit" to limit?.toString(),
        "offset" to offset?.toString(),
    ),
)

fun getPublishedGeoJsonDetailURL(slug: String): String = buildBackendUrl(
    pathSegments = listOf("published", "geojson", slug),
)

fun getPublishedGeoJsonDownloadURL(slug: String): String = buildBackendUrl(
    pathSegments = listOf("published", "geojson", slug, "geojson"),
)

fun getPublishedGeoJsonReportURL(slug: String): String = buildBackendUrl(
    pathSegments = listOf("published", "geojson", slug, "report"),
)

fun getStyleIdFromURL(styleUrl: String?): String? {
    if (styleUrl.isNullOrBlank()) return null
    val marker = "/styles/"
    val markerIndex = styleUrl.indexOf(marker)
    if (markerIndex < 0) return null

    val startIndex = markerIndex + marker.length
    val endIndex = styleUrl.indexOf("/style.json", startIndex)
    if (endIndex <= startIndex) return null

    return styleUrl.substring(startIndex, endIndex).takeIf { it.isNotBlank() }
}

private fun normalizeServerBaseUrl(baseUrl: String): String {
    return baseUrl.trim().trimEnd('/')
}

private fun buildBackendUrl(
    pathSegments: List<String>,
    queryParameters: List<Pair<String, String?>> = emptyList(),
): String = buildOnlineUrl(
    pathSegments = listOf("be") + pathSegments,
    queryParameters = queryParameters,
)

private fun buildOnlineUrl(
    pathSegments: List<String>,
    queryParameters: List<Pair<String, String?>> = emptyList(),
): String {
    val baseUrl = getOnlineURL().toHttpUrlOrNull()
        ?: error("Configured server base URL is invalid: ${getOnlineURL()}")
    return baseUrl.newBuilder().apply {
        pathSegments.forEach(::addPathSegment)
        queryParameters.forEach { (key, value) ->
            value?.takeIf { it.isNotBlank() }?.let { addQueryParameter(key, it) }
        }
    }.build().toString()
}

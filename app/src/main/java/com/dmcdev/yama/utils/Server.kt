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

fun getEntitlementsURL(): String = buildOnlineUrl(
    pathSegments = listOf("be", "me", "entitlements"),
)

fun getGeoJsonPrivateListURL(): String = buildOnlineUrl(
    pathSegments = listOf("be", "geojson", "list"),
)

fun getGeoJsonPrivateCreateURL(): String = buildOnlineUrl(
    pathSegments = listOf("be", "geojson"),
)

fun getGeoJsonPrivateDocumentURL(documentId: String): String = buildOnlineUrl(
    pathSegments = listOf("be", "geojson", documentId),
)

fun getGeoJsonPrivateDocumentDownloadURL(documentId: String): String = buildOnlineUrl(
    pathSegments = listOf("be", "geojson", documentId, "geojson"),
)

fun getGeoJsonPublishURL(documentId: String): String = buildOnlineUrl(
    pathSegments = listOf("be", "geojson", documentId, "publish"),
)

fun getPublishedGeoJsonListURL(
    title: String? = null,
    bbox: String? = null,
    limit: Int? = null,
    offset: Int? = null,
): String = buildOnlineUrl(
    pathSegments = listOf("be", "published", "geojson"),
    queryParameters = listOf(
        "title" to title,
        "bbox" to bbox,
        "limit" to limit?.toString(),
        "offset" to offset?.toString(),
    ),
)

fun getPublishedGeoJsonDetailURL(slug: String): String = buildOnlineUrl(
    pathSegments = listOf("be", "published", "geojson", slug),
)

fun getPublishedGeoJsonDownloadURL(slug: String): String = buildOnlineUrl(
    pathSegments = listOf("be", "published", "geojson", slug, "geojson"),
)

fun getPublishedGeoJsonReportURL(slug: String): String = buildOnlineUrl(
    pathSegments = listOf("be", "published", "geojson", slug, "report"),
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

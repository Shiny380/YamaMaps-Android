package com.dmcdev.yama.draw.cloud

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.UUID

private const val GEOJSON_SHARE_LINK_SCHEME = "https"
private const val GEOJSON_SHARE_LINK_HOST = "yamamaps.com"

data class PendingGeoJsonShareLink(
    val documentId: String,
    val token: String,
)

fun buildGeoJsonShareUrl(documentId: String, token: String): String {
    require(isCanonicalUuid(documentId)) {
        "Share link document ID must be a UUID"
    }
    require(token.isNotBlank()) { "Share link token is required" }
    return "https://$GEOJSON_SHARE_LINK_HOST/share/plan/$documentId?token=" +
            URLEncoder.encode(token, StandardCharsets.UTF_8.name())
}

fun parseGeoJsonShareLinkUrl(rawUrl: String?): PendingGeoJsonShareLink? {
    if (rawUrl.isNullOrBlank()) return null
    val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return null
    if (!uri.scheme.equals(GEOJSON_SHARE_LINK_SCHEME, ignoreCase = true)) return null
    if (!uri.host.equals(GEOJSON_SHARE_LINK_HOST, ignoreCase = true)) return null
    if (uri.port != -1 && uri.port != 443) return null
    if (uri.userInfo != null || uri.fragment != null) return null
    val rawPath = uri.rawPath ?: return null
    if (rawPath.endsWith('/')) return null

    val segments = rawPath
        .split('/')
        .filter(String::isNotEmpty)
    if (segments.size != 3 || segments[0] != "share" || segments[1] != "plan") return null

    val documentId = decodeQueryPart(segments[2])
    if (!isCanonicalUuid(documentId)) return null

    val tokens = uri.rawQuery
        ?.split('&')
        .orEmpty()
        .mapNotNull { part ->
            val separator = part.indexOf('=')
            val key = decodeQueryPart(if (separator >= 0) part.substring(0, separator) else part)
            if (key != "token") return@mapNotNull null
            decodeQueryPart(if (separator >= 0) part.substring(separator + 1) else "")
        }
    if (tokens.size != 1 || tokens.single().isBlank()) return null

    return PendingGeoJsonShareLink(
        documentId = documentId,
        token = tokens.single(),
    )
}

fun isGeoJsonShareLinkIntentUrl(rawUrl: String?): Boolean {
    if (rawUrl.isNullOrBlank()) return false
    val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return false
    return uri.scheme.equals(GEOJSON_SHARE_LINK_SCHEME, ignoreCase = true) &&
            uri.host.equals(GEOJSON_SHARE_LINK_HOST, ignoreCase = true) &&
            (uri.port == -1 || uri.port == 443) &&
            uri.userInfo == null &&
            uri.rawPath?.startsWith("/share/plan/") == true
}

private fun isCanonicalUuid(value: String): Boolean {
    val parsed = runCatching { UUID.fromString(value) }.getOrNull() ?: return false
    return parsed.toString().equals(value, ignoreCase = true)
}

private fun decodeQueryPart(value: String): String =
    runCatching {
        URLDecoder.decode(value, StandardCharsets.UTF_8.name())
    }.getOrDefault(value)

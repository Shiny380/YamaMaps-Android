package com.example.mapapp.utils

import com.example.mapapp.BuildConfig
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

fun getOnlineURL(): String {
    return BuildConfig.SERVER_URL + "/api"
}

fun getAuthURL(): String {
    return getOnlineURL() + "/auth"
}

fun getAuthPasswordlessStartURL(): String {
    return getAuthURL() + "/signinup/code"
}

fun getAuthPasswordlessVerifyURL(): String {
    return getAuthURL() + "/signinup/code/consume"
}

fun getAuthSessionRefreshURL(): String {
    return getAuthURL() + "/session/refresh"
}


fun getAvailableRegionsURL(): String {
    return getOnlineURL() + "/available_regions"
}

fun getMapApiPrefix(): String {
    return "/tiles"
}

fun getBaseStylesURL(id: String): String {
    return getOnlineURL() + getMapApiPrefix() + "/styles.json"
}

fun getStyleURL(id: String): String {
    return getOnlineURL() + getMapApiPrefix() + "/styles/$id/style.json"
}

fun getFilteredStyleURL(
    styleId: String,
    selectedSourceIds: List<String>
): String {
    val baseUrl = getOnlineURL() + "/api/filteredstyle/$styleId"
    if (selectedSourceIds.isEmpty()) return baseUrl

    val query = selectedSourceIds.joinToString("&") { sourceId ->
        "source=" + URLEncoder.encode(sourceId, StandardCharsets.UTF_8)
    }
    return "$baseUrl?$query"
}

fun getFeedbackSubmitURL(): String {
    return getOnlineURL() + "/be/feedback/submit"
}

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

package com.example.mapapp.utils

import com.example.mapapp.BuildConfig

fun getOnlineURL(): String {
    return BuildConfig.SERVER_URL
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
    return getOnlineURL() + "/api/available_regions"
}

fun getMapApiPrefix(): String {
    return "/api/tiles"
}

fun getBaseStylesURL(id: String): String {
    return getOnlineURL() + getMapApiPrefix() + "/styles.json"
}

fun getStyleURL(id: String): String {
    return getOnlineURL() + getMapApiPrefix() + "/styles/$id/style.json"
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

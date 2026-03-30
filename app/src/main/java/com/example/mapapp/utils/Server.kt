package com.example.mapapp.utils

import com.example.mapapp.BuildConfig

fun getOnlineURL(): String {
    return BuildConfig.SERVER_URL
}

fun getAuthURL(): String {
    return getOnlineURL() + "/auth"
}

fun getAuthPasswordlessStartURL(): String {
    return getAuthURL() + "/passwordless/start"
}

fun getAuthPasswordlessVerifyURL(): String {
    return getAuthURL() + "/passwordless/verify"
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

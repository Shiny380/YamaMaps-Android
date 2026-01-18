package com.example.mapapp.utils

import com.example.mapapp.BuildConfig

fun getOnlineURL(): String {
    return BuildConfig.SERVER_URL
}

fun getAuthURL(): String {
    return getOnlineURL() + "/auth"
}

fun getAvailableTilesURL(): String {
    return getOnlineURL() + "/api/available_tiles"
}

fun getAvailableRegionsURL(): String {
    return getOnlineURL() + "/api/available_regions"
}

fun getMapApiPrefix(): String {
    return "/api/tiles"
}

fun getSourceURL(id: String): String {
    return getOnlineURL() + getMapApiPrefix() + "/data/$id.json"
}

fun getStyleURL(id: String): String {
    return getOnlineURL() + getMapApiPrefix() + "/styles/$id/style.json"
}

//fun getStyleURLBase(): String {
//    return getStyleURL("terrain")
//}
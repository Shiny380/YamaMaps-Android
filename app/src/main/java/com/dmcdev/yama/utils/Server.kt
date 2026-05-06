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
    return getCurrentServerBaseUrl() + "/api"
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

fun getAuthThirdPartySignInUpURL(): String {
    return getAuthURL() + "/signinup"
}

fun getAuthSessionRefreshURL(): String {
    return getAuthURL() + "/session/refresh"
}

fun getAuthSignOutURL(): String {
    return getAuthURL() + "/signout"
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
    val baseUrl = getOnlineURL() + "/be/filteredstyle/$styleId"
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

private fun normalizeServerBaseUrl(baseUrl: String): String {
    return baseUrl.trim().trimEnd('/')
}

package com.dmcdev.yama

internal const val website_url = "yamamaps.com/"
internal const val website_roadmap_url = "yamamaps.com/#roadmap"

internal fun resolveExternalUrl(url: String): String =
    if (url.startsWith("http://") || url.startsWith("https://")) {
        url
    } else {
        "https://$url"
    }

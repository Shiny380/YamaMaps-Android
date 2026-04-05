package com.example.mapapp.auth

import okhttp3.Headers

const val ST_AUTH_MODE_HEADER = "st-auth-mode"
const val ST_AUTH_MODE_HEADER_VALUE = "header"
const val ST_ACCESS_TOKEN_HEADER = "st-access-token"
const val ST_REFRESH_TOKEN_HEADER = "st-refresh-token"

fun extractSessionTokens(headers: Headers, fallbackRefreshToken: String? = null): SessionTokens? {
    val accessToken = headers[ST_ACCESS_TOKEN_HEADER]?.takeIf { it.isNotBlank() } ?: return null
    val refreshToken =
        headers[ST_REFRESH_TOKEN_HEADER]?.takeIf { it.isNotBlank() } ?: fallbackRefreshToken
    return SessionTokens(accessToken = accessToken, refreshToken = refreshToken)
}

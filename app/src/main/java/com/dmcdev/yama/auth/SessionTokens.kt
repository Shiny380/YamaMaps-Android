package com.dmcdev.yama.auth

data class SessionTokens(
    val accessToken: String,
    val refreshToken: String? = null
)

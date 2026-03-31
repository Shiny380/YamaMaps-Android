package com.example.mapapp.auth

data class SessionTokens(
    val accessToken: String,
    val refreshToken: String? = null
)

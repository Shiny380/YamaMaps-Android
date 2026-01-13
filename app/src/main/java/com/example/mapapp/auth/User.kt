package com.example.mapapp.auth

data class User(
    val id: String,
    val displayName: String?,
    val email: String?,
    var idToken: String? = null
)

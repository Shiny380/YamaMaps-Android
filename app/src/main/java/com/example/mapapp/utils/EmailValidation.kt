package com.example.mapapp.utils

private val emailRegex = Regex("^[A-Za-z0-9+_.%-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

fun validateEmailAddress(email: String): Boolean {
    if (email.length > 254 || email.contains("..")) {
        return false
    }

    return emailRegex.matches(email)
}

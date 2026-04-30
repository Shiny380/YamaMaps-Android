package com.example.mapapp.utils

fun stripOptionalFileExtension(
    fileName: String,
    extension: String,
): String {
    val trimmed = fileName.trim()
    return if (trimmed.endsWith(extension, ignoreCase = true)) {
        trimmed.dropLast(extension.length).trim()
    } else {
        trimmed
    }
}

fun normalizeFileNameWithExtension(
    fileName: String,
    extension: String,
): String = "${stripOptionalFileExtension(fileName, extension)}$extension"

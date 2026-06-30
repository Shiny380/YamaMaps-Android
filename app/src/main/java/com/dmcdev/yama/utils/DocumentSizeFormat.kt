package com.dmcdev.yama.utils

import java.util.Locale

private const val ONE_KIB = 1024.0
private const val ONE_MIB = 1024.0 * 1024.0

fun formatDocumentSize(sizeBytes: Long?): String? {
    val bytes = sizeBytes?.takeIf { it > 0L } ?: return null
    val unitValue: Double
    val unitLabel: String
    if (bytes >= ONE_MIB) {
        unitValue = bytes / ONE_MIB
        unitLabel = "MB"
    } else {
        unitValue = bytes / ONE_KIB
        unitLabel = "KB"
    }
    val decimals = if (unitValue < 10.0) 2 else 1
    val format = "%.${decimals}f %s"
    return String.format(Locale.US, format, unitValue, unitLabel)
}

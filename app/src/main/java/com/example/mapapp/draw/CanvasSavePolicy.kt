package com.example.mapapp.draw

internal fun resolveCanvasIdForSave(
    currentCanvasId: String?,
    currentCanvasName: String?,
    requestedName: String,
): String? {
    val normalizedRequestedName = requestedName.trim()
    val normalizedCurrentName = currentCanvasName?.trim()

    return currentCanvasId?.takeIf {
        !normalizedCurrentName.isNullOrEmpty() && normalizedCurrentName == normalizedRequestedName
    }
}

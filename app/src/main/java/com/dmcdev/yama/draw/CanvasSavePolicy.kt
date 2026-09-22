package com.dmcdev.yama.draw

enum class CloudOnlySaveDestination {
    UPDATE_CLOUD_PLAN,
    CREATE_LOCAL_COPY,
}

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

package com.dmcdev.yama.draw

import com.dmcdev.yama.cloud.CloudOnlyPlanOrigin
import com.dmcdev.yama.draw.cloud.canEditCloudDocument

enum class CloudOnlySaveDestination {
    UPDATE_CLOUD_PLAN,
    CREATE_LOCAL_COPY,
}

enum class CanvasSaveMode {
    STANDARD,
    CLOUD_PLAN,
    COPY_ONLY;

    val showsCloudOptions: Boolean
        get() = this != STANDARD

    val requiresCopy: Boolean
        get() = this == COPY_ONLY

    fun resolveDestination(
        requested: CloudOnlySaveDestination,
    ): CloudOnlySaveDestination = if (requiresCopy) {
        CloudOnlySaveDestination.CREATE_LOCAL_COPY
    } else {
        requested
    }
}

internal fun resolveCanvasSaveMode(
    savedCanvas: SavedCanvas?,
    cloudOnlyOrigin: CloudOnlyPlanOrigin?,
): CanvasSaveMode = when {
    savedCanvas?.canEditCloudDocument() == false ||
            cloudOnlyOrigin?.permission?.canEditDocument == false ->
        CanvasSaveMode.COPY_ONLY

    cloudOnlyOrigin != null -> CanvasSaveMode.CLOUD_PLAN
    else -> CanvasSaveMode.STANDARD
}

internal fun resolveCanvasIdForSave(
    currentCanvasId: String?,
    currentCanvasName: String?,
    requestedName: String,
): String? {
    // A title change is an edit to the current plan, not an implicit "save as".
    // Copy/new-plan flows decide that explicitly before reaching this policy.
    return currentCanvasId?.takeIf(String::isNotBlank)
}


internal fun defaultCanvasCopyName(originalName: String): String {
    val baseName = originalName.trim().ifEmpty { "Untitled" }
    return "$baseName - Copy"
}

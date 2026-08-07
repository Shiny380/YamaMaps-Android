package com.dmcdev.yama.draw

import com.dmcdev.yama.draw.cloud.GeoJsonSyncConflictAction

fun buildSavedCanvasEnableSyncSuccessMessage(
    canvas: SavedCanvas,
): String = if (canvas.cloud.canRestoreDeletedCloudDocument) {
    "Private sync restored. Uploading latest plan."
} else {
    "Sync enabled. Uploading latest plan."
}

fun buildSavedCanvasDisableSyncSuccessMessage(
    canvas: SavedCanvas,
): String = if (canvas.publish.isPublished) {
    "Private sync disabled. Published copy may still be live."
} else {
    "Sync disabled. Plan kept local only."
}

fun buildSavedCanvasDeleteSuccessMessage(
    canvas: SavedCanvas,
): String = when {
    canvas.syncEnabled && canvas.publish.isPublished ->
        "Plan deleted. Published copy may still be live."

    canvas.syncEnabled -> "Plan deleted from device and cloud."
    canvas.publish.isPublished -> "Local plan deleted. Published copy may still be live."
    else -> "Plan deleted."
}

fun buildSavedCanvasConflictResolutionSuccessMessage(
    action: GeoJsonSyncConflictAction,
): String = when (action) {
    GeoJsonSyncConflictAction.SYNC_LOCAL -> "Local plan replaced with cloud version."
    GeoJsonSyncConflictAction.COPY_AND_SYNC -> "Created a local copy, then synced cloud version."
    GeoJsonSyncConflictAction.OVERWRITE_LOCAL -> "Local changes discarded in favor of cloud version."
    GeoJsonSyncConflictAction.OVERWRITE_CLOUD -> "Cloud version overwritten with local plan."
}

fun buildSavedCanvasRetrySyncSuccessMessage(): String = "Plan sync finished."

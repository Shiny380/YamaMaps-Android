package com.dmcdev.yama.draw

import com.dmcdev.yama.draw.cloud.GeoJsonSyncConflictAction

fun buildSavedCanvasEnableSyncSuccessMessage(): String = "Sync enabled. Uploading latest plan."

fun buildSavedCanvasDisableSyncSuccessMessage(
    canvas: SavedCanvas,
): String = if (canvas.publish.isPublished) {
    "Sync disabled. Private and published cloud copies deleted."
} else {
    "Sync disabled. Plan kept local only."
}

fun buildSavedCanvasDeleteSuccessMessage(
    canvas: SavedCanvas,
    deletedCloudCopy: Boolean,
): String = when {
    deletedCloudCopy && canvas.publish.isPublished ->
        "Plan deleted from device, private cloud, and published listing."

    deletedCloudCopy -> "Plan deleted from device and cloud."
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

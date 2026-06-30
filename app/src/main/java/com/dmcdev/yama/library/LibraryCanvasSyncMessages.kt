package com.dmcdev.yama.library

import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.cloud.GeoJsonSyncConflictAction

fun buildLibraryEnableSyncSuccessMessage(
    canvas: SavedCanvas,
): String = if (canvas.cloud.canRestoreDeletedCloudDocument) {
    "Private sync restored. Uploading latest plan."
} else {
    "Sync enabled. Uploading latest plan."
}

fun buildLibraryDisableSyncSuccessMessage(
    canvas: SavedCanvas,
): String = if (canvas.publish.isPublished) {
    "Private sync disabled. Published copy may still be live."
} else {
    "Sync disabled. Plan kept local only."
}

fun buildLibraryDeleteCanvasSuccessMessage(
    canvas: SavedCanvas,
): String = when {
    canvas.syncEnabled && canvas.publish.isPublished ->
        "Plan deleted. Published copy may still be live."

    canvas.syncEnabled -> "Plan deleted from device and cloud."
    canvas.publish.isPublished -> "Local plan deleted. Published copy may still be live."
    else -> "Plan deleted."
}

fun buildLibraryConflictResolutionSuccessMessage(
    action: GeoJsonSyncConflictAction,
): String = when (action) {
    GeoJsonSyncConflictAction.SYNC_LOCAL -> "Local plan replaced with cloud version."
    GeoJsonSyncConflictAction.COPY_AND_SYNC -> "Created a local copy, then synced cloud version."
    GeoJsonSyncConflictAction.OVERWRITE_LOCAL -> "Local changes discarded in favor of cloud version."
    GeoJsonSyncConflictAction.OVERWRITE_CLOUD -> "Cloud version overwritten with local plan."
}

fun buildLibraryRetrySyncSuccessMessage(): String = "Plan sync finished."

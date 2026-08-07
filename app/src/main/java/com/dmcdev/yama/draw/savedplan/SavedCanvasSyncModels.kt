package com.dmcdev.yama.draw.savedplan

import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.SavedCanvasCloudDeleteState
import com.dmcdev.yama.draw.SavedCanvasCloudErrorCode
import com.dmcdev.yama.draw.SavedCanvasCloudSyncStatus
import com.dmcdev.yama.draw.cloud.GeoJsonSyncConflictPrompt
import com.dmcdev.yama.draw.cloud.toGeoJsonSyncConflictPrompt

enum class LibraryCanvasSyncBadge {
    LOCAL_ONLY,
    CLEAN,
    DIRTY,
    SYNCING,
    OUT_OF_DATE,
    CONFLICT,
    ERROR,
}

data class LibraryCanvasSyncUiState(
    val badge: LibraryCanvasSyncBadge,
    val label: String,
    val retryAvailable: Boolean,
    val conflictPrompt: GeoJsonSyncConflictPrompt? = null,
)

data class LibraryCanvasActionDialogCopy(
    val title: String,
    val message: String,
    val confirmLabel: String,
)

fun buildLibraryCanvasSyncUiState(canvas: SavedCanvas): LibraryCanvasSyncUiState =
    when (canvas.cloud.syncStatus) {
        SavedCanvasCloudSyncStatus.LOCAL_ONLY -> LibraryCanvasSyncUiState(
            badge = LibraryCanvasSyncBadge.LOCAL_ONLY,
            label = if (canvas.cloud.canRestoreDeletedCloudDocument) "Sync disabled" else "Local only",
            retryAvailable = false,
        )

        SavedCanvasCloudSyncStatus.CLEAN -> LibraryCanvasSyncUiState(
            LibraryCanvasSyncBadge.CLEAN,
            "Synced",
            false
        )

        SavedCanvasCloudSyncStatus.DIRTY -> LibraryCanvasSyncUiState(
            LibraryCanvasSyncBadge.DIRTY,
            "Sync pending",
            true
        )

        SavedCanvasCloudSyncStatus.SYNCING -> LibraryCanvasSyncUiState(
            LibraryCanvasSyncBadge.SYNCING,
            "Syncing",
            false
        )

        SavedCanvasCloudSyncStatus.OUT_OF_DATE -> LibraryCanvasSyncUiState(
            LibraryCanvasSyncBadge.OUT_OF_DATE,
            "Cloud newer",
            false,
            canvas.toGeoJsonSyncConflictPrompt()
        )

        SavedCanvasCloudSyncStatus.CONFLICT -> LibraryCanvasSyncUiState(
            LibraryCanvasSyncBadge.CONFLICT, "Conflict", false, canvas.toGeoJsonSyncConflictPrompt()
        )

        SavedCanvasCloudSyncStatus.ERROR -> LibraryCanvasSyncUiState(
            LibraryCanvasSyncBadge.ERROR,
            "Sync error",
            true
        )
    }

fun buildLibraryCanvasSyncDetailMessage(canvas: SavedCanvas): String =
    when (canvas.cloud.syncStatus) {
        SavedCanvasCloudSyncStatus.LOCAL_ONLY -> when {
            canvas.cloud.canRestoreDeletedCloudDocument -> "Private sync is off. You can restore the same cloud plan later."
            canvas.cloud.deleteState == SavedCanvasCloudDeleteState.REMOTE_MISSING ->
                canvas.cloud.syncErrorMessage?.trim().orEmpty()
                    .ifBlank { "The cloud copy disappeared. This plan was kept locally only." }

            else -> "This plan only exists on this device until you enable sync."
        }

        SavedCanvasCloudSyncStatus.CLEAN -> "Cloud is up to date."
        SavedCanvasCloudSyncStatus.DIRTY -> "Local changes are waiting to sync."
        SavedCanvasCloudSyncStatus.SYNCING -> "Syncing..."
        SavedCanvasCloudSyncStatus.OUT_OF_DATE -> "A newer private cloud version is available. Review sync options before editing further."
        SavedCanvasCloudSyncStatus.CONFLICT -> "This plan changed both locally and in the cloud. Choose how to resolve the conflict."
        SavedCanvasCloudSyncStatus.ERROR -> canvas.cloud.syncErrorMessage?.trim().orEmpty()
            .ifBlank {
                when (canvas.cloud.syncErrorCode) {
                    SavedCanvasCloudErrorCode.UNAUTHORIZED -> "Your session expired. Sign in again, then retry sync."
                    SavedCanvasCloudErrorCode.INVALID_REQUEST -> "The plan could not be synced because the server rejected it."
                    SavedCanvasCloudErrorCode.NOT_FOUND -> "The cloud plan could not be found. Review sync options before continuing."
                    SavedCanvasCloudErrorCode.TOO_LARGE -> "This plan is too large for cloud sync. Reduce it, then retry."
                    SavedCanvasCloudErrorCode.SERVER_ERROR -> "The server failed while syncing this plan. Try again later."
                    SavedCanvasCloudErrorCode.NETWORK_ERROR -> "Network error while syncing this plan. Check your connection and retry."
                    SavedCanvasCloudErrorCode.UNKNOWN, null -> "This plan could not be synced right now. Retry when ready."
                }
            }
    }

fun buildLibraryDisableSyncDialogCopy(canvas: SavedCanvas): LibraryCanvasActionDialogCopy =
    LibraryCanvasActionDialogCopy(
        title = "Disable sync?",
        message = if (canvas.publish.isPublished) {
            "This removes the private cloud copy for this plan and keeps the local copy here. Its published copy may still stay live. You can restore private sync later."
        } else {
            "This removes the private cloud copy for this plan and keeps the local copy on this device only."
        },
        confirmLabel = "Disable sync",
    )

fun buildLibraryDeleteCanvasDialogCopy(canvas: SavedCanvas): LibraryCanvasActionDialogCopy = when {
    canvas.syncEnabled && canvas.publish.isPublished -> LibraryCanvasActionDialogCopy(
        "Delete synced plan?",
        "This deletes the local copy and removes private sync. Its published copy may still stay live.",
        "Delete plan"
    )

    canvas.syncEnabled -> LibraryCanvasActionDialogCopy(
        "Delete synced plan?",
        "This deletes the local copy and the private cloud copy for this plan.",
        "Delete plan"
    )

    canvas.publish.isPublished -> LibraryCanvasActionDialogCopy(
        "Delete local plan?",
        "This deletes only the local copy. Its published copy may still stay live.",
        "Delete local copy"
    )

    else -> LibraryCanvasActionDialogCopy(
        "Delete local plan?",
        "This deletes the local copy from this device.",
        "Delete plan"
    )
}

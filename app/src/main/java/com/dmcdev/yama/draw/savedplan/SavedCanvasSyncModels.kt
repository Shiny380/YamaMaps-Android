package com.dmcdev.yama.draw.savedplan

import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.SavedCanvasCloudDeleteState
import com.dmcdev.yama.draw.SavedCanvasCloudErrorCode
import com.dmcdev.yama.draw.SavedCanvasCloudSyncStatus
import com.dmcdev.yama.draw.cloud.GeoJsonSyncConflictPrompt
import com.dmcdev.yama.draw.cloud.toGeoJsonSyncConflictPrompt
import com.dmcdev.yama.ui.ActionConfirmationCopy

enum class LibraryCanvasSyncBadge {
    LOCAL_ONLY,
    REMOTE_MISSING,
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

fun buildLibraryCanvasSyncUiState(canvas: SavedCanvas): LibraryCanvasSyncUiState =
    when (canvas.cloud.syncStatus) {
        SavedCanvasCloudSyncStatus.LOCAL_ONLY -> if (
            canvas.cloud.deleteState == SavedCanvasCloudDeleteState.REMOTE_MISSING
        ) {
            LibraryCanvasSyncUiState(
                badge = LibraryCanvasSyncBadge.REMOTE_MISSING,
                label = "Cloud copy removed",
                retryAvailable = false,
            )
        } else {
            LibraryCanvasSyncUiState(
                badge = LibraryCanvasSyncBadge.LOCAL_ONLY,
                label = "Local only",
                retryAvailable = false,
            )
        }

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

fun buildLibraryDisableSyncDialogCopy(canvas: SavedCanvas): ActionConfirmationCopy =
    ActionConfirmationCopy(
        title = "Disable sync?",
        message = if (canvas.publish.isPublished) {
            "This deletes private cloud copy and published listing for this plan. Local copy stays here."
        } else {
            "This removes the private cloud copy for this plan and keeps the local copy on this device only."
        },
        confirmLabel = "Disable sync",
    )

fun buildLibraryDeleteCanvasDialogCopy(canvas: SavedCanvas): ActionConfirmationCopy = when {
    canvas.syncEnabled && canvas.publish.isPublished -> ActionConfirmationCopy(
        "Delete synced plan?",
        "This deletes local copy, private cloud copy, and published listing.",
        "Delete plan"
    )

    canvas.syncEnabled -> ActionConfirmationCopy(
        "Delete synced plan?",
        "This deletes the local copy and the private cloud copy for this plan.",
        "Delete plan"
    )

    canvas.publish.isPublished -> ActionConfirmationCopy(
        "Delete local plan?",
        "This deletes local copy. Cloud copies were deleted when sync was disabled.",
        "Delete local copy"
    )

    else -> ActionConfirmationCopy(
        "Delete local plan?",
        "This deletes the local copy from this device.",
        "Delete plan"
    )
}

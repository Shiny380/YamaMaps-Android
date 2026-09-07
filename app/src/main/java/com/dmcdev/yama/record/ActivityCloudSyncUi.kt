package com.dmcdev.yama.record

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dmcdev.yama.record.cloud.ActivityCloudState
import com.dmcdev.yama.record.cloud.ActivityCloudSummary
import com.dmcdev.yama.record.cloud.ActivityCloudSyncStatus
import com.dmcdev.yama.ui.ActionConfirmationCopy
import com.dmcdev.yama.ui.ActionConfirmationDialog
import com.dmcdev.yama.ui.LibrarySyncActionButton
import com.dmcdev.yama.ui.LibrarySyncActionStyle
import com.dmcdev.yama.ui.LibrarySyncStatusChip
import com.dmcdev.yama.ui.LibrarySyncStatusChipStyle

data class ActivityCloudSyncUiState(
    val label: String,
    val chipStyle: LibrarySyncStatusChipStyle,
    val action: ActivityCloudSyncAction? = null,
    val canDeleteCloudCopy: Boolean = false,
)

enum class ActivityCloudSyncAction {
    ENABLE,
    RETRY,
    DISABLE,
}

internal fun buildActivityCloudSyncUiState(state: ActivityCloudState?): ActivityCloudSyncUiState =
    when (state?.status) {
        null,
        ActivityCloudSyncStatus.LOCAL_ONLY -> ActivityCloudSyncUiState(
            label = "Local only",
            chipStyle = LibrarySyncStatusChipStyle.LOCAL_ONLY,
            action = ActivityCloudSyncAction.ENABLE,
        )

        ActivityCloudSyncStatus.WAITING -> ActivityCloudSyncUiState(
            label = "Sync pending",
            chipStyle = LibrarySyncStatusChipStyle.PENDING,
            action = ActivityCloudSyncAction.RETRY,
        )

        ActivityCloudSyncStatus.SYNCING -> ActivityCloudSyncUiState(
            label = "Syncing",
            chipStyle = LibrarySyncStatusChipStyle.SYNCING,
        )

        ActivityCloudSyncStatus.SYNCED -> ActivityCloudSyncUiState(
            label = "Synced",
            chipStyle = LibrarySyncStatusChipStyle.SYNCED,
            action = ActivityCloudSyncAction.DISABLE,
        )

        ActivityCloudSyncStatus.REMOTE_MISSING -> ActivityCloudSyncUiState(
            label = "Cloud copy removed",
            chipStyle = LibrarySyncStatusChipStyle.ERROR,
            action = ActivityCloudSyncAction.ENABLE,
        )

        ActivityCloudSyncStatus.PAUSED_PRO -> ActivityCloudSyncUiState(
            label = "Sync paused",
            chipStyle = LibrarySyncStatusChipStyle.PAUSED,
            action = ActivityCloudSyncAction.RETRY,
        )

        ActivityCloudSyncStatus.FAILED -> ActivityCloudSyncUiState(
            label = "Sync failed",
            chipStyle = LibrarySyncStatusChipStyle.ERROR,
            action = ActivityCloudSyncAction.RETRY,
        )

        ActivityCloudSyncStatus.DELETING -> ActivityCloudSyncUiState(
            label = "Removing",
            chipStyle = LibrarySyncStatusChipStyle.REMOVING,
        )
    }.copy(canDeleteCloudCopy = state?.serverVersion != null)

@Composable
internal fun ActivityCloudSyncControls(
    sync: ActivityCloudSyncUiState,
    isActionRunning: Boolean,
    onEnableSyncRequested: () -> Unit,
    onRetrySyncRequested: () -> Unit,
    onDisableSyncRequested: () -> Unit,
) {
    var showDisableConfirmation by remember { mutableStateOf(false) }

    LibrarySyncStatusChip(label = sync.label, style = sync.chipStyle)
    sync.action?.let { action ->
        LibrarySyncActionButton(
            label = action.label,
            style = action.style,
            isLoading = isActionRunning,
            onClick = {
                when (action) {
                    ActivityCloudSyncAction.ENABLE -> onEnableSyncRequested()
                    ActivityCloudSyncAction.RETRY -> onRetrySyncRequested()
                    ActivityCloudSyncAction.DISABLE -> showDisableConfirmation = true
                }
            },
        )
    }
    if (showDisableConfirmation) {
        ActionConfirmationDialog(
            copy = disableActivitySyncConfirmationCopy(),
            onDismiss = { showDisableConfirmation = false },
            onConfirm = {
                onDisableSyncRequested()
                showDisableConfirmation = false
            },
        )
    }
}

internal fun disableActivitySyncConfirmationCopy(): ActionConfirmationCopy = ActionConfirmationCopy(
    title = "Disable sync?",
    message = "This deletes the cloud copy for this activity. Local copy stays on this device.",
    confirmLabel = "Disable sync",
)

internal fun cloudOnlyActivitiesForRegion(
    summaries: List<ActivityCloudSummary>,
    regionId: String?,
): List<ActivityCloudSummary> = summaries.filter { it.inferredRegionId == regionId }

private val ActivityCloudSyncAction.label: String
    get() = when (this) {
        ActivityCloudSyncAction.ENABLE -> "Enable sync"
        ActivityCloudSyncAction.RETRY -> "Retry sync"
        ActivityCloudSyncAction.DISABLE -> "Disable sync"
    }

private val ActivityCloudSyncAction.style: LibrarySyncActionStyle
    get() = when (this) {
        ActivityCloudSyncAction.ENABLE -> LibrarySyncActionStyle.EMPHASIZED
        ActivityCloudSyncAction.RETRY -> LibrarySyncActionStyle.DEFAULT
        ActivityCloudSyncAction.DISABLE -> LibrarySyncActionStyle.DESTRUCTIVE
    }

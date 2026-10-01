package com.dmcdev.yama.map.screen

import android.util.Log
import com.dmcdev.yama.MAP_SCREEN_TAG
import com.dmcdev.yama.community.loadTransientCanvasIntoSession
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.cloud.GeoJsonPrivateDocumentListItem
import com.dmcdev.yama.draw.cloud.canCopyOrExport
import com.dmcdev.yama.map.screen.route.replaceCloudOnlyActivityWithSavedRecording
import com.dmcdev.yama.record.SavedRouteRecording
import com.dmcdev.yama.record.cloud.ActivityCloudSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun openCloudOnlyPlan(
    state: MapScreenDialogEventBuilderState,
    callbacks: MapScreenDialogEventBuilderCallbacks,
    summary: GeoJsonPrivateDocumentListItem,
) {
    state.coroutineScope.launch {
        runCatching { state.geoJsonSyncCoordinator.loadCloudOnlyPlan(summary) }
            .onSuccess { plan ->
                if (plan.regionId != state.activeCanvasRegionId) {
                    showShortToast(state.context, "Region for library item not available in app.")
                } else {
                    callbacks.requestCanvasCloseIfDirty {
                        callbacks.clearTrackedLine()
                        loadTransientCanvasIntoSession(plan, state.drawingCanvasSession)
                        callbacks.requestDrawingCamera(plan.drawings)
                        callbacks.setShowCanvasPicker(false)
                        if (
                            shouldOpenPlanReadOnly(
                                canEdit = summary.permission.canEditDocument,
                                canCopyOrExport = summary.canCopyOrExport(),
                            )
                        ) {
                            callbacks.enterReadOnlyCanvasSession()
                        } else {
                            callbacks.enterDrawSession()
                        }
                    }
                }
            }.onFailure { error ->
                Log.e(MAP_SCREEN_TAG, "Failed to open cloud plan.", error)
                showShortToast(state.context, error.message ?: "Couldn't open this plan.")
            }
    }
}

internal fun restoreCloudOnlyPlan(
    state: MapScreenDialogEventBuilderState,
    callbacks: MapScreenDialogEventBuilderCallbacks,
    summary: GeoJsonPrivateDocumentListItem,
    onRestored: (SavedCanvas) -> Unit = {},
    onComplete: () -> Unit,
) {
    val userId = state.currentUserId ?: run {
        onComplete()
        return
    }
    state.coroutineScope.launch {
        try {
            runCatching { state.geoJsonSyncCoordinator.restoreCloudOnlyPlan(userId, summary) }
                .onSuccess { restoredCanvas ->
                    onRestored(restoredCanvas)
                    callbacks.refreshSavedCanvases(state.activeCanvasRegionId)
                    showShortToast(state.context, "Plan restored.")
                }.onFailure { error ->
                    Log.e(MAP_SCREEN_TAG, "Failed to restore cloud plan.", error)
                    showShortToast(state.context, error.message ?: "Couldn't restore this plan.")
                }
        } finally {
            onComplete()
        }
    }
}

internal fun restoreCloudOnlyPlanFromInfo(
    state: MapScreenDialogEventBuilderState,
    callbacks: MapScreenDialogEventBuilderCallbacks,
    summary: GeoJsonPrivateDocumentListItem,
) {
    restoreCloudOnlyPlan(
        state = state,
        callbacks = callbacks,
        summary = summary,
        onRestored = { restoredCanvas ->
            state.drawingCanvasSession.promoteCloudOnlyPlanToSavedCanvas(restoredCanvas)
            callbacks.openSavedCanvasInfoEditor(restoredCanvas)
        },
        onComplete = {},
    )
}

internal fun openCloudOnlyActivity(
    state: MapScreenDialogEventBuilderState,
    callbacks: MapScreenDialogEventBuilderCallbacks,
    summary: ActivityCloudSummary,
) {
    state.coroutineScope.launch {
        runCatching {
            state.activityCloudSyncCoordinator.loadCloudOnlyActivity(
                summary = summary,
                availableRegionsRoot = state.rootNavRegion,
            )
        }.onSuccess { activity ->
            if (activity.route.regionMetadata?.regionId.isNullOrBlank()) {
                showShortToast(state.context, "Region for library item not available in app.")
            } else {
                callbacks.dismissRecordingPicker()
                callbacks.showRoute(
                    com.dmcdev.yama.map.screen.route.transientActivityRouteDisplayPayload(activity),
                )
            }
        }.onFailure { error ->
            Log.e(MAP_SCREEN_TAG, "Failed to open cloud activity.", error)
            showShortToast(state.context, error.message ?: "Couldn't open this activity.")
        }
    }
}

internal fun restoreCloudOnlyActivity(
    state: MapScreenDialogEventBuilderState,
    callbacks: MapScreenDialogEventBuilderCallbacks,
    summary: ActivityCloudSummary,
    onRestored: (SavedRouteRecording) -> Unit = {},
    onComplete: () -> Unit,
) {
    val userId = state.currentUserId
    if (userId == null) {
        onComplete()
        return
    }
    state.coroutineScope.launch {
        val result = runCatching {
            state.activityCloudSyncCoordinator.restoreCloudActivity(
                userId = userId,
                summary = summary,
                availableRegionsRoot = state.rootNavRegion,
            )
        }
        result.onSuccess { restored ->
            onRestored(restored.recording)
            callbacks.refreshSavedRecordings(callbacks.resolveCurrentRecordingRegionId())
            showShortToast(state.context, "Activity restored.")
        }.onFailure { error ->
            Log.e(MAP_SCREEN_TAG, "Failed to restore cloud activity.", error)
            showShortToast(state.context, error.message ?: "Couldn't restore this activity.")
        }
        onComplete()
    }
}

internal fun restoreCloudOnlyActivityFromInfo(
    state: MapScreenDialogEventBuilderState,
    callbacks: MapScreenDialogEventBuilderCallbacks,
    summary: ActivityCloudSummary,
    onComplete: () -> Unit,
) {
    restoreCloudOnlyActivity(
        state = state,
        callbacks = callbacks,
        summary = summary,
        onRestored = { recording ->
            callbacks.setDisplayedSavedRoute(
                replaceCloudOnlyActivityWithSavedRecording(
                    displayedSavedRoute = state.displayedSavedRoute,
                    cloudActivityId = summary.activityId,
                    recording = recording,
                ),
            )
            callbacks.dismissRecordingInfoEditor()
        },
        onComplete = onComplete,
    )
}

internal fun saveCloudOnlyRecordingInfo(
    state: MapScreenDialogEventBuilderState,
    callbacks: MapScreenDialogEventBuilderCallbacks,
    editor: RecordingInfoEditorSession?,
    title: String,
    notes: String,
): Boolean {
    if (editor?.isCloudOnly != true) return false
    val route = editor.transientRoute ?: return true
    val summary = editor.cloudSummary ?: return true
    val regionId = callbacks.resolveCurrentRecordingRegionId() ?: return true
    val userId = state.currentUserId ?: return true
    if (!canConfirmRecordingInfo(editor, title)) return true
    if (!hasRecordingInfoChanges(editor, title, notes)) {
        callbacks.dismissRecordingInfoEditor()
        return true
    }
    state.coroutineScope.launch {
        val updatedRecording = withContext(Dispatchers.IO) {
            state.activityCloudSyncCoordinator.updateCloudOnlyActivityAndSync(
                userId = userId,
                summary = summary,
                route = route,
                requestedName = title.trim(),
                requestedNotes = notes,
            )
        }
        callbacks.setDisplayedSavedRoute(
            replaceCloudOnlyActivityWithSavedRecording(
                displayedSavedRoute = state.displayedSavedRoute,
                cloudActivityId = summary.activityId,
                recording = updatedRecording,
            ),
        )
        callbacks.refreshSavedRecordings(updatedRecording.regionMetadata.regionId ?: regionId)
        callbacks.dismissRecordingInfoEditor()
    }
    return true
}

internal fun showShortToast(
    context: android.content.Context,
    message: String,
) {
    android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
}

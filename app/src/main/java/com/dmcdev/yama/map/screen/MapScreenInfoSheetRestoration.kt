package com.dmcdev.yama.map.screen

import androidx.compose.runtime.saveable.Saver
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.draw.cloud.GeoJsonDocumentPermission
import com.dmcdev.yama.draw.cloud.GeoJsonPrivateDocumentListItem
import com.dmcdev.yama.draw.cloud.GeoJsonPublishedAuthor
import com.dmcdev.yama.draw.replaceManagedSavedCanvas
import com.dmcdev.yama.map.screen.route.DisplayedSavedRoute
import com.dmcdev.yama.record.SavedRouteRecording

internal data class CanvasInfoEditorRestoreState(
    val target: CanvasInfoEditorTarget,
    val savedCanvasId: String? = null,
    val savedCanvasRegionId: String? = null,
    val isEditable: Boolean = true,
    val cloudOnlyDocumentId: String? = null,
    val cloudOnlyName: String? = null,
    val cloudOnlyVersion: Int? = null,
    val cloudOnlySizeBytes: Long? = null,
    val isCommunityPublished: Boolean = false,
    val communityAuthorUserId: String? = null,
    val communityAuthorUsername: String? = null,
    val communityAuthorDisplayName: String? = null,
    val communityAuthorAvatarPath: String? = null,
    val cloudOnlyOwnerUserId: String? = null,
    val cloudOnlyPermission: GeoJsonDocumentPermission? = null,
) {
    companion object {
        val Saver: Saver<CanvasInfoEditorRestoreState?, Any> = Saver(
            save = { state ->
                state?.let {
                    listOf(
                        it.target.name,
                        it.savedCanvasId.orEmpty(),
                        it.savedCanvasRegionId.orEmpty(),
                        it.isEditable.toString(),
                        it.cloudOnlyDocumentId.orEmpty(),
                        it.cloudOnlyName.orEmpty(),
                        it.cloudOnlyVersion?.toString().orEmpty(),
                        it.cloudOnlySizeBytes?.toString().orEmpty(),
                        it.isCommunityPublished.toString(),
                        it.communityAuthorUserId.orEmpty(),
                        it.communityAuthorUsername.orEmpty(),
                        it.communityAuthorDisplayName.orEmpty(),
                        it.communityAuthorAvatarPath.orEmpty(),
                        it.cloudOnlyOwnerUserId.orEmpty(),
                        it.cloudOnlyPermission?.name.orEmpty(),
                    )
                }
            },
            restore = { saved ->
                val values = saved as? List<*> ?: return@Saver null
                CanvasInfoEditorRestoreState(
                    target = enumValueOf<CanvasInfoEditorTarget>(values[0] as String),
                    savedCanvasId = (values[1] as String).ifBlank { null },
                    savedCanvasRegionId = (values[2] as String).ifBlank { null },
                    isEditable = values.getOrNull(3)?.toString()?.toBooleanStrictOrNull() ?: true,
                    cloudOnlyDocumentId = (values.getOrNull(4) as? String)?.ifBlank { null },
                    cloudOnlyName = (values.getOrNull(5) as? String)?.ifBlank { null },
                    cloudOnlyVersion = (values.getOrNull(6) as? String)
                        ?.ifBlank { null }?.toIntOrNull(),
                    cloudOnlySizeBytes = (values.getOrNull(7) as? String)
                        ?.ifBlank { null }?.toLongOrNull(),
                    isCommunityPublished = values.getOrNull(8)?.toString()
                        ?.toBooleanStrictOrNull() ?: false,
                    communityAuthorUserId = (values.getOrNull(9) as? String)?.ifBlank { null },
                    communityAuthorUsername = (values.getOrNull(10) as? String)?.ifBlank { null },
                    communityAuthorDisplayName = (values.getOrNull(11) as? String)?.ifBlank { null },
                    communityAuthorAvatarPath = (values.getOrNull(12) as? String)?.ifBlank { null },
                    cloudOnlyOwnerUserId = (values.getOrNull(13) as? String)?.ifBlank { null },
                    cloudOnlyPermission = (values.getOrNull(14) as? String)
                        ?.ifBlank { null }
                        ?.let { raw -> runCatching { enumValueOf<GeoJsonDocumentPermission>(raw) }.getOrNull() },
                )
            },
        )
    }
}

internal data class RecordingInfoEditorRestoreState(
    val recordingId: String,
    val syncOnApply: Boolean = false,
    val isCloudOnly: Boolean = false,
    val cloudActivityId: String? = null,
) {
    companion object {
        val Saver: Saver<RecordingInfoEditorRestoreState?, Any> = Saver(
            save = { state ->
                state?.let {
                    listOf(
                        it.recordingId,
                        it.syncOnApply.toString(),
                        it.isCloudOnly.toString(),
                        it.cloudActivityId.orEmpty(),
                    )
                }
            },
            restore = { saved ->
                val values = saved as? List<*> ?: return@Saver null
                RecordingInfoEditorRestoreState(
                    recordingId = values[0] as String,
                    syncOnApply = values.getOrNull(1)?.toString()?.toBooleanStrictOrNull() ?: false,
                    isCloudOnly = values.getOrNull(2)?.toString()?.toBooleanStrictOrNull() ?: false,
                    cloudActivityId = (values.getOrNull(3) as? String)?.ifBlank { null },
                )
            },
        )
    }
}

internal data class DrawingStatsSheetRestoreState(
    val drawingId: String,
    val title: String,
    val notes: String,
    val isEditable: Boolean = true,
) {
    companion object {
        val Saver: Saver<DrawingStatsSheetRestoreState?, Any> = Saver(
            save = { state ->
                state?.let {
                    listOf(
                        it.drawingId,
                        it.title,
                        it.notes,
                        it.isEditable.toString()
                    )
                }
            },
            restore = { saved ->
                val values = saved as? List<*> ?: return@Saver null
                DrawingStatsSheetRestoreState(
                    drawingId = values[0] as String,
                    title = values[1] as String,
                    notes = values[2] as String,
                    isEditable = values.getOrNull(3)?.toString()?.toBooleanStrictOrNull() ?: true,
                )
            },
        )
    }
}

internal fun CanvasInfoEditorSession.toRestoreState(): CanvasInfoEditorRestoreState =
    CanvasInfoEditorRestoreState(
        target = target,
        savedCanvasId = savedCanvas?.id,
        savedCanvasRegionId = savedCanvas?.regionId,
        isEditable = isEditable,
        cloudOnlyDocumentId = cloudOnlyPlan?.documentId,
        cloudOnlyName = cloudOnlyPlan?.name,
        cloudOnlyVersion = cloudOnlyPlan?.version,
        cloudOnlySizeBytes = cloudOnlyPlan?.sizeBytes,
        isCommunityPublished = isCommunityPublished,
        communityAuthorUserId = communityPublishedAuthor?.userId,
        communityAuthorUsername = communityPublishedAuthor?.username,
        communityAuthorDisplayName = communityPublishedAuthor?.displayName,
        communityAuthorAvatarPath = communityPublishedAuthor?.avatarPath,
        cloudOnlyOwnerUserId = cloudOnlyPlan?.ownerUserId,
        cloudOnlyPermission = cloudOnlyPlan?.permission,
    )

internal fun RecordingInfoEditorSession.toRestoreState(): RecordingInfoEditorRestoreState =
    RecordingInfoEditorRestoreState(
        recordingId = savedRecording?.id ?: transientRoute?.name.orEmpty(),
        syncOnApply = syncOnApply,
        isCloudOnly = isCloudOnly,
        cloudActivityId = cloudSummary?.activityId,
    )

internal fun DrawingStatsSheetState.toRestoreState(): DrawingStatsSheetRestoreState =
    DrawingStatsSheetRestoreState(
        drawingId = drawing.id,
        title = title,
        notes = notes,
        isEditable = isEditable,
    )

internal fun restoreCanvasInfoEditor(
    restoreState: CanvasInfoEditorRestoreState?,
    savedCanvases: List<SavedCanvas>,
): CanvasInfoEditorSession? = when (restoreState?.target) {
    null -> null
    CanvasInfoEditorTarget.Draft -> CanvasInfoEditorSession(
        target = CanvasInfoEditorTarget.Draft,
        savedCanvas = resolveRestoredCanvas(restoreState, savedCanvases),
        isEditable = restoreState.isEditable,
        cloudOnlyPlan = restoreState.cloudOnlyDocumentId?.let { documentId ->
            GeoJsonPrivateDocumentListItem(
                documentId = documentId,
                ownerUserId = restoreState.cloudOnlyOwnerUserId,
                name = restoreState.cloudOnlyName.orEmpty(),
                version = restoreState.cloudOnlyVersion ?: 0,
                permission = restoreState.cloudOnlyPermission ?: GeoJsonDocumentPermission.MANAGER,
                sizeBytes = restoreState.cloudOnlySizeBytes ?: 0L,
            )
        },
        isCommunityPublished = restoreState.isCommunityPublished,
        communityPublishedAuthor = restoreState.communityAuthorUserId?.let { userId ->
            GeoJsonPublishedAuthor(
                userId = userId,
                username = restoreState.communityAuthorUsername,
                displayName = restoreState.communityAuthorDisplayName,
                avatarPath = restoreState.communityAuthorAvatarPath,
            )
        },
    )

    CanvasInfoEditorTarget.SavedCanvas -> {
        resolveRestoredCanvas(restoreState, savedCanvases)?.let { savedCanvas ->
            CanvasInfoEditorSession(
                target = CanvasInfoEditorTarget.SavedCanvas,
                savedCanvas = savedCanvas,
                isEditable = restoreState.isEditable,
            )
        }
    }
}

private fun resolveRestoredCanvas(
    restoreState: CanvasInfoEditorRestoreState,
    savedCanvases: List<SavedCanvas>,
): SavedCanvas? = savedCanvases.firstOrNull { savedCanvas ->
    savedCanvas.id == restoreState.savedCanvasId &&
            savedCanvas.regionId == restoreState.savedCanvasRegionId
}

internal fun retainOpenCanvasInfoEditor(
    currentEditor: CanvasInfoEditorSession?,
    restoredEditor: CanvasInfoEditorSession?,
): CanvasInfoEditorSession? = restoredEditor ?: currentEditor

internal fun restoreRecordingInfoEditor(
    restoreState: RecordingInfoEditorRestoreState?,
    displayedSavedRoute: DisplayedSavedRoute?,
    savedRecordings: List<SavedRouteRecording>,
): RecordingInfoEditorSession? {
    val state = restoreState ?: return null
    if (state.isCloudOnly) {
        val summary = displayedSavedRoute?.cloudOnlyActivity
            ?.takeIf { it.activityId == state.cloudActivityId }
        val route = displayedSavedRoute?.transientRoute
        if (summary == null || route == null) return null
        return RecordingInfoEditorSession(
            savedRecording = null,
            transientRoute = route,
            cloudSummary = summary,
            syncOnApply = state.syncOnApply,
        )
    }
    val recordingId = state.recordingId
    val savedRecording = displayedSavedRoute?.recording?.takeIf { it.id == recordingId }
        ?: savedRecordings.firstOrNull { it.id == recordingId }
        ?: return null
    return RecordingInfoEditorSession(
        savedRecording = savedRecording,
        syncOnApply = state.syncOnApply,
    )
}

internal fun restoreDrawingStatsSheet(
    restoreState: DrawingStatsSheetRestoreState?,
    drawings: List<MapDrawing>,
    lineElevationState: DrawingStatsLineElevationState = DrawingStatsLineElevationState.Idle,
): DrawingStatsSheetState? {
    val state = restoreState ?: return null
    val drawing = drawings.firstOrNull { it.id == state.drawingId } ?: return null
    return DrawingStatsSheetState(
        drawing = drawing,
        title = state.title,
        notes = state.notes,
        isEditable = state.isEditable,
        lineElevationState = lineElevationState,
    )
}

internal fun MapScreenUiState.updateCanvasInfoEditorSession(
    editor: CanvasInfoEditorSession?,
) {
    val currentCanvas = canvasInfoEditor.value?.savedCanvas
    val updatedCanvas = editor?.savedCanvas
    if (currentCanvas != null &&
        updatedCanvas != null &&
        currentCanvas.id == updatedCanvas.id &&
        currentCanvas.regionId == updatedCanvas.regionId &&
        currentCanvas != updatedCanvas
    ) {
        val rebasedDraft = rebaseSavedCanvasInfoDraft(
            previousCanvas = currentCanvas,
            updatedCanvas = updatedCanvas,
            title = canvasInfoTitle.value,
            notes = canvasInfoNotes.value,
        )
        canvasInfoTitle.value = rebasedDraft.title
        canvasInfoNotes.value = rebasedDraft.notes
    }

    canvasInfoEditor.value = editor
    canvasInfoEditorRestoreState.value = editor?.toRestoreState()
}

internal fun MapScreenUiState.applyManagedSavedCanvas(
    previousCanvas: SavedCanvas,
    updatedCanvas: SavedCanvas,
) {
    savedCanvases.value = savedCanvases.value.replaceManagedSavedCanvas(
        previousCanvas = previousCanvas,
        updatedCanvas = updatedCanvas,
    )
    val currentEditor = canvasInfoEditor.value
    if (currentEditor?.savedCanvas?.id == previousCanvas.id &&
        currentEditor.savedCanvas.regionId == previousCanvas.regionId
    ) {
        updateCanvasInfoEditorSession(currentEditor.copy(savedCanvas = updatedCanvas))
    }
}

internal fun MapScreenUiState.updateRecordingInfoEditorSession(
    editor: RecordingInfoEditorSession?,
) {
    recordingInfoEditor.value = editor
    recordingInfoEditorRestoreState.value = editor?.toRestoreState()
}

internal fun MapScreenUiState.updateDrawingStatsSheet(
    sheetState: DrawingStatsSheetState?,
) {
    drawingStatsSheetState.value = sheetState
    drawingStatsSheetRestoreState.value = sheetState?.toRestoreState()
    drawingStatsLineElevationState.value =
        sheetState?.lineElevationState ?: DrawingStatsLineElevationState.Idle
}

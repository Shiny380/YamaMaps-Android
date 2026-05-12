package com.dmcdev.yama.map.screen

import com.dmcdev.yama.record.RecordedRoute
import com.dmcdev.yama.record.RecordedRouteStats
import com.dmcdev.yama.record.SavedRouteRecording
import com.dmcdev.yama.record.calculateRecordedRouteStats

internal data class RecordingInfoEditorSession(
    val savedRecording: SavedRouteRecording,
) {
    val editorConfig: EntityInfoEditorConfig = EntityInfoEditorConfig(
        confirmLabel = "Apply",
        requiresNonBlankTitle = true,
    )
}

internal fun canConfirmRecordingInfo(
    editor: RecordingInfoEditorSession?,
    title: String,
): Boolean = canConfirmEntityInfo(editor?.editorConfig, title)

internal fun recordingInfoConfirmLabel(
    editor: RecordingInfoEditorSession?,
    title: String,
    notes: String,
): String = when {
    editor == null -> "Close"
    hasEntityInfoChanges(
        originalTitle = editor.savedRecording.name,
        originalNotes = editor.savedRecording.notes,
        currentTitle = title,
        currentNotes = notes,
        normalizeNotes = { value -> value.takeUnless(String::isBlank).orEmpty() },
    ) -> editor.editorConfig.confirmLabel

    else -> "Close"
}

internal sealed interface RecordingInfoStatsState {
    data object Unloaded : RecordingInfoStatsState

    data object Loading : RecordingInfoStatsState

    data class Loaded(
        val recordedDurationMillis: Long?,
        val stats: RecordedRouteStats,
    ) : RecordingInfoStatsState

    data object Failed : RecordingInfoStatsState
}

internal fun loadedRecordingInfoStatsFromDisplayedRoute(
    savedRecordingId: String,
    displayedSavedRoute: com.dmcdev.yama.map.screen.route.DisplayedSavedRoute?,
): RecordingInfoStatsState.Loaded? {
    if (displayedSavedRoute?.recordingId != savedRecordingId) {
        return null
    }
    return RecordingInfoStatsState.Loaded(
        recordedDurationMillis = displayedSavedRoute.recordedDurationMillis,
        stats = displayedSavedRoute.stats,
    )
}

internal fun loadedRecordingInfoStatsFromRoute(
    route: RecordedRoute,
): RecordingInfoStatsState.Loaded = RecordingInfoStatsState.Loaded(
    recordedDurationMillis = route.recordedDurationMillis,
    stats = calculateRecordedRouteStats(route),
)

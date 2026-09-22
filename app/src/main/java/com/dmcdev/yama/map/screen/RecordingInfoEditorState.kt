package com.dmcdev.yama.map.screen

import com.dmcdev.yama.elevation.ElevationProfile
import com.dmcdev.yama.record.RecordedRoute
import com.dmcdev.yama.record.RecordedRouteStats
import com.dmcdev.yama.record.RouteGpxRepository
import com.dmcdev.yama.record.SavedRouteRecording
import com.dmcdev.yama.record.calculateRecordedRouteStats
import com.dmcdev.yama.record.cloud.ActivityCloudSummary
import com.dmcdev.yama.record.deriveRecordedRouteElevationProfile

internal data class RecordingInfoEditorSession(
    val savedRecording: SavedRouteRecording?,
    val transientRoute: RecordedRoute? = null,
    val cloudSummary: ActivityCloudSummary? = null,
    val syncOnApply: Boolean = false,
) {
    val editorConfig: EntityInfoEditorConfig = EntityInfoEditorConfig(
        confirmLabel = "Apply",
        requiresNonBlankTitle = true,
    )

    val isCloudOnly: Boolean
        get() = savedRecording == null && transientRoute != null && cloudSummary != null

    val originalTitle: String?
        get() = savedRecording?.name ?: transientRoute?.name

    val originalNotes: String
        get() = savedRecording?.notes ?: transientRoute?.notes.orEmpty()
}

internal fun canConfirmRecordingInfo(
    editor: RecordingInfoEditorSession?,
    title: String,
): Boolean = canConfirmEntityInfo(editor?.editorConfig, title)

internal fun hasRecordingInfoChanges(
    editor: RecordingInfoEditorSession?,
    title: String,
    notes: String,
): Boolean = when {
    editor == null -> false
    else -> hasEntityInfoChanges(
        originalTitle = editor.originalTitle.orEmpty(),
        originalNotes = editor.originalNotes,
        currentTitle = title,
        currentNotes = notes,
        normalizeNotes = { value -> value.takeUnless(String::isBlank).orEmpty() },
    )
}

internal fun recordingInfoConfirmLabel(
    editor: RecordingInfoEditorSession?,
    title: String,
    notes: String,
): String = when {
    editor == null -> "Close"
    hasRecordingInfoChanges(editor, title, notes) -> editor.editorConfig.confirmLabel

    else -> "Close"
}

internal sealed interface RecordingInfoStatsState {
    data object Unloaded : RecordingInfoStatsState

    data object Loading : RecordingInfoStatsState

    data class Loaded(
        val recordedDurationMillis: Long?,
        val stats: RecordedRouteStats,
        val elevationProfile: ElevationProfile?,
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
        elevationProfile = deriveRecordedRouteElevationProfile(displayedSavedRoute.points),
    )
}

internal fun loadedRecordingInfoStatsFromRoute(
    route: RecordedRoute,
): RecordingInfoStatsState.Loaded = RecordingInfoStatsState.Loaded(
    recordedDurationMillis = route.recordedDurationMillis,
    stats = calculateRecordedRouteStats(route),
    elevationProfile = deriveRecordedRouteElevationProfile(route.points),
)

internal fun loadRecordingInfoStatsFromRepository(
    savedRecording: SavedRouteRecording,
    routeGpxRepository: RouteGpxRepository,
): RecordingInfoStatsState = routeGpxRepository.loadSavedRoute(savedRecording)
    ?.let(::loadedRecordingInfoStatsFromRoute)
    ?: RecordingInfoStatsState.Failed

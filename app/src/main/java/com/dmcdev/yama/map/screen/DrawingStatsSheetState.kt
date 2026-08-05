package com.dmcdev.yama.map.screen

import com.dmcdev.yama.draw.DrawingLineElevationFailureReason
import com.dmcdev.yama.draw.DrawingLineElevationStats
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.elevation.ElevationProfile

internal data class DrawingStatsSheetState(
    val drawing: MapDrawing,
    val editor: DrawingInfoEditorSession = DrawingInfoEditorSession(drawing),
    val title: String = drawing.name,
    val notes: String = drawing.notes,
    val isEditable: Boolean = true,
    val focusTitleOnOpen: Boolean = false,
    val lineElevationState: DrawingStatsLineElevationState = DrawingStatsLineElevationState.Idle,
)

internal sealed interface DrawingStatsLineElevationState {
    data object Idle : DrawingStatsLineElevationState

    data object Loading : DrawingStatsLineElevationState

    data class Loaded(
        val profile: ElevationProfile,
        val stats: DrawingLineElevationStats,
        val partialFailureCount: Int,
    ) : DrawingStatsLineElevationState

    data class Failed(
        val reason: DrawingLineElevationFailureReason,
    ) : DrawingStatsLineElevationState
}

internal fun openDrawingStatsSheet(
    drawing: MapDrawing,
    isEditable: Boolean = true,
    focusTitleOnOpen: Boolean = false,
): DrawingStatsSheetState = DrawingStatsSheetState(
    drawing = drawing,
    isEditable = isEditable,
    focusTitleOnOpen = focusTitleOnOpen,
)

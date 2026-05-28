package com.dmcdev.yama.library

import com.dmcdev.yama.draw.SavedCanvas
import com.dmcdev.yama.record.SavedRouteRecording

internal data class PendingLibraryMapOpenRequest(
    val requestToken: Int,
    val regionId: String,
    val target: LibraryMapOpenTarget,
)

internal sealed interface LibraryMapOpenTarget {
    data class Canvas(
        val canvas: SavedCanvas,
    ) : LibraryMapOpenTarget

    data class Recording(
        val recording: SavedRouteRecording,
        val startTrackingOnDisplay: Boolean,
    ) : LibraryMapOpenTarget
}

internal sealed interface PendingLibraryMapOpenAction {
    data class OpenCanvas(
        val requestToken: Int,
        val regionId: String,
        val canvas: SavedCanvas,
    ) : PendingLibraryMapOpenAction

    data class OpenRecording(
        val requestToken: Int,
        val regionId: String,
        val recording: SavedRouteRecording,
        val startTrackingOnDisplay: Boolean,
    ) : PendingLibraryMapOpenAction
}

internal fun resolvePendingLibraryMapOpenAction(
    request: PendingLibraryMapOpenRequest?,
    activeCanvasRegionId: String?,
    activeRecordingRegionId: String?,
): PendingLibraryMapOpenAction? {
    request ?: return null
    return when (val target = request.target) {
        is LibraryMapOpenTarget.Canvas -> {
            if (activeCanvasRegionId != request.regionId) return null
            PendingLibraryMapOpenAction.OpenCanvas(
                requestToken = request.requestToken,
                regionId = request.regionId,
                canvas = target.canvas,
            )
        }

        is LibraryMapOpenTarget.Recording -> {
            if (activeRecordingRegionId != request.regionId) return null
            PendingLibraryMapOpenAction.OpenRecording(
                requestToken = request.requestToken,
                regionId = request.regionId,
                recording = target.recording,
                startTrackingOnDisplay = target.startTrackingOnDisplay,
            )
        }
    }
}

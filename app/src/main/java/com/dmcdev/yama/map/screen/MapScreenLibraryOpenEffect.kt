package com.dmcdev.yama.map.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.dmcdev.yama.library.PendingLibraryMapOpenAction
import com.dmcdev.yama.library.PendingLibraryMapOpenRequest
import com.dmcdev.yama.library.resolvePendingLibraryMapOpenAction

@Composable
internal fun MapScreenLibraryOpenEffect(
    pendingLibraryMapOpenRequest: PendingLibraryMapOpenRequest?,
    activeCanvasRegionId: String?,
    activeRecordingRegionId: String?,
    regionNavigationNonce: Int,
    onCanvasOpenRequested: (regionId: String, canvas: com.dmcdev.yama.draw.SavedCanvas) -> Unit,
    onRecordingOpenRequested: (
        regionId: String,
        recording: com.dmcdev.yama.record.SavedRouteRecording,
        startTrackingOnDisplay: Boolean,
    ) -> Unit,
    onPendingLibraryMapOpenRequestConsumed: (Int) -> Unit,
) {
    LaunchedEffect(
        pendingLibraryMapOpenRequest,
        activeCanvasRegionId,
        activeRecordingRegionId,
        regionNavigationNonce,
    ) {
        when (
            val action = resolvePendingLibraryMapOpenAction(
                request = pendingLibraryMapOpenRequest,
                activeCanvasRegionId = activeCanvasRegionId,
                activeRecordingRegionId = activeRecordingRegionId,
            )
        ) {
            null -> Unit
            is PendingLibraryMapOpenAction.OpenCanvas -> {
                onCanvasOpenRequested(action.regionId, action.canvas)
                onPendingLibraryMapOpenRequestConsumed(action.requestToken)
            }

            is PendingLibraryMapOpenAction.OpenRecording -> {
                onRecordingOpenRequested(
                    action.regionId,
                    action.recording,
                    action.startTrackingOnDisplay,
                )
                onPendingLibraryMapOpenRequestConsumed(action.requestToken)
            }
        }
    }
}

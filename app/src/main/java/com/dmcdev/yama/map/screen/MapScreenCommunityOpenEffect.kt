package com.dmcdev.yama.map.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.dmcdev.yama.cloud.PendingTransientMapOpenRequest
import com.dmcdev.yama.cloud.TransientMapOpenTarget
import com.dmcdev.yama.cloud.resolvePendingTransientMapOpenRequest

internal fun isTransientPlanOpenReady(
    target: TransientMapOpenTarget.Plan,
    loadedCanvasRegionId: String?,
): Boolean = loadedCanvasRegionId == target.regionId

@Composable
internal fun MapScreenTransientOpenEffect(
    pendingTransientMapOpenRequest: PendingTransientMapOpenRequest?,
    activeCanvasRegionId: String?,
    activeRecordingRegionId: String?,
    loadedCanvasRegionId: String?,
    regionNavigationNonce: Int,
    onPlanOpenRequested: (TransientMapOpenTarget.Plan) -> Unit,
    onActivityOpenRequested: (TransientMapOpenTarget.Activity) -> Unit,
    onPendingTransientMapOpenRequestConsumed: (Int) -> Unit,
) {
    LaunchedEffect(
        pendingTransientMapOpenRequest,
        activeCanvasRegionId,
        activeRecordingRegionId,
        loadedCanvasRegionId,
        regionNavigationNonce,
    ) {
        val request = pendingTransientMapOpenRequest ?: return@LaunchedEffect
        when (val target = resolvePendingTransientMapOpenRequest(
            request = request,
            activeCanvasRegionId = activeCanvasRegionId,
            activeRecordingRegionId = activeRecordingRegionId,
        )) {
            null -> Unit
            is TransientMapOpenTarget.Plan -> {
                if (!isTransientPlanOpenReady(target, loadedCanvasRegionId)) {
                    return@LaunchedEffect
                }
                onPlanOpenRequested(target)
                onPendingTransientMapOpenRequestConsumed(request.requestToken)
            }

            is TransientMapOpenTarget.Activity -> {
                onActivityOpenRequested(target)
                onPendingTransientMapOpenRequestConsumed(request.requestToken)
            }
        }
    }
}

package com.dmcdev.yama.map.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.dmcdev.yama.cloud.PendingTransientMapOpenRequest
import com.dmcdev.yama.cloud.TransientMapOpenTarget
import com.dmcdev.yama.cloud.resolvePendingTransientMapOpenRequest

@Composable
internal fun MapScreenTransientOpenEffect(
    pendingTransientMapOpenRequest: PendingTransientMapOpenRequest?,
    activeCanvasRegionId: String?,
    activeRecordingRegionId: String?,
    regionNavigationNonce: Int,
    onPlanOpenRequested: (TransientMapOpenTarget.Plan) -> Unit,
    onActivityOpenRequested: (TransientMapOpenTarget.Activity) -> Unit,
    onPendingTransientMapOpenRequestConsumed: (Int) -> Unit,
) {
    LaunchedEffect(
        pendingTransientMapOpenRequest,
        activeCanvasRegionId,
        activeRecordingRegionId,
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

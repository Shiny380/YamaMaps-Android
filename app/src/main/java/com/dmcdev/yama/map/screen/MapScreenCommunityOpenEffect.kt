package com.dmcdev.yama.map.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.dmcdev.yama.community.PendingCommunityMapOpenRequest
import com.dmcdev.yama.community.resolvePendingCommunityMapOpenAction
import com.dmcdev.yama.draw.MapDrawing

@Composable
internal fun MapScreenCommunityOpenEffect(
    pendingCommunityMapOpenRequest: PendingCommunityMapOpenRequest?,
    activeCanvasRegionId: String?,
    regionNavigationNonce: Int,
    onPublishedCanvasOpenRequested: (
        regionId: String,
        title: String,
        notes: String,
        drawings: List<MapDrawing>,
    ) -> Unit,
    onPendingCommunityMapOpenRequestConsumed: (Int) -> Unit,
) {
    LaunchedEffect(
        pendingCommunityMapOpenRequest,
        activeCanvasRegionId,
        regionNavigationNonce,
    ) {
        val action = resolvePendingCommunityMapOpenAction(
            request = pendingCommunityMapOpenRequest,
            activeCanvasRegionId = activeCanvasRegionId,
        ) ?: return@LaunchedEffect
        onPublishedCanvasOpenRequested(
            action.regionId,
            action.title,
            action.notes,
            action.drawings,
        )
        onPendingCommunityMapOpenRequestConsumed(action.requestToken)
    }
}

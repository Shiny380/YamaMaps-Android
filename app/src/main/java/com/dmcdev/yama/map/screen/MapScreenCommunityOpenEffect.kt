package com.dmcdev.yama.map.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.dmcdev.yama.cloud.PendingTransientMapOpenRequest
import com.dmcdev.yama.cloud.TransientMapOpenTarget
import com.dmcdev.yama.cloud.TransientPlan
import com.dmcdev.yama.cloud.resolvePendingTransientMapOpenRequest

internal fun isTransientPlanOpenReady(
    target: TransientMapOpenTarget.Plan,
    loadedCanvasRegionId: String?,
): Boolean = loadedCanvasRegionId == target.regionId

internal fun shouldAutoOpenSharedPlanInfo(
    notes: String,
    ownerUserId: String?,
    currentUserId: String?,
): Boolean {
    if (notes.isBlank()) return false
    val userId = currentUserId?.takeIf(String::isNotBlank) ?: return false
    return ownerUserId?.takeIf(String::isNotBlank)?.let { it != userId } == true
}

internal fun shouldAutoOpenTransientPlanInfo(
    plan: TransientPlan,
    currentUserId: String?,
    ownedPublishedSlugs: Set<String>,
): Boolean {
    if (plan.notes.isBlank()) return false
    val userId = currentUserId?.takeIf(String::isNotBlank) ?: return false

    plan.cloudOnlyOrigin?.let { origin ->
        val ownerUserId = origin.ownerUserId ?: origin.owner?.userId
        return shouldAutoOpenSharedPlanInfo(
            notes = plan.notes,
            ownerUserId = ownerUserId,
            currentUserId = userId,
        )
    }

    val publishedAuthorUserId = plan.publishedAuthor?.userId
        ?.trim()
        ?.takeIf(String::isNotEmpty)
    if (publishedAuthorUserId != null) {
        return publishedAuthorUserId != userId
    }

    return plan.cloudDocumentId !in ownedPublishedSlugs
}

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

package com.dmcdev.yama.map.screen.route

import android.location.Location
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.draw.calculateLineTrackingResult
import kotlinx.coroutines.flow.collectLatest
import org.maplibre.android.offline.OfflineRegion

internal sealed interface LineTrackingEffectUpdate {
    data object ClearTracking : LineTrackingEffectUpdate
    data object ClearDistances : LineTrackingEffectUpdate
    data object Recalculate : LineTrackingEffectUpdate
}

private data class LineTrackingSnapshot(
    val trackedLineTarget: TrackedLineTarget?,
    val trackedLineDrawing: MapDrawing?,
    val userLocation: Location,
)

@Composable
internal fun MapRouteDisplayLineTrackingEffect(
    routeDisplayState: MapRouteDisplayState,
    userLocation: Location,
    resolveTrackedLineDrawing: () -> MapDrawing?,
    clearTrackedLine: () -> Unit,
) {
    LaunchedEffect(routeDisplayState, resolveTrackedLineDrawing, userLocation) {
        snapshotFlow {
            LineTrackingSnapshot(
                trackedLineTarget = routeDisplayState.trackedLineTarget.value,
                trackedLineDrawing = resolveTrackedLineDrawing(),
                userLocation = userLocation,
            )
        }.collectLatest { snapshot ->
            when (
                val update = resolveLineTrackingEffectUpdate(
                    trackedLineTarget = snapshot.trackedLineTarget,
                    trackedLineDrawing = snapshot.trackedLineDrawing,
                    hasUserLocationFix = snapshot.userLocation.provider != null,
                )
            ) {
                LineTrackingEffectUpdate.ClearTracking -> clearTrackedLine()
                LineTrackingEffectUpdate.ClearDistances -> {
                    routeDisplayState.trackedLineDistances.value = null
                }

                LineTrackingEffectUpdate.Recalculate -> {
                    routeDisplayState.trackedLineDistances.value = calculateLineTrackingResult(
                        drawing = snapshot.trackedLineDrawing ?: return@collectLatest,
                        location = snapshot.userLocation,
                    )
                }
            }
        }
    }
}

internal fun resolveLineTrackingEffectUpdate(
    trackedLineTarget: TrackedLineTarget?,
    trackedLineDrawing: MapDrawing?,
    hasUserLocationFix: Boolean,
): LineTrackingEffectUpdate = when {
    trackedLineTarget == null -> LineTrackingEffectUpdate.ClearDistances
    trackedLineDrawing == null -> LineTrackingEffectUpdate.ClearTracking
    !hasUserLocationFix -> LineTrackingEffectUpdate.ClearDistances
    else -> LineTrackingEffectUpdate.Recalculate
}

@Composable
internal fun MapRouteDisplayPendingOpenEffect(
    routeDisplayState: MapRouteDisplayState,
    offlineRegion: OfflineRegion?,
    activeRecordingRegionId: String?,
    regionNavigationNonce: Int,
    showRoute: (RouteDisplayPayload) -> Unit,
) {
    LaunchedEffect(
        routeDisplayState.pendingRouteDisplayRequest.value,
        offlineRegion?.id,
        activeRecordingRegionId,
        regionNavigationNonce,
    ) {
        when (val pending = routeDisplayState.pendingRouteDisplayRequest.value) {
            null -> Unit
            is PendingRouteDisplayRequest.AwaitOfflineRegion -> {
                val activeOfflineRegionId = offlineRegion?.id
                when {
                    activeOfflineRegionId == pending.targetOfflineRegionId -> {
                        showRoute(pending.payload)
                        routeDisplayState.pendingRouteDisplayRequest.value = null
                    }

                    activeOfflineRegionId == null ||
                            activeOfflineRegionId != pending.originOfflineRegionId -> {
                        routeDisplayState.pendingRouteDisplayRequest.value = null
                    }
                }
            }

            is PendingRouteDisplayRequest.AwaitRecordingRegion -> {
                if (activeRecordingRegionId != pending.targetRegionId) return@LaunchedEffect
                showRoute(pending.payload)
                routeDisplayState.pendingRouteDisplayRequest.value = null
            }
        }
    }
}

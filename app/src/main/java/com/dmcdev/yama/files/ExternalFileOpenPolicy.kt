package com.dmcdev.yama.files

import com.dmcdev.yama.RegionOpenByIdResult
import com.dmcdev.yama.map.screen.route.PendingRouteDisplayRequest
import com.dmcdev.yama.map.screen.route.RouteDisplayPayload
import com.dmcdev.yama.record.RecordedRouteStats
import com.dmcdev.yama.record.RecordedTrackPoint
import com.dmcdev.yama.record.RecordingRegionMetadata
import com.dmcdev.yama.record.SavedRouteRecording

internal data class PendingExternalFileOpenState(
    val pendingRequest: ExternalFileOpenRequest? = null,
    val pendingRequestToken: String? = null,
    val consumedRequestToken: String? = null,
    val showConfirmDialog: Boolean = false,
)

internal data class PendingExternalFileOpenTokenState(
    val pendingRequestToken: String? = null,
    val consumedRequestToken: String? = null,
    val showConfirmDialog: Boolean = false,
)

internal enum class PendingExternalFileOpenGateAction {
    NONE,
    REJECT_SIGN_IN_REQUIRED,
    WAIT_FOR_READINESS,
    SHOW_CONFIRM,
}

internal data class PendingExternalFileOpenGateResult(
    val state: PendingExternalFileOpenState,
    val action: PendingExternalFileOpenGateAction,
)

internal data class ConfirmPendingExternalFileOpenResult(
    val state: PendingExternalFileOpenState,
    val confirmedRequest: ExternalFileOpenRequest?,
)

internal data class ConfirmPendingExternalFileOpenTokenResult(
    val state: PendingExternalFileOpenTokenState,
    val confirmedRequestToken: String?,
)

internal fun enqueuePendingExternalFileOpenToken(
    state: PendingExternalFileOpenTokenState,
    requestToken: String?,
): PendingExternalFileOpenTokenState {
    if (requestToken == null || requestToken == state.consumedRequestToken) {
        return state
    }
    return state.copy(
        pendingRequestToken = requestToken,
        showConfirmDialog = false,
    )
}

internal fun advancePendingExternalFileOpenTokenGate(
    state: PendingExternalFileOpenTokenState,
    userId: String?,
    hasReadyRootRegion: Boolean,
): PendingExternalFileOpenGateResult {
    val requestToken = state.pendingRequestToken
        ?: return PendingExternalFileOpenGateResult(
            PendingExternalFileOpenState(
                pendingRequestToken = state.pendingRequestToken,
                consumedRequestToken = state.consumedRequestToken,
                showConfirmDialog = state.showConfirmDialog,
            ),
            PendingExternalFileOpenGateAction.NONE,
        )
    if (requestToken == state.consumedRequestToken) {
        return PendingExternalFileOpenGateResult(
            PendingExternalFileOpenState(
                pendingRequestToken = state.pendingRequestToken,
                consumedRequestToken = state.consumedRequestToken,
                showConfirmDialog = state.showConfirmDialog,
            ),
            PendingExternalFileOpenGateAction.NONE,
        )
    }
    if (userId == null) {
        return PendingExternalFileOpenGateResult(
            PendingExternalFileOpenState(
                pendingRequestToken = null,
                consumedRequestToken = requestToken,
                showConfirmDialog = false,
            ),
            PendingExternalFileOpenGateAction.REJECT_SIGN_IN_REQUIRED,
        )
    }
    if (!hasReadyRootRegion) {
        return PendingExternalFileOpenGateResult(
            PendingExternalFileOpenState(
                pendingRequestToken = state.pendingRequestToken,
                consumedRequestToken = state.consumedRequestToken,
                showConfirmDialog = state.showConfirmDialog,
            ),
            PendingExternalFileOpenGateAction.WAIT_FOR_READINESS,
        )
    }
    if (!state.showConfirmDialog) {
        return PendingExternalFileOpenGateResult(
            PendingExternalFileOpenState(
                pendingRequestToken = state.pendingRequestToken,
                consumedRequestToken = state.consumedRequestToken,
                showConfirmDialog = true,
            ),
            PendingExternalFileOpenGateAction.SHOW_CONFIRM,
        )
    }
    return PendingExternalFileOpenGateResult(
        PendingExternalFileOpenState(
            pendingRequestToken = state.pendingRequestToken,
            consumedRequestToken = state.consumedRequestToken,
            showConfirmDialog = state.showConfirmDialog,
        ),
        PendingExternalFileOpenGateAction.NONE,
    )
}

internal fun clearPendingExternalFileOpenToken(
    state: PendingExternalFileOpenTokenState,
): PendingExternalFileOpenTokenState {
    return state.copy(
        pendingRequestToken = null,
        consumedRequestToken = state.pendingRequestToken ?: state.consumedRequestToken,
        showConfirmDialog = false,
    )
}

internal fun confirmPendingExternalFileOpenToken(
    state: PendingExternalFileOpenTokenState,
): ConfirmPendingExternalFileOpenTokenResult {
    return ConfirmPendingExternalFileOpenTokenResult(
        state = state.copy(
            pendingRequestToken = null,
            consumedRequestToken = state.pendingRequestToken ?: state.consumedRequestToken,
            showConfirmDialog = false,
        ),
        confirmedRequestToken = state.pendingRequestToken,
    )
}

internal fun enqueuePendingExternalFileOpenRequest(
    state: PendingExternalFileOpenState,
    request: ExternalFileOpenRequest?,
): PendingExternalFileOpenState {
    val tokenState = enqueuePendingExternalFileOpenToken(
        state = PendingExternalFileOpenTokenState(
            pendingRequestToken = state.pendingRequestToken,
            consumedRequestToken = state.consumedRequestToken,
            showConfirmDialog = state.showConfirmDialog,
        ),
        requestToken = request?.requestToken,
    )
    if (request == null || tokenState == PendingExternalFileOpenTokenState(
            pendingRequestToken = state.pendingRequestToken,
            consumedRequestToken = state.consumedRequestToken,
            showConfirmDialog = state.showConfirmDialog,
        )
    ) {
        return state
    }
    return state.copy(pendingRequest = request).copyFromTokenState(tokenState)
}

internal fun advancePendingExternalFileOpenGate(
    state: PendingExternalFileOpenState,
    userId: String?,
    hasReadyRootRegion: Boolean,
): PendingExternalFileOpenGateResult {
    val tokenResult = advancePendingExternalFileOpenTokenGate(
        state = PendingExternalFileOpenTokenState(
            pendingRequestToken = state.pendingRequestToken,
            consumedRequestToken = state.consumedRequestToken,
            showConfirmDialog = state.showConfirmDialog,
        ),
        userId = userId,
        hasReadyRootRegion = hasReadyRootRegion,
    )
    val nextState = state.copyFromTokenState(
        PendingExternalFileOpenTokenState(
            pendingRequestToken = tokenResult.state.pendingRequestToken,
            consumedRequestToken = tokenResult.state.consumedRequestToken,
            showConfirmDialog = tokenResult.state.showConfirmDialog,
        ),
    ).let {
        if (tokenResult.action == PendingExternalFileOpenGateAction.REJECT_SIGN_IN_REQUIRED) {
            it.copy(pendingRequest = null)
        } else {
            it
        }
    }
    return PendingExternalFileOpenGateResult(nextState, tokenResult.action)
}

internal fun clearPendingExternalFileOpenRequest(
    state: PendingExternalFileOpenState,
): PendingExternalFileOpenState {
    val tokenState = clearPendingExternalFileOpenToken(
        PendingExternalFileOpenTokenState(
            pendingRequestToken = state.pendingRequestToken,
            consumedRequestToken = state.consumedRequestToken,
            showConfirmDialog = state.showConfirmDialog,
        ),
    )
    return state.copy(pendingRequest = null).copyFromTokenState(tokenState)
}

internal fun confirmPendingExternalFileOpenRequest(
    state: PendingExternalFileOpenState,
): ConfirmPendingExternalFileOpenResult {
    val tokenResult = confirmPendingExternalFileOpenToken(
        PendingExternalFileOpenTokenState(
            pendingRequestToken = state.pendingRequestToken,
            consumedRequestToken = state.consumedRequestToken,
            showConfirmDialog = state.showConfirmDialog,
        ),
    )
    return ConfirmPendingExternalFileOpenResult(
        state = state.copy(pendingRequest = null).copyFromTokenState(tokenResult.state),
        confirmedRequest = state.pendingRequest,
    )
}

internal fun consumeConfirmedExternalFileOpenRequest(
    confirmedRequest: ExternalFileOpenRequest?,
    requestToken: String,
): ExternalFileOpenRequest? {
    return confirmedRequest?.takeUnless { it.requestToken == requestToken }
}

internal sealed interface ExternalGeoJsonImportAction {
    data object None : ExternalGeoJsonImportAction
    data object OpenTargetRegion : ExternalGeoJsonImportAction
    data class ShowError(val message: String) : ExternalGeoJsonImportAction
}

internal fun resolveExternalGeoJsonImportAction(
    targetRegionId: String,
    activeCanvasRegionId: String?,
    openResult: RegionOpenByIdResult?,
): ExternalGeoJsonImportAction {
    if (targetRegionId == activeCanvasRegionId) {
        return ExternalGeoJsonImportAction.None
    }
    return when (openResult) {
        is RegionOpenByIdResult.Online,
        is RegionOpenByIdResult.Offline -> ExternalGeoJsonImportAction.OpenTargetRegion

        RegionOpenByIdResult.Unresolved -> {
            ExternalGeoJsonImportAction.ShowError("Imported GeoJSON region not available in app.")
        }

        null -> ExternalGeoJsonImportAction.None
    }
}

internal sealed interface ExternalGpxImportAction {
    data class ShowRouteNow(
        val recordingId: String,
        val regionId: String,
        val name: String,
        val recordedDurationMillis: Long?,
        val stats: RecordedRouteStats,
        val points: List<RecordedTrackPoint>,
        val startTrackingOnDisplay: Boolean,
    ) : ExternalGpxImportAction

    data class QueuePendingImportedRoute(
        val request: PendingRouteDisplayRequest.AwaitRecordingRegion,
    ) : ExternalGpxImportAction

    data class QueuePendingOfflineRoute(
        val request: PendingRouteDisplayRequest.AwaitOfflineRegion,
    ) : ExternalGpxImportAction

    data class ShowError(val message: String) : ExternalGpxImportAction
}

internal fun resolveExternalGpxImportAction(
    recordingId: String,
    targetRegionId: String?,
    name: String,
    recordedDurationMillis: Long?,
    stats: RecordedRouteStats,
    points: List<RecordedTrackPoint>,
    openResult: RegionOpenByIdResult?,
    originOfflineRegionId: Long?,
): ExternalGpxImportAction {
    if (targetRegionId.isNullOrBlank()) {
        return ExternalGpxImportAction.ShowError("Imported GPX region not available in app.")
    }
    val payload = RouteDisplayPayload(
        recording = SavedRouteRecording(
            id = recordingId,
            name = name,
            savedAtEpochMs = 0L,
            updatedAtEpochMs = 0L,
            backingFile = java.io.File(recordingId),
            regionMetadata = RecordingRegionMetadata(
                regionId = targetRegionId,
                regionName = null,
                regionSlug = null,
                source = "external_import",
            ),
        ),
        recordingId = recordingId,
        regionId = targetRegionId,
        name = name,
        notes = "",
        recordedDurationMillis = recordedDurationMillis,
        stats = stats,
        points = points,
        startTrackingOnDisplay = false,
    )
    return when (openResult) {
        is RegionOpenByIdResult.Online -> {
            if (openResult.changed) {
                ExternalGpxImportAction.QueuePendingImportedRoute(
                    PendingRouteDisplayRequest.AwaitRecordingRegion(
                        payload = payload,
                        targetRegionId = targetRegionId,
                    ),
                )
            } else {
                ExternalGpxImportAction.ShowRouteNow(
                    recordingId = recordingId,
                    regionId = targetRegionId,
                    name = name,
                    recordedDurationMillis = recordedDurationMillis,
                    stats = stats,
                    points = points,
                    startTrackingOnDisplay = false,
                )
            }
        }

        is RegionOpenByIdResult.Offline -> {
            if (openResult.changed) {
                ExternalGpxImportAction.QueuePendingOfflineRoute(
                    PendingRouteDisplayRequest.AwaitOfflineRegion(
                        payload = payload,
                        originOfflineRegionId = originOfflineRegionId,
                        targetOfflineRegionId = openResult.region.offlineRegion.id,
                    ),
                )
            } else {
                ExternalGpxImportAction.ShowRouteNow(
                    recordingId = recordingId,
                    regionId = targetRegionId,
                    name = name,
                    recordedDurationMillis = recordedDurationMillis,
                    stats = stats,
                    points = points,
                    startTrackingOnDisplay = false,
                )
            }
        }

        RegionOpenByIdResult.Unresolved,
        null -> ExternalGpxImportAction.ShowError("Imported GPX region not available in app.")
    }
}

private fun PendingExternalFileOpenState.copyFromTokenState(
    tokenState: PendingExternalFileOpenTokenState,
): PendingExternalFileOpenState = copy(
    pendingRequestToken = tokenState.pendingRequestToken,
    consumedRequestToken = tokenState.consumedRequestToken,
    showConfirmDialog = tokenState.showConfirmDialog,
)

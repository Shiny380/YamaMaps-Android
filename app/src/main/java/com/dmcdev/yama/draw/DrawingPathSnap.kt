package com.dmcdev.yama.draw

import com.dmcdev.yama.LayerGroup
import com.dmcdev.yama.draw.snap.PathSnapConfig
import com.dmcdev.yama.draw.snap.PathSnapFailureReason
import com.dmcdev.yama.draw.snap.PathSnapRequest
import com.dmcdev.yama.draw.snap.PathSnapResult
import com.dmcdev.yama.draw.snap.SnapAnchor
import com.dmcdev.yama.map.snap.RenderedMapPathSnapper
import org.maplibre.android.maps.MapLibreMap

private const val CONTINUATION_SNAP_SEED_TOLERANCE_METERS = 1.0

internal data class RenderedLayerInfo(
    val layerId: String,
    val typeName: String,
    val visibility: String?,
    val sourceId: String?,
    val sourceLayerId: String?,
)

internal sealed interface TapAddPathAction {
    data class AppendRaw(
        val point: GeoPoint,
    ) : TapAddPathAction

    data class AppendSnapped(
        val points: List<GeoPoint>,
        val anchor: SnapAnchor,
    ) : TapAddPathAction

    data object NoOp : TapAddPathAction
}

internal fun resolveTapAddPathAction(
    selectedTool: DrawingToolMode,
    isPathSnapEnabled: Boolean,
    rawPoint: GeoPoint,
    screenPoint: ScreenPoint,
    previousAnchor: SnapAnchor?,
    snapLayerIds: Set<String>,
    config: PathSnapConfig = PathSnapConfig(),
    snapper: (PathSnapRequest, Set<String>) -> PathSnapResult,
): TapAddPathAction {
    if (!supportsTapPathSnap(selectedTool) || !isPathSnapEnabled || snapLayerIds.isEmpty()) {
        return TapAddPathAction.AppendRaw(rawPoint)
    }

    return when (
        val result = snapper(
            PathSnapRequest(
                rawPoint = rawPoint,
                screenPoint = screenPoint,
                previousAnchor = previousAnchor,
                config = config,
            ),
            snapLayerIds,
        )
    ) {
        is PathSnapResult.Snapped -> TapAddPathAction.AppendSnapped(
            points = result.appendPoints,
            anchor = result.anchor,
        )

        is PathSnapResult.NotSnapped -> when (result.reason) {
            PathSnapFailureReason.NO_CANDIDATE,
            PathSnapFailureReason.TOO_FAR -> TapAddPathAction.AppendRaw(rawPoint)

            PathSnapFailureReason.ZERO_LENGTH_CONTINUATION -> TapAddPathAction.NoOp
        }
    }
}

internal fun supportsTapPathSnap(selectedTool: DrawingToolMode): Boolean =
    selectedTool == DrawingToolMode.LINE || selectedTool == DrawingToolMode.POLYGON

internal fun resolveVisibleRenderedLineLayerIds(
    map: MapLibreMap,
    layerGroups: Map<String, LayerGroup>,
): Set<String> = resolveVisibleRenderedLineLayerIds(layerGroups) { layerId ->
    map.style?.getLayer(layerId)?.toRenderedLayerInfo()
}

internal fun resolveVisibleRenderedLineLayerIds(
    layerGroups: Map<String, LayerGroup>,
    layerInfoResolver: (String) -> RenderedLayerInfo?,
): Set<String> = buildSet {
    layerGroups.values
        .asSequence()
        .filter(LayerGroup::visible)
        .flatMap { group -> group.layers.asSequence().map { layer -> layer.id } }
        .forEach { layerId ->
            val layerInfo = layerInfoResolver(layerId) ?: return@forEach
            if (layerInfo.isVisibleLineLayer()) {
                add(layerId)
            }
        }
}

internal fun seedContinuationPathSnapAnchor(
    tailPoint: GeoPoint,
    map: MapLibreMap,
    snapLayerIds: Set<String>,
    snapper: (PathSnapRequest, Set<String>) -> PathSnapResult = { request, layerIds ->
        RenderedMapPathSnapper(map).snap(request, layerIds)
    },
    config: PathSnapConfig = PathSnapConfig(),
): SnapAnchor? = seedContinuationPathSnapAnchor(
    tailPoint = tailPoint,
    screenProjector = { point ->
        map.projection.toScreenLocation(point.toLatLng()).let { projected ->
            ScreenPoint(projected.x, projected.y)
        }
    },
    snapLayerIds = snapLayerIds,
    snapper = snapper,
    config = config,
)

internal fun seedContinuationPathSnapAnchor(
    tailPoint: GeoPoint,
    screenProjector: (GeoPoint) -> ScreenPoint?,
    snapLayerIds: Set<String>,
    snapper: (PathSnapRequest, Set<String>) -> PathSnapResult = { _, _ ->
        PathSnapResult.NotSnapped(PathSnapFailureReason.NO_CANDIDATE)
    },
    config: PathSnapConfig = PathSnapConfig(),
): SnapAnchor? {
    if (snapLayerIds.isEmpty()) {
        return null
    }

    val projected = screenProjector(tailPoint) ?: return null
    val result = snapper(
        PathSnapRequest(
            rawPoint = tailPoint,
            screenPoint = projected,
            previousAnchor = null,
            config = config,
        ),
        snapLayerIds,
    )

    val snapped = result as? PathSnapResult.Snapped ?: return null
    return snapped.anchor.takeIf {
        segmentDistanceMeters(tailPoint, it.snappedPoint) <= CONTINUATION_SNAP_SEED_TOLERANCE_METERS
    }
}

internal fun shouldShowPathSnapToggle(
    selectedTool: DrawingToolMode,
    canCancelActiveShape: Boolean,
    canCompleteActiveShape: Boolean,
): Boolean = supportsTapPathSnap(selectedTool) || canCancelActiveShape || canCompleteActiveShape

internal fun isPathSnapToggleEnabled(
    selectedTool: DrawingToolMode,
): Boolean = supportsTapPathSnap(selectedTool)

private fun RenderedLayerInfo.isVisibleLineLayer(): Boolean =
    typeName == "LineLayer" &&
            !visibility.equals("none", ignoreCase = true) &&
            !isContourLayer()

private fun RenderedLayerInfo.isContourLayer(): Boolean =
    listOf(layerId, sourceId, sourceLayerId).any(::containsContourToken)

private fun containsContourToken(value: String?): Boolean =
    value?.contains("contour", ignoreCase = true) == true

private fun Any.toRenderedLayerInfo(): RenderedLayerInfo = RenderedLayerInfo(
    layerId = invokeStringGetter(this, "getId").orEmpty(),
    typeName = javaClass.simpleName,
    visibility = invokeStringGetter(this, "getVisibility"),
    sourceId = invokeStringGetter(this, "getSourceId"),
    sourceLayerId = invokeStringGetter(this, "getSourceLayer"),
)

private fun invokeStringGetter(target: Any, methodName: String): String? = runCatching {
    target.javaClass.methods
        .firstOrNull { it.name == methodName && it.parameterCount == 0 }
        ?.invoke(target) as? String
}.getOrNull()

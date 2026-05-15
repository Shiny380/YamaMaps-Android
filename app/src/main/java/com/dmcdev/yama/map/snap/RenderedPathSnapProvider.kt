package com.dmcdev.yama.map.snap

import android.graphics.RectF
import com.dmcdev.yama.draw.GeoPoint
import com.dmcdev.yama.draw.ScreenPoint
import com.dmcdev.yama.draw.snap.PathSnapConfig
import com.dmcdev.yama.draw.snap.SnapCandidateFeature
import com.dmcdev.yama.draw.snap.SnapFeatureRef
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.geojson.Feature
import org.maplibre.geojson.LineString
import java.security.MessageDigest
import kotlin.math.hypot

class RenderedPathSnapProvider internal constructor(
    private val queryClient: RenderedFeatureQueryClient,
    private val layerMetadataResolver: SnapLayerMetadataResolver,
    private val screenProjector: ScreenProjector,
) {
    constructor(map: MapLibreMap) : this(
        queryClient = MapLibreRenderedFeatureQueryClient(map),
        layerMetadataResolver = MapLibreSnapLayerMetadataResolver(map),
        screenProjector = MapLibreScreenProjector(map),
    )

    fun findCandidates(
        screenPoint: ScreenPoint,
        config: PathSnapConfig,
        snapLayerIds: Set<String>,
        layerPriorities: Map<String, Int> = emptyMap(),
    ): List<SnapCandidateFeature> {
        if (snapLayerIds.isEmpty()) {
            debugRenderedPathSnap("RenderedPathSnapProvider: no snap layers")
            return emptyList()
        }

        val queryBox = queryBox(screenPoint, config.queryRadiusPx)
        val candidates = snapLayerIds.toList().flatMap { layerId ->
            val metadata = layerMetadataResolver.resolve(layerId) ?: return@flatMap emptyList()
            queryClient.query(queryBox, layerId).mapNotNull { feature ->
                feature.toCandidate(
                    layerId = layerId,
                    layerPriority = layerPriorities[layerId] ?: 0,
                    screenPoint = screenPoint,
                    metadata = metadata,
                    projector = screenProjector,
                )
            }
        }
        debugRenderedPathSnap(
            "RenderedPathSnapProvider: screen=$screenPoint queryRadius=${config.queryRadiusPx} " +
                    "layers=${snapLayerIds.size} candidates=${candidates.size}",
        )
        candidates.forEachIndexed { index, candidate ->
            debugRenderedPathSnap(
                "RenderedPathSnapProvider: candidate[$index] layer=${candidate.layerId} " +
                        "feature=${candidate.featureRef.stableId} seg=${candidate.segmentIndex} " +
                        "t=${candidate.segmentT} tapPx=${candidate.tapDistancePx} " +
                        "points=${candidate.sourceGeometry.size} snapped=${candidate.snappedPoint}",
            )
        }
        debugRenderedPathSnap(
            "RenderedPathSnapProvider: candidateKeys=" +
                    candidates.map { "${it.layerId}:${it.featureRef.stableId}:${it.segmentIndex}" },
        )
        return candidates
    }
}

class RenderedMapPathSnapper(
    private val provider: RenderedPathSnapProvider,
    private val engine: com.dmcdev.yama.draw.snap.PathSnapEngine =
        com.dmcdev.yama.draw.snap.PathSnapEngine(),
) {
    constructor(map: MapLibreMap) : this(RenderedPathSnapProvider(map))

    fun snap(
        request: com.dmcdev.yama.draw.snap.PathSnapRequest,
        snapLayerIds: Set<String>,
        layerPriorities: Map<String, Int> = emptyMap(),
    ): com.dmcdev.yama.draw.snap.PathSnapResult {
        val candidates = provider.findCandidates(
            screenPoint = request.screenPoint,
            config = request.config,
            snapLayerIds = snapLayerIds,
            layerPriorities = layerPriorities,
        )
        debugRenderedPathSnap(
            "RenderedMapPathSnapper: raw=${request.rawPoint} prev=${request.previousAnchor?.featureRef?.stableId} " +
                    "prevSeg=${request.previousAnchor?.segmentIndex} candidateCount=${candidates.size}",
        )
        return engine.snap(request, candidates)
    }
}

private fun debugRenderedPathSnap(message: String) {
    println("MapScreen $message")
}

internal data class RenderedQueryBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

internal data class SnapLayerMetadata(
    val sourceId: String,
    val sourceLayerId: String?,
)

internal fun interface RenderedFeatureQueryClient {
    fun query(box: RenderedQueryBox, layerId: String): List<Feature>
}

internal fun interface SnapLayerMetadataResolver {
    fun resolve(layerId: String): SnapLayerMetadata?
}

internal fun interface ScreenProjector {
    fun project(point: GeoPoint): ScreenPoint?
}

private class MapLibreRenderedFeatureQueryClient(
    private val map: MapLibreMap,
) : RenderedFeatureQueryClient {
    override fun query(box: RenderedQueryBox, layerId: String): List<Feature> =
        map.queryRenderedFeatures(
            RectF(box.left, box.top, box.right, box.bottom),
            layerId,
        )
}

private class MapLibreSnapLayerMetadataResolver(
    private val map: MapLibreMap,
) : SnapLayerMetadataResolver {
    override fun resolve(layerId: String): SnapLayerMetadata? {
        val layer = map.style?.getLayer(layerId) ?: return null
        val sourceId =
            invokeStringGetter(layer, "getSourceId")?.takeIf { it.isNotBlank() } ?: return null
        val sourceLayerId = invokeStringGetter(layer, "getSourceLayer")?.takeIf { it.isNotBlank() }
        return SnapLayerMetadata(sourceId = sourceId, sourceLayerId = sourceLayerId)
    }
}

private class MapLibreScreenProjector(
    private val map: MapLibreMap,
) : ScreenProjector {
    override fun project(point: GeoPoint): ScreenPoint? = map.projection.toScreenLocation(
        point.toLatLng()
    ).let { projected ->
        ScreenPoint(projected.x, projected.y)
    }
}

private fun queryBox(
    point: ScreenPoint,
    radiusPx: Float,
): RenderedQueryBox = RenderedQueryBox(
    left = point.x - radiusPx,
    top = point.y - radiusPx,
    right = point.x + radiusPx,
    bottom = point.y + radiusPx,
)

private fun Feature.toCandidate(
    layerId: String,
    layerPriority: Int,
    screenPoint: ScreenPoint,
    metadata: SnapLayerMetadata,
    projector: ScreenProjector,
): SnapCandidateFeature? {
    val geometry = geometry() as? LineString ?: return null
    val sourceGeometry = geometry.coordinates().map { point ->
        GeoPoint(latitude = point.latitude(), longitude = point.longitude())
    }
    if (sourceGeometry.size < 2) {
        return null
    }

    val featureRef = buildFeatureRef(
        feature = this,
        sourceGeometry = sourceGeometry,
        metadata = metadata,
    ) ?: return null
    val projectedLine = sourceGeometry.map { point ->
        projector.project(point) ?: return null
    }
    val snappedProjection = projectNearestPoint(
        screenPoint = screenPoint,
        sourceGeometry = sourceGeometry,
        projectedGeometry = projectedLine,
    ) ?: return null

    return SnapCandidateFeature(
        featureRef = featureRef,
        layerId = layerId,
        sourceGeometry = sourceGeometry,
        snappedPoint = snappedProjection.snappedPoint,
        segmentIndex = snappedProjection.segmentIndex,
        segmentT = snappedProjection.segmentT,
        tapDistancePx = snappedProjection.distancePx,
        layerPriority = layerPriority,
    )
}

private fun buildFeatureRef(
    feature: Feature,
    sourceGeometry: List<GeoPoint>,
    metadata: SnapLayerMetadata,
): SnapFeatureRef? {
    val featureId = feature.id()?.takeIf { it.isNotBlank() }
    val coordinateHash = sourceGeometry.coordinateHash()
    val stableId = when {
        featureId != null -> buildString {
            append(metadata.sourceId)
            append('|')
            append(metadata.sourceLayerId.orEmpty())
            append('|')
            append(featureId)
        }

        coordinateHash != null -> buildString {
            append(metadata.sourceId)
            append('|')
            append(metadata.sourceLayerId.orEmpty())
            append('|')
            append(coordinateHash)
        }

        else -> return null
    }

    return SnapFeatureRef(
        sourceId = metadata.sourceId,
        sourceLayerId = metadata.sourceLayerId,
        featureId = featureId,
        coordinateHash = if (featureId == null) coordinateHash else null,
        stableId = stableId,
    )
}

private data class NearestProjectedPoint(
    val snappedPoint: GeoPoint,
    val segmentIndex: Int,
    val segmentT: Double,
    val distancePx: Float,
)

private fun projectNearestPoint(
    screenPoint: ScreenPoint,
    sourceGeometry: List<GeoPoint>,
    projectedGeometry: List<ScreenPoint>,
): NearestProjectedPoint? {
    if (sourceGeometry.size < 2 || projectedGeometry.size != sourceGeometry.size) {
        return null
    }

    var best: NearestProjectedPoint? = null
    projectedGeometry.zipWithNext().forEachIndexed { segmentIndex, (start, end) ->
        val projection = nearestScreenProjection(screenPoint, start, end)
        val snapped = interpolate(
            sourceGeometry[segmentIndex],
            sourceGeometry[segmentIndex + 1],
            projection.t
        )
        val candidate = NearestProjectedPoint(
            snappedPoint = snapped,
            segmentIndex = segmentIndex,
            segmentT = projection.t,
            distancePx = projection.distancePx,
        )
        val currentBest = best
        if (currentBest == null || candidate.distancePx < currentBest.distancePx) {
            best = candidate
        }
    }
    return best
}

private data class SegmentProjection(
    val t: Double,
    val distancePx: Float,
)

private fun nearestScreenProjection(
    point: ScreenPoint,
    start: ScreenPoint,
    end: ScreenPoint,
): SegmentProjection {
    val dx = end.x - start.x
    val dy = end.y - start.y
    if (dx == 0f && dy == 0f) {
        return SegmentProjection(
            t = 0.0,
            distancePx = hypot(point.x - start.x, point.y - start.y),
        )
    }

    val rawT = (
            ((point.x - start.x) * dx) + ((point.y - start.y) * dy)
            ) / ((dx * dx) + (dy * dy))
    val t = rawT.coerceIn(0f, 1f).toDouble()
    val projectedX = start.x + (dx * t.toFloat())
    val projectedY = start.y + (dy * t.toFloat())
    return SegmentProjection(
        t = t,
        distancePx = hypot(point.x - projectedX, point.y - projectedY),
    )
}

private fun interpolate(
    start: GeoPoint,
    end: GeoPoint,
    t: Double,
): GeoPoint = GeoPoint(
    latitude = start.latitude + ((end.latitude - start.latitude) * t),
    longitude = start.longitude + ((end.longitude - start.longitude) * t),
)

private fun List<GeoPoint>.coordinateHash(): String? {
    if (isEmpty()) {
        return null
    }

    val payload = joinToString(separator = ";") { point ->
        "${point.latitude},${point.longitude}"
    }
    val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray())
    return digest.joinToString(separator = "") { byte ->
        "%02x".format(byte.toInt() and 0xff)
    }
}

private fun invokeStringGetter(target: Any, methodName: String): String? = runCatching {
    target.javaClass.methods
        .firstOrNull { it.name == methodName && it.parameterCount == 0 }
        ?.invoke(target) as? String
}.getOrNull()

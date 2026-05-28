package com.dmcdev.yama.draw.snap

import com.dmcdev.yama.draw.GeoPoint
import com.dmcdev.yama.draw.segmentDistanceMeters
import kotlin.math.abs
import kotlin.math.cos

class PathSnapEngine {
    fun snap(
        request: PathSnapRequest,
        candidates: List<SnapCandidateFeature>,
    ): PathSnapResult {
        if (candidates.isEmpty()) {
            debugPathSnap("PathSnapEngine: no candidates")
            return PathSnapResult.NotSnapped(PathSnapFailureReason.NO_CANDIDATE)
        }

        val boundedCandidates = candidates.filter {
            it.tapDistancePx <= request.config.maxSnapDistancePx
        }
        val rejectedByDistance =
            candidates.filterNot { it.tapDistancePx <= request.config.maxSnapDistancePx }
        if (rejectedByDistance.isNotEmpty()) {
            rejectedByDistance.forEachIndexed { index, candidate ->
                debugPathSnap(
                    "PathSnapEngine: rejectedByDistance[$index] ${candidate.debugSummary()} " +
                            "maxPx=${request.config.maxSnapDistancePx}",
                )
            }
        }
        if (boundedCandidates.isEmpty()) {
            debugPathSnap(
                "PathSnapEngine: candidates=${candidates.size} but all too far max=${request.config.maxSnapDistancePx}",
            )
            return PathSnapResult.NotSnapped(PathSnapFailureReason.TOO_FAR)
        }

        val rankedCandidates = rankCandidates(
            candidates = boundedCandidates,
            previousAnchor = request.previousAnchor,
            config = request.config,
        )
        rankedCandidates.forEachIndexed { index, ranked ->
            debugPathSnap(
                "PathSnapEngine: ranked[$index] ${ranked.candidate.debugSummary()} " +
                        "sameFeature=${ranked.sameFeature} adjusted=${ranked.adjustedDistance} " +
                        "layerBonus=${ranked.layerPriorityBonus} sameFeatureBonus=${ranked.sameFeatureBonus}",
            )
        }
        val selected = rankedCandidates.first().candidate
        debugPathSnap(
            "PathSnapEngine: selected ${selected.debugSummary()} " +
                    "reason=lowestAdjustedDistance sameFeature=${request.previousAnchor?.featureRef == selected.featureRef}",
        )
        val snappedMeasure = measureAlongLineMeters(
            points = selected.sourceGeometry,
            segmentIndex = selected.segmentIndex,
            segmentT = selected.segmentT,
        )
        val anchor = SnapAnchor(
            featureRef = selected.featureRef,
            layerId = selected.layerId,
            sourceGeometry = selected.sourceGeometry,
            snappedPoint = selected.snappedPoint,
            segmentIndex = selected.segmentIndex,
            segmentT = selected.segmentT,
            distanceAlongLineMeters = snappedMeasure,
            tapDistancePx = selected.tapDistancePx,
        )

        val previousAnchor = request.previousAnchor
        val continuationStart = previousAnchor
            ?.takeIf { it.featureRef == selected.featureRef }
            ?.let {
                reanchorToGeometry(
                    previousAnchor = it,
                    geometry = selected.sourceGeometry,
                    config = request.config,
                )
            }
        val isContinuousFeature = continuationStart != null
        debugPathSnap(
            "PathSnapEngine: prev=${previousAnchor?.featureRef?.stableId} selected=${selected.featureRef.stableId} " +
                    "continuous=$isContinuousFeature prevSeg=${previousAnchor?.segmentIndex} newSeg=${selected.segmentIndex} " +
                    "prevMeasure=${previousAnchor?.distanceAlongLineMeters} newMeasure=$snappedMeasure " +
                    "tapPx=${selected.tapDistancePx} candidates=${boundedCandidates.size}",
        )
        if (!isContinuousFeature) {
            debugPathSnap(
                "PathSnapEngine: snapped new feature appendCount=1 point=${selected.snappedPoint}",
            )
            return PathSnapResult.Snapped(
                anchor = anchor,
                appendPoints = listOf(selected.snappedPoint),
                distancePx = selected.tapDistancePx,
                continuity = SnapContinuity.NEW_FEATURE,
            )
        }

        if (abs(previousAnchor.distanceAlongLineMeters - snappedMeasure) <=
            request.config.zeroLengthToleranceMeters
        ) {
            debugPathSnap(
                "PathSnapEngine: zero-length continuation prevMeasure=${previousAnchor.distanceAlongLineMeters} newMeasure=$snappedMeasure",
            )
            return PathSnapResult.NotSnapped(PathSnapFailureReason.ZERO_LENGTH_CONTINUATION)
        }

        val appendPoints = buildContinuationDelta(
            previousAnchor = continuationStart,
            currentAnchor = anchor,
        )
        if (appendPoints.isEmpty()) {
            debugPathSnap("PathSnapEngine: continuation delta empty")
            return PathSnapResult.NotSnapped(PathSnapFailureReason.ZERO_LENGTH_CONTINUATION)
        }

        debugPathSnap(
            "PathSnapEngine: followed feature appendCount=${appendPoints.size} appendPoints=$appendPoints",
        )

        return PathSnapResult.Snapped(
            anchor = anchor,
            appendPoints = appendPoints,
            distancePx = selected.tapDistancePx,
            continuity = SnapContinuity.FOLLOWED_FEATURE,
        )
    }

    private fun rankCandidates(
        candidates: List<SnapCandidateFeature>,
        previousAnchor: SnapAnchor?,
        config: PathSnapConfig,
    ): List<RankedCandidate> {
        val rankedCandidates = previousAnchor?.let { anchor ->
            candidates.filter { it.featureRef == anchor.featureRef }
                .takeIf { it.isNotEmpty() }
                ?: candidates
        } ?: candidates

        return rankedCandidates
            .map { candidate ->
                RankedCandidate(
                    candidate = candidate,
                    sameFeature = previousAnchor?.featureRef == candidate.featureRef,
                    adjustedDistance = adjustedDistance(
                        candidate = candidate,
                        previousAnchor = previousAnchor,
                        config = config,
                    ),
                    sameFeatureBonus = if (previousAnchor?.featureRef == candidate.featureRef) {
                        config.sameFeatureDistanceBonusPx
                    } else {
                        0f
                    },
                    layerPriorityBonus = candidate.layerPriority * config.layerPriorityDistanceBonusPx,
                )
            }
            .sortedWith(
                compareBy<RankedCandidate> {
                    it.adjustedDistance
                }.thenByDescending {
                    it.sameFeature
                }.thenByDescending {
                    it.candidate.layerPriority
                }.thenBy {
                    it.candidate.tapDistancePx
                },
            )
    }

    private fun adjustedDistance(
        candidate: SnapCandidateFeature,
        previousAnchor: SnapAnchor?,
        config: PathSnapConfig,
    ): Float {
        var adjusted = candidate.tapDistancePx
        if (previousAnchor?.featureRef == candidate.featureRef) {
            adjusted -= config.sameFeatureDistanceBonusPx
        }
        adjusted -= candidate.layerPriority * config.layerPriorityDistanceBonusPx
        return adjusted
    }
}

private data class RankedCandidate(
    val candidate: SnapCandidateFeature,
    val sameFeature: Boolean,
    val adjustedDistance: Float,
    val sameFeatureBonus: Float,
    val layerPriorityBonus: Float,
)

private fun debugPathSnap(message: String) {
    println("MapScreen $message")
}

private fun SnapCandidateFeature.debugSummary(): String =
    "layer=$layerId feature=${featureRef.stableId} seg=$segmentIndex t=$segmentT tapPx=$tapDistancePx " +
            "priority=$layerPriority points=${sourceGeometry.size} snapped=$snappedPoint"

private fun measureAlongLineMeters(
    points: List<GeoPoint>,
    segmentIndex: Int,
    segmentT: Double,
): Double {
    if (points.size < 2) {
        return 0.0
    }

    var distance = 0.0
    for (index in 0 until segmentIndex) {
        distance += segmentDistanceMeters(points[index], points[index + 1])
    }

    val segmentStart = points[segmentIndex]
    val segmentEnd = points[segmentIndex + 1]
    distance += segmentDistanceMeters(segmentStart, segmentEnd) * segmentT.coerceIn(0.0, 1.0)
    return distance
}

private fun buildContinuationDelta(
    previousAnchor: SnapAnchor,
    currentAnchor: SnapAnchor,
): List<GeoPoint> {
    val points = currentAnchor.sourceGeometry
    val isForward = currentAnchor.distanceAlongLineMeters > previousAnchor.distanceAlongLineMeters
    val appendPoints = mutableListOf<GeoPoint>()

    if (isForward) {
        for (vertexIndex in (previousAnchor.segmentIndex + 1)..currentAnchor.segmentIndex) {
            appendPoints += points[vertexIndex]
        }
    } else {
        for (vertexIndex in previousAnchor.segmentIndex downTo (currentAnchor.segmentIndex + 1)) {
            appendPoints += points[vertexIndex]
        }
    }

    appendPoints += currentAnchor.snappedPoint
    return appendPoints.distinctAdjacent()
}

private fun reanchorToGeometry(
    previousAnchor: SnapAnchor,
    geometry: List<GeoPoint>,
    config: PathSnapConfig,
): SnapAnchor? {
    if (geometry.size < 2) {
        return null
    }

    val reprojection = projectNearestPointOnLine(
        point = previousAnchor.snappedPoint,
        geometry = geometry,
    ) ?: return null

    if (segmentDistanceMeters(previousAnchor.snappedPoint, reprojection.snappedPoint) >
        config.continuityReprojectToleranceMeters
    ) {
        debugPathSnap(
            "PathSnapEngine: continuity reprojection too far prev=${previousAnchor.snappedPoint} " +
                    "reprojected=${reprojection.snappedPoint}",
        )
        return null
    }

    return previousAnchor.copy(
        sourceGeometry = geometry,
        snappedPoint = reprojection.snappedPoint,
        segmentIndex = reprojection.segmentIndex,
        segmentT = reprojection.segmentT,
        distanceAlongLineMeters = measureAlongLineMeters(
            points = geometry,
            segmentIndex = reprojection.segmentIndex,
            segmentT = reprojection.segmentT,
        ),
    )
}

private data class GeoLineProjection(
    val snappedPoint: GeoPoint,
    val segmentIndex: Int,
    val segmentT: Double,
)

private fun projectNearestPointOnLine(
    point: GeoPoint,
    geometry: List<GeoPoint>,
): GeoLineProjection? {
    if (geometry.size < 2) {
        return null
    }

    var best: GeoLineProjection? = null
    var bestDistanceMeters = Double.POSITIVE_INFINITY
    geometry.zipWithNext().forEachIndexed { segmentIndex, (start, end) ->
        val projection = projectPointToSegment(point, start, end)
        val distanceMeters = segmentDistanceMeters(point, projection.snappedPoint)
        if (distanceMeters < bestDistanceMeters) {
            bestDistanceMeters = distanceMeters
            best = projection.copy(segmentIndex = segmentIndex)
        }
    }
    return best
}

private fun projectPointToSegment(
    point: GeoPoint,
    start: GeoPoint,
    end: GeoPoint,
): GeoLineProjection {
    val avgLatitudeRadians = Math.toRadians((start.latitude + end.latitude + point.latitude) / 3.0)
    val metersPerDegreeLongitude = 111_320.0 * cos(avgLatitudeRadians)
    val startX = start.longitude * metersPerDegreeLongitude
    val startY = start.latitude * 111_320.0
    val endX = end.longitude * metersPerDegreeLongitude
    val endY = end.latitude * 111_320.0
    val pointX = point.longitude * metersPerDegreeLongitude
    val pointY = point.latitude * 111_320.0

    val dx = endX - startX
    val dy = endY - startY
    if (dx == 0.0 && dy == 0.0) {
        return GeoLineProjection(
            snappedPoint = start,
            segmentIndex = 0,
            segmentT = 0.0,
        )
    }

    val rawT = (((pointX - startX) * dx) + ((pointY - startY) * dy)) / ((dx * dx) + (dy * dy))
    val t = rawT.coerceIn(0.0, 1.0)
    return GeoLineProjection(
        snappedPoint = interpolate(start, end, t),
        segmentIndex = 0,
        segmentT = t,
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

private fun List<GeoPoint>.distinctAdjacent(): List<GeoPoint> {
    if (isEmpty()) {
        return emptyList()
    }

    val result = ArrayList<GeoPoint>(size)
    for (point in this) {
        if (result.lastOrNull() != point) {
            result += point
        }
    }
    return result
}

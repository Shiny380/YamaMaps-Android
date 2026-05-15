package com.dmcdev.yama.draw.snap

import com.dmcdev.yama.draw.GeoPoint
import com.dmcdev.yama.draw.ScreenPoint

data class PathSnapRequest(
    val rawPoint: GeoPoint,
    val screenPoint: ScreenPoint,
    val previousAnchor: SnapAnchor?,
    val config: PathSnapConfig = PathSnapConfig(),
)

data class PathSnapConfig(
    val queryRadiusPx: Float = 64f,
    val maxSnapDistancePx: Float = 64f,
    val sameFeatureDistanceBonusPx: Float = 8f,
    val layerPriorityDistanceBonusPx: Float = 2f,
    val zeroLengthToleranceMeters: Double = 0.01,
    val continuityReprojectToleranceMeters: Double = 12.0,
)

data class SnapFeatureRef(
    val sourceId: String,
    val sourceLayerId: String?,
    val featureId: String?,
    val coordinateHash: String?,
    val stableId: String,
)

data class SnapAnchor(
    val featureRef: SnapFeatureRef,
    val layerId: String,
    val sourceGeometry: List<GeoPoint>,
    val snappedPoint: GeoPoint,
    val segmentIndex: Int,
    val segmentT: Double,
    val distanceAlongLineMeters: Double,
    val tapDistancePx: Float,
)

data class SnapCandidateFeature(
    val featureRef: SnapFeatureRef,
    val layerId: String,
    val sourceGeometry: List<GeoPoint>,
    val snappedPoint: GeoPoint,
    val segmentIndex: Int,
    val segmentT: Double,
    val tapDistancePx: Float,
    val layerPriority: Int = 0,
)

enum class PathSnapFailureReason {
    NO_CANDIDATE,
    TOO_FAR,
    ZERO_LENGTH_CONTINUATION,
}

enum class SnapContinuity {
    NEW_FEATURE,
    FOLLOWED_FEATURE,
}

sealed interface PathSnapResult {
    data class Snapped(
        val anchor: SnapAnchor,
        val appendPoints: List<GeoPoint>,
        val distancePx: Float,
        val continuity: SnapContinuity,
    ) : PathSnapResult

    data class NotSnapped(
        val reason: PathSnapFailureReason,
    ) : PathSnapResult
}

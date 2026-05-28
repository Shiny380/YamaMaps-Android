package com.dmcdev.yama.draw.snap

import com.dmcdev.yama.draw.GeoPoint
import com.dmcdev.yama.draw.ScreenPoint
import com.dmcdev.yama.draw.segmentDistanceMeters
import org.junit.Assert.assertEquals
import org.junit.Test

class PathSnapEngineTest {
    private val engine = PathSnapEngine()
    private val tolerance = 1e-9

    @Test
    fun firstSnap_returnsIsolatedSnappedPointAndAnchor() {
        val candidate = candidate(
            featureRef = featureRef("trail-1"),
            snappedPoint = point(0.0, 0.5),
            segmentIndex = 0,
            segmentT = 0.5,
            distancePx = 3f,
        )

        val result = engine.snap(
            request = request(),
            candidates = listOf(candidate),
        )

        val snapped = result as PathSnapResult.Snapped
        assertEquals(SnapContinuity.NEW_FEATURE, snapped.continuity)
        assertPointListEquals(listOf(point(0.0, 0.5)), snapped.appendPoints)
        assertEquals(featureRef("trail-1"), snapped.anchor.featureRef)
        assertEquals(0, snapped.anchor.segmentIndex)
        assertEquals(0.5, snapped.anchor.segmentT, tolerance)
    }

    @Test
    fun sameFeatureForwardContinuation_returnsDeltaVertices() {
        val geometry = listOf(
            point(0.0, 0.0),
            point(0.0, 1.0),
            point(0.0, 2.0),
            point(0.0, 3.0),
        )
        val featureRef = featureRef("trail-1")
        val previousAnchor = anchor(
            featureRef = featureRef,
            geometry = geometry,
            snappedPoint = point(0.0, 0.25),
            segmentIndex = 0,
            segmentT = 0.25,
        )
        val currentCandidate = candidate(
            featureRef = featureRef,
            geometry = geometry,
            snappedPoint = point(0.0, 2.5),
            segmentIndex = 2,
            segmentT = 0.5,
            distancePx = 2f,
        )

        val result = engine.snap(
            request = request(previousAnchor = previousAnchor),
            candidates = listOf(currentCandidate),
        )

        val snapped = result as PathSnapResult.Snapped
        assertEquals(SnapContinuity.FOLLOWED_FEATURE, snapped.continuity)
        assertPointListEquals(
            listOf(point(0.0, 1.0), point(0.0, 2.0), point(0.0, 2.5)),
            snapped.appendPoints,
        )
    }

    @Test
    fun sameFeatureReverseContinuation_returnsReversedDeltaVertices() {
        val geometry = listOf(
            point(0.0, 0.0),
            point(0.0, 1.0),
            point(0.0, 2.0),
            point(0.0, 3.0),
        )
        val featureRef = featureRef("trail-1")
        val previousAnchor = anchor(
            featureRef = featureRef,
            geometry = geometry,
            snappedPoint = point(0.0, 2.75),
            segmentIndex = 2,
            segmentT = 0.75,
        )
        val currentCandidate = candidate(
            featureRef = featureRef,
            geometry = geometry,
            snappedPoint = point(0.0, 0.5),
            segmentIndex = 0,
            segmentT = 0.5,
            distancePx = 2f,
        )

        val result = engine.snap(
            request = request(previousAnchor = previousAnchor),
            candidates = listOf(currentCandidate),
        )

        val snapped = result as PathSnapResult.Snapped
        assertEquals(SnapContinuity.FOLLOWED_FEATURE, snapped.continuity)
        assertPointListEquals(
            listOf(point(0.0, 2.0), point(0.0, 1.0), point(0.0, 0.5)),
            snapped.appendPoints,
        )
    }

    @Test
    fun sameFeatureWithChangedGeometry_reprojectsAndReturnsDeltaVertices() {
        val previousGeometry = listOf(
            point(0.0, 0.0),
            point(0.0, 1.0),
            point(0.0, 2.0),
        )
        val currentGeometry = listOf(
            point(0.0, 0.0),
            point(0.0, 0.5),
            point(0.0, 1.0),
            point(0.0, 1.5),
            point(0.0, 2.0),
        )
        val featureRef = featureRef("trail-1")
        val previousAnchor = anchor(
            featureRef = featureRef,
            geometry = previousGeometry,
            snappedPoint = point(0.0, 0.25),
            segmentIndex = 0,
            segmentT = 0.25,
        )
        val currentCandidate = candidate(
            featureRef = featureRef,
            geometry = currentGeometry,
            snappedPoint = point(0.0, 1.75),
            segmentIndex = 3,
            segmentT = 0.5,
            distancePx = 2f,
        )

        val result = engine.snap(
            request = request(previousAnchor = previousAnchor),
            candidates = listOf(currentCandidate),
        )

        val snapped = result as PathSnapResult.Snapped
        assertEquals(SnapContinuity.FOLLOWED_FEATURE, snapped.continuity)
        assertPointListEquals(
            listOf(point(0.0, 0.5), point(0.0, 1.0), point(0.0, 1.5), point(0.0, 1.75)),
            snapped.appendPoints,
        )
    }

    @Test
    fun sameFeatureWithChangedGeometryTooFar_breaksContinuity() {
        val previousAnchor = anchor(
            featureRef = featureRef("trail-1"),
            geometry = listOf(point(0.0, 0.0), point(0.0, 1.0)),
            snappedPoint = point(0.0, 0.25),
            segmentIndex = 0,
            segmentT = 0.25,
        )
        val currentCandidate = candidate(
            featureRef = featureRef("trail-1"),
            geometry = listOf(point(1.0, 0.0), point(1.0, 1.0)),
            snappedPoint = point(1.0, 0.75),
            segmentIndex = 0,
            segmentT = 0.75,
            distancePx = 2f,
        )

        val result = engine.snap(
            request = request(previousAnchor = previousAnchor),
            candidates = listOf(currentCandidate),
        )

        val snapped = result as PathSnapResult.Snapped
        assertEquals(SnapContinuity.NEW_FEATURE, snapped.continuity)
        assertPointListEquals(listOf(point(1.0, 0.75)), snapped.appendPoints)
    }

    @Test
    fun sameFeatureReverseWithChangedGeometry_returnsReversedDeltaVertices() {
        val previousGeometry = listOf(
            point(0.0, 0.0),
            point(0.0, 1.0),
            point(0.0, 2.0),
        )
        val currentGeometry = listOf(
            point(0.0, 0.0),
            point(0.0, 0.5),
            point(0.0, 1.0),
            point(0.0, 1.5),
            point(0.0, 2.0),
        )
        val featureRef = featureRef("trail-1")
        val previousAnchor = anchor(
            featureRef = featureRef,
            geometry = previousGeometry,
            snappedPoint = point(0.0, 1.75),
            segmentIndex = 1,
            segmentT = 0.75,
        )
        val currentCandidate = candidate(
            featureRef = featureRef,
            geometry = currentGeometry,
            snappedPoint = point(0.0, 0.25),
            segmentIndex = 0,
            segmentT = 0.5,
            distancePx = 2f,
        )

        val result = engine.snap(
            request = request(previousAnchor = previousAnchor),
            candidates = listOf(currentCandidate),
        )

        val snapped = result as PathSnapResult.Snapped
        assertEquals(SnapContinuity.FOLLOWED_FEATURE, snapped.continuity)
        assertPointListEquals(
            listOf(point(0.0, 1.5), point(0.0, 1.0), point(0.0, 0.5), point(0.0, 0.25)),
            snapped.appendPoints,
        )
    }

    @Test
    fun featureJump_returnsIsolatedSnappedPointWithNewAnchor() {
        val previousAnchor = anchor(featureRef = featureRef("trail-1"))
        val jumpCandidate = candidate(
            featureRef = featureRef("trail-2"),
            snappedPoint = point(1.0, 0.5),
            distancePx = 4f,
        )

        val result = engine.snap(
            request = request(previousAnchor = previousAnchor),
            candidates = listOf(jumpCandidate),
        )

        val snapped = result as PathSnapResult.Snapped
        assertEquals(SnapContinuity.NEW_FEATURE, snapped.continuity)
        assertPointListEquals(listOf(point(1.0, 0.5)), snapped.appendPoints)
        assertEquals(featureRef("trail-2"), snapped.anchor.featureRef)
    }

    @Test
    fun noCandidate_returnsNoCandidate() {
        val result = engine.snap(
            request = request(),
            candidates = emptyList(),
        )

        assertEquals(
            PathSnapResult.NotSnapped(PathSnapFailureReason.NO_CANDIDATE),
            result,
        )
    }

    @Test
    fun zeroLengthSameFeatureContinuation_returnsZeroLengthContinuation() {
        val featureRef = featureRef("trail-1")
        val previousAnchor = anchor(
            featureRef = featureRef,
            snappedPoint = point(0.0, 0.5),
            segmentIndex = 0,
            segmentT = 0.5,
        )
        val duplicateCandidate = candidate(
            featureRef = featureRef,
            snappedPoint = point(0.0, 0.5),
            segmentIndex = 0,
            segmentT = 0.5,
        )

        val result = engine.snap(
            request = request(previousAnchor = previousAnchor),
            candidates = listOf(duplicateCandidate),
        )

        assertEquals(
            PathSnapResult.NotSnapped(PathSnapFailureReason.ZERO_LENGTH_CONTINUATION),
            result,
        )
    }

    @Test
    fun sameFeatureBonus_beatsSlightlyCloserDifferentFeature() {
        val sameFeature = featureRef("trail-1")
        val previousAnchor = anchor(featureRef = sameFeature)
        val result = engine.snap(
            request = request(
                previousAnchor = previousAnchor,
                config = PathSnapConfig(
                    sameFeatureDistanceBonusPx = 8f,
                    maxSnapDistancePx = 30f,
                ),
            ),
            candidates = listOf(
                candidate(
                    featureRef = sameFeature,
                    snappedPoint = point(0.0, 0.6),
                    distancePx = 9f,
                    segmentT = 0.6,
                ),
                candidate(
                    featureRef = featureRef("trail-2"),
                    snappedPoint = point(1.0, 0.4),
                    distancePx = 4f,
                    geometry = listOf(point(1.0, 0.0), point(1.0, 1.0)),
                ),
            ),
        )

        val snapped = result as PathSnapResult.Snapped
        assertEquals(sameFeature, snapped.anchor.featureRef)
    }

    @Test
    fun sameFeatureAlwaysWinsWhenPresentInQuery() {
        val sameFeature = featureRef("trail-1")
        val previousAnchor = anchor(featureRef = sameFeature)

        val result = engine.snap(
            request = request(
                previousAnchor = previousAnchor,
                config = PathSnapConfig(
                    sameFeatureDistanceBonusPx = 0f,
                    maxSnapDistancePx = 100f,
                ),
            ),
            candidates = listOf(
                candidate(
                    featureRef = sameFeature,
                    snappedPoint = point(0.0, 0.8),
                    distancePx = 40f,
                    segmentT = 0.8,
                ),
                candidate(
                    featureRef = featureRef("trail-2"),
                    snappedPoint = point(1.0, 0.4),
                    distancePx = 2f,
                    geometry = listOf(point(1.0, 0.0), point(1.0, 1.0)),
                ),
            ),
        )

        val snapped = result as PathSnapResult.Snapped
        assertEquals(sameFeature, snapped.anchor.featureRef)
    }

    @Test
    fun higherPriorityLayer_beatsEqualDistanceLowerPriorityLayer() {
        val result = engine.snap(
            request = request(),
            candidates = listOf(
                candidate(
                    featureRef = featureRef("trail-low"),
                    layerId = "low",
                    distancePx = 5f,
                    layerPriority = 0,
                ),
                candidate(
                    featureRef = featureRef("trail-high"),
                    layerId = "high",
                    distancePx = 5f,
                    layerPriority = 2,
                    geometry = listOf(point(1.0, 0.0), point(1.0, 1.0)),
                    snappedPoint = point(1.0, 0.5),
                ),
            ),
        )

        val snapped = result as PathSnapResult.Snapped
        assertEquals("high", snapped.anchor.layerId)
    }

    @Test
    fun candidatesOutsideMaxSnapDistance_returnTooFar() {
        val result = engine.snap(
            request = request(config = PathSnapConfig(maxSnapDistancePx = 5f)),
            candidates = listOf(candidate(distancePx = 6f)),
        )

        assertEquals(
            PathSnapResult.NotSnapped(PathSnapFailureReason.TOO_FAR),
            result,
        )
    }

    private fun request(
        previousAnchor: SnapAnchor? = null,
        config: PathSnapConfig = PathSnapConfig(maxSnapDistancePx = 30f),
    ): PathSnapRequest = PathSnapRequest(
        rawPoint = point(0.0, 0.0),
        screenPoint = ScreenPoint(x = 100f, y = 100f),
        previousAnchor = previousAnchor,
        config = config,
    )

    private fun candidate(
        featureRef: SnapFeatureRef = featureRef("trail-1"),
        layerId: String = "roads",
        geometry: List<GeoPoint> = listOf(point(0.0, 0.0), point(0.0, 1.0)),
        snappedPoint: GeoPoint = point(0.0, 0.5),
        segmentIndex: Int = 0,
        segmentT: Double = 0.5,
        distancePx: Float = 3f,
        layerPriority: Int = 0,
    ): SnapCandidateFeature = SnapCandidateFeature(
        featureRef = featureRef,
        layerId = layerId,
        sourceGeometry = geometry,
        snappedPoint = snappedPoint,
        segmentIndex = segmentIndex,
        segmentT = segmentT,
        tapDistancePx = distancePx,
        layerPriority = layerPriority,
    )

    private fun anchor(
        featureRef: SnapFeatureRef,
        geometry: List<GeoPoint> = listOf(point(0.0, 0.0), point(0.0, 1.0)),
        snappedPoint: GeoPoint = point(0.0, 0.5),
        segmentIndex: Int = 0,
        segmentT: Double = 0.5,
        distancePx: Float = 2f,
    ): SnapAnchor = SnapAnchor(
        featureRef = featureRef,
        layerId = "roads",
        sourceGeometry = geometry,
        snappedPoint = snappedPoint,
        segmentIndex = segmentIndex,
        segmentT = segmentT,
        distanceAlongLineMeters = distanceMeters(geometry, segmentIndex, segmentT),
        tapDistancePx = distancePx,
    )

    private fun featureRef(id: String): SnapFeatureRef = SnapFeatureRef(
        sourceId = "source",
        sourceLayerId = "layer",
        featureId = id,
        coordinateHash = null,
        stableId = "source|layer|$id",
    )

    private fun point(latitude: Double, longitude: Double): GeoPoint = GeoPoint(latitude, longitude)

    private fun distanceMeters(
        geometry: List<GeoPoint>,
        segmentIndex: Int,
        segmentT: Double,
    ): Double {
        var distance = 0.0
        for (index in 0 until segmentIndex) {
            distance += segmentDistanceMeters(geometry[index], geometry[index + 1])
        }
        distance += segmentDistanceMeters(
            geometry[segmentIndex],
            geometry[segmentIndex + 1],
        ) * segmentT
        return distance
    }

    private fun assertPointListEquals(expected: List<GeoPoint>, actual: List<GeoPoint>) {
        assertEquals(expected.size, actual.size)
        expected.zip(actual).forEach { (expectedPoint, actualPoint) ->
            assertEquals(expectedPoint.latitude, actualPoint.latitude, tolerance)
            assertEquals(expectedPoint.longitude, actualPoint.longitude, tolerance)
        }
    }
}

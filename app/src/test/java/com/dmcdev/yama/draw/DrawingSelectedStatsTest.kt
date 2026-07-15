package com.dmcdev.yama.draw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos

class DrawingSelectedStatsTest {
    private val toleranceMeters = 0.75
    private val origin = GeoPoint(latitude = 0.0, longitude = 0.0)

    @Test
    fun lineShorterThanSpacing_stillSamplesStartAndEnd() {
        val end = offsetPoint(origin, eastMeters = 5.0)
        val drawing = lineDrawing(origin, end)

        val samples = sampleLineElevationPoints(drawing)

        assertEquals(2, samples.size)
        assertEquals(0.0, samples.first().distanceMeters, toleranceMeters)
        assertEquals(5.0, samples.last().distanceMeters, toleranceMeters)
        assertEquals(origin, samples.first().point)
        assertEquals(end, samples.last().point)
    }

    @Test
    fun adaptiveSpacing_growsForLongLines() {
        val end = offsetPoint(origin, eastMeters = 200_000.0)
        val drawing = lineDrawing(origin, end)

        val samples = sampleLineElevationPoints(drawing)

        assertTrue(samples.size > 2)
        assertEquals(20.0, samples[1].distanceMeters, toleranceMeters)
    }

    @Test
    fun interpolationAcrossMultipleSegments_keepsMonotonicDistance() {
        val elbow = offsetPoint(origin, eastMeters = 100.0)
        val end = offsetPoint(elbow, northMeters = 100.0)
        val drawing = lineDrawing(origin, elbow, end)

        val samples = sampleLineElevationPoints(
            drawing = drawing,
            samplingConfig = DrawingLineElevationSamplingConfig(
                minimumSpacingMeters = 10.0,
                targetSampleCount = 1_000,
            ),
        )

        assertTrue(samples.zipWithNext().all { (first, second) ->
            second.distanceMeters >= first.distanceMeters
        })
        val sampleAt150 = samples.first { sample ->
            kotlin.math.abs(sample.distanceMeters - 150.0) < toleranceMeters
        }
        assertEquals(50.0, segmentDistanceMeters(elbow, sampleAt150.point), toleranceMeters)
        assertEquals(200.0, samples.last().distanceMeters, toleranceMeters)
    }

    @Test
    fun minorityFailures_stillReturnUsableProfileWhenTwoValidSamplesRemain() {
        val drawing = lineDrawing(
            origin,
            offsetPoint(origin, eastMeters = 20.0),
        )

        val result = buildDrawingLineElevationProfile(
            drawing = drawing,
            samplingConfig = DrawingLineElevationSamplingConfig(
                minimumSpacingMeters = 10.0,
                targetSampleCount = 1_000,
            ),
            queryElevationMeters = { samplePoint ->
                when {
                    samplePoint.longitude == origin.longitude -> 100.0
                    segmentDistanceMeters(
                        samplePoint,
                        offsetPoint(origin, eastMeters = 10.0)
                    ) < 0.5 ->
                        null

                    else -> 110.0
                }
            },
        )

        assertNull(result.failureReason)
        assertNotNull(result.profile)
        assertEquals(1, result.partialFailureCount)
        assertEquals(3, result.totalSampleCount)
        assertEquals(2, result.profile?.samples?.size)
    }

    @Test
    fun majorityFailures_returnExplicitErrorOutcome() {
        val drawing = lineDrawing(
            origin,
            offsetPoint(origin, eastMeters = 20.0),
        )

        val result = buildDrawingLineElevationProfile(
            drawing = drawing,
            samplingConfig = DrawingLineElevationSamplingConfig(
                minimumSpacingMeters = 10.0,
                targetSampleCount = 1_000,
            ),
            queryElevationMeters = { samplePoint ->
                if (samplePoint.longitude == origin.longitude) 100.0 else null
            },
        )

        assertEquals(DrawingLineElevationFailureReason.MajorityQueryFailure, result.failureReason)
        assertNull(result.profile)
    }

    @Test
    fun fewerThanTwoValidSamples_returnNoDataWhenFailuresNotMajority() {
        val drawing = lineDrawing(
            origin,
            offsetPoint(origin, eastMeters = 5.0),
        )

        val result = buildDrawingLineElevationProfile(
            drawing = drawing,
            queryElevationMeters = { samplePoint ->
                if (samplePoint.longitude == origin.longitude) 100.0 else null
            },
        )

        assertEquals(DrawingLineElevationFailureReason.NoData, result.failureReason)
        assertNull(result.profile)
        assertEquals(1, result.partialFailureCount)
        assertEquals(2, result.totalSampleCount)
    }

    @Test
    fun ascentAndDescent_areComputedFromSampledElevations() {
        val drawing = lineDrawing(
            origin,
            offsetPoint(origin, eastMeters = 30.0),
        )

        val result = buildDrawingLineElevationProfile(
            drawing = drawing,
            samplingConfig = DrawingLineElevationSamplingConfig(
                minimumSpacingMeters = 10.0,
                targetSampleCount = 1_000,
            ),
            queryElevationMeters = { samplePoint ->
                when (val distance = samplePointDistance(samplePoint)) {
                    in 0.0..0.5 -> 100.0
                    in 9.5..10.5 -> 120.0
                    in 19.5..20.5 -> 110.0
                    else -> {
                        assertEquals(30.0, distance, toleranceMeters)
                        140.0
                    }
                }
            },
        )

        assertNull(result.failureReason)
        assertEquals(50.0, result.stats.totalAscentMeters, toleranceMeters)
        assertEquals(10.0, result.stats.totalDescentMeters, toleranceMeters)
    }

    @Test
    fun poiBasicStats_showPlaceholderElevationWhenUnavailable() {
        val drawing = MapDrawing(
            id = "1",
            featureType = DrawingFeatureType.POI,
            points = listOf(origin),
        )

        val stats = buildDrawingBasicStats(drawing)

        assertEquals("--", stats.first { it.label == "Elevation" }.value)
    }

    @Test
    fun poiBasicStats_showStoredElevationWhenAvailable() {
        val drawing = MapDrawing(
            id = "1",
            featureType = DrawingFeatureType.POI,
            points = listOf(origin),
        ).withPoiElevationMeters(123.4)

        val stats = buildDrawingBasicStats(drawing)

        assertEquals("123 m", stats.first { it.label == "Elevation" }.value)
    }

    @Test
    fun browseSelectedDrawingStats_excludeTypeAndPointsForLine() {
        val drawing = lineDrawing(
            origin,
            offsetPoint(origin, eastMeters = 25.0),
        )

        val stats = buildBrowseSelectedDrawingStats(
            drawing = drawing,
            selectedPoiDistanceDisplay = null,
        )

        assertEquals(listOf("Distance"), stats.map { it.label })
    }

    @Test
    fun defaultSelectedDrawingStats_keepLegacyPoiRows() {
        val drawing = MapDrawing(
            id = "1",
            featureType = DrawingFeatureType.POI,
            points = listOf(origin),
        )

        val stats = buildDefaultSelectedDrawingStats(
            drawing = drawing,
            selectedPoiDistanceDisplay = "42 m",
        )

        assertEquals(listOf("Type", "Distance", "Elevation", "Lat/Lng"), stats.map { it.label })
    }

    @Test
    fun selectedDrawingNotesPreview_trimsWhitespaceAndDropsBlankText() {
        assertNull(selectedDrawingNotesPreview("  \n  "))
        assertEquals("hello\nworld", selectedDrawingNotesPreview("  hello\nworld  "))
    }

    private fun samplePointDistance(point: GeoPoint): Double = segmentDistanceMeters(origin, point)

    private fun lineDrawing(vararg points: GeoPoint) = MapDrawing(
        id = "1",
        featureType = DrawingFeatureType.LINE,
        points = points.toList(),
    )

    private fun offsetPoint(
        base: GeoPoint,
        eastMeters: Double = 0.0,
        northMeters: Double = 0.0,
    ) = GeoPoint(
        latitude = base.latitude + (northMeters / 111_320.0),
        longitude = base.longitude + (
                eastMeters / (111_320.0 * cos(Math.toRadians(base.latitude)))
                ),
    )
}

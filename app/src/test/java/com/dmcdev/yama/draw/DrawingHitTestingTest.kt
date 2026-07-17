package com.dmcdev.yama.draw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawingHitTestingTest {
    @Test
    fun nearestDrawingBodyHit_returnsNearestDrawing() {
        val drawingA = ProjectedDrawing(
            drawing = MapDrawing(
                id = "1",
                featureType = DrawingFeatureType.LINE,
                points = listOf(GeoPoint(0.0, 0.0), GeoPoint(0.0, 1.0)),
            ),
            points = listOf(ScreenPoint(0f, 0f), ScreenPoint(10f, 0f)),
        )
        val drawingB = ProjectedDrawing(
            drawing = MapDrawing(
                id = "2",
                featureType = DrawingFeatureType.LINE,
                points = listOf(GeoPoint(0.0, 0.0), GeoPoint(0.0, 1.0)),
            ),
            points = listOf(ScreenPoint(0f, 20f), ScreenPoint(10f, 20f)),
        )

        val hit = DrawingHitTesting.nearestDrawingBodyHit(
            tap = ScreenPoint(6f, 2f),
            drawings = listOf(drawingA, drawingB),
        )

        assertEquals(DrawingHitTarget.DrawingBody("1"), hit?.target)
    }

    @Test
    fun locationPuckHit_returnsNullWhenOutsideThreshold() {
        val hit = DrawingHitTesting.locationPuckHit(
            tap = ScreenPoint(100f, 100f),
            puck = ScreenPoint(150f, 150f),
            hitRadiusPx = 20f,
        )

        assertTrue(hit == null)
    }

    @Test
    fun nearestDrawingBodyHit_returnsHitForInteriorTapOnClosedShape() {
        val rectangle = ProjectedDrawing(
            drawing = MapDrawing(
                id = "9",
                featureType = DrawingFeatureType.RECTANGLE,
                points = listOf(
                    GeoPoint(0.0, 0.0),
                    GeoPoint(0.0, 1.0),
                    GeoPoint(1.0, 1.0),
                    GeoPoint(1.0, 0.0),
                ),
            ),
            points = listOf(
                ScreenPoint(0f, 0f),
                ScreenPoint(10f, 0f),
                ScreenPoint(10f, 10f),
                ScreenPoint(0f, 10f),
            ),
        )

        val hit = DrawingHitTesting.nearestDrawingBodyHit(
            tap = ScreenPoint(5f, 5f),
            drawings = listOf(rectangle),
        )

        assertEquals(DrawingHitTarget.DrawingBody("9"), hit?.target)
        assertEquals(0f, hit?.distancePx)
    }

    @Test
    fun nearestDrawingBodyHit_returnsHitForInteriorTapOnPolygon() {
        val polygon = ProjectedDrawing(
            drawing = MapDrawing(
                id = "12",
                featureType = DrawingFeatureType.POLYGON,
                points = listOf(
                    GeoPoint(0.0, 0.0),
                    GeoPoint(0.0, 2.0),
                    GeoPoint(2.0, 1.0),
                ),
            ),
            points = listOf(
                ScreenPoint(0f, 0f),
                ScreenPoint(0f, 20f),
                ScreenPoint(20f, 10f),
            ),
        )

        val hit = DrawingHitTesting.nearestDrawingBodyHit(
            tap = ScreenPoint(6f, 10f),
            drawings = listOf(polygon),
        )

        assertEquals(DrawingHitTarget.DrawingBody("12"), hit?.target)
        assertEquals(0f, hit?.distancePx)
    }

    @Test
    fun nearestHandleHit_prefersClosestParametricHandle() {
        val hit = DrawingHitTesting.nearestHandleHit(
            tap = ScreenPoint(12f, 12f),
            handles = listOf(
                ProjectedHandle(
                    target = DrawingHitTarget.EllipseCenter(drawingId = "5"),
                    point = ScreenPoint(10f, 10f),
                ),
                ProjectedHandle(
                    target = DrawingHitTarget.EllipseAxisHandle(
                        drawingId = "5",
                        axis = EllipseAxis.EAST,
                    ),
                    point = ScreenPoint(50f, 10f),
                ),
            ),
        )

        assertEquals(DrawingHitTarget.EllipseCenter("5"), hit?.target)
    }

    @Test
    fun nearestHandleHit_supportsRotateHandleTargets() {
        val hit = DrawingHitTesting.nearestHandleHit(
            tap = ScreenPoint(42f, 6f),
            handles = listOf(
                ProjectedHandle(
                    target = DrawingHitTarget.EllipseAxisHandle(
                        drawingId = "8",
                        axis = EllipseAxis.NORTH,
                    ),
                    point = ScreenPoint(10f, 10f),
                ),
                ProjectedHandle(
                    target = DrawingHitTarget.ShapeRotateHandle(drawingId = "8"),
                    point = ScreenPoint(40f, 8f),
                ),
            ),
        )

        assertEquals(DrawingHitTarget.ShapeRotateHandle("8"), hit?.target)
    }

    @Test
    fun nearestDrawingBodyHit_returnsHitForPoiPointNearIconCenter() {
        val poi = ProjectedDrawing(
            drawing = MapDrawing(
                id = "20",
                featureType = DrawingFeatureType.POI,
                geometry = SinglePointGeometry(
                    point = GeoPoint(0.0, 0.0),
                ),
            ),
            points = listOf(ScreenPoint(40f, 30f)),
        )

        val hit = DrawingHitTesting.nearestDrawingBodyHit(
            tap = ScreenPoint(52f, 36f),
            drawings = listOf(poi),
        )

        assertEquals(DrawingHitTarget.DrawingBody("20"), hit?.target)
    }

    @Test
    fun nearestDrawingBodyHit_returnsHitForPoiPointWithinExpandedRadius() {
        val poi = ProjectedDrawing(
            drawing = MapDrawing(
                id = "20",
                featureType = DrawingFeatureType.POI,
                geometry = SinglePointGeometry(
                    point = GeoPoint(0.0, 0.0),
                ),
            ),
            points = listOf(ScreenPoint(40f, 30f)),
        )

        val hit = DrawingHitTesting.nearestDrawingBodyHit(
            tap = ScreenPoint(72f, 30f),
            drawings = listOf(poi),
        )

        assertEquals(DrawingHitTarget.DrawingBody("20"), hit?.target)
    }

    @Test
    fun nearestDrawingBodyHit_returnsNullForPoiPointOutsideExpandedHitRadius() {
        val poi = ProjectedDrawing(
            drawing = MapDrawing(
                id = "20",
                featureType = DrawingFeatureType.POI,
                geometry = SinglePointGeometry(
                    point = GeoPoint(0.0, 0.0),
                ),
            ),
            points = listOf(ScreenPoint(40f, 30f)),
        )

        val hit = DrawingHitTesting.nearestDrawingBodyHit(
            tap = ScreenPoint(80f, 70f),
            drawings = listOf(poi),
        )

        assertNull(hit)
    }

    @Test
    fun preferredDrawingBodyHit_prefersPoiOverPolygonInterior() {
        val poi = ProjectedDrawing(
            drawing = MapDrawing(
                id = "poi",
                featureType = DrawingFeatureType.POI,
                geometry = SinglePointGeometry(GeoPoint(0.0, 0.0)),
            ),
            points = listOf(ScreenPoint(40f, 30f)),
        )
        val polygon = ProjectedDrawing(
            drawing = MapDrawing(
                id = "polygon",
                featureType = DrawingFeatureType.POLYGON,
                points = listOf(
                    GeoPoint(0.0, 0.0),
                    GeoPoint(0.0, 2.0),
                    GeoPoint(2.0, 2.0),
                    GeoPoint(2.0, 0.0),
                ),
            ),
            points = listOf(
                ScreenPoint(10f, 10f),
                ScreenPoint(10f, 70f),
                ScreenPoint(70f, 70f),
                ScreenPoint(70f, 10f),
            ),
        )

        val hit = DrawingHitTesting.preferredDrawingBodyHit(
            tap = ScreenPoint(48f, 34f),
            drawings = listOf(polygon, poi),
        )

        assertEquals(DrawingHitTarget.DrawingBody("poi"), hit?.target)
    }

    @Test
    fun preferredDrawingBodyHit_prefersLineOverPolygonInterior() {
        val line = ProjectedDrawing(
            drawing = MapDrawing(
                id = "line",
                featureType = DrawingFeatureType.LINE,
                points = listOf(GeoPoint(0.0, 0.0), GeoPoint(0.0, 1.0)),
            ),
            points = listOf(ScreenPoint(20f, 40f), ScreenPoint(60f, 40f)),
        )
        val polygon = ProjectedDrawing(
            drawing = MapDrawing(
                id = "polygon",
                featureType = DrawingFeatureType.POLYGON,
                points = listOf(
                    GeoPoint(0.0, 0.0),
                    GeoPoint(0.0, 2.0),
                    GeoPoint(2.0, 2.0),
                    GeoPoint(2.0, 0.0),
                ),
            ),
            points = listOf(
                ScreenPoint(10f, 10f),
                ScreenPoint(10f, 70f),
                ScreenPoint(70f, 70f),
                ScreenPoint(70f, 10f),
            ),
        )

        val hit = DrawingHitTesting.preferredDrawingBodyHit(
            tap = ScreenPoint(40f, 58f),
            drawings = listOf(polygon, line),
        )

        assertEquals(DrawingHitTarget.DrawingBody("line"), hit?.target)
    }

    @Test
    fun resolveBrowseDrawingHitTarget_prefersLineSegmentOverPolygonBody() {
        val line = ProjectedDrawing(
            drawing = MapDrawing(
                id = "line",
                featureType = DrawingFeatureType.LINE,
                points = listOf(GeoPoint(0.0, 0.0), GeoPoint(0.0, 1.0)),
            ),
            points = listOf(ScreenPoint(0f, 40f), ScreenPoint(100f, 40f)),
        )
        val polygon = ProjectedDrawing(
            drawing = MapDrawing(
                id = "polygon",
                featureType = DrawingFeatureType.POLYGON,
                points = listOf(
                    GeoPoint(0.0, 0.0),
                    GeoPoint(0.0, 2.0),
                    GeoPoint(2.0, 2.0),
                    GeoPoint(2.0, 0.0),
                ),
            ),
            points = listOf(
                ScreenPoint(10f, 10f),
                ScreenPoint(10f, 70f),
                ScreenPoint(70f, 70f),
                ScreenPoint(70f, 10f),
            ),
        )

        val hit = resolveBrowseDrawingHitTarget(
            projectedDrawings = listOf(polygon, line),
            tap = ScreenPoint(50f, 45f),
        )

        assertEquals(DrawingHitTarget.Segment("line", 0), hit?.target)
    }

    @Test
    fun resolveBrowseDrawingHitTarget_returnsPolygonBodyWhenNoPoiOrLineCandidate() {
        val polygon = ProjectedDrawing(
            drawing = MapDrawing(
                id = "polygon",
                featureType = DrawingFeatureType.POLYGON,
                points = listOf(
                    GeoPoint(0.0, 0.0),
                    GeoPoint(0.0, 2.0),
                    GeoPoint(2.0, 2.0),
                    GeoPoint(2.0, 0.0),
                ),
            ),
            points = listOf(
                ScreenPoint(10f, 10f),
                ScreenPoint(10f, 70f),
                ScreenPoint(70f, 70f),
                ScreenPoint(70f, 10f),
            ),
        )

        val hit = resolveBrowseDrawingHitTarget(
            projectedDrawings = listOf(polygon),
            tap = ScreenPoint(40f, 40f),
        )

        assertEquals(DrawingHitTarget.DrawingBody("polygon"), hit?.target)
    }
}

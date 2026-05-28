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
                id = 1L,
                mode = DrawMode.LINE,
                points = listOf(GeoPoint(0.0, 0.0), GeoPoint(0.0, 1.0)),
            ),
            points = listOf(ScreenPoint(0f, 0f), ScreenPoint(10f, 0f)),
        )
        val drawingB = ProjectedDrawing(
            drawing = MapDrawing(
                id = 2L,
                mode = DrawMode.LINE,
                points = listOf(GeoPoint(0.0, 0.0), GeoPoint(0.0, 1.0)),
            ),
            points = listOf(ScreenPoint(0f, 20f), ScreenPoint(10f, 20f)),
        )

        val hit = DrawingHitTesting.nearestDrawingBodyHit(
            tap = ScreenPoint(6f, 2f),
            drawings = listOf(drawingA, drawingB),
        )

        assertEquals(DrawingHitTarget.DrawingBody(1L), hit?.target)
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
                id = 9L,
                mode = DrawMode.RECTANGLE,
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

        assertEquals(DrawingHitTarget.DrawingBody(9L), hit?.target)
        assertEquals(0f, hit?.distancePx)
    }

    @Test
    fun nearestDrawingBodyHit_returnsHitForInteriorTapOnPolygon() {
        val polygon = ProjectedDrawing(
            drawing = MapDrawing(
                id = 12L,
                mode = DrawMode.POLYGON,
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

        assertEquals(DrawingHitTarget.DrawingBody(12L), hit?.target)
        assertEquals(0f, hit?.distancePx)
    }

    @Test
    fun nearestHandleHit_prefersClosestParametricHandle() {
        val hit = DrawingHitTesting.nearestHandleHit(
            tap = ScreenPoint(12f, 12f),
            handles = listOf(
                ProjectedHandle(
                    target = DrawingHitTarget.EllipseCenter(drawingId = 5L),
                    point = ScreenPoint(10f, 10f),
                ),
                ProjectedHandle(
                    target = DrawingHitTarget.EllipseAxisHandle(
                        drawingId = 5L,
                        axis = EllipseAxis.EAST,
                    ),
                    point = ScreenPoint(50f, 10f),
                ),
            ),
        )

        assertEquals(DrawingHitTarget.EllipseCenter(5L), hit?.target)
    }

    @Test
    fun nearestHandleHit_supportsRotateHandleTargets() {
        val hit = DrawingHitTesting.nearestHandleHit(
            tap = ScreenPoint(42f, 6f),
            handles = listOf(
                ProjectedHandle(
                    target = DrawingHitTarget.EllipseAxisHandle(
                        drawingId = 8L,
                        axis = EllipseAxis.NORTH,
                    ),
                    point = ScreenPoint(10f, 10f),
                ),
                ProjectedHandle(
                    target = DrawingHitTarget.ShapeRotateHandle(drawingId = 8L),
                    point = ScreenPoint(40f, 8f),
                ),
            ),
        )

        assertEquals(DrawingHitTarget.ShapeRotateHandle(8L), hit?.target)
    }

    @Test
    fun nearestDrawingBodyHit_returnsHitForPoiPointNearIconCenter() {
        val poi = ProjectedDrawing(
            drawing = MapDrawing(
                id = 20L,
                mode = DrawMode.POI,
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

        assertEquals(DrawingHitTarget.DrawingBody(20L), hit?.target)
    }

    @Test
    fun nearestDrawingBodyHit_returnsNullForPoiPointOutsideHitRadius() {
        val poi = ProjectedDrawing(
            drawing = MapDrawing(
                id = 20L,
                mode = DrawMode.POI,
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
}

package com.dmcdev.yama.draw

import com.dmcdev.yama.draw.snap.SnapAnchor
import com.dmcdev.yama.draw.snap.SnapFeatureRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawingCanvasStateTest {
    private val coordinateTolerance = 1e-9
    private val geometryToleranceMeters = 1e-6

    private fun linePoint(index: Int): GeoPoint = GeoPoint(
        latitude = -36.0 + (index * 0.001),
        longitude = 148.0 + (index * 0.001),
    )

    private fun snapAnchor(point: GeoPoint = linePoint(1)): SnapAnchor = SnapAnchor(
        featureRef = SnapFeatureRef(
            sourceId = "source",
            sourceLayerId = "layer",
            featureId = "feature",
            coordinateHash = null,
            stableId = "source|layer|feature",
        ),
        layerId = "roads",
        sourceGeometry = listOf(linePoint(0), point),
        snappedPoint = point,
        segmentIndex = 0,
        segmentT = 1.0,
        distanceAlongLineMeters = segmentDistanceMeters(linePoint(0), point),
        tapDistancePx = 4f,
    )

    private fun assertGeoPointEquals(expected: GeoPoint, actual: GeoPoint) {
        assertEquals(expected.latitude, actual.latitude, coordinateTolerance)
        assertEquals(expected.longitude, actual.longitude, coordinateTolerance)
    }

    private fun assertGeoPointListEquals(expected: List<GeoPoint>, actual: List<GeoPoint>) {
        assertEquals(expected.size, actual.size)
        expected.zip(actual).forEach { (expectedPoint, actualPoint) ->
            assertGeoPointEquals(expectedPoint, actualPoint)
        }
    }

    @Test
    fun defaultMode_isHand() {
        val canvas = DrawingCanvasState()

        assertEquals(DrawingToolMode.HAND, canvas.selectedTool)
    }

    @Test
    fun appendPoint_ignoresNearbyPoints() {
        val canvas = DrawingCanvasState()

        canvas.startStroke(GeoPoint(-36.0, 148.0))
        canvas.appendPoint(GeoPoint(-36.0, 148.0))
        canvas.appendPoint(GeoPoint(-36.0, 148.000001))

        assertEquals(1, canvas.activeStroke.size)
    }

    @Test
    fun appendPoints_appendsChunkAndRecordsSingleUndoStep() {
        val canvas = DrawingCanvasState()
        val start = linePoint(0)
        val first = linePoint(1)
        val nearFirst = GeoPoint(first.latitude, first.longitude + 0.000001)
        val second = linePoint(2)

        canvas.setTool(DrawMode.LINE)
        canvas.startStroke(start)
        canvas.appendPoints(listOf(first, nearFirst, second))

        assertEquals(listOf(start, first, second), canvas.activeStroke)

        canvas.undo()
        assertEquals(listOf(start), canvas.activeStroke)

        canvas.undo()
        assertTrue(canvas.activeStroke.isEmpty())
    }

    @Test
    fun cancelFinishModeSwitchAndUndoClearPathSnapAnchor() {
        val canvas = DrawingCanvasState()

        canvas.setTool(DrawMode.LINE)
        canvas.startStroke(linePoint(0))
        canvas.updatePathSnapAnchor(snapAnchor())
        canvas.cancelActiveStroke()
        assertNull(canvas.lastPathSnapAnchor)

        canvas.startStroke(linePoint(0))
        canvas.appendPoint(linePoint(1))
        canvas.updatePathSnapAnchor(snapAnchor(linePoint(1)))
        canvas.finishStroke()
        assertNull(canvas.lastPathSnapAnchor)

        canvas.startStroke(linePoint(0))
        canvas.updatePathSnapAnchor(snapAnchor())
        canvas.setTool(DrawMode.POLYGON)
        assertNull(canvas.lastPathSnapAnchor)

        canvas.startStroke(linePoint(0))
        canvas.updatePathSnapAnchor(snapAnchor())
        canvas.undo()
        assertTrue(canvas.activeStroke.isEmpty())
        assertNull(canvas.lastPathSnapAnchor)
    }

    @Test
    fun undoAndRedoActiveStrokeClearPathSnapAnchorWhenStrokeRemains() {
        val canvas = DrawingCanvasState()

        canvas.setTool(DrawMode.LINE)
        canvas.startStroke(linePoint(0))
        canvas.appendPoints(listOf(linePoint(1), linePoint(2)))
        canvas.updatePathSnapAnchor(snapAnchor(linePoint(2)))

        canvas.undo()

        assertEquals(listOf(linePoint(0)), canvas.activeStroke)
        assertNull(canvas.lastPathSnapAnchor)

        canvas.updatePathSnapAnchor(snapAnchor(linePoint(1)))
        canvas.redo()

        assertEquals(listOf(linePoint(0), linePoint(1), linePoint(2)), canvas.activeStroke)
        assertNull(canvas.lastPathSnapAnchor)
    }

    @Test
    fun finishStroke_addsLineWhenStrokeHasTwoPoints() {
        val canvas = DrawingCanvasState()
        val start = GeoPoint(-36.0, 148.0)
        val end = GeoPoint(-36.0, 148.001)

        canvas.setTool(DrawMode.LINE)
        canvas.startStroke(start)
        canvas.appendPoint(end)
        canvas.finishStroke()

        assertEquals(1, canvas.drawings.size)
        val drawing = canvas.drawings.single()
        assertEquals(DrawingFeatureType.LINE, drawing.featureType)
        assertEquals(
            segmentDistanceMeters(start, end),
            drawing.measurements.lineDistanceMeters ?: 0.0,
            geometryToleranceMeters,
        )
        assertTrue(canvas.activeStroke.isEmpty())
        assertTrue(canvas.canUndo)
        assertFalse(canvas.canRedo)
    }

    @Test
    fun finishStroke_addsPencilStrokeWhenStrokeHasTwoPoints() {
        val canvas = DrawingCanvasState()

        canvas.setTool(DrawMode.LINE)
        canvas.startStroke(GeoPoint(-36.0, 148.0))
        canvas.appendPoint(GeoPoint(-36.0, 148.001))
        canvas.finishStroke()

        assertEquals(1, canvas.drawings.size)
        assertEquals(DrawingFeatureType.LINE, canvas.drawings.single().featureType)
    }

    @Test
    fun finishStroke_discardsSinglePointStroke() {
        val canvas = DrawingCanvasState()

        canvas.startStroke(GeoPoint(-36.0, 148.0))
        canvas.finishStroke()

        assertTrue(canvas.drawings.isEmpty())
        assertFalse(canvas.hasActiveStroke)
        assertFalse(canvas.canUndo)
    }

    @Test
    fun poiMode_placesSinglePointDrawingAndReturnsToHand() {
        val canvas = DrawingCanvasState()
        val point = GeoPoint(-36.0, 148.0)

        canvas.setTool(DrawMode.POI)
        canvas.setColor(DrawingColor.Green)
        canvas.startStroke(point)

        val drawing = canvas.drawings.single()
        assertEquals(DrawingToolMode.HAND, canvas.selectedTool)
        assertEquals(drawing.id, canvas.selectedDrawingId)
        assertEquals(DrawingFeatureType.POI, drawing.featureType)
        assertEquals(DrawingColor.Green, drawing.color)
        assertEquals(SinglePointGeometry(point), drawing.geometry)
        assertTrue(canvas.activeStroke.isEmpty())
        assertFalse(canvas.canCompleteActiveShape)
        assertFalse(canvas.canCancelActiveShape)
    }

    @Test
    fun translatePoi_updatesSinglePointGeometryAndSupportsUndoRedo() {
        val canvas = DrawingCanvasState()
        val point = GeoPoint(-36.0, 148.0)

        canvas.setTool(DrawMode.POI)
        canvas.startStroke(point)
        val drawingId = canvas.drawings.single().id

        canvas.translateDrawing(
            drawingId = drawingId,
            target = DrawingHitTarget.DrawingBody(drawingId),
            deltaLatitude = 0.25,
            deltaLongitude = -0.5,
        )

        val moved = canvas.drawings.single().geometry as SinglePointGeometry
        assertEquals(-35.75, moved.point.latitude, coordinateTolerance)
        assertEquals(147.5, moved.point.longitude, coordinateTolerance)

        canvas.undo()

        val restored = canvas.drawings.single().geometry as SinglePointGeometry
        assertEquals(point.latitude, restored.point.latitude, coordinateTolerance)
        assertEquals(point.longitude, restored.point.longitude, coordinateTolerance)

        canvas.redo()

        val redone = canvas.drawings.single().geometry as SinglePointGeometry
        assertEquals(-35.75, redone.point.latitude, coordinateTolerance)
        assertEquals(147.5, redone.point.longitude, coordinateTolerance)
    }

    @Test
    fun poiMode_hasNoActiveStrokeCompleteOrCancelFlowAfterPlacement() {
        val canvas = DrawingCanvasState()
        val point = GeoPoint(-36.0, 148.0)

        canvas.setTool(DrawMode.POI)
        canvas.startStroke(point)
        val createdDrawing = canvas.drawings.single()

        canvas.finishStroke()
        canvas.cancelActiveStroke()

        assertEquals(listOf(createdDrawing), canvas.drawings)
        assertTrue(canvas.activeStroke.isEmpty())
        assertFalse(canvas.canCompleteActiveShape)
        assertFalse(canvas.canCancelActiveShape)
    }

    @Test
    fun updatePoiElevation_updatesOnlyTargetPoi() {
        val canvas = DrawingCanvasState()
        val poiPoint = GeoPoint(-36.0, 148.0)

        canvas.setTool(DrawMode.POI)
        canvas.startStroke(poiPoint)
        val poiId = canvas.drawings.single().id

        canvas.setTool(DrawMode.LINE)
        canvas.startStroke(linePoint(0))
        canvas.appendPoint(linePoint(1))
        canvas.finishStroke()
        val lineId = canvas.drawings.last().id

        canvas.updatePoiElevation(
            drawingId = poiId,
            elevationMeters = 123.4,
        )

        assertEquals(
            123.4,
            canvas.drawings.first { it.id == poiId }.measurements.poiElevationMeters ?: 0.0,
            geometryToleranceMeters,
        )
        assertNull(canvas.drawings.first { it.id == lineId }.measurements.poiElevationMeters)
    }

    @Test
    fun rectangleMode_commitsClosedFourCornerShape() {
        val state = DrawingCanvasState()

        state.setTool(DrawMode.RECTANGLE)
        state.startStroke(
            point = GeoPoint(latitude = -36.0, longitude = 148.0),
            rotationDegrees = 45.0,
        )
        state.updateDragPoint(GeoPoint(latitude = -35.5, longitude = 148.5))
        val preview = state.activePreviewPoints()
        state.finishStroke()

        val shape = state.drawings.single()
        assertEquals(DrawingFeatureType.RECTANGLE, shape.featureType)
        assertEquals(4, shape.points.size)
        val geometry = shape.geometry as RectangleGeometry
        assertEquals(45.0, geometry.rotationDegrees, coordinateTolerance)
        assertGeoPointListEquals(preview, shape.points)
    }

    @Test
    fun ellipseMode_commitsPolygonApproximation() {
        val state = DrawingCanvasState()

        state.setTool(DrawMode.ELLIPSE)
        state.startStroke(
            point = GeoPoint(latitude = -36.0, longitude = 148.0),
            rotationDegrees = 30.0,
        )
        state.updateDragPoint(GeoPoint(latitude = -35.5, longitude = 148.5))
        val preview = state.activePreviewPoints()
        state.finishStroke()

        val shape = state.drawings.single()
        assertEquals(DrawingFeatureType.ELLIPSE, shape.featureType)
        assertTrue(shape.points.size >= 24)
        val geometry = shape.geometry as EllipseGeometry
        assertEquals(30.0, geometry.rotationDegrees, coordinateTolerance)
        assertGeoPointListEquals(preview, shape.points)
    }

    @Test
    fun updateRectangleCorner_preservesRectangleGeometryAndSupportsUndo() {
        val state = DrawingCanvasState()

        state.setTool(DrawMode.RECTANGLE)
        state.startStroke(
            point = GeoPoint(latitude = -36.0, longitude = 148.0),
            rotationDegrees = 45.0,
        )
        state.updateDragPoint(GeoPoint(latitude = -35.5, longitude = 148.5))
        state.finishStroke()
        val drawingId = state.drawings.single().id
        val original = state.drawings.single().geometry as RectangleGeometry
        val northEast = original.pointFor(RectangleCornerHandle.NORTH_EAST)

        state.updateRectangleCorner(
            drawingId = drawingId,
            corner = RectangleCornerHandle.NORTH_EAST,
            newPoint = GeoPoint(
                latitude = northEast.latitude + (northEast.latitude - original.center.latitude),
                longitude = northEast.longitude + (northEast.longitude - original.center.longitude),
            ),
        )

        val rectangle = state.drawings.single().geometry as RectangleGeometry
        assertEquals(45.0, rectangle.rotationDegrees, coordinateTolerance)
        assertTrue(rectangle.halfWidthMeters > original.halfWidthMeters)
        assertTrue(rectangle.halfHeightMeters > original.halfHeightMeters)

        state.undo()

        val restored = state.drawings.single().geometry as RectangleGeometry
        assertEquals(original.rotationDegrees, restored.rotationDegrees, coordinateTolerance)
        assertEquals(original.halfWidthMeters, restored.halfWidthMeters, geometryToleranceMeters)
        assertEquals(original.halfHeightMeters, restored.halfHeightMeters, geometryToleranceMeters)
    }

    @Test
    fun ellipseHandleAndTranslationUpdatesCanonicalGeometry() {
        val state = DrawingCanvasState()

        state.setTool(DrawMode.ELLIPSE)
        state.startStroke(
            point = GeoPoint(latitude = -36.0, longitude = 148.0),
            rotationDegrees = 30.0,
        )
        state.updateDragPoint(GeoPoint(latitude = -35.5, longitude = 148.5))
        state.finishStroke()
        val drawingId = state.drawings.single().id
        val original = state.drawings.single().geometry as EllipseGeometry
        val eastHandle = original.pointFor(EllipseAxis.EAST)

        state.updateEllipseAxisHandle(
            drawingId = drawingId,
            axis = EllipseAxis.EAST,
            newPoint = GeoPoint(
                latitude = eastHandle.latitude + (eastHandle.latitude - original.center.latitude),
                longitude = eastHandle.longitude + (eastHandle.longitude - original.center.longitude),
            ),
        )
        state.translateDrawing(
            drawingId = drawingId,
            target = DrawingHitTarget.EllipseCenter(drawingId),
            deltaLatitude = 0.1,
            deltaLongitude = -0.2,
        )

        val ellipse = state.drawings.single().geometry as EllipseGeometry
        assertEquals(-35.65, ellipse.center.latitude, coordinateTolerance)
        assertEquals(148.05, ellipse.center.longitude, coordinateTolerance)
        assertEquals(30.0, ellipse.rotationDegrees, coordinateTolerance)
        assertTrue(ellipse.radiusXMeters > original.radiusXMeters)
        assertEquals(original.radiusYMeters, ellipse.radiusYMeters, geometryToleranceMeters)

        state.undo()
        state.undo()

        val restored = state.drawings.single().geometry as EllipseGeometry
        assertEquals(-35.75, restored.center.latitude, coordinateTolerance)
        assertEquals(148.25, restored.center.longitude, coordinateTolerance)
        assertEquals(original.rotationDegrees, restored.rotationDegrees, coordinateTolerance)
        assertEquals(original.radiusXMeters, restored.radiusXMeters, geometryToleranceMeters)
        assertEquals(original.radiusYMeters, restored.radiusYMeters, geometryToleranceMeters)
    }

    @Test
    fun updateShapeRotation_rotatesRectangleAndSupportsUndo() {
        val state = DrawingCanvasState()

        state.setTool(DrawMode.RECTANGLE)
        state.startStroke(
            point = GeoPoint(latitude = -36.0, longitude = 148.0),
            rotationDegrees = 0.0,
        )
        state.updateDragPoint(GeoPoint(latitude = -35.5, longitude = 148.5))
        state.finishStroke()
        val drawingId = state.drawings.single().id
        val original = state.drawings.single().geometry as RectangleGeometry
        val eastPoint = GeoPoint(
            latitude = original.center.latitude,
            longitude = original.pointFor(RectangleCornerHandle.SOUTH_EAST).longitude,
        )

        state.updateShapeRotation(
            drawingId = drawingId,
            newHandlePoint = eastPoint,
        )

        val rotated = state.drawings.single().geometry as RectangleGeometry
        assertEquals(270.0, rotated.rotationDegrees, coordinateTolerance)
        assertGeoPointEquals(original.center, rotated.center)
        assertEquals(original.halfWidthMeters, rotated.halfWidthMeters, geometryToleranceMeters)
        assertEquals(original.halfHeightMeters, rotated.halfHeightMeters, geometryToleranceMeters)

        state.undo()

        val restored = state.drawings.single().geometry as RectangleGeometry
        assertEquals(original.rotationDegrees, restored.rotationDegrees, coordinateTolerance)
        assertEquals(original.halfWidthMeters, restored.halfWidthMeters, geometryToleranceMeters)
        assertEquals(original.halfHeightMeters, restored.halfHeightMeters, geometryToleranceMeters)
    }

    @Test
    fun updateShapeRotation_rotatesEllipseAndSupportsUndo() {
        val state = DrawingCanvasState()

        state.setTool(DrawMode.ELLIPSE)
        state.startStroke(
            point = GeoPoint(latitude = -36.0, longitude = 148.0),
            rotationDegrees = 0.0,
        )
        state.updateDragPoint(GeoPoint(latitude = -35.5, longitude = 148.5))
        state.finishStroke()
        val drawingId = state.drawings.single().id
        val original = state.drawings.single().geometry as EllipseGeometry

        state.updateShapeRotation(
            drawingId = drawingId,
            newHandlePoint = original.pointFor(EllipseAxis.EAST),
        )

        val rotated = state.drawings.single().geometry as EllipseGeometry
        assertEquals(270.0, rotated.rotationDegrees, coordinateTolerance)
        assertGeoPointEquals(original.center, rotated.center)
        assertEquals(original.radiusXMeters, rotated.radiusXMeters, geometryToleranceMeters)
        assertEquals(original.radiusYMeters, rotated.radiusYMeters, geometryToleranceMeters)

        state.undo()

        val restored = state.drawings.single().geometry as EllipseGeometry
        assertEquals(original.rotationDegrees, restored.rotationDegrees, coordinateTolerance)
        assertEquals(original.radiusXMeters, restored.radiusXMeters, geometryToleranceMeters)
        assertEquals(original.radiusYMeters, restored.radiusYMeters, geometryToleranceMeters)
    }

    @Test
    fun polygonMode_requiresAtLeastThreePointsToCommit() {
        val state = DrawingCanvasState()

        state.setTool(DrawMode.POLYGON)
        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.1, longitude = 148.1))
        state.finishStroke()

        assertTrue(state.drawings.isEmpty())

        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.1, longitude = 148.1))
        state.appendPoint(GeoPoint(latitude = -36.2, longitude = 148.2))
        state.finishStroke()

        assertEquals(1, state.drawings.size)
        assertEquals(DrawingFeatureType.POLYGON, state.drawings.single().featureType)
    }

    @Test
    fun polygonBodyTranslation_updatesPointsAndSupportsUndo() {
        val state = DrawingCanvasState()

        state.setTool(DrawMode.POLYGON)
        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.1, longitude = 148.1))
        state.appendPoint(GeoPoint(latitude = -36.2, longitude = 148.0))
        state.finishStroke()
        val drawingId = state.drawings.single().id

        state.translateDrawing(
            drawingId = drawingId,
            target = DrawingHitTarget.DrawingBody(drawingId),
            deltaLatitude = 0.25,
            deltaLongitude = -0.5,
        )

        val translated = state.drawings.single().points
        assertEquals(-35.75, translated[0].latitude, coordinateTolerance)
        assertEquals(147.5, translated[0].longitude, coordinateTolerance)
        assertEquals(-35.85, translated[1].latitude, coordinateTolerance)
        assertEquals(147.6, translated[1].longitude, coordinateTolerance)
        assertEquals(-35.95, translated[2].latitude, coordinateTolerance)
        assertEquals(147.5, translated[2].longitude, coordinateTolerance)

        state.undo()

        val restored = state.drawings.single().points
        assertEquals(-36.0, restored[0].latitude, coordinateTolerance)
        assertEquals(148.0, restored[0].longitude, coordinateTolerance)
        assertEquals(-36.1, restored[1].latitude, coordinateTolerance)
        assertEquals(148.1, restored[1].longitude, coordinateTolerance)
        assertEquals(-36.2, restored[2].latitude, coordinateTolerance)
        assertEquals(148.0, restored[2].longitude, coordinateTolerance)
    }

    @Test
    fun updateDrawingVertex_refreshesMeasurementWhenEditTransactionEnds() {
        val state = DrawingCanvasState()

        state.setTool(DrawMode.LINE)
        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.0, longitude = 148.001))
        state.finishStroke()

        val drawingId = state.drawings.single().id
        val originalDistance = state.drawings.single().measurements.lineDistanceMeters ?: 0.0

        state.beginEditTransaction(DrawingHitTarget.Vertex(drawingId = drawingId, vertexIndex = 1))
        state.updateDrawingVertex(
            drawingId = drawingId,
            vertexIndex = 1,
            newPoint = GeoPoint(latitude = -36.0, longitude = 148.002),
        )

        assertEquals(
            originalDistance,
            state.drawings.single().measurements.lineDistanceMeters ?: 0.0,
            geometryToleranceMeters,
        )

        state.endEditTransaction()

        assertTrue(
            (state.drawings.single().measurements.lineDistanceMeters ?: 0.0) > originalDistance
        )
    }

    @Test
    fun updateDrawingVertex_multipleChangesInEditTransactionUndoAsSingleStep() {
        val state = DrawingCanvasState()

        state.setTool(DrawMode.LINE)
        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.0, longitude = 148.001))
        state.finishStroke()

        val originalDrawing = state.drawings.single()
        val drawingId = originalDrawing.id
        val originalPoints = originalDrawing.points
        val originalDistance = originalDrawing.measurements.lineDistanceMeters ?: 0.0

        state.beginEditTransaction(DrawingHitTarget.Vertex(drawingId = drawingId, vertexIndex = 1))
        state.updateDrawingVertex(
            drawingId = drawingId,
            vertexIndex = 1,
            newPoint = GeoPoint(latitude = -36.0, longitude = 148.002),
        )
        state.updateDrawingVertex(
            drawingId = drawingId,
            vertexIndex = 1,
            newPoint = GeoPoint(latitude = -36.0, longitude = 148.003),
        )

        assertEquals(
            originalDistance,
            state.drawings.single().measurements.lineDistanceMeters ?: 0.0,
            geometryToleranceMeters,
        )

        state.endEditTransaction()

        assertTrue(
            (state.drawings.single().measurements.lineDistanceMeters ?: 0.0) > originalDistance
        )

        state.undo()

        assertGeoPointListEquals(originalPoints, state.drawings.single().points)
        assertEquals(
            originalDistance,
            state.drawings.single().measurements.lineDistanceMeters ?: 0.0,
            geometryToleranceMeters,
        )
    }

    @Test
    fun replaceDrawingPoints_refreshesMeasurementImmediatelyWithoutEditTransaction() {
        val state = DrawingCanvasState()

        state.setTool(DrawMode.POLYGON)
        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.1, longitude = 148.1))
        state.appendPoint(GeoPoint(latitude = -36.2, longitude = 148.0))
        state.finishStroke()

        val drawingId = state.drawings.single().id
        val originalPerimeter = state.drawings.single().measurements.perimeterMeters ?: 0.0

        state.replaceDrawingPoints(
            drawingId = drawingId,
            target = DrawingHitTarget.Segment(drawingId = drawingId, segmentIndex = 0),
            newPoints = listOf(
                GeoPoint(latitude = -36.0, longitude = 148.0),
                GeoPoint(latitude = -36.15, longitude = 148.15),
                GeoPoint(latitude = -36.2, longitude = 148.0),
            ),
        )

        assertTrue(
            (state.drawings.single().measurements.perimeterMeters ?: 0.0) > originalPerimeter
        )
    }

    @Test
    fun clear_removesDrawingsAndActiveStroke() {
        val canvas = DrawingCanvasState()

        canvas.setTool(DrawMode.LINE)
        canvas.startStroke(GeoPoint(-36.0, 148.0))
        canvas.appendPoint(GeoPoint(-36.0, 148.001))
        canvas.finishStroke()
        canvas.startStroke(GeoPoint(-36.1, 148.1))
        canvas.clear()

        assertTrue(canvas.drawings.isEmpty())
        assertTrue(canvas.activeStroke.isEmpty())
        assertTrue(canvas.canUndo)
    }

    @Test
    fun setMode_clearsActiveStrokeWhenSwitchingTools() {
        val state = DrawingCanvasState()

        state.setTool(DrawMode.LINE)
        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.0001, longitude = 148.0001))

        state.setTool(DrawMode.HAND)

        assertEquals(DrawingToolMode.HAND, state.selectedTool)
        assertFalse(state.hasActiveStroke)
        assertFalse(state.hasDrawings)
    }

    @Test
    fun undo_restoresPreviousDrawingState() {
        val state = DrawingCanvasState()

        state.setTool(DrawMode.LINE)
        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.001, longitude = 148.001))
        state.finishStroke()

        state.startStroke(GeoPoint(latitude = -36.1, longitude = 148.1))
        state.appendPoint(GeoPoint(latitude = -36.101, longitude = 148.101))
        state.finishStroke()

        state.undo()

        assertEquals(1, state.drawings.size)
        assertTrue(state.canUndo)
        assertTrue(state.canRedo)
    }

    @Test
    fun undo_redo_workWithinLineInProgress() {
        val state = DrawingCanvasState()

        state.setTool(DrawMode.LINE)
        state.appendPoint(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.1, longitude = 148.1))
        state.appendPoint(GeoPoint(latitude = -36.2, longitude = 148.2))

        state.undo()
        assertEquals(2, state.activeStroke.size)
        assertTrue(state.canRedo)

        state.redo()
        assertEquals(3, state.activeStroke.size)
    }

    @Test
    fun activeStrokeVertexEdit_undoRedoTracksSingleDragForLine() {
        val state = DrawingCanvasState()
        val originalMiddle = GeoPoint(latitude = -36.1, longitude = 148.1)
        val draggedMiddle = GeoPoint(latitude = -36.15, longitude = 148.12)
        val finalMiddle = GeoPoint(latitude = -36.2, longitude = 148.14)

        state.setTool(DrawMode.LINE)
        state.appendPoint(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(originalMiddle)
        state.appendPoint(GeoPoint(latitude = -36.3, longitude = 148.3))

        state.beginActiveStrokeEdit()
        state.updateActiveStrokeVertex(vertexIndex = 1, newPoint = draggedMiddle)
        state.updateActiveStrokeVertex(vertexIndex = 1, newPoint = finalMiddle)

        assertGeoPointEquals(finalMiddle, state.activeStroke[1])

        state.undo()
        assertGeoPointEquals(originalMiddle, state.activeStroke[1])

        state.redo()
        assertGeoPointEquals(finalMiddle, state.activeStroke[1])
    }

    @Test
    fun freehandHistoryGroup_undoRedoRemovesWholeRun() {
        val state = DrawingCanvasState()
        val start = GeoPoint(latitude = -36.0, longitude = 148.0)
        val anchor = GeoPoint(latitude = -36.1, longitude = 148.1)
        val freehandPoints = listOf(
            GeoPoint(latitude = -36.2, longitude = 148.2),
            GeoPoint(latitude = -36.3, longitude = 148.3),
            GeoPoint(latitude = -36.4, longitude = 148.4),
        )

        state.setTool(DrawMode.LINE)
        state.startStroke(start)
        state.appendPoint(anchor)
        state.beginFreehandHistoryGroup()
        freehandPoints.forEach(state::appendPoint)
        state.endFreehandHistoryGroup()

        assertGeoPointListEquals(listOf(start, anchor) + freehandPoints, state.activeStroke)

        state.undo()
        assertGeoPointListEquals(listOf(start, anchor), state.activeStroke)
        assertTrue(state.canRedo)

        state.redo()
        assertGeoPointListEquals(listOf(start, anchor) + freehandPoints, state.activeStroke)
    }

    @Test
    fun freehandHistoryGroup_separateRunsCreateSeparateUndoSteps() {
        val state = DrawingCanvasState()
        val start = GeoPoint(latitude = -36.0, longitude = 148.0)
        val anchor = GeoPoint(latitude = -36.1, longitude = 148.1)
        val runOne = listOf(
            GeoPoint(latitude = -36.2, longitude = 148.2),
            GeoPoint(latitude = -36.3, longitude = 148.3),
        )
        val runTwo = listOf(
            GeoPoint(latitude = -36.4, longitude = 148.4),
            GeoPoint(latitude = -36.5, longitude = 148.5),
        )

        state.setTool(DrawMode.LINE)
        state.startStroke(start)
        state.appendPoint(anchor)

        state.beginFreehandHistoryGroup()
        runOne.forEach(state::appendPoint)
        state.endFreehandHistoryGroup()

        state.beginFreehandHistoryGroup()
        runTwo.forEach(state::appendPoint)
        state.endFreehandHistoryGroup()

        state.undo()
        assertGeoPointListEquals(listOf(start, anchor) + runOne, state.activeStroke)

        state.undo()
        assertGeoPointListEquals(listOf(start, anchor), state.activeStroke)
    }

    @Test
    fun appendPoint_afterFreehandHistoryGroupFallsBackToSingleStepUndo() {
        val state = DrawingCanvasState()
        val start = GeoPoint(latitude = -36.0, longitude = 148.0)
        val anchor = GeoPoint(latitude = -36.1, longitude = 148.1)
        val freehandPoint = GeoPoint(latitude = -36.2, longitude = 148.2)
        val manualPoint = GeoPoint(latitude = -36.3, longitude = 148.3)

        state.setTool(DrawMode.LINE)
        state.startStroke(start)
        state.appendPoint(anchor)
        state.beginFreehandHistoryGroup()
        state.appendPoint(freehandPoint)
        state.endFreehandHistoryGroup()

        state.appendPoint(manualPoint)

        state.undo()
        assertGeoPointListEquals(listOf(start, anchor, freehandPoint), state.activeStroke)

        state.undo()
        assertGeoPointListEquals(listOf(start, anchor), state.activeStroke)
    }

    @Test
    fun finishStroke_usesEditedActiveStrokeVerticesForPolygon() {
        val state = DrawingCanvasState()
        val editedFirst = GeoPoint(latitude = -35.95, longitude = 148.02)

        state.setTool(DrawMode.POLYGON)
        state.appendPoint(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.1, longitude = 148.1))
        state.appendPoint(GeoPoint(latitude = -36.2, longitude = 148.0))

        state.beginActiveStrokeEdit()
        state.updateActiveStrokeVertex(vertexIndex = 0, newPoint = editedFirst)
        state.finishStroke()

        assertEquals(1, state.drawings.size)
        assertGeoPointEquals(editedFirst, state.drawings.single().points.first())
    }

    @Test
    fun appendPoint_afterUndo_clearsInProgressRedoHistory() {
        val state = DrawingCanvasState()

        state.setTool(DrawMode.POLYGON)
        state.appendPoint(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.1, longitude = 148.1))
        state.appendPoint(GeoPoint(latitude = -36.2, longitude = 148.2))

        state.undo()
        assertTrue(state.canRedo)

        state.appendPoint(GeoPoint(latitude = -36.3, longitude = 148.3))

        assertFalse(state.canRedo)
        assertEquals(3, state.activeStroke.size)
    }

    @Test
    fun undo_pastStartOfInProgressLineFallsBackToNormalHistory() {
        val state = DrawingCanvasState()

        state.setTool(DrawMode.LINE)
        state.appendPoint(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.1, longitude = 148.1))
        state.finishStroke()

        state.appendPoint(GeoPoint(latitude = -36.2, longitude = 148.2))
        state.appendPoint(GeoPoint(latitude = -36.3, longitude = 148.3))

        state.undo()
        assertEquals(1, state.activeStroke.size)
        assertEquals(1, state.drawings.size)

        state.undo()
        assertTrue(state.activeStroke.isEmpty())
        assertEquals(1, state.drawings.size)

        state.undo()
        assertTrue(state.drawings.isEmpty())
    }

    @Test
    fun redo_reappliesUndoneDrawingState() {
        val state = DrawingCanvasState()

        state.setTool(DrawMode.LINE)
        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.001, longitude = 148.001))
        state.finishStroke()
        state.clear()
        state.undo()

        state.redo()

        assertTrue(state.drawings.isEmpty())
        assertTrue(state.canUndo)
        assertFalse(state.canRedo)
    }

    @Test
    fun deleteSelectedDrawing_removesOnlySelectionAndSupportsUndo() {
        val state = DrawingCanvasState()
        state.setTool(DrawMode.POI)
        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        val selectedDrawingId = state.selectedDrawingId ?: error("Expected selected drawing.")

        state.setTool(DrawMode.POI)
        state.startStroke(GeoPoint(latitude = -36.1, longitude = 148.1))
        val remainingDrawingId = state.selectedDrawingId ?: error("Expected selected drawing.")

        state.selectDrawing(selectedDrawingId)
        state.deleteSelectedDrawing()

        assertEquals(listOf(remainingDrawingId), state.drawings.map(MapDrawing::id))
        assertNull(state.selectedDrawingId)

        state.undo()

        assertEquals(
            listOf(selectedDrawingId, remainingDrawingId),
            state.drawings.map(MapDrawing::id)
        )
        assertNull(state.selectedDrawingId)

        state.deleteSelectedDrawing()
        assertEquals(
            listOf(selectedDrawingId, remainingDrawingId),
            state.drawings.map(MapDrawing::id)
        )
    }

    @Test
    fun loadCanvas_resetsUndoRedoHistory() {
        val state = DrawingCanvasState()

        state.setTool(DrawMode.LINE)
        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.0001, longitude = 148.0001))
        state.finishStroke()

        state.loadCanvas(
            savedDrawings = listOf(
                MapDrawing(
                    id = "8",
                    featureType = DrawingFeatureType.LINE,
                    points = listOf(
                        GeoPoint(latitude = -35.0, longitude = 149.0),
                        GeoPoint(latitude = -35.0001, longitude = 149.0001),
                    ),
                )
            )
        )

        assertEquals(1, state.drawings.size)
        assertEquals("8", state.drawings.single().id)
        assertFalse(state.canUndo)
        assertFalse(state.canRedo)
    }

    @Test
    fun clear_withResetHistoryClearsUndoRedoStacks() {
        val state = DrawingCanvasState()

        state.setTool(DrawMode.LINE)
        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.0001, longitude = 148.0001))
        state.finishStroke()

        state.clear(resetHistory = true)

        assertTrue(state.drawings.isEmpty())
        assertFalse(state.canUndo)
        assertFalse(state.canRedo)
    }

    @Test
    fun shapeActionCapabilities_areEnabledOnlyForLineAndPolygon() {
        val state = DrawingCanvasState()

        state.setTool(DrawMode.LINE)
        state.appendPoint(GeoPoint(latitude = -36.0, longitude = 148.0))
        assertTrue(state.canCancelActiveShape)
        assertFalse(state.canCompleteActiveShape)
        state.appendPoint(GeoPoint(latitude = -36.1, longitude = 148.1))
        assertTrue(state.canCompleteActiveShape)

        state.setTool(DrawMode.POLYGON)
        state.appendPoint(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.1, longitude = 148.1))
        assertFalse(state.canCompleteActiveShape)
        state.appendPoint(GeoPoint(latitude = -36.2, longitude = 148.2))
        assertTrue(state.canCompleteActiveShape)

        state.setTool(DrawMode.RECTANGLE)
        state.startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.updateDragPoint(GeoPoint(latitude = -35.9, longitude = 148.1))
        assertFalse(state.canCancelActiveShape)
        assertFalse(state.canCompleteActiveShape)
    }

    @Test
    fun undoHistory_isBoundedToMostRecentEntries() {
        val state = DrawingCanvasState()

        state.setTool(DrawMode.LINE)
        repeat(105) { index ->
            state.startStroke(linePoint(index))
            state.appendPoint(linePoint(index + 1))
            state.finishStroke()
        }

        repeat(100) {
            state.undo()
        }

        assertFalse(state.canUndo)
        assertEquals(5, state.drawings.size)
    }

    @Test
    fun activeStrokeHistory_isBoundedToMostRecentEntries() {
        val state = DrawingCanvasState()
        state.setTool(DrawMode.LINE)

        repeat(205) { index ->
            state.appendPoint(linePoint(index))
        }

        repeat(200) {
            state.undo()
        }

        assertEquals(5, state.activeStroke.size)
        assertTrue(state.canUndo)
        assertTrue(state.canRedo)
    }

    @Test
    fun setMode_clearsSelectionState() {
        val state = DrawingCanvasState()

        state.setTool(DrawMode.LINE)
        state.startStroke(GeoPoint(-36.0, 148.0))
        state.appendPoint(GeoPoint(-36.0, 148.01))
        state.finishStroke()
        val drawingId = state.drawings.single().id
        state.selectDrawing(drawingId)

        state.setTool(DrawMode.LINE)

        assertEquals(null, state.selectedDrawingId)
        assertEquals(null, state.selectedHitTarget)
    }

    @Test
    fun loadCanvas_clearsSelectionState() {
        val state = DrawingCanvasState()

        state.setTool(DrawMode.LINE)
        state.startStroke(GeoPoint(-36.0, 148.0))
        state.appendPoint(GeoPoint(-36.0, 148.01))
        state.finishStroke()
        state.selectDrawing(state.drawings.single().id)

        state.loadCanvas(savedDrawings = emptyList())

        assertEquals(null, state.selectedDrawingId)
    }

    @Test
    fun selectDrawing_keepsSelectedModeInHandMode() {
        val state = DrawingCanvasState()

        state.loadCanvas(
            savedDrawings = listOf(
                MapDrawing(
                    id = "12",
                    featureType = DrawingFeatureType.POLYGON,
                    points = listOf(linePoint(0), linePoint(1), linePoint(2)),
                )
            ),
            selectedTool = DrawingToolMode.HAND,
        )

        state.selectDrawing("12")

        assertEquals(DrawingToolMode.HAND, state.selectedTool)
        assertEquals("12", state.selectedDrawingId)
    }

    @Test
    fun selectDrawing_switchesSelectedColorToDrawingColor() {
        val state = DrawingCanvasState()

        state.loadCanvas(
            savedDrawings = listOf(
                MapDrawing(
                    id = "12",
                    featureType = DrawingFeatureType.POLYGON,
                    points = listOf(linePoint(0), linePoint(1), linePoint(2)),
                    color = DrawingColor.Blue,
                )
            ),
            selectedTool = DrawingToolMode.HAND,
        )

        state.selectDrawing("12")

        assertEquals(DrawingColor.Blue, state.selectedColor)
    }

    @Test
    fun setColor_updatesSelectedDrawingColorAndSupportsUndoRedo() {
        val state = DrawingCanvasState()
        state.setTool(DrawMode.LINE)
        state.startStroke(GeoPoint(-36.0, 148.0))
        state.appendPoint(GeoPoint(-36.0, 148.01))
        state.finishStroke()
        val drawingId = state.drawings.single().id
        state.selectDrawing(drawingId)

        state.setColor(DrawingColor.Green)

        assertEquals(DrawingColor.Green, state.drawings.single().color)
        assertEquals(DrawingColor.Green, state.selectedColor)

        state.undo()

        assertEquals(DrawingColor.Red, state.drawings.single().color)
        assertEquals(DrawingColor.Red, state.selectedColor)
        assertEquals(drawingId, state.selectedDrawingId)

        state.redo()

        assertEquals(DrawingColor.Green, state.drawings.single().color)
        assertEquals(DrawingColor.Green, state.selectedColor)
        assertEquals(drawingId, state.selectedDrawingId)
    }

    @Test
    fun setColor_preservesDrawingInfo() {
        val state = DrawingCanvasState()
        val drawing = MapDrawing(
            id = "11",
            featureType = DrawingFeatureType.LINE,
            points = listOf(linePoint(0), linePoint(1)),
            info = CanvasInfo(
                title = "Ridge path",
                notes = "keep for export",
            ),
        )
        state.loadCanvas(listOf(drawing))
        state.selectDrawing(drawing.id)

        state.setColor(DrawingColor.Green)

        val updatedDrawing = state.drawings.single()
        assertEquals("Ridge path", updatedDrawing.name)
        assertEquals("keep for export", updatedDrawing.notes)
    }

    @Test
    fun setColor_withoutSelectionLeavesExistingDrawingsUnchanged() {
        val state = DrawingCanvasState()
        state.setTool(DrawMode.LINE)
        state.startStroke(GeoPoint(-36.0, 148.0))
        state.appendPoint(GeoPoint(-36.0, 148.01))
        state.finishStroke()

        state.setColor(DrawingColor.Black)

        assertEquals(DrawingColor.Red, state.drawings.single().color)
        assertEquals(DrawingColor.Black, state.selectedColor)
    }

    @Test
    fun updateDrawingInfo_updatesSelectedDrawingAndSupportsUndo() {
        val state = DrawingCanvasState()
        val drawing = MapDrawing(
            id = "12",
            featureType = DrawingFeatureType.LINE,
            points = listOf(linePoint(0), linePoint(1)),
        )
        state.loadCanvas(listOf(drawing))
        state.selectDrawing(drawing.id)

        state.updateDrawingInfo(
            drawingId = drawing.id,
            title = "Ridge path",
            notes = "windy section",
        )

        assertEquals("Ridge path", state.drawings.single().name)
        assertEquals("windy section", state.drawings.single().notes)

        state.undo()

        assertEquals("", state.drawings.single().name)
        assertEquals("", state.drawings.single().notes)
    }

    @Test
    fun updateDrawingVertex_preservesDrawingInfo() {
        val state = DrawingCanvasState()
        val drawing = MapDrawing(
            id = "13",
            featureType = DrawingFeatureType.LINE,
            points = listOf(linePoint(0), linePoint(1)),
            info = CanvasInfo(
                title = "Ridge path",
                notes = "keep during geometry edit",
            ),
        )
        state.loadCanvas(listOf(drawing))

        state.updateDrawingVertex(
            drawingId = drawing.id,
            vertexIndex = 1,
            newPoint = linePoint(2),
        )

        val updatedDrawing = state.drawings.single()
        assertEquals("Ridge path", updatedDrawing.name)
        assertEquals("keep during geometry edit", updatedDrawing.notes)
        assertEquals(linePoint(2), updatedDrawing.points[1])
    }

    @Test
    fun updateDrawingVertex_mutatesVertexAndUndoRestoresPreviousPoint() {
        val state = DrawingCanvasState()
        state.setTool(DrawMode.LINE)
        state.appendPoint(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.1, longitude = 148.1))
        state.finishStroke()
        val drawingId = state.drawings.single().id

        state.updateDrawingVertex(
            drawingId = drawingId,
            vertexIndex = 1,
            newPoint = GeoPoint(latitude = -36.2, longitude = 148.2),
        )

        assertEquals(
            GeoPoint(latitude = -36.2, longitude = 148.2),
            state.drawings.single().points[1]
        )
        state.undo()
        assertEquals(
            GeoPoint(latitude = -36.1, longitude = 148.1),
            state.drawings.single().points[1]
        )
    }

    @Test
    fun replaceDrawingPoints_updatesGeometryAndSupportsUndo() {
        val state = DrawingCanvasState()
        state.setTool(DrawMode.POLYGON)
        state.appendPoint(GeoPoint(latitude = -36.0, longitude = 148.0))
        state.appendPoint(GeoPoint(latitude = -36.1, longitude = 148.1))
        state.appendPoint(GeoPoint(latitude = -36.0, longitude = 148.2))
        state.finishStroke()
        val drawingId = state.drawings.single().id

        val newPoints = listOf(
            GeoPoint(latitude = -35.9, longitude = 148.0),
            GeoPoint(latitude = -36.0, longitude = 148.1),
            GeoPoint(latitude = -35.9, longitude = 148.2),
        )
        state.replaceDrawingPoints(
            drawingId = drawingId,
            target = DrawingHitTarget.DrawingBody(drawingId),
            newPoints = newPoints,
        )

        assertEquals(newPoints, state.drawings.single().points)
        state.undo()
        assertFalse(state.drawings.single().points == newPoints)
    }

    @Test
    fun beginContinuation_fromLineEndExtendsExistingLine() {
        val state = DrawingCanvasState()
        val points = listOf(linePoint(0), linePoint(1), linePoint(2))

        state.loadCanvas(
            savedDrawings = listOf(
                MapDrawing(
                    id = "3",
                    featureType = DrawingFeatureType.LINE,
                    points = points,
                )
            ),
            selectedTool = DrawingToolMode.LINE,
        )

        val continuationTarget = DrawingHitTarget.Endpoint(drawingId = "3", endpointIndex = 2)
        assertFalse(state.beginContinuation(continuationTarget))

        state.selectDrawing(drawingId = "3")
        val started = state.beginContinuation(
            continuationTarget
        )

        assertTrue(started)
        assertEquals(DrawingToolMode.LINE, state.selectedTool)
        assertEquals(points, state.activeStroke)
        assertEquals("3", state.continuedDrawingSession?.sourceDrawingId)
        assertEquals(null, state.selectedDrawingId)
        assertEquals(null, state.selectedHitTarget)

        val extension = linePoint(3)
        state.appendPoint(extension)
        state.finishStroke()

        assertEquals(1, state.drawings.size)
        assertEquals(points + extension, state.drawings.single().points)
        assertFalse(state.hasActiveStroke)
        assertEquals(DrawingToolMode.HAND, state.selectedTool)
        assertEquals("3", state.selectedDrawingId)
    }

    @Test
    fun beginContinuation_fromLineStartReversesStrokeBeforeExtending() {
        val state = DrawingCanvasState()
        val points = listOf(linePoint(0), linePoint(1), linePoint(2))

        state.loadCanvas(
            savedDrawings = listOf(
                MapDrawing(
                    id = "4",
                    featureType = DrawingFeatureType.LINE,
                    points = points,
                )
            ),
            selectedTool = DrawingToolMode.LINE,
        )

        val continuationTarget = DrawingHitTarget.Endpoint(drawingId = "4", endpointIndex = 0)
        state.selectDrawing(drawingId = "4")
        val started = state.beginContinuation(
            continuationTarget
        )

        assertTrue(started)
        assertEquals(DrawingToolMode.LINE, state.selectedTool)
        assertEquals(points.reversed(), state.activeStroke)
    }

    @Test
    fun beginContinuation_fromPolygonVertexRotatesPolygonBeforeExtending() {
        val state = DrawingCanvasState()
        val points = listOf(linePoint(0), linePoint(1), linePoint(2), linePoint(3))

        state.loadCanvas(
            savedDrawings = listOf(
                MapDrawing(
                    id = "7",
                    featureType = DrawingFeatureType.POLYGON,
                    points = points,
                )
            ),
            selectedTool = DrawingToolMode.POLYGON,
        )

        val continuationTarget = DrawingHitTarget.Vertex(drawingId = "7", vertexIndex = 1)
        state.selectDrawing(drawingId = "7")
        val started = state.beginContinuation(
            continuationTarget
        )

        assertTrue(started)
        assertEquals(DrawingToolMode.POLYGON, state.selectedTool)
        assertEquals(
            listOf(points[2], points[3], points[0], points[1]),
            state.activeStroke,
        )

        val extension = linePoint(4)
        state.appendPoint(extension)
        state.finishStroke()

        assertEquals(1, state.drawings.size)
        assertEquals(
            listOf(points[2], points[3], points[0], points[1], extension),
            state.drawings.single().points,
        )
        assertEquals(DrawingToolMode.HAND, state.selectedTool)
        assertEquals("7", state.selectedDrawingId)
    }

}

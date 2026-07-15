package com.dmcdev.yama.draw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawingVisibleHandlesTest {
    @Test
    fun shouldRenderSelectedEditingHandles_requiresPlanningModeAndSelection() {
        val drawing = MapDrawing(
            id = "7",
            featureType = DrawingFeatureType.LINE,
            points = listOf(
                GeoPoint(latitude = -35.0, longitude = 149.0),
                GeoPoint(latitude = -35.001, longitude = 149.001),
            ),
        )

        assertTrue(shouldRenderSelectedEditingHandles(editingEnabled = true, drawing = drawing))
        assertFalse(shouldRenderSelectedEditingHandles(editingEnabled = false, drawing = drawing))
        assertFalse(shouldRenderSelectedEditingHandles(editingEnabled = true, drawing = null))
    }

    @Test
    fun buildDrawingVisibleHandleSnapshotRebuildRequest_isStableForSameInputs() {
        val canvas = lineCanvasState()

        val firstRequest = buildDrawingVisibleHandleSnapshotRebuildRequest(
            canvasState = canvas,
            viewportVersion = 3,
        )
        val secondRequest = buildDrawingVisibleHandleSnapshotRebuildRequest(
            canvasState = canvas,
            viewportVersion = 3,
        )

        assertEquals(firstRequest, secondRequest)
    }

    @Test
    fun buildDrawingVisibleHandleSnapshotRebuildRequest_changesWhenViewportVersionChanges() {
        val canvas = lineCanvasState()

        val initialRequest = buildDrawingVisibleHandleSnapshotRebuildRequest(
            canvasState = canvas,
            viewportVersion = 3,
        )
        val updatedRequest = buildDrawingVisibleHandleSnapshotRebuildRequest(
            canvasState = canvas,
            viewportVersion = 4,
        )

        assertNotEquals(initialRequest, updatedRequest)
    }

    @Test
    fun buildDrawingVisibleHandleSnapshotRebuildRequest_changesWhenGeometryChanges() {
        val canvas = lineCanvasState()
        val initialRequest = buildDrawingVisibleHandleSnapshotRebuildRequest(
            canvasState = canvas,
            viewportVersion = 3,
        )

        canvas.appendPoint(GeoPoint(latitude = -35.998, longitude = 148.002))

        val updatedRequest = buildDrawingVisibleHandleSnapshotRebuildRequest(
            canvasState = canvas,
            viewportVersion = 3,
        )

        assertNotEquals(initialRequest, updatedRequest)
    }

    @Test
    fun deriveVisibleHandles_keepsAllSparseHandles() {
        val handles = deriveVisibleHandles(
            featureType = DrawingFeatureType.LINE,
            projectedPoints = projectedHandles(0f, 40f, 80f, 120f),
            context = VisibleHandleContext.ACTIVE_STROKE,
            viewport = viewport(maxX = 160f),
            minSpacingPx = 20f,
            maxVisibleHandles = 10,
        )

        assertEquals(listOf(0, 1, 2, 3), handles.map(VisibleHandle::pointIndex))
        assertEquals(VisibleHandleRole.START, handles.first().role)
        assertEquals(VisibleHandleRole.END, handles.last().role)
    }

    @Test
    fun deriveVisibleHandles_reducesDenseIntermediateHandles() {
        val handles = deriveVisibleHandles(
            featureType = DrawingFeatureType.LINE,
            projectedPoints = projectedHandles(0f, 5f, 10f, 15f, 20f, 25f, 30f, 35f, 40f, 45f),
            context = VisibleHandleContext.ACTIVE_STROKE,
            viewport = viewport(maxX = 80f),
            minSpacingPx = 20f,
            maxVisibleHandles = 10,
        )

        assertEquals(listOf(0, 4, 8, 9), handles.map(VisibleHandle::pointIndex))
    }

    @Test
    fun deriveVisibleHandles_alwaysPreservesLineEndpoints() {
        val handles = deriveVisibleHandles(
            featureType = DrawingFeatureType.LINE,
            projectedPoints = projectedHandles(0f, 5f, 10f, 15f, 20f, 25f, 30f, 35f),
            context = VisibleHandleContext.SELECTED_DRAWING,
            viewport = viewport(maxX = 60f),
            minSpacingPx = 24f,
            maxVisibleHandles = 3,
        )

        assertEquals(0, handles.first().pointIndex)
        assertEquals(7, handles.last().pointIndex)
        assertEquals(VisibleHandleRole.START, handles.first().role)
        assertEquals(VisibleHandleRole.END, handles.last().role)
    }

    @Test
    fun deriveVisibleHandles_respectsMaximumVisibleHandleCap() {
        val handles = deriveVisibleHandles(
            featureType = DrawingFeatureType.LINE,
            projectedPoints = projectedHandles(
                0f,
                50f,
                100f,
                150f,
                200f,
                250f,
                300f,
                350f,
                400f,
                450f,
                500f,
                550f,
            ),
            context = VisibleHandleContext.ACTIVE_STROKE,
            viewport = viewport(maxX = 600f),
            minSpacingPx = 1f,
            maxVisibleHandles = 5,
        )

        assertTrue(handles.size <= 5)
        assertEquals(0, handles.first().pointIndex)
        assertEquals(11, handles.last().pointIndex)
    }

    @Test
    fun deriveVisibleHandles_shrinksIntermediateRadiusWhenNeighborsAreDense() {
        val sparseHandles = deriveVisibleHandles(
            featureType = DrawingFeatureType.LINE,
            projectedPoints = projectedHandles(0f, 20f, 40f),
            context = VisibleHandleContext.ACTIVE_STROKE,
            viewport = viewport(maxX = 60f),
            minSpacingPx = 20f,
            maxVisibleHandles = 10,
        )
        val denseHandles = deriveVisibleHandles(
            featureType = DrawingFeatureType.LINE,
            projectedPoints = projectedHandles(0f, 5f, 20f, 25f, 40f),
            context = VisibleHandleContext.ACTIVE_STROKE,
            viewport = viewport(maxX = 60f),
            minSpacingPx = 20f,
            maxVisibleHandles = 10,
        )

        val sparseIntermediate = sparseHandles.first { it.pointIndex == 1 }
        val denseIntermediate = denseHandles.first { it.pointIndex == 2 }

        assertTrue(denseIntermediate.radius < sparseIntermediate.radius)
    }

    @Test
    fun deriveVisibleHandles_ignoresOffscreenPointsWhenApplyingCap() {
        val handles = deriveVisibleHandles(
            featureType = DrawingFeatureType.LINE,
            projectedPoints = projectedHandles(
                -300f,
                -250f,
                -200f,
                -150f,
                -100f,
                10f,
                40f,
                70f,
                180f,
                230f,
                280f,
            ),
            context = VisibleHandleContext.ACTIVE_STROKE,
            viewport = viewport(maxX = 100f),
            minSpacingPx = 1f,
            maxVisibleHandles = 3,
        )

        assertEquals(listOf(5, 6, 7), handles.map(VisibleHandle::pointIndex))
    }

    @Test
    fun deriveVisibleHandles_keepsNearEdgePointsInsideViewportMargin() {
        val handles = deriveVisibleHandles(
            featureType = DrawingFeatureType.LINE,
            projectedPoints = projectedHandles(-10f, 50f, 110f, 140f),
            context = VisibleHandleContext.ACTIVE_STROKE,
            viewport = viewport(maxX = 100f, marginPx = 24f),
            minSpacingPx = 1f,
            maxVisibleHandles = 10,
        )

        assertEquals(listOf(0, 1, 2), handles.map(VisibleHandle::pointIndex))
        assertEquals(VisibleHandleRole.START, handles.first().role)
    }

    @Test
    fun deriveVisibleHandles_onlyPreservesLineEndpointWhenItIsInViewport() {
        val handles = deriveVisibleHandles(
            featureType = DrawingFeatureType.LINE,
            projectedPoints = projectedHandles(-20f, 20f, 40f, 60f),
            context = VisibleHandleContext.SELECTED_DRAWING,
            viewport = viewport(maxX = 100f, marginPx = 0f),
            minSpacingPx = 1f,
            maxVisibleHandles = 10,
        )

        assertEquals(listOf(1, 2, 3), handles.map(VisibleHandle::pointIndex))
        assertTrue(handles.none { it.role == VisibleHandleRole.START })
        assertEquals(VisibleHandleRole.END, handles.last().role)
    }

    @Test
    fun deriveVisibleHandles_offscreenNeighborsDoNotShrinkVisibleRadius() {
        val sparseHandles = deriveVisibleHandles(
            featureType = DrawingFeatureType.LINE,
            projectedPoints = projectedHandles(10f, 50f, 90f, 130f),
            context = VisibleHandleContext.ACTIVE_STROKE,
            viewport = viewport(maxX = 100f, marginPx = 0f),
            minSpacingPx = 20f,
            maxVisibleHandles = 10,
        )
        val offscreenDenseHandles = deriveVisibleHandles(
            featureType = DrawingFeatureType.LINE,
            projectedPoints = projectedHandles(-15f, -10f, -5f, 10f, 50f, 90f, 130f, 135f, 140f),
            context = VisibleHandleContext.ACTIVE_STROKE,
            viewport = viewport(maxX = 100f, marginPx = 0f),
            minSpacingPx = 20f,
            maxVisibleHandles = 10,
        )

        val sparseVisible = sparseHandles.first { it.pointIndex == 1 }
        val offscreenDenseVisible = offscreenDenseHandles.first { it.pointIndex == 4 }

        assertEquals(sparseVisible.radius, offscreenDenseVisible.radius, 0.001f)
    }

    private fun projectedHandles(vararg xs: Float): List<ProjectedVertexHandle> =
        xs.mapIndexed { index, x ->
            ProjectedVertexHandle(
                pointIndex = index,
                point = GeoPoint(latitude = 0.0, longitude = index.toDouble()),
                screenPoint = ScreenPoint(x = x, y = 0f),
            )
        }

    private fun lineCanvasState(): DrawingCanvasState = DrawingCanvasState().apply {
        setTool(DrawMode.LINE)
        startStroke(GeoPoint(latitude = -36.0, longitude = 148.0))
        appendPoint(GeoPoint(latitude = -35.999, longitude = 148.001))
    }

    private fun viewport(
        minX: Float = 0f,
        minY: Float = 0f,
        maxX: Float,
        maxY: Float = 100f,
        marginPx: Float = 0f,
    ): HandleViewport = HandleViewport(
        minX = minX,
        minY = minY,
        maxX = maxX,
        maxY = maxY,
        marginPx = marginPx,
    )
}

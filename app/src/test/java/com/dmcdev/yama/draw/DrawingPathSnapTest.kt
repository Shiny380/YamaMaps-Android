package com.dmcdev.yama.draw

import com.dmcdev.yama.LayerGroup
import com.dmcdev.yama.LayerProps
import com.dmcdev.yama.draw.snap.PathSnapFailureReason
import com.dmcdev.yama.draw.snap.PathSnapRequest
import com.dmcdev.yama.draw.snap.PathSnapResult
import com.dmcdev.yama.draw.snap.SnapAnchor
import com.dmcdev.yama.draw.snap.SnapFeatureRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawingPathSnapTest {
    @Test
    fun resolveTapAddPathAction_lineAndPolygonAppendSnappedChunks() {
        val snappedAnchor = anchor(point(0.0, 2.0))
        val snapper: (PathSnapRequest, Set<String>) -> PathSnapResult = { _, _ ->
            PathSnapResult.Snapped(
                anchor = snappedAnchor,
                appendPoints = listOf(point(0.0, 1.0), point(0.0, 2.0)),
                distancePx = 4f,
                continuity = com.dmcdev.yama.draw.snap.SnapContinuity.FOLLOWED_FEATURE,
            )
        }

        val lineAction = resolveTapAddPathAction(
            selectedTool = DrawingToolMode.LINE,
            isPathSnapEnabled = true,
            rawPoint = point(4.0, 4.0),
            screenPoint = ScreenPoint(10f, 10f),
            previousAnchor = anchor(point(0.0, 0.0)),
            snapLayerIds = setOf("roads"),
            snapper = snapper,
        )
        val polygonAction = resolveTapAddPathAction(
            selectedTool = DrawingToolMode.POLYGON,
            isPathSnapEnabled = true,
            rawPoint = point(4.0, 4.0),
            screenPoint = ScreenPoint(10f, 10f),
            previousAnchor = anchor(point(0.0, 0.0)),
            snapLayerIds = setOf("roads"),
            snapper = snapper,
        )

        assertTrue(lineAction is TapAddPathAction.AppendSnapped)
        assertEquals(
            listOf(point(0.0, 1.0), point(0.0, 2.0)),
            (lineAction as TapAddPathAction.AppendSnapped).points,
        )
        assertTrue(polygonAction is TapAddPathAction.AppendSnapped)
    }

    @Test
    fun resolveTapAddPathAction_missFallsBackToRawAndZeroLengthNoOps() {
        val missAction = resolveTapAddPathAction(
            selectedTool = DrawingToolMode.LINE,
            isPathSnapEnabled = true,
            rawPoint = point(4.0, 4.0),
            screenPoint = ScreenPoint(10f, 10f),
            previousAnchor = null,
            snapLayerIds = setOf("roads"),
            snapper = { _, _ -> PathSnapResult.NotSnapped(PathSnapFailureReason.TOO_FAR) },
        )
        val zeroLengthAction = resolveTapAddPathAction(
            selectedTool = DrawingToolMode.POLYGON,
            isPathSnapEnabled = true,
            rawPoint = point(4.0, 4.0),
            screenPoint = ScreenPoint(10f, 10f),
            previousAnchor = anchor(point(0.0, 0.0)),
            snapLayerIds = setOf("roads"),
            snapper = { _, _ ->
                PathSnapResult.NotSnapped(PathSnapFailureReason.ZERO_LENGTH_CONTINUATION)
            },
        )
        val disabledAction = resolveTapAddPathAction(
            selectedTool = DrawingToolMode.LINE,
            isPathSnapEnabled = false,
            rawPoint = point(5.0, 5.0),
            screenPoint = ScreenPoint(10f, 10f),
            previousAnchor = anchor(point(0.0, 0.0)),
            snapLayerIds = setOf("roads"),
            snapper = { _, _ -> error("snapper should not run when disabled") },
        )

        assertEquals(point(4.0, 4.0), (missAction as TapAddPathAction.AppendRaw).point)
        assertTrue(zeroLengthAction is TapAddPathAction.NoOp)
        assertEquals(point(5.0, 5.0), (disabledAction as TapAddPathAction.AppendRaw).point)
    }

    @Test
    fun resolveVisibleRenderedLineLayerIds_onlyKeepsVisibleLineLayers() {
        val groups = mapOf(
            "visible" to LayerGroup(
                id = "visible",
                label = "Visible",
                layers = mutableListOf(
                    LayerProps("roads"),
                    LayerProps("fills"),
                    LayerProps("hidden-line"),
                ),
                visible = true,
            ),
            "hidden" to LayerGroup(
                id = "hidden",
                label = "Hidden",
                layers = mutableListOf(LayerProps("other-roads")),
                visible = false,
            ),
        )

        val layerIds = resolveVisibleRenderedLineLayerIds(groups) { layerId ->
            when (layerId) {
                "roads" -> RenderedLayerInfo(
                    layerId = "roads",
                    typeName = "LineLayer",
                    visibility = "visible",
                    sourceId = "roads-source",
                    sourceLayerId = "roads-layer",
                )

                "fills" -> RenderedLayerInfo(
                    layerId = "fills",
                    typeName = "FillLayer",
                    visibility = "visible",
                    sourceId = "fills-source",
                    sourceLayerId = "fills-layer",
                )

                "hidden-line" -> RenderedLayerInfo(
                    layerId = "hidden-line",
                    typeName = "LineLayer",
                    visibility = "none",
                    sourceId = "hidden-source",
                    sourceLayerId = "hidden-layer",
                )

                "other-roads" -> RenderedLayerInfo(
                    layerId = "other-roads",
                    typeName = "LineLayer",
                    visibility = "visible",
                    sourceId = "other-source",
                    sourceLayerId = "other-layer",
                )

                else -> null
            }
        }

        assertEquals(setOf("roads"), layerIds)
    }

    @Test
    fun resolveVisibleRenderedLineLayerIds_excludesContourLayersAndSources() {
        val groups = mapOf(
            "visible" to LayerGroup(
                id = "visible",
                label = "Visible",
                layers = mutableListOf(
                    LayerProps("contour-lines"),
                    LayerProps("elevation"),
                    LayerProps("roads"),
                ),
                visible = true,
            ),
        )

        val layerIds = resolveVisibleRenderedLineLayerIds(groups) { layerId ->
            when (layerId) {
                "contour-lines" -> RenderedLayerInfo(
                    layerId = "contour-lines",
                    typeName = "LineLayer",
                    visibility = "visible",
                    sourceId = "terrain",
                    sourceLayerId = "lines",
                )

                "elevation" -> RenderedLayerInfo(
                    layerId = "elevation",
                    typeName = "LineLayer",
                    visibility = "visible",
                    sourceId = "terrain",
                    sourceLayerId = "contours",
                )

                "roads" -> RenderedLayerInfo(
                    layerId = "roads",
                    typeName = "LineLayer",
                    visibility = "visible",
                    sourceId = "transport",
                    sourceLayerId = "roads",
                )

                else -> null
            }
        }

        assertEquals(setOf("roads"), layerIds)
    }

    @Test
    fun seedContinuationPathSnapAnchor_acceptsMatchingSnapAndRejectsMisses() {
        val tail = point(0.0, 1.0)
        val matchingAnchor = anchor(tail)

        val matching = seedContinuationPathSnapAnchor(
            tailPoint = tail,
            screenProjector = { ScreenPoint(40f, 50f) },
            snapLayerIds = setOf("roads"),
            snapper = { _, _ ->
                PathSnapResult.Snapped(
                    anchor = matchingAnchor,
                    appendPoints = listOf(tail),
                    distancePx = 0f,
                    continuity = com.dmcdev.yama.draw.snap.SnapContinuity.NEW_FEATURE,
                )
            },
        )
        val mismatched = seedContinuationPathSnapAnchor(
            tailPoint = tail,
            screenProjector = { ScreenPoint(40f, 50f) },
            snapLayerIds = setOf("roads"),
            snapper = { _, _ ->
                PathSnapResult.Snapped(
                    anchor = anchor(point(2.0, 2.0)),
                    appendPoints = listOf(point(2.0, 2.0)),
                    distancePx = 0f,
                    continuity = com.dmcdev.yama.draw.snap.SnapContinuity.NEW_FEATURE,
                )
            },
        )

        assertEquals(matchingAnchor, matching)
        assertNull(mismatched)
    }

    @Test
    fun pathSnapToggleHelpers_followActiveShapeRowRules() {
        assertTrue(
            shouldShowPathSnapToggle(
                selectedTool = DrawingToolMode.LINE,
                canCancelActiveShape = false,
                canCompleteActiveShape = false,
            )
        )
        assertTrue(
            shouldShowPathSnapToggle(
                selectedTool = DrawingToolMode.POLYGON,
                canCancelActiveShape = false,
                canCompleteActiveShape = false,
            )
        )
        assertFalse(
            shouldShowPathSnapToggle(
                selectedTool = DrawingToolMode.RECTANGLE,
                canCancelActiveShape = false,
                canCompleteActiveShape = false,
            )
        )
        assertTrue(isPathSnapToggleEnabled(selectedTool = DrawingToolMode.LINE))
        assertTrue(isPathSnapToggleEnabled(selectedTool = DrawingToolMode.POLYGON))
        assertFalse(isPathSnapToggleEnabled(selectedTool = DrawingToolMode.RECTANGLE))
    }

    private fun point(latitude: Double, longitude: Double) = GeoPoint(latitude, longitude)

    private fun anchor(point: GeoPoint): SnapAnchor = SnapAnchor(
        featureRef = SnapFeatureRef(
            sourceId = "source",
            sourceLayerId = "layer",
            featureId = "feature",
            coordinateHash = null,
            stableId = "source|layer|feature",
        ),
        layerId = "roads",
        sourceGeometry = listOf(point(0.0, 0.0), point),
        snappedPoint = point,
        segmentIndex = 0,
        segmentT = 1.0,
        distanceAlongLineMeters = segmentDistanceMeters(point(0.0, 0.0), point),
        tapDistancePx = 4f,
    )
}

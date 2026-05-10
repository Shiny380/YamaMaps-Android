package com.dmcdev.yama.map.screen

import com.dmcdev.yama.draw.DrawMode
import com.dmcdev.yama.draw.GeoPoint
import com.dmcdev.yama.draw.LineTrackingResult
import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.map.model.MapActivityState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapScreenLineTrackingTest {
    @Test
    fun startLineTracking_tracksCommittedLineAndExitsDrawActivity() {
        val drawing = lineDrawing(id = 7L)
        var trackedLineDrawingId: Long? = null
        var trackedLineDistances: LineTrackingResult? = LineTrackingResult(origin, 1.0, 2.0)
        var activityState: MapActivityState? = null

        startLineTracking(
            drawing = drawing,
            setTrackedLineDrawingId = { trackedLineDrawingId = it },
            setTrackedLineDistances = { trackedLineDistances = it },
            setActivityState = { activityState = it },
        )

        assertEquals(drawing.id, trackedLineDrawingId)
        assertNull(trackedLineDistances)
        assertEquals(MapActivityState.DEFAULT, activityState)
    }

    @Test
    fun startLineTracking_ignoresNonTrackableDrawing() {
        val drawing = MapDrawing(
            id = 9L,
            mode = DrawMode.POI,
            points = listOf(origin),
        )
        var trackedLineDrawingId: Long? = 3L
        var trackedLineDistances: LineTrackingResult? = LineTrackingResult(origin, 1.0, 2.0)
        var activityState: MapActivityState? = null

        startLineTracking(
            drawing = drawing,
            setTrackedLineDrawingId = { trackedLineDrawingId = it },
            setTrackedLineDistances = { trackedLineDistances = it },
            setActivityState = { activityState = it },
        )

        assertEquals(3L, trackedLineDrawingId)
        assertEquals(LineTrackingResult(origin, 1.0, 2.0), trackedLineDistances)
        assertNull(activityState)
    }

    @Test
    fun resolveTrackedLineDrawing_returnsNullWhenCanvasChangedOrLineInvalid() {
        val trackedId = 11L
        val validLine = lineDrawing(id = trackedId)
        val invalidReplacement = MapDrawing(
            id = trackedId,
            mode = DrawMode.LINE,
            points = listOf(origin),
        )

        assertEquals(validLine, resolveTrackedLineDrawing(listOf(validLine), trackedId))
        assertNull(resolveTrackedLineDrawing(emptyList(), trackedId))
        assertNull(resolveTrackedLineDrawing(listOf(invalidReplacement), trackedId))
        assertNull(resolveTrackedLineDrawing(listOf(lineDrawing(id = 99L)), trackedId))
    }

    @Test
    fun resolveLineTrackingEffectUpdate_clearsTrackingWhenTrackedLineDisappears() {
        val update = resolveLineTrackingEffectUpdate(
            trackedLineDrawingId = 5L,
            trackedLineDrawing = null,
            hasUserLocationFix = true,
        )

        assertTrue(update is LineTrackingEffectUpdate.ClearTracking)
    }

    @Test
    fun resolveLineTrackingEffectUpdate_clearsDistancesWhenLocationUnavailable() {
        val update = resolveLineTrackingEffectUpdate(
            trackedLineDrawingId = 5L,
            trackedLineDrawing = lineDrawing(id = 5L),
            hasUserLocationFix = false,
        )

        assertTrue(update is LineTrackingEffectUpdate.ClearDistances)
    }

    @Test
    fun resolveLineTrackingEffectUpdate_recalculatesForValidTrackedLine() {
        val drawing = lineDrawing(id = 5L)

        val update = resolveLineTrackingEffectUpdate(
            trackedLineDrawingId = 5L,
            trackedLineDrawing = drawing,
            hasUserLocationFix = true,
        )

        assertTrue(update is LineTrackingEffectUpdate.Recalculate)
    }

    private fun lineDrawing(id: Long) = MapDrawing(
        id = id,
        mode = DrawMode.LINE,
        points = listOf(
            origin,
            GeoPoint(latitude = 0.0, longitude = 1.0),
        ),
    )

    companion object {
        private val origin = GeoPoint(latitude = 0.0, longitude = 0.0)
    }
}

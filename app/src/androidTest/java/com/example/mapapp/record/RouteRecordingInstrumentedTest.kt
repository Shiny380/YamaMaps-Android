package com.example.mapapp.record

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RouteRecordingInstrumentedTest {
    @Test
    fun saveRouteWritesGpxIntoPrivateRoutesDirectory() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repository = RouteGpxRepository(context)
        val route = RecordedRoute(
            name = "instrumented_route",
            exportedAtEpochMillis = 1_710_000_000_000L,
            recordedDurationMillis = 30_000L,
            points = listOf(
                RecordedTrackPoint(
                    latitude = -36.0,
                    longitude = 148.0,
                    timeEpochMillis = 1_710_000_000_000L,
                ),
                RecordedTrackPoint(
                    latitude = -36.001,
                    longitude = 148.001,
                    timeEpochMillis = 1_710_000_010_000L,
                    speedMetersPerSecond = 2.0,
                ),
            ),
            regionMetadata = RecordingRegionMetadata(
                regionId = "region-1",
                regionName = "Region 1",
                regionSlug = "region_1",
                source = "online",
            ),
        )

        val savedFile = repository.saveRoute(route, "instrumented_route")
        val parsed = repository.readRouteFile(savedFile.toPath())

        assertTrue(savedFile.exists())
        assertEquals("routes", savedFile.parentFile?.name)
        assertEquals(1, parsed.gpx.getTracks().size)
        assertEquals(2, parsed.gpx.getTracks().single().getSegments().single().getPoints().size)
        assertEquals("region-1", parsed.metadataExtension("id"))
    }

    @Test
    fun primaryActionLabelMatchesStartResumePauseStates() {
        val emptyPaused = RouteRecordingSessionSnapshot(status = RouteRecordingStatus.PAUSED)
        val pausedWithPoints = emptyPaused.copy(
            points = listOf(
                RecordedTrackPoint(
                    latitude = 0.0,
                    longitude = 0.0,
                    timeEpochMillis = 1L,
                )
            )
        )
        val recording = pausedWithPoints.copy(status = RouteRecordingStatus.RECORDING)

        assertEquals("Start", routeRecordingPrimaryActionLabel(emptyPaused))
        assertEquals("Resume", routeRecordingPrimaryActionLabel(pausedWithPoints))
        assertEquals("Pause", routeRecordingPrimaryActionLabel(recording))
    }

    @Test
    fun savePolicyRequiresPausedStateWithPoints() {
        val pausedWithPoints = RouteRecordingSessionSnapshot(
            status = RouteRecordingStatus.PAUSED,
            points = listOf(
                RecordedTrackPoint(
                    latitude = 0.0,
                    longitude = 0.0,
                    timeEpochMillis = 1L,
                )
            ),
        )
        val recordingWithPoints = pausedWithPoints.copy(status = RouteRecordingStatus.RECORDING)

        assertTrue(canConfirmSaveRecordedRoute(pausedWithPoints, "route.gpx"))
        assertFalse(canConfirmSaveRecordedRoute(recordingWithPoints, "route.gpx"))
    }
}

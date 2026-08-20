package com.dmcdev.yama.record

import com.dmcdev.yama.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteRecordingSessionStateTest {
    @Test
    fun idleSessionDoesNotTreatRegionMetadataAsDraft() {
        val session = RouteRecordingSessionState()
        val regionMetadata = RecordingRegionMetadata(
            regionId = "region-1",
            regionName = "Alps",
            regionSlug = "alps",
            source = "online",
        )

        session.updateRegionMetadata(regionMetadata)

        val snapshot = session.currentState()
        assertFalse(snapshot.hasDraft)
        assertNull(snapshot.regionMetadata)
    }

    @Test
    fun ensureDraftCreatesPausedDraftAndRegionMetadataOnlyUpdatesExistingDraft() {
        val session = RouteRecordingSessionState()
        val initialMetadata = RecordingRegionMetadata(
            regionId = "region-1",
            regionName = "Alps",
            regionSlug = "alps",
            source = "online",
        )
        val updatedMetadata = initialMetadata.copy(
            regionId = "region-2",
            regionName = "Valley",
            regionSlug = "valley",
        )

        session.ensureDraft(initialMetadata)

        val draftSnapshot = session.currentState()
        assertTrue(draftSnapshot.hasDraft)
        assertEquals(RouteRecordingStatus.PAUSED, draftSnapshot.status)
        assertEquals("alps", draftSnapshot.regionMetadata?.regionSlug)

        session.updateRegionMetadata(updatedMetadata)

        val updatedSnapshot = session.currentState()
        assertEquals("region-2", updatedSnapshot.regionMetadata?.regionId)
        assertEquals("valley", updatedSnapshot.regionMetadata?.regionSlug)
    }

    @Test
    fun recordedDurationCountsOnlyWhileActivelyRecording() {
        val session = RouteRecordingSessionState()

        session.ensureDraft(
            RecordingRegionMetadata(
                regionId = "region-1",
                regionName = "Alps",
                regionSlug = "alps",
                source = "online",
            )
        )
        session.resume(nowElapsedRealtimeMillis = 1_000L)
        session.pause(nowElapsedRealtimeMillis = 4_000L)
        session.resume(nowElapsedRealtimeMillis = 9_000L)

        assertEquals(5_000L, session.recordedDurationMillis(nowElapsedRealtimeMillis = 11_000L))
    }

    @Test
    fun appendPointAccumulatesRouteTotals() {
        val session = RouteRecordingSessionState()
        session.ensureDraft(null)
        session.start(nowElapsedRealtimeMillis = 1_000L)
        session.appendPoint(
            RecordedTrackPoint(
                latitude = -36.0,
                longitude = 148.0,
                elevationMeters = 100.0,
                timeEpochMillis = 1_000L,
            )
        )
        session.appendPoint(
            RecordedTrackPoint(
                latitude = -36.0,
                longitude = 148.001,
                elevationMeters = 115.0,
                timeEpochMillis = 2_000L,
            )
        )
        session.appendPoint(
            RecordedTrackPoint(
                latitude = -36.0,
                longitude = 148.002,
                elevationMeters = 110.0,
                timeEpochMillis = 3_000L,
            )
        )

        val totals = session.currentState().totals
        assertTrue(totals.totalDistanceMeters > 0.0)
        assertEquals(15.0, totals.totalAscentMeters, 0.0)
        assertEquals(5.0, totals.totalDescentMeters, 0.0)
    }

    @Test
    fun saveVisibilityIsOnlyTrueWhenPausedAndPointsExist() {
        val session = RouteRecordingSessionState()

        session.ensureDraft(null)
        assertFalse(canSaveRecordedRoute(session.currentState()))

        session.resume(1_000L)
        session.appendPoint(
            RecordedTrackPoint(
                latitude = -36.0,
                longitude = 148.0,
                timeEpochMillis = 1_500L,
            )
        )
        assertFalse(canSaveRecordedRoute(session.currentState()))

        session.pause(2_000L)
        assertTrue(canSaveRecordedRoute(session.currentState()))
    }

    @Test
    fun cancelConfirmationDependsOnRecordedPoints() {
        val emptySnapshot = RouteRecordingSessionSnapshot(
            status = RouteRecordingStatus.PAUSED,
            points = emptyList(),
        )
        val populatedSnapshot = emptySnapshot.copy(
            points = listOf(
                RecordedTrackPoint(
                    latitude = -36.0,
                    longitude = 148.0,
                    timeEpochMillis = 1_000L,
                )
            )
        )

        assertFalse(shouldConfirmCancelRecording(emptySnapshot))
        assertTrue(shouldConfirmCancelRecording(populatedSnapshot))
    }

    @Test
    fun pausingForInterruptionKeepsDraftButClearsActiveTimer() {
        val session = RouteRecordingSessionState()
        session.ensureDraft(null)
        session.start(nowElapsedRealtimeMillis = 5_000L)
        session.appendPoint(
            RecordedTrackPoint(
                latitude = -36.0,
                longitude = 148.0,
                timeEpochMillis = 6_000L,
            )
        )

        session.pause(
            nowElapsedRealtimeMillis = 7_500L,
            interruptionReason = RouteRecordingInterruptionReason.LOCATION_UNAVAILABLE,
            interruptionMessageRes = R.string.route_recording_interruption_location_unavailable,
        )

        val snapshot = session.currentState()
        assertEquals(RouteRecordingStatus.PAUSED, snapshot.status)
        assertEquals(1, snapshot.points.size)
        assertEquals(
            RouteRecordingInterruptionReason.LOCATION_UNAVAILABLE,
            snapshot.interruptionReason
        )
        assertEquals(
            R.string.route_recording_interruption_location_unavailable,
            snapshot.interruptionMessageRes
        )
        assertNull(snapshot.activeRecordingStartedElapsedRealtimeMillis)
    }

    @Test
    fun doneKeepsDraftInMemory() {
        val session = RouteRecordingSessionState()
        session.ensureDraft(
            RecordingRegionMetadata(
                regionId = "region-7",
                regionName = "Valley",
                regionSlug = "valley",
                source = "offline",
            )
        )
        session.start(nowElapsedRealtimeMillis = 10L)
        session.appendPoint(
            RecordedTrackPoint(
                latitude = -35.9,
                longitude = 148.2,
                timeEpochMillis = 50L,
            )
        )
        session.pause(nowElapsedRealtimeMillis = 100L)

        val snapshot = session.currentState()
        assertEquals(RouteRecordingStatus.PAUSED, snapshot.status)
        assertEquals(1, snapshot.points.size)
        assertEquals("valley", snapshot.regionMetadata?.regionSlug)
    }

    @Test
    fun saveClearsDraftAndReturnsIdleState() {
        val session = RouteRecordingSessionState()
        session.ensureDraft(
            RecordingRegionMetadata(
                regionId = "region-7",
                regionName = "Valley",
                regionSlug = "valley",
                source = "offline",
            )
        )
        session.start(nowElapsedRealtimeMillis = 10L)
        session.appendPoint(
            RecordedTrackPoint(
                latitude = -35.9,
                longitude = 148.2,
                timeEpochMillis = 50L,
            )
        )
        session.pause(nowElapsedRealtimeMillis = 100L)

        val route = session.snapshotRoute(
            name = "valley_walk",
            exportedAtEpochMillis = 200L,
            nowElapsedRealtimeMillis = 100L,
        )
        assertEquals(1, route.points.size)

        session.clearDraft()

        val snapshot = session.currentState()
        assertEquals(RouteRecordingStatus.IDLE, snapshot.status)
        assertTrue(snapshot.points.isEmpty())
        assertNull(snapshot.regionMetadata)
    }
}

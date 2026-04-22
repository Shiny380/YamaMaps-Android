package com.example.mapapp.record

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteRecordingPolicyTest {
    @Test
    fun confirmSaveRequiresPausedStateAndPoints() {
        val pausedWithPoint = RouteRecordingSessionSnapshot(
            status = RouteRecordingStatus.PAUSED,
            points = listOf(
                RecordedTrackPoint(
                    latitude = -36.0,
                    longitude = 148.0,
                    timeEpochMillis = 1_000L,
                )
            ),
        )
        val recordingWithPoint = pausedWithPoint.copy(status = RouteRecordingStatus.RECORDING)

        assertTrue(canConfirmSaveRecordedRoute(pausedWithPoint, "route.gpx"))
        assertFalse(canConfirmSaveRecordedRoute(pausedWithPoint, " "))
        assertFalse(canConfirmSaveRecordedRoute(recordingWithPoint, "route.gpx"))
    }

    @Test
    fun pauseCanCarryNotificationPermissionInterruptionState() {
        val session = RouteRecordingSessionState()
        session.ensureDraft(null)
        session.pause(
            nowElapsedRealtimeMillis = 1_000L,
            interruptionReason = RouteRecordingInterruptionReason.NOTIFICATION_PERMISSION_REQUIRED,
            interruptionMessage = "Notification permission is required.",
        )

        val snapshot = session.currentState()
        assertEquals(RouteRecordingStatus.PAUSED, snapshot.status)
        assertEquals(
            RouteRecordingInterruptionReason.NOTIFICATION_PERMISSION_REQUIRED,
            snapshot.interruptionReason,
        )
    }

    @Test
    fun serviceRestartSyncsOnlyForRecordingSessions() {
        val recording = resolveServiceRestart(
            snapshot = RouteRecordingSessionSnapshot(status = RouteRecordingStatus.RECORDING),
            hasNotificationPermission = true,
        )
        val paused = resolveServiceRestart(
            snapshot = RouteRecordingSessionSnapshot(status = RouteRecordingStatus.PAUSED),
            hasNotificationPermission = true,
        )

        assertTrue(recording.shouldSyncWithSession)
        assertFalse(recording.shouldStopSelf)
        assertFalse(paused.shouldSyncWithSession)
        assertTrue(paused.shouldStopSelf)
    }

    @Test
    fun serviceRestartStopsWhenPermissionMissingOrDraftAbsent() {
        val noDraft = resolveServiceRestart(
            snapshot = RouteRecordingSessionSnapshot(status = RouteRecordingStatus.IDLE),
            hasNotificationPermission = true,
        )
        val missingNotificationPermission = resolveServiceRestart(
            snapshot = RouteRecordingSessionSnapshot(status = RouteRecordingStatus.RECORDING),
            hasNotificationPermission = false,
        )

        assertTrue(noDraft.shouldStopSelf)
        assertFalse(noDraft.shouldEnterForeground)
        assertTrue(missingNotificationPermission.shouldStopSelf)
        assertFalse(missingNotificationPermission.shouldEnterForeground)
    }

    @Test
    fun callbackFailureInterruptionReasonCanBeStored() {
        val session = RouteRecordingSessionState()
        session.ensureDraft(null)
        session.start(nowElapsedRealtimeMillis = 100L)
        session.pause(
            nowElapsedRealtimeMillis = 200L,
            interruptionReason = RouteRecordingInterruptionReason.PROVIDER_CALLBACK_FAILED,
            interruptionMessage = "Location callback failed. Recording paused.",
        )

        assertEquals(
            RouteRecordingInterruptionReason.PROVIDER_CALLBACK_FAILED,
            session.currentState().interruptionReason,
        )
    }
}

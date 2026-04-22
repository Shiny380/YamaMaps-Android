package com.example.mapapp.record

import com.example.mapapp.MapActivityState
import com.example.mapapp.R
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
            interruptionMessageRes = R.string.route_recording_interruption_notification_permission_required,
        )

        val snapshot = session.currentState()
        assertEquals(RouteRecordingStatus.PAUSED, snapshot.status)
        assertEquals(
            RouteRecordingInterruptionReason.NOTIFICATION_PERMISSION_REQUIRED,
            snapshot.interruptionReason,
        )
        assertEquals(
            R.string.route_recording_interruption_notification_permission_required,
            snapshot.interruptionMessageRes,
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

        assertTrue(recording.shouldEnterForeground)
        assertTrue(recording.shouldSyncWithSession)
        assertFalse(recording.shouldStopSelf)
        assertTrue(paused.shouldEnterForeground)
        assertFalse(paused.shouldSyncWithSession)
        assertFalse(paused.shouldStopSelf)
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
            interruptionMessageRes = R.string.route_recording_interruption_provider_callback_failed,
        )

        assertEquals(
            RouteRecordingInterruptionReason.PROVIDER_CALLBACK_FAILED,
            session.currentState().interruptionReason,
        )
        assertEquals(
            R.string.route_recording_interruption_provider_callback_failed,
            session.currentState().interruptionMessageRes,
        )
    }

    @Test
    fun primaryActionPolicyDifferentiatesStartResumeAndPause() {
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

        assertEquals(RouteRecordingPrimaryAction.START, resolveRouteRecordingPrimaryAction(emptyPaused))
        assertEquals(RouteRecordingPrimaryAction.RESUME, resolveRouteRecordingPrimaryAction(pausedWithPoints))
        assertEquals(RouteRecordingPrimaryAction.PAUSE, resolveRouteRecordingPrimaryAction(recording))
    }

    @Test
    fun exitPoliciesPreserveDraftForBackAndDoneButClearAfterSaveOrDiscard() {
        val back = resolveRouteRecordingExit(RouteRecordingExitTrigger.BACK)
        val done = resolveRouteRecordingExit(RouteRecordingExitTrigger.DONE)
        val saveSuccess = resolveRouteRecordingExit(RouteRecordingExitTrigger.SAVE_SUCCESS)
        val discard = resolveRouteRecordingExit(RouteRecordingExitTrigger.DISCARD)

        assertEquals(MapActivityState.DEFAULT, back.nextActivityState)
        assertTrue(back.shouldStopBackgroundCapture)
        assertFalse(back.shouldClearDraft)
        assertTrue(back.shouldNavigateBack)

        assertEquals(MapActivityState.DEFAULT, done.nextActivityState)
        assertTrue(done.shouldStopBackgroundCapture)
        assertFalse(done.shouldClearDraft)
        assertFalse(done.shouldNavigateBack)

        assertEquals(MapActivityState.DEFAULT, saveSuccess.nextActivityState)
        assertTrue(saveSuccess.shouldStopBackgroundCapture)
        assertTrue(saveSuccess.shouldClearDraft)
        assertFalse(saveSuccess.shouldNavigateBack)

        assertEquals(MapActivityState.DEFAULT, discard.nextActivityState)
        assertTrue(discard.shouldStopBackgroundCapture)
        assertTrue(discard.shouldClearDraft)
        assertFalse(discard.shouldNavigateBack)
    }
}

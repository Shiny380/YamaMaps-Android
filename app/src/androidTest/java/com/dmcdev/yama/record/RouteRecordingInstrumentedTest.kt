package com.dmcdev.yama.record

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dmcdev.yama.R
import com.dmcdev.yama.map.chrome.MapActionDock
import com.dmcdev.yama.map.model.MapActivityState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RouteRecordingInstrumentedTest {
    private val userId = "user-1"

    @get:Rule
    val composeRule = createComposeRule()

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

        val savedFile = repository.saveRoute(
            userId = userId,
            route = route,
            requestedFileName = "instrumented_route",
        )
        val parsed = repository.readRouteDocument(savedFile.toPath())

        assertTrue(savedFile.exists())
        assertEquals("routes", savedFile.parentFile?.parentFile?.name)
        assertEquals(2, parsed.trackPoints().size)
        assertEquals("region-1", parsed.metadataExtension("id"))
    }

    @Test
    fun primaryActionResourcesMatchStartResumePauseStates() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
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

        assertEquals(
            context.getString(R.string.route_recording_action_start),
            context.getString(routeRecordingPrimaryActionLabelRes(emptyPaused)),
        )
        assertEquals(
            context.getString(R.string.route_recording_action_resume),
            context.getString(routeRecordingPrimaryActionLabelRes(pausedWithPoints)),
        )
        assertEquals(
            context.getString(R.string.route_recording_action_pause),
            context.getString(routeRecordingPrimaryActionLabelRes(recording)),
        )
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

    @Test
    fun mapActionDockShowsRecordToolAndHonorsRegionAvailability() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val recordLabel = context.getString(R.string.route_recording_dock_label)
        val recordingsLabel = context.getString(R.string.route_recordings_dock_label)
        var disabledRecordClicks = 0
        var disabledRecordingsClicks = 0

        composeRule.setContent {
            MaterialTheme {
                var expanded by remember { mutableStateOf(true) }
                MapActionDock(
                    dockOnLeft = false,
                    expanded = expanded,
                    canDraw = true,
                    canRecord = false,
                    canDownloadRegion = false,
                    onExpandedChange = { expanded = it },
                    onMainMenuClick = {},
                    onCanvasPickerClick = {},
                    onRecordingsClick = { disabledRecordingsClicks += 1 },
                    onDrawClick = {},
                    onRecordClick = { disabledRecordClicks += 1 },
                    onDownloadRegionClick = {},
                    utilityButtons = {},
                )
            }
        }

        assertEquals(1, composeRule.onAllNodesWithText(recordLabel).fetchSemanticsNodes().size)
        assertEquals(1, composeRule.onAllNodesWithText(recordingsLabel).fetchSemanticsNodes().size)
        composeRule.onNodeWithText(recordLabel).performClick()
        composeRule.onNodeWithText(recordingsLabel).performClick()
        assertEquals(0, disabledRecordClicks)
        assertEquals(0, disabledRecordingsClicks)

        var enabledRecordClicks = 0
        var enabledRecordingsClicks = 0
        composeRule.setContent {
            MaterialTheme {
                var expanded by remember { mutableStateOf(true) }
                MapActionDock(
                    dockOnLeft = false,
                    expanded = expanded,
                    canDraw = true,
                    canRecord = true,
                    canDownloadRegion = false,
                    onExpandedChange = { expanded = it },
                    onMainMenuClick = {},
                    onCanvasPickerClick = {},
                    onRecordingsClick = { enabledRecordingsClicks += 1 },
                    onDrawClick = {},
                    onRecordClick = { enabledRecordClicks += 1 },
                    onDownloadRegionClick = {},
                    utilityButtons = {},
                )
            }
        }

        composeRule.onNodeWithText(recordingsLabel).performClick()
        composeRule.onNodeWithText(recordLabel).performClick()
        assertEquals(1, enabledRecordClicks)
        assertEquals(1, enabledRecordingsClicks)
    }

    @Test
    fun recordingPickerSheetShowsEmptyStateWhenThereAreNoSavedRoutes() {
        composeRule.setContent {
            MaterialTheme {
                RecordingPickerSheet(
                    recordings = emptyList(),
                    regionName = "Ridge",
                    onDismiss = {},
                    onRecordingImportRequested = {},
                    onRecordingSelected = {},
                    onRecordingTrackRequested = {},
                    onRecordingExportRequested = {},
                    onRecordingInfoRequested = {},
                    onRecordingDeleteRequested = {},
                )
            }
        }

        assertEquals(
            1,
            composeRule.onAllNodesWithText("Activities for Ridge").fetchSemanticsNodes().size,
        )
        assertEquals(
            1,
            composeRule.onAllNodesWithText("No saved activities for this region yet.")
                .fetchSemanticsNodes().size,
        )
    }

    @Test
    fun recordingPickerSheetShowsDeleteMenuAndRowTapDoesNotTriggerDelete() {
        var deleteClicks = 0
        var selectClicks = 0
        composeRule.setContent {
            MaterialTheme {
                RecordingPickerSheet(
                    recordings = listOf(
                        SavedRouteRecording(
                            id = "route-1",
                            name = "Morning Walk",
                            savedAtEpochMs = 1_700_000_000_000L,
                            updatedAtEpochMs = 1_700_000_000_000L,
                            backingFile = InstrumentationRegistry.getInstrumentation()
                                .targetContext
                                .filesDir
                                .resolve("route-1.gpx"),
                            regionMetadata = RecordingRegionMetadata(
                                regionId = "region-1",
                                regionName = "Ridge",
                                regionSlug = "ridge",
                                source = "online",
                            ),
                        )
                    ),
                    regionName = "Ridge",
                    onDismiss = {},
                    onRecordingImportRequested = {},
                    onRecordingSelected = { selectClicks += 1 },
                    onRecordingTrackRequested = {},
                    onRecordingExportRequested = {},
                    onRecordingInfoRequested = {},
                    onRecordingDeleteRequested = { deleteClicks += 1 },
                )
            }
        }

        composeRule.onNodeWithText("Morning Walk").performClick()
        assertEquals(1, selectClicks)
        assertEquals(0, deleteClicks)

        composeRule.onNodeWithContentDescription("Recording actions").performClick()
        assertEquals(1, composeRule.onAllNodesWithText("Delete").fetchSemanticsNodes().size)
        composeRule.onNodeWithText("Delete").performClick()
        assertEquals(1, deleteClicks)
    }

    @Test
    fun newRecordDraftStartsPausedAndCloseLeavesDraftResumable() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val session = RouteRecordingSessionState()
        session.ensureDraft(
            RecordingRegionMetadata(
                regionId = "region-1",
                regionName = "Region 1",
                regionSlug = "region_1",
                source = "online",
            )
        )

        val snapshot = session.currentState()
        assertEquals(RouteRecordingStatus.PAUSED, snapshot.status)
        assertTrue(snapshot.hasDraft)
        assertTrue(snapshot.points.isEmpty())
        assertEquals(
            RouteRecordingPrimaryAction.START,
            resolveRouteRecordingPrimaryAction(snapshot)
        )

        var closeClicks = 0
        composeRule.setContent {
            MaterialTheme {
                RecordingPalette(
                    snapshot = snapshot,
                    recordedDurationMillis = null,
                    stats = null,
                    onStartOrResume = {},
                    onPause = {},
                    onCancel = {},
                    onSave = {},
                    onClose = { closeClicks += 1 },
                )
            }
        }

        composeRule.onNodeWithContentDescription(
            context.getString(R.string.route_recording_action_start_description),
        )
        assertEquals(
            1,
            composeRule.onAllNodesWithContentDescription(
                context.getString(R.string.route_recording_action_start_description),
            ).fetchSemanticsNodes().size,
        )
        composeRule.onNodeWithContentDescription(
            context.getString(R.string.route_recording_close_description),
        ).performClick()
        assertEquals(
            1,
            composeRule.onAllNodesWithContentDescription(
                context.getString(R.string.route_recording_save_description),
            ).fetchSemanticsNodes().size,
        )

        assertEquals(1, closeClicks)
        assertFalse(resolveRouteRecordingExit(RouteRecordingExitTrigger.CLOSE).shouldClearDraft)
        assertEquals(RouteRecordingStatus.PAUSED, session.currentState().status)
        assertTrue(session.currentState().hasDraft)
    }

    @Test
    fun pausedSaveFlowWritesRouteAndClearsDraft() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val session = RouteRecordingSessionState()
        val repository = RouteGpxRepository(context)

        session.ensureDraft(
            RecordingRegionMetadata(
                regionId = "region-9",
                regionName = "Region 9",
                regionSlug = "region_9",
                source = "offline",
            )
        )
        session.start(nowElapsedRealtimeMillis = 10L)
        session.appendPoint(
            RecordedTrackPoint(
                latitude = -36.0,
                longitude = 148.0,
                timeEpochMillis = 100L,
            )
        )
        session.pause(nowElapsedRealtimeMillis = 25L)

        val savedFile = repository.saveRoute(
            userId = userId,
            route = session.snapshotRoute(
                name = "paused_route",
                exportedAtEpochMillis = 50L,
                nowElapsedRealtimeMillis = 25L,
            ),
            requestedFileName = "paused_route",
        )

        assertTrue(savedFile.exists())
        assertTrue(session.currentState().hasDraft)
        assertEquals(RouteRecordingStatus.PAUSED, session.currentState().status)
        assertTrue(canConfirmSaveRecordedRoute(session.currentState(), "paused_route.gpx"))

        session.clearDraft()

        assertEquals(RouteRecordingStatus.IDLE, session.currentState().status)
        assertFalse(session.currentState().hasDraft)
        assertEquals(
            MapActivityState.DEFAULT,
            resolveRouteRecordingExit(RouteRecordingExitTrigger.SAVE_SUCCESS).nextActivityState,
        )
    }
}

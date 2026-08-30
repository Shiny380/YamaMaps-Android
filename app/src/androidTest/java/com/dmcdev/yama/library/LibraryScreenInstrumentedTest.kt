package com.dmcdev.yama.library

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LibraryScreenInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun emptyState_pullToRefreshRequestsRefresh() {
        assertPullToRefreshRequestsRefresh(
            LibraryScreenState(
                selectedTab = LibraryTab.Canvases,
                canImport = false,
                isLoading = false,
                isRefreshing = false,
                emptyMessage = "No saved plans.",
            ),
        )
    }

    private fun assertPullToRefreshRequestsRefresh(state: LibraryScreenState) {
        var refreshRequests = 0
        composeRule.setContent {
            MaterialTheme {
                LibraryScreen(
                    state = state,
                    onTabSelected = {},
                    onImportClick = {},
                    onCanvasOpenRequested = {},
                    onCanvasExportRequested = {},
                    onCanvasInfoRequested = {},
                    onCanvasDeleteRequested = {},
                    onRecordingOpenRequested = {},
                    onRecordingTrackRequested = {},
                    onRecordingExportRequested = {},
                    onRecordingInfoRequested = {},
                    onRecordingDeleteRequested = {},
                    onRefreshRequested = { refreshRequests += 1 },
                )
            }
        }

        composeRule.onNodeWithTag(LIBRARY_EMPTY_STATE_TEST_TAG).performTouchInput {
            swipeDown()
        }

        composeRule.runOnIdle {
            assertEquals(1, refreshRequests)
        }
    }
}

package com.dmcdev.yama.map.screen

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecordingInfoStatsFooterInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun unloadedLoadingAndFailedStatesStayUnchanged() {
        composeRule.setContent {
            MaterialTheme {
                RecordingInfoStatsFooter(
                    state = RecordingInfoStatsState.Unloaded,
                    onLoad = {},
                )
            }
        }
        composeRule.onNodeWithText("Load").assertExists()

        composeRule.setContent {
            MaterialTheme {
                RecordingInfoStatsFooter(
                    state = RecordingInfoStatsState.Loading,
                    onLoad = {},
                )
            }
        }
        composeRule.onNodeWithText("Loading stats...").assertExists()
        composeRule.onNodeWithText("Load").assertExists()

        composeRule.setContent {
            MaterialTheme {
                RecordingInfoStatsFooter(
                    state = RecordingInfoStatsState.Failed,
                    onLoad = {},
                )
            }
        }
        composeRule.onNodeWithText("Couldn't load stats.").assertExists()
        composeRule.onNodeWithText("Load").assertExists()
    }
}

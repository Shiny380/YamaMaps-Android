package com.dmcdev.yama.elevation

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ElevationProfileContentInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun profileShowsChartContainer() {
        composeRule.setContent {
            MaterialTheme {
                ElevationProfileContent(profile = profile())
            }
        }

        assertEquals(
            1,
            composeRule.onAllNodesWithTag(ELEVATION_PROFILE_CHART_TEST_TAG)
                .fetchSemanticsNodes().size,
        )
        assertEquals(
            0,
            composeRule.onAllNodesWithText(ELEVATION_PROFILE_NO_DATA_TEXT)
                .fetchSemanticsNodes().size,
        )
    }

    @Test
    fun nullProfileShowsNoDataMessage() {
        composeRule.setContent {
            MaterialTheme {
                ElevationProfileContent(profile = null)
            }
        }

        assertEquals(
            1,
            composeRule.onAllNodesWithText(ELEVATION_PROFILE_NO_DATA_TEXT)
                .fetchSemanticsNodes().size,
        )
        assertEquals(
            0,
            composeRule.onAllNodesWithTag(ELEVATION_PROFILE_CHART_TEST_TAG)
                .fetchSemanticsNodes().size,
        )
    }

    @Test
    fun singleSampleProfileFallsBackToNoDataMessage() {
        composeRule.setContent {
            MaterialTheme {
                ElevationProfileContent(
                    profile = ElevationProfile(
                        samples = listOf(
                            ElevationProfileSample(
                                distanceMeters = 0.0,
                                elevationMeters = 120.0,
                            ),
                        ),
                    ),
                )
            }
        }

        assertEquals(
            1,
            composeRule.onAllNodesWithText(ELEVATION_PROFILE_NO_DATA_TEXT)
                .fetchSemanticsNodes().size,
        )
        assertEquals(
            0,
            composeRule.onAllNodesWithTag(ELEVATION_PROFILE_CHART_TEST_TAG)
                .fetchSemanticsNodes().size,
        )
    }

    private fun profile() = ElevationProfile(
        samples = listOf(
            ElevationProfileSample(
                distanceMeters = 0.0,
                elevationMeters = 120.0,
            ),
            ElevationProfileSample(
                distanceMeters = 400.0,
                elevationMeters = 138.0,
            ),
            ElevationProfileSample(
                distanceMeters = 900.0,
                elevationMeters = 128.0,
            ),
            ElevationProfileSample(
                distanceMeters = 1_250.0,
                elevationMeters = 154.0,
            ),
        ),
    )
}

package com.dmcdev.yama.map.chrome

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MapChromeTest {
    @Test
    fun formatLocationAccuracyFormatsCompactMeters() {
        assertEquals(
            "±8m",
            formatLocationAccuracyMeters(
                hasUserLocationFix = true,
                hasAccuracy = true,
                accuracyMeters = 8.4f,
            ),
        )
    }

    @Test
    fun formatLocationAccuracyReturnsNullWithoutFixOrAccuracy() {
        assertNull(
            formatLocationAccuracyMeters(
                hasUserLocationFix = false,
                hasAccuracy = true,
                accuracyMeters = 8f,
            ),
        )
        assertNull(
            formatLocationAccuracyMeters(
                hasUserLocationFix = true,
                hasAccuracy = false,
                accuracyMeters = 8f,
            ),
        )
    }

    @Test
    fun formatLocationAccuracyReturnsNullForInvalidAccuracy() {
        assertNull(
            formatLocationAccuracyMeters(
                hasUserLocationFix = true,
                hasAccuracy = true,
                accuracyMeters = Float.NaN,
            ),
        )
    }
}

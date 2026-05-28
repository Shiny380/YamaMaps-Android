package com.dmcdev.yama.elevation

import org.junit.Assert.assertEquals
import org.junit.Test

class ElevationProfileChartTest {
    @Test
    fun sanitizeChartXValue_limitsPrecisionToFourDecimals() {
        assertEquals(12.3457, sanitizeChartXValue(12.3456789), 0.0)
        assertEquals(12.3456, sanitizeChartXValue(12.3456499), 0.0)
        assertEquals(0.0, sanitizeChartXValue(0.00004), 0.0)
    }
}

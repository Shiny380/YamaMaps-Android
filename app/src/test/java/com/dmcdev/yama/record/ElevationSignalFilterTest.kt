package com.dmcdev.yama.record

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ElevationSignalFilterTest {
    @Test
    fun apply_rejectsIsolatedSpikeBeforeMedianFilter() {
        val filter = filter()
        repeat(3) { index -> filter.apply(100.0, index * NANOS_PER_SECOND) }

        val spike = filter.apply(110.0, 3L * NANOS_PER_SECOND)
        val recovered = filter.apply(100.1, 4L * NANOS_PER_SECOND)

        assertFalse(spike.accepted)
        assertEquals(100.0, spike.filteredMeters ?: 0.0, 0.0)
        assertTrue(recovered.accepted)
        assertEquals(100.0, recovered.filteredMeters ?: 0.0, 0.0)
    }

    @Test
    fun apply_confirmsRapidSustainedDescentWithoutRateLimit() {
        val filter = filter()
        repeat(3) { index -> filter.apply(100.0, index * NANOS_PER_SECOND) }

        val firstRapidSample = filter.apply(90.0, 3L * NANOS_PER_SECOND)
        val confirmingRapidSample = filter.apply(80.0, 4L * NANOS_PER_SECOND)

        assertFalse(firstRapidSample.accepted)
        assertTrue(confirmingRapidSample.accepted)
    }

    @Test
    fun apply_usesConfiguredElapsedTimeForEma() {
        val config = ElevationFilterConfig(
            medianWindowSize = 5,
            timeConstantNanos = 3L * NANOS_PER_SECOND,
            spikeDeviationFloorMeters = 20.0,
        )
        val filter = ElevationSignalFilter(config)
        filter.apply(100.0, 0L)

        val result = filter.apply(110.0, config.timeConstantNanos)

        assertEquals(106.32120558828558, result.filteredMeters ?: 0.0, 0.0000001)
    }

    private fun filter() = ElevationSignalFilter(
        ElevationFilterConfig(
            medianWindowSize = 5,
            timeConstantNanos = 3L * NANOS_PER_SECOND,
            spikeDeviationFloorMeters = 3.0,
        )
    )

    private companion object {
        const val NANOS_PER_SECOND = 1_000_000_000L
    }
}

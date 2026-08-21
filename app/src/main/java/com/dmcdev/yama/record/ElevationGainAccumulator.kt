package com.dmcdev.yama.record

data class ElevationGainAccumulator(
    val source: RecordedElevationSource? = null,
    private val direction: ElevationDirection? = null,
    private val extremumMeters: Double? = null,
) {
    fun add(elevationMeters: Double?): ElevationGainUpdate {
        elevationMeters ?: return ElevationGainUpdate(this)
        val previousExtremumMeters = extremumMeters ?: return ElevationGainUpdate(
            accumulator = copy(extremumMeters = elevationMeters),
        )
        val thresholdMeters = source?.gainReversalMeters ?: return ElevationGainUpdate(this)
        return when (direction) {
            null -> startExcursion(elevationMeters, previousExtremumMeters, thresholdMeters)
            ElevationDirection.ASCENDING -> continueAscending(
                elevationMeters,
                previousExtremumMeters,
                thresholdMeters,
            )

            ElevationDirection.DESCENDING -> continueDescending(
                elevationMeters,
                previousExtremumMeters,
                thresholdMeters,
            )
        }
    }

    private fun startExcursion(
        elevationMeters: Double,
        previousExtremumMeters: Double,
        thresholdMeters: Double,
    ): ElevationGainUpdate {
        val deltaMeters = elevationMeters - previousExtremumMeters
        return when {
            deltaMeters >= thresholdMeters -> ElevationGainUpdate(
                accumulator = copy(
                    direction = ElevationDirection.ASCENDING,
                    extremumMeters = elevationMeters,
                ),
                ascentMeters = deltaMeters,
            )

            -deltaMeters >= thresholdMeters -> ElevationGainUpdate(
                accumulator = copy(
                    direction = ElevationDirection.DESCENDING,
                    extremumMeters = elevationMeters,
                ),
                descentMeters = -deltaMeters,
            )

            else -> ElevationGainUpdate(this)
        }
    }

    private fun continueAscending(
        elevationMeters: Double,
        previousExtremumMeters: Double,
        thresholdMeters: Double,
    ): ElevationGainUpdate = when {
        elevationMeters > previousExtremumMeters -> ElevationGainUpdate(
            accumulator = copy(extremumMeters = elevationMeters),
            ascentMeters = elevationMeters - previousExtremumMeters,
        )

        previousExtremumMeters - elevationMeters >= thresholdMeters -> ElevationGainUpdate(
            accumulator = copy(
                direction = ElevationDirection.DESCENDING,
                extremumMeters = elevationMeters,
            ),
            descentMeters = previousExtremumMeters - elevationMeters,
        )

        else -> ElevationGainUpdate(this)
    }

    private fun continueDescending(
        elevationMeters: Double,
        previousExtremumMeters: Double,
        thresholdMeters: Double,
    ): ElevationGainUpdate = when {
        elevationMeters < previousExtremumMeters -> ElevationGainUpdate(
            accumulator = copy(extremumMeters = elevationMeters),
            descentMeters = previousExtremumMeters - elevationMeters,
        )

        elevationMeters - previousExtremumMeters >= thresholdMeters -> ElevationGainUpdate(
            accumulator = copy(
                direction = ElevationDirection.ASCENDING,
                extremumMeters = elevationMeters,
            ),
            ascentMeters = elevationMeters - previousExtremumMeters,
        )

        else -> ElevationGainUpdate(this)
    }
}

data class ElevationGainUpdate(
    val accumulator: ElevationGainAccumulator,
    val ascentMeters: Double = 0.0,
    val descentMeters: Double = 0.0,
)

enum class ElevationDirection {
    ASCENDING,
    DESCENDING,
}

private val RecordedElevationSource.gainReversalMeters: Double
    get() = when (this) {
        RecordedElevationSource.GPS_FALLBACK -> ElevationAlgorithmConfig.GPS_GAIN_REVERSAL_METERS
        RecordedElevationSource.BAROMETER -> ElevationAlgorithmConfig.BAROMETER_GAIN_REVERSAL_METERS
    }

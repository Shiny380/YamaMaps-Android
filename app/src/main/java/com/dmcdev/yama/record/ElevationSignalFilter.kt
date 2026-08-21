package com.dmcdev.yama.record

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

internal data class ElevationFilterResult(
    val filteredMeters: Double?,
    val accepted: Boolean,
)

internal class ElevationSignalFilter(
    private val config: ElevationFilterConfig,
) {
    private val recentMeasurements = ArrayDeque<Double>()
    private var filteredMeters: Double? = null
    private var lastAcceptedTimestampNanos: Long? = null
    private var pendingSpike: ElevationSample? = null

    fun reset() {
        recentMeasurements.clear()
        filteredMeters = null
        lastAcceptedTimestampNanos = null
        pendingSpike = null
    }

    fun apply(rawMeters: Double, elapsedRealtimeNanos: Long): ElevationFilterResult {
        if (!rawMeters.isFinite() || !hasNewerTimestamp(elapsedRealtimeNanos)) {
            return ElevationFilterResult(filteredMeters, accepted = false)
        }

        val sample = ElevationSample(rawMeters, elapsedRealtimeNanos)
        val pending = pendingSpike
        if (pending != null && isSpike(sample) && supportsPendingSpike(pending, sample)) {
            pendingSpike = null
            accept(pending)
            return accept(sample)
        }

        if (isSpike(sample)) {
            pendingSpike = sample
            return ElevationFilterResult(filteredMeters, accepted = false)
        }

        pendingSpike = null
        return accept(sample)
    }

    fun currentFilteredMeters(): Double? = filteredMeters

    private fun hasNewerTimestamp(timestampNanos: Long): Boolean =
        lastAcceptedTimestampNanos?.let { timestampNanos > it } ?: true

    private fun isSpike(sample: ElevationSample): Boolean {
        if (recentMeasurements.isEmpty()) return false
        val median = recentMeasurements.median()
        val medianAbsoluteDeviation = recentMeasurements
            .map { abs(it - median) }
            .median()
        val threshold = max(
            config.spikeDeviationFloorMeters,
            medianAbsoluteDeviation * MEDIAN_ABSOLUTE_DEVIATION_MULTIPLIER,
        )
        return abs(sample.meters - median) > threshold
    }

    private fun supportsPendingSpike(
        pending: ElevationSample,
        candidate: ElevationSample,
    ): Boolean {
        val median = recentMeasurements.median()
        val pendingDelta = pending.meters - median
        val candidateDelta = candidate.meters - median
        return candidate.elapsedRealtimeNanos > pending.elapsedRealtimeNanos &&
                pendingDelta * candidateDelta > 0.0
    }

    private fun accept(sample: ElevationSample): ElevationFilterResult {
        val alpha = lastAcceptedTimestampNanos?.let { timestampNanos ->
            smoothingAlpha(sample.elapsedRealtimeNanos - timestampNanos)
        } ?: 1.0
        recentMeasurements.addLast(sample.meters)
        if (recentMeasurements.size > config.medianWindowSize) {
            recentMeasurements.removeFirst()
        }
        val median = recentMeasurements.median()
        val nextFilteredMeters = filteredMeters?.let { previous ->
            previous + alpha * (median - previous)
        } ?: median
        filteredMeters = nextFilteredMeters
        lastAcceptedTimestampNanos = sample.elapsedRealtimeNanos
        return ElevationFilterResult(nextFilteredMeters, accepted = true)
    }

    private fun smoothingAlpha(elapsedNanos: Long): Double =
        1.0 - exp(elapsedNanos.toDouble() / -config.timeConstantNanos)

    private fun Collection<Double>.median(): Double = sorted()[size / 2]

    private data class ElevationSample(
        val meters: Double,
        val elapsedRealtimeNanos: Long,
    )

    private companion object {
        const val MEDIAN_ABSOLUTE_DEVIATION_MULTIPLIER = 3.0
    }
}

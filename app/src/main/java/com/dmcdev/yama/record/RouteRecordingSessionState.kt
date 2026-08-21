package com.dmcdev.yama.record

import androidx.annotation.StringRes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class RouteRecordingSessionSnapshot(
    val status: RouteRecordingStatus = RouteRecordingStatus.IDLE,
    val points: List<RecordedTrackPoint> = emptyList(),
    val totals: RouteRecordingTotals = RouteRecordingTotals(),
    val accumulatedRecordedMillis: Long = 0L,
    val activeRecordingStartedElapsedRealtimeMillis: Long? = null,
    val hasStartedRecording: Boolean = false,
    val regionMetadata: RecordingRegionMetadata? = null,
    val barometricCalibration: BarometricCalibration? = null,
    val elevationStatus: RecordingElevationStatus = RecordingElevationStatus.NOT_STARTED,
    @param:StringRes val recordingWarningMessageRes: Int? = null,
    val interruptionReason: RouteRecordingInterruptionReason? = null,
    @param:StringRes val interruptionMessageRes: Int? = null,
) {
    val hasDraft: Boolean
        get() = status != RouteRecordingStatus.IDLE || points.isNotEmpty()

    val canSave: Boolean
        get() = canSaveRecordedRoute(this)

    val shouldConfirmCancel: Boolean
        get() = shouldConfirmCancelRecording(this)
}

class RouteRecordingSessionState {
    private val lock = Any()
    private val _state = MutableStateFlow(RouteRecordingSessionSnapshot())

    val state: StateFlow<RouteRecordingSessionSnapshot> = _state.asStateFlow()

    fun currentState(): RouteRecordingSessionSnapshot = _state.value

    fun ensureDraft(regionMetadata: RecordingRegionMetadata?) {
        synchronized(lock) {
            val current = _state.value
            val resolvedRegion = current.regionMetadata ?: regionMetadata
            _state.value = when {
                current.status == RouteRecordingStatus.IDLE && current.points.isEmpty() -> {
                    current.copy(
                        status = RouteRecordingStatus.PAUSED,
                        regionMetadata = resolvedRegion,
                    )
                }

                current.regionMetadata == null && resolvedRegion != null -> {
                    current.copy(regionMetadata = resolvedRegion)
                }

                else -> current
            }
        }
    }

    fun updateRegionMetadata(regionMetadata: RecordingRegionMetadata?) {
        synchronized(lock) {
            val current = _state.value
            if (current.hasDraft) {
                _state.value = current.copy(regionMetadata = regionMetadata)
            }
        }
    }

    fun start(nowElapsedRealtimeMillis: Long) {
        activateRecording(nowElapsedRealtimeMillis)
    }

    fun resume(nowElapsedRealtimeMillis: Long) {
        activateRecording(nowElapsedRealtimeMillis)
    }

    private fun activateRecording(nowElapsedRealtimeMillis: Long) {
        synchronized(lock) {
            val current = _state.value
            if (current.status == RouteRecordingStatus.RECORDING) {
                return
            }
            _state.value = current.copy(
                status = RouteRecordingStatus.RECORDING,
                activeRecordingStartedElapsedRealtimeMillis = nowElapsedRealtimeMillis,
                hasStartedRecording = true,
                recordingWarningMessageRes = null,
                interruptionReason = null,
                interruptionMessageRes = null,
            )
        }
    }

    fun pause(
        nowElapsedRealtimeMillis: Long,
        interruptionReason: RouteRecordingInterruptionReason? = null,
        @StringRes interruptionMessageRes: Int? = null,
    ) {
        synchronized(lock) {
            val current = _state.value
            if (current.status == RouteRecordingStatus.IDLE) {
                return
            }
            val additionalRecordedMillis =
                if (current.status == RouteRecordingStatus.RECORDING) {
                    (nowElapsedRealtimeMillis - (current.activeRecordingStartedElapsedRealtimeMillis
                        ?: nowElapsedRealtimeMillis)).coerceAtLeast(0L)
                } else {
                    0L
                }
            val recordedDurationMillis =
                current.accumulatedRecordedMillis + additionalRecordedMillis
            _state.value = current.copy(
                status = RouteRecordingStatus.PAUSED,
                accumulatedRecordedMillis = recordedDurationMillis,
                activeRecordingStartedElapsedRealtimeMillis = null,
                recordingWarningMessageRes = null,
                interruptionReason = interruptionReason,
                interruptionMessageRes = interruptionMessageRes,
            )
        }
    }

    fun clearDraft() {
        synchronized(lock) {
            _state.value = RouteRecordingSessionSnapshot()
        }
    }

    fun appendPoint(point: RecordedTrackPoint) {
        synchronized(lock) {
            val current = _state.value
            if (current.status != RouteRecordingStatus.RECORDING) {
                return
            }
            _state.value = current.copy(
                points = current.points + point,
                totals = current.points.lastOrNull()?.let { previousPoint ->
                    current.totals.addSegment(previousPoint, point)
                } ?: current.totals,
            )
        }
    }

    fun setElevationStatus(status: RecordingElevationStatus) {
        synchronized(lock) {
            val current = _state.value
            if (current.status != RouteRecordingStatus.IDLE && current.elevationStatus != status) {
                _state.value = current.copy(elevationStatus = status)
            }
        }
    }

    fun applyBarometricCalibration(calibration: BarometricCalibration) {
        synchronized(lock) {
            val current = _state.value
            val points = current.points.map { point ->
                (point.barometerFilteredRelativeAltitudeMeters
                    ?: point.barometerRelativeAltitudeMeters)
                    ?.let { relativeAltitude ->
                        point.copy(
                            elevationMeters = calibration.deriveElevationMeters(relativeAltitude),
                            elevationSource = RecordedElevationSource.BAROMETER,
                        )
                    } ?: point
            }
            _state.value = current.copy(
                points = points,
                totals = calculateRouteRecordingTotals(points),
                barometricCalibration = calibration,
            )
        }
    }

    fun setRecordingWarning(@StringRes warningMessageRes: Int) {
        synchronized(lock) {
            val current = _state.value
            if (current.status != RouteRecordingStatus.RECORDING ||
                current.recordingWarningMessageRes == warningMessageRes
            ) {
                return
            }
            _state.value = current.copy(recordingWarningMessageRes = warningMessageRes)
        }
    }

    fun clearRecordingWarning() {
        synchronized(lock) {
            val current = _state.value
            if (current.recordingWarningMessageRes == null) {
                return
            }
            _state.value = current.copy(recordingWarningMessageRes = null)
        }
    }

    fun recordedDurationMillis(nowElapsedRealtimeMillis: Long): Long {
        val current = _state.value
        val activeAdditional =
            if (current.status == RouteRecordingStatus.RECORDING) {
                (nowElapsedRealtimeMillis - (current.activeRecordingStartedElapsedRealtimeMillis
                    ?: nowElapsedRealtimeMillis)).coerceAtLeast(0L)
            } else {
                0L
            }
        return current.accumulatedRecordedMillis + activeAdditional
    }

    fun snapshotRoute(
        name: String,
        exportedAtEpochMillis: Long,
        nowElapsedRealtimeMillis: Long,
    ): RecordedRoute = RecordedRoute(
        name = name,
        exportedAtEpochMillis = exportedAtEpochMillis,
        recordedDurationMillis = recordedDurationMillis(nowElapsedRealtimeMillis),
        points = _state.value.points,
        regionMetadata = _state.value.regionMetadata,
        barometricCalibration = _state.value.barometricCalibration,
    )
}

package com.dmcdev.yama.record

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

enum class BarometricAltitudeAvailability {
    AVAILABLE,
    UNSUPPORTED,
}

data class BarometricAltitudeSample(
    val relativeAltitudeMeters: Double,
    val elapsedRealtimeNanos: Long,
)

interface BarometricAltitudeSource {
    val availability: BarometricAltitudeAvailability

    fun start()
    fun stop()
    fun latestSample(): BarometricAltitudeSample?
}

internal object UnsupportedBarometricAltitudeSource : BarometricAltitudeSource {
    override val availability = BarometricAltitudeAvailability.UNSUPPORTED

    override fun start() = Unit
    override fun stop() = Unit
    override fun latestSample(): BarometricAltitudeSample? = null
}

class AndroidBarometricAltitudeSource(context: Context) : BarometricAltitudeSource,
    SensorEventListener {
    private val sensorManager = context.getSystemService(SensorManager::class.java)
    private val pressureSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_PRESSURE)
    override val availability: BarometricAltitudeAvailability = if (pressureSensor == null) {
        BarometricAltitudeAvailability.UNSUPPORTED
    } else {
        BarometricAltitudeAvailability.AVAILABLE
    }

    private var streamReferencePressureHpa: Float? = null
    private var accumulatedRelativeAltitudeMeters = 0.0
    private var lastRelativeAltitudeMeters: Double? = null
    private var sensorIsReliable = true

    @Volatile
    private var latestSample: BarometricAltitudeSample? = null

    override fun start() {
        val sensor = pressureSensor ?: return
        streamReferencePressureHpa = null
        latestSample = null
        sensorManager?.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
    }

    override fun stop() {
        lastRelativeAltitudeMeters?.let { accumulatedRelativeAltitudeMeters = it }
        sensorManager?.unregisterListener(this)
        streamReferencePressureHpa = null
        latestSample = null
    }

    override fun latestSample(): BarometricAltitudeSample? = latestSample

    override fun onSensorChanged(event: SensorEvent) {
        val pressureHpa = event.values.firstOrNull() ?: return
        if (!pressureHpa.isFinite() || pressureHpa <= 0f) return
        val referencePressureHpa = streamReferencePressureHpa ?: pressureHpa.also {
            streamReferencePressureHpa = it
        }
        val relativeAltitudeMeters = accumulatedRelativeAltitudeMeters +
                SensorManager.getAltitude(referencePressureHpa, pressureHpa).toDouble()
        if (!relativeAltitudeMeters.isFinite() || !sensorIsReliable) return
        lastRelativeAltitudeMeters = relativeAltitudeMeters

        latestSample = BarometricAltitudeSample(
            relativeAltitudeMeters = relativeAltitudeMeters,
            elapsedRealtimeNanos = event.timestamp,
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        val nowReliable = accuracy != SensorManager.SENSOR_STATUS_UNRELIABLE
        if (sensorIsReliable == nowReliable) return
        sensorIsReliable = nowReliable
        latestSample = null
    }
}

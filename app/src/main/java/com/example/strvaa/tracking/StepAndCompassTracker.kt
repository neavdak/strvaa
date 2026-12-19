package com.example.strvaa.tracking

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.example.strvaa.domain.GeoMath
import kotlin.math.abs

class StepAndCompassTracker(
    context: Context,
    private val onStep: () -> Unit,
    private val onHeading: (Float) -> Unit,
) : SensorEventListener {

    private val sensorManager = context.applicationContext.getSystemService(SensorManager::class.java)
    private var started = false
    private var baselineCounter: Float? = null
    private var lastHeadingDeg: Float? = null

    private val rotationMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)
    private var lastAccel: FloatArray? = null
    private var lastMag: FloatArray? = null

    val hasStepSensor: Boolean
        get() = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR) != null ||
            sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null

    fun start(includeSteps: Boolean, includeCompass: Boolean) {
        if (started) return
        val sm = sensorManager ?: return
        baselineCounter = null
        lastAccel = null
        lastMag = null

        if (includeSteps) {
            val detector = sm.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
            if (detector != null) {
                sm.registerListener(this, detector, SensorManager.SENSOR_DELAY_FASTEST)
            } else {
                val counter = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
                if (counter != null) {
                    sm.registerListener(this, counter, SensorManager.SENSOR_DELAY_UI)
                }
            }
        }

        if (includeCompass) {
            val rotation = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            if (rotation != null) {
                sm.registerListener(this, rotation, SensorManager.SENSOR_DELAY_UI)
            } else {
                val accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
                val mag = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
                if (accel != null && mag != null) {
                    sm.registerListener(this, accel, SensorManager.SENSOR_DELAY_UI)
                    sm.registerListener(this, mag, SensorManager.SENSOR_DELAY_UI)
                }
            }
        }
        started = true
    }

    fun stop() {
        if (!started) return
        sensorManager?.unregisterListener(this)
        started = false
        baselineCounter = null
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_STEP_DETECTOR -> {
                onStep()
            }
            Sensor.TYPE_STEP_COUNTER -> {
                val total = event.values.firstOrNull() ?: return
                val base = baselineCounter
                if (base == null) {
                    baselineCounter = total
                } else {
                    val delta = (total - base).toInt().coerceIn(0, 20)
                    if (delta > 0) {
                        baselineCounter = total
                        repeat(delta) { onStep() }
                    }
                }
            }
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                SensorManager.getOrientation(rotationMatrix, orientationAngles)
                emitHeading(Math.toDegrees(orientationAngles[0].toDouble()).toFloat())
            }
            Sensor.TYPE_ACCELEROMETER -> {
                lastAccel = event.values.clone()
                computeFallbackHeading()
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                lastMag = event.values.clone()
                computeFallbackHeading()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun computeFallbackHeading() {
        val a = lastAccel ?: return
        val m = lastMag ?: return
        if (SensorManager.getRotationMatrix(rotationMatrix, null, a, m)) {
            SensorManager.getOrientation(rotationMatrix, orientationAngles)
            emitHeading(Math.toDegrees(orientationAngles[0].toDouble()).toFloat())
        }
    }

    private fun emitHeading(rawDeg: Float) {
        val normalized = GeoMath.normalizeAngle(rawDeg)
        val prev = lastHeadingDeg
        if (prev == null) {
            lastHeadingDeg = normalized
            onHeading(normalized)
            return
        }
        // Low-pass angular filter to smooth wrist/hand sway
        val delta = ((normalized - prev + 540f) % 360f) - 180f
        if (abs(delta) < 1.5f) return
        val smoothed = GeoMath.normalizeAngle(prev + delta * 0.25f)
        lastHeadingDeg = smoothed
        onHeading(smoothed)
    }
}

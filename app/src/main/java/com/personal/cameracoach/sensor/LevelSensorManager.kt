package com.personal.cameracoach.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Streams smoothed gravity readings for the horizon and flat-lay level indicators.
 * Prefers [Sensor.TYPE_GRAVITY] and falls back to [Sensor.TYPE_ACCELEROMETER] on devices without it.
 */
class LevelSensorManager(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gravitySensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
        ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val _levelState = MutableStateFlow(LevelState())
    val levelState: StateFlow<LevelState> = _levelState.asStateFlow()

    val isSensorAvailable: Boolean
        get() = gravitySensor != null

    private var smoothedX = 0f
    private var smoothedY = 0f
    private var smoothedZ = 0f
    private var prevRawX = 0f
    private var prevRawY = 0f
    private var prevRawZ = 0f
    private var motionMagnitude = 0f
    private var initialized = false
    private var registered = false

    fun start() {
        if (registered || gravitySensor == null) return
        registered = sensorManager.registerListener(
            this,
            gravitySensor,
            SensorManager.SENSOR_DELAY_UI
        )
    }

    fun stop() {
        if (!registered) return
        sensorManager.unregisterListener(this)
        registered = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        val rawX = event.values[0]
        val rawY = event.values[1]
        val rawZ = event.values[2]

        val alpha = if (event.sensor.type == Sensor.TYPE_GRAVITY) 0.35f else 0.18f
        if (!initialized) {
            smoothedX = rawX
            smoothedY = rawY
            smoothedZ = rawZ
            prevRawX = rawX
            prevRawY = rawY
            prevRawZ = rawZ
            motionMagnitude = 0f
            initialized = true
        } else {
            val dx = rawX - prevRawX
            val dy = rawY - prevRawY
            val dz = rawZ - prevRawZ
            val delta = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
            // Fast rise / gentle decay captures real shake without sticky lag.
            val motionAlpha = if (delta > motionMagnitude) 0.45f else 0.16f
            motionMagnitude += motionAlpha * (delta - motionMagnitude)
            prevRawX = rawX
            prevRawY = rawY
            prevRawZ = rawZ

            smoothedX += alpha * (rawX - smoothedX)
            smoothedY += alpha * (rawY - smoothedY)
            smoothedZ += alpha * (rawZ - smoothedZ)
        }

        val currentMode = _levelState.value.mode
        _levelState.value = LevelCalculator.calculate(
            ax = smoothedX,
            ay = smoothedY,
            az = smoothedZ,
            previousMode = currentMode
        ).copy(motionMagnitude = motionMagnitude)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // No-op
    }
}

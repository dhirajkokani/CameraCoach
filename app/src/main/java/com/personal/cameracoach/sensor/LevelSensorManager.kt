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
        val alpha = if (event.sensor.type == Sensor.TYPE_GRAVITY) 0.35f else 0.18f
        if (!initialized) {
            smoothedX = event.values[0]
            smoothedY = event.values[1]
            smoothedZ = event.values[2]
            initialized = true
        } else {
            smoothedX += alpha * (event.values[0] - smoothedX)
            smoothedY += alpha * (event.values[1] - smoothedY)
            smoothedZ += alpha * (event.values[2] - smoothedZ)
        }

        val currentMode = _levelState.value.mode
        _levelState.value = LevelCalculator.calculate(
            ax = smoothedX,
            ay = smoothedY,
            az = smoothedZ,
            previousMode = currentMode
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // No-op
    }
}

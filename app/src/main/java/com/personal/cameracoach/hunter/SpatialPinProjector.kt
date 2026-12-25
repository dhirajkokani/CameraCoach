package com.personal.cameracoach.hunter

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.personal.cameracoach.director.NormalizedPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

data class DeviceOrientation(
    val azimuthDeg: Float = 0f,
    val pitchDeg: Float = 0f,
    val hasReading: Boolean = false
)

/**
 * Pure-Kotlin 3D azimuth/pitch projector handling ±180° wrap-around cleanly for floating 360° Scout pins.
 */
object SpatialPinProjector {

    const val DEFAULT_H_FOV_DEG = 56f
    const val DEFAULT_V_FOV_DEG = 74f

    /**
     * Signed shortest angular delta `to - from` in `[-180, +180]`.
     */
    fun shortestAngleDeltaDeg(fromDeg: Float, toDeg: Float): Float {
        var delta = (toDeg - fromDeg) % 360f
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        return delta
    }

    data class ProjectionResult(
        val point: NormalizedPoint,
        val isVisible: Boolean,
        val yawDeltaDeg: Float,
        val pitchDeltaDeg: Float,
        val offscreenDirection: Int // -1 left, +1 right, 0 visible
    )

    fun project(
        pinAzimuthDeg: Float,
        pinPitchDeg: Float,
        currentAzimuthDeg: Float,
        currentPitchDeg: Float,
        hFovDeg: Float = DEFAULT_H_FOV_DEG,
        vFovDeg: Float = DEFAULT_V_FOV_DEG,
        driftOffsetX: Float = 0f,
        driftOffsetY: Float = 0f
    ): ProjectionResult {
        val yawDelta = shortestAngleDeltaDeg(currentAzimuthDeg, pinAzimuthDeg)
        val pitchDelta = shortestAngleDeltaDeg(currentPitchDeg, pinPitchDeg)
        // Turning camera right (+yaw) moves pins left (-screenX).
        val nx = (0.5f + yawDelta / hFovDeg) + driftOffsetX
        val ny = (0.5f - pitchDelta / vFovDeg) + driftOffsetY
        val visible = nx in 0.04f..0.96f && ny in 0.06f..0.94f && abs(yawDelta) <= hFovDeg * 0.60f
        val offDir = when {
            visible -> 0
            yawDelta < 0f -> -1
            else -> 1
        }
        return ProjectionResult(
            point = NormalizedPoint(nx.coerceIn(0.05f, 0.95f), ny.coerceIn(0.08f, 0.92f)),
            isVisible = visible,
            yawDeltaDeg = yawDelta,
            pitchDeltaDeg = pitchDelta,
            offscreenDirection = offDir
        )
    }
}

/**
 * Streams upright camera 3D azimuth & pitch using [Sensor.TYPE_ROTATION_VECTOR].
 */
class RotationTracker(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotationSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        ?: sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)

    private val _orientation = MutableStateFlow(DeviceOrientation())
    val orientation: StateFlow<DeviceOrientation> = _orientation.asStateFlow()

    val isAvailable: Boolean get() = rotationSensor != null

    private val rotMatrix = FloatArray(9)
    private val remapped = FloatArray(9)
    private val angles = FloatArray(3)
    private var registered = false

    fun start() {
        if (registered || rotationSensor == null) return
        registered = sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() {
        if (!registered) return
        sensorManager.unregisterListener(this)
        registered = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
        // Remap for upright portrait rear-camera pointing forward along device -Z.
        SensorManager.remapCoordinateSystem(rotMatrix, SensorManager.AXIS_X, SensorManager.AXIS_Z, remapped)
        SensorManager.getOrientation(remapped, angles)

        val az = Math.toDegrees(angles[0].toDouble()).toFloat()
        val pitch = Math.toDegrees(angles[1].toDouble()).toFloat()
        _orientation.value = DeviceOrientation(azimuthDeg = az, pitchDeg = pitch, hasReading = true)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}

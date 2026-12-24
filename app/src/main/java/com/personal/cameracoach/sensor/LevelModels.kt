package com.personal.cameracoach.sensor

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class LevelMode {
    /** Standard horizon line when holding the camera upright or sideways. */
    HORIZON,

    /** Two-axis crosshair/bubble target when pointing down >60° for flat-lay shots. */
    FLAT_LAY
}

data class LevelState(
    val mode: LevelMode = LevelMode.HORIZON,
    /** Horizon tilt angle in degrees relative to nearest 90° cardinal orientation (-45..+45). */
    val horizonTiltDeg: Float = 0f,
    /** Pitch angle pointing the rear camera down (0° = horizontal, 90° = straight down). */
    val pitchDownDeg: Float = 0f,
    /** Flat-lay bubble normalized X offset (-1..+1, +1 = right edge higher). */
    val bubbleX: Float = 0f,
    /** Flat-lay bubble normalized Y offset (-1..+1, -1 = top edge higher on screen). */
    val bubbleY: Float = 0f,
    /** Flat-lay total tilt off straight-down in degrees (0..90). */
    val flatLayTiltDeg: Float = 0f,
    /** True when within [LevelCalculator.LEVEL_TOLERANCE_DEG] degrees of level. */
    val isLevel: Boolean = true,
    /** Rolling hand-shake magnitude (m/s^2) derived from sensor deltas. */
    val motionMagnitude: Float = 0f,
    /** True once a valid gravity/accelerometer reading has been processed. */
    val hasReading: Boolean = false
)

/**
 * Pure Kotlin level geometry calculator using Android's standard right-handed sensor frame
 * where a device at rest reports the upward reaction acceleration:
 * - Upright portrait: (0, +g, 0)
 * - Flat screen-up (rear camera pointing straight down): (0, 0, +g)
 * - Left edge tilted down: +ax
 * - Top edge lifted up while flat: +ay
 */
object LevelCalculator {
    const val LEVEL_TOLERANCE_DEG = 1.5f
    const val FLAT_LAY_ENTER_DEG = 60.0f
    const val FLAT_LAY_EXIT_DEG = 55.0f

    /** Maximum tilt angle (degrees) mapped to full bubble travel radius in flat-lay view. */
    const val FLAT_LAY_MAX_DISPLAY_DEG = 20.0f

    fun calculate(
        ax: Float,
        ay: Float,
        az: Float,
        previousMode: LevelMode = LevelMode.HORIZON
    ): LevelState {
        val magnitude = sqrt(ax * ax + ay * ay + az * az)
        if (magnitude < 1e-3f) {
            return LevelState(mode = previousMode, hasReading = false)
        }

        val nx = ax / magnitude
        val ny = ay / magnitude
        val nz = az / magnitude

        val horizontalMag = hypot(nx, ny)
        val pitchDownDeg = Math.toDegrees(atan2(nz.toDouble(), horizontalMag.toDouble())).toFloat()

        // Hysteresis prevents rapid mode flicker right at the 60° boundary.
        val mode = when (previousMode) {
            LevelMode.HORIZON -> if (pitchDownDeg > FLAT_LAY_ENTER_DEG) LevelMode.FLAT_LAY else LevelMode.HORIZON
            LevelMode.FLAT_LAY -> if (pitchDownDeg < FLAT_LAY_EXIT_DEG) LevelMode.HORIZON else LevelMode.FLAT_LAY
        }

        // Horizon roll angle projected onto the screen plane (x-y).
        // Upright (nx=0, ny=1) -> 0°. Top tilted right/CW (nx<0, ny>0) -> positive roll.
        val rawRollDeg = if (horizontalMag > 0.05f) {
            Math.toDegrees(atan2(-nx.toDouble(), ny.toDouble())).toFloat()
        } else {
            0f
        }
        val nearestCardinal = (rawRollDeg / 90f).roundToInt() * 90f
        val horizonTiltDeg = normalizeToHalfRange(rawRollDeg - nearestCardinal)

        // Flat-lay tilt: angle between the camera optical axis (-Z) and straight down (-gravity).
        val flatLayTiltDeg = Math.toDegrees(atan2(horizontalMag.toDouble(), nz.toDouble()))
            .toFloat()
            .coerceIn(0f, 180f)

        // Bubble floats uphill toward the higher edge of the phone:
        // +nx means left edge down (right edge higher) -> bubble right (+X in Canvas).
        // +ny means bottom edge down (top edge higher) -> bubble up (-Y in Canvas).
        val tiltXDeg = Math.toDegrees(atan2(nx.toDouble(), nz.coerceAtLeast(0.01f).toDouble())).toFloat()
        val tiltYDeg = Math.toDegrees(atan2(ny.toDouble(), nz.coerceAtLeast(0.01f).toDouble())).toFloat()
        val bubbleX = (tiltXDeg / FLAT_LAY_MAX_DISPLAY_DEG).coerceIn(-1f, 1f)
        val bubbleY = (-tiltYDeg / FLAT_LAY_MAX_DISPLAY_DEG).coerceIn(-1f, 1f)

        val isLevel = when (mode) {
            LevelMode.HORIZON -> abs(horizonTiltDeg) <= LEVEL_TOLERANCE_DEG
            LevelMode.FLAT_LAY -> flatLayTiltDeg <= LEVEL_TOLERANCE_DEG
        }

        return LevelState(
            mode = mode,
            horizonTiltDeg = horizonTiltDeg,
            pitchDownDeg = pitchDownDeg,
            bubbleX = bubbleX,
            bubbleY = bubbleY,
            flatLayTiltDeg = flatLayTiltDeg,
            isLevel = isLevel,
            hasReading = true
        )
    }

    private fun normalizeToHalfRange(deg: Float): Float {
        var result = deg
        while (result > 45f) result -= 90f
        while (result < -45f) result += 90f
        return result
    }
}

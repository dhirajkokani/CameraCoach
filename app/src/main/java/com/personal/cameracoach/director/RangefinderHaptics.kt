package com.personal.cameracoach.director

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Mechanical rangefinder haptic engine using Android [VibrationEffect].
 * Safely handles budget devices without amplitude control and provides proximity micro-ticks
 * plus a crisp double-click on emerald `LOCKED`.
 */
class RangefinderHaptics(context: Context) {

    private val vibrator: Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    private val hasAmplitude: Boolean
        get() = vibrator?.hasAmplitudeControl() == true

    private var lastTickAtMs = 0L
    private var lastBucket = -1
    private var wasLocked = false

    fun update(convergenceScore: Float, isLocked: Boolean, enabled: Boolean, nowMs: Long) {
        if (!enabled) {
            wasLocked = isLocked
            return
        }
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return

        if (isLocked && !wasLocked) {
            wasLocked = true
            lastBucket = 10
            lastTickAtMs = nowMs
            fireDoubleClick(vib)
            return
        }
        if (!isLocked) {
            wasLocked = false
        }

        // Emit subtle proximity micro-ticks as alignment improves across 0.45 -> 0.90.
        val bucket = when {
            convergenceScore >= 0.85f -> 3
            convergenceScore >= 0.68f -> 2
            convergenceScore >= 0.50f -> 1
            else -> 0
        }
        if (bucket > lastBucket && bucket in 1..3 && nowMs - lastTickAtMs >= 140L) {
            lastTickAtMs = nowMs
            fireMicroTick(vib, strength = bucket)
        }
        lastBucket = bucket
    }

    fun reset() {
        lastBucket = -1
        wasLocked = false
    }

    private fun fireMicroTick(vib: Vibrator, strength: Int) {
        runCatching {
            val durationMs = 8L + strength * 2L
            val effect = if (hasAmplitude) {
                val amp = (45 + strength * 28).coerceIn(1, 255)
                VibrationEffect.createOneShot(durationMs, amp)
            } else {
                VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
            }
            vib.vibrate(effect)
        }
    }

    private fun fireDoubleClick(vib: Vibrator) {
        runCatching {
            val timings = longArrayOf(0L, 14L, 48L, 18L)
            val effect = if (hasAmplitude) {
                val amps = intArrayOf(0, 175, 0, 230)
                VibrationEffect.createWaveform(timings, amps, -1)
            } else {
                VibrationEffect.createWaveform(timings, -1)
            }
            vib.vibrate(effect)
        }
    }
}

package com.personal.cameracoach.director

/**
 * Unified, fast Auto-Capture gate that works identically across:
 * - X-Ray `LOCKED` (`350 ms` hold)
 * - Shot Hunter `MISSION` `SHOT LOCKED` (`300 ms` hold)
 * - Minimal coach `Ready` (`450 ms` hold)
 *
 * Includes a cooldown after firing so consecutive frames never spam duplicate photos.
 */
class AutoCaptureGate(
    private val missionHoldMs: Long = 300L,
    private val xrayHoldMs: Long = 350L,
    private val minimalHoldMs: Long = 450L,
    private val cooldownMs: Long = 2500L
) {
    data class Decision(
        val progress: Float,
        val shouldCapture: Boolean
    )

    private var lockStartMs: Long = 0L
    private var lastCaptureMs: Long = -cooldownMs

    fun reset() {
        lockStartMs = 0L
    }

    fun update(
        enabled: Boolean,
        isCapturing: Boolean,
        isMissionLocked: Boolean,
        isXrayLocked: Boolean,
        isMinimalReady: Boolean,
        nowMs: Long
    ): Decision {
        if (!enabled || isCapturing) {
            lockStartMs = 0L
            return Decision(progress = 0f, shouldCapture = false)
        }
        val holdMs = when {
            isMissionLocked -> missionHoldMs
            isXrayLocked -> xrayHoldMs
            isMinimalReady -> minimalHoldMs
            else -> {
                lockStartMs = 0L
                return Decision(progress = 0f, shouldCapture = false)
            }
        }
        if (nowMs - lastCaptureMs < cooldownMs) {
            lockStartMs = 0L
            return Decision(progress = 0f, shouldCapture = false)
        }
        if (lockStartMs == 0L) {
            lockStartMs = nowMs
        }
        val elapsed = (nowMs - lockStartMs).coerceAtLeast(0L)
        val progress = (elapsed.toFloat() / holdMs.toFloat()).coerceIn(0f, 1f)
        return if (elapsed >= holdMs) {
            lastCaptureMs = nowMs
            lockStartMs = 0L
            Decision(progress = 1f, shouldCapture = true)
        } else {
            Decision(progress = progress, shouldCapture = false)
        }
    }
}

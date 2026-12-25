package com.personal.cameracoach.director

/**
 * Coordinates the optional Blink-Free Peak Shutter (ON by default in Portrait / Full body).
 *
 * If the shutter is pressed while a detected face is mid-blink (`eyeBlink > 0.55`) or the phone
 * is jiggling, delays full-resolution capture by up to [MAX_WAIT_MS] (450 ms) and fires the
 * instant both eyes open and steadiness peaks — always capturing by 450 ms max.
 */
class PeakShutterController(
    val blinkThreshold: Float = BLINK_THRESHOLD,
    val motionThreshold: Float = MOTION_THRESHOLD,
    val maxWaitMs: Long = MAX_WAIT_MS
) {
    private var waiting = false
    private var startedAtMs = 0L

    val isWaiting: Boolean get() = waiting

    fun isMomentClean(
        hasFace: Boolean,
        blinkLeft: Float,
        blinkRight: Float,
        motionMagnitude: Float
    ): Boolean {
        val eyesClosed = hasFace && (blinkLeft > blinkThreshold || blinkRight > blinkThreshold)
        val jiggling = motionMagnitude > motionThreshold
        return !eyesClosed && !jiggling
    }

    /**
     * Call on shutter press. Returns `true` to capture immediately, or `false` if armed and
     * waiting up to [maxWaitMs] for a blink-free, steady frame.
     */
    fun onShutterPressed(
        enabled: Boolean,
        nowMs: Long,
        hasFace: Boolean,
        blinkLeft: Float,
        blinkRight: Float,
        motionMagnitude: Float
    ): Boolean {
        if (!enabled || isMomentClean(hasFace, blinkLeft, blinkRight, motionMagnitude)) {
            waiting = false
            return true
        }
        waiting = true
        startedAtMs = nowMs
        return false
    }

    /**
     * Call on each analyzer tick or timeout poll while armed. Returns `true` the exact instant
     * the shutter should fire (clean frame or 450 ms hard timeout reached).
     */
    fun poll(
        nowMs: Long,
        hasFace: Boolean,
        blinkLeft: Float,
        blinkRight: Float,
        motionMagnitude: Float
    ): Boolean {
        if (!waiting) return false
        val elapsed = nowMs - startedAtMs
        if (elapsed >= maxWaitMs || isMomentClean(hasFace, blinkLeft, blinkRight, motionMagnitude)) {
            waiting = false
            return true
        }
        return false
    }

    fun cancel() {
        waiting = false
    }

    companion object {
        const val BLINK_THRESHOLD = 0.55f
        const val MOTION_THRESHOLD = 0.45f
        const val MAX_WAIT_MS = 450L
    }
}

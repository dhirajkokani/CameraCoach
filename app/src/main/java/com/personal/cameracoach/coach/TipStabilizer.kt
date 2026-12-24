package com.personal.cameracoach.coach

data class StabilizedCoachState(
    val tip: CoachTip,
    /** 0..1 progress while auto-shutter is arming in the green Ready state. */
    val autoShutterProgress: Float = 0f,
    /** True on the single update where auto-shutter should fire. */
    val triggerAutoShutter: Boolean = false
)

/**
 * Holds each displayed coaching tip stable for ~[holdDurationMs] (default 1000 ms) so
 * the guidance pill never flickers between borderline thresholds.
 * Also tracks continuous green Ready hold duration for optional auto-shutter.
 */
class TipStabilizer(
    private val holdDurationMs: Long = 1000L,
    private val autoShutterHoldMs: Long = 1200L,
    private val autoShutterCooldownMs: Long = 3000L
) {
    private var displayedTip: CoachTip? = null
    private var lastChangeTimeMs: Long = 0L
    private var readySinceMs: Long? = null
    private var lastAutoShutterMs: Long = Long.MIN_VALUE / 2

    fun reset() {
        displayedTip = null
        lastChangeTimeMs = 0L
        readySinceMs = null
    }

    fun update(
        candidate: CoachTip,
        nowMs: Long,
        autoShutterEnabled: Boolean
    ): StabilizedCoachState {
        val current = displayedTip
        if (current == null || (candidate != current && nowMs - lastChangeTimeMs >= holdDurationMs)) {
            displayedTip = candidate
            lastChangeTimeMs = nowMs
        }

        val activeTip = displayedTip ?: candidate
        if (!activeTip.isReady || !autoShutterEnabled) {
            readySinceMs = null
            return StabilizedCoachState(tip = activeTip, autoShutterProgress = 0f, triggerAutoShutter = false)
        }

        if (nowMs - lastAutoShutterMs < autoShutterCooldownMs) {
            readySinceMs = null
            return StabilizedCoachState(tip = activeTip, autoShutterProgress = 0f, triggerAutoShutter = false)
        }

        val startedAt = readySinceMs ?: nowMs.also { readySinceMs = it }
        val elapsed = (nowMs - startedAt).coerceAtLeast(0L)
        val progress = (elapsed.toFloat() / autoShutterHoldMs.toFloat()).coerceIn(0f, 1f)

        return if (elapsed >= autoShutterHoldMs) {
            lastAutoShutterMs = nowMs
            readySinceMs = null
            StabilizedCoachState(
                tip = activeTip,
                autoShutterProgress = 1f,
                triggerAutoShutter = true
            )
        } else {
            StabilizedCoachState(
                tip = activeTip,
                autoShutterProgress = progress,
                triggerAutoShutter = false
            )
        }
    }
}

package com.personal.cameracoach.coach

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TipStabilizerTest {

    @Test
    fun tipHoldsStableForOneSecondBeforeSwitching() {
        val stabilizer = TipStabilizer(holdDurationMs = 1000L)
        val first = CoachTip(TipCategory.TILT, "Tilt phone left", TipArrow.ROTATE_LEFT)
        val second = CoachTip(TipCategory.DISTANCE, "Move phone back", TipArrow.BACK)

        val s0 = stabilizer.update(first, nowMs = 0L, autoShutterEnabled = false)
        assertEquals(first, s0.tip)

        // At 600ms, still holds first tip.
        val s600 = stabilizer.update(second, nowMs = 600L, autoShutterEnabled = false)
        assertEquals(first, s600.tip)

        // At 1050ms, switches cleanly to second tip.
        val s1050 = stabilizer.update(second, nowMs = 1050L, autoShutterEnabled = false)
        assertEquals(second, s1050.tip)
    }

    @Test
    fun autoShutterOffByDefault_neverTriggers() {
        val stabilizer = TipStabilizer(holdDurationMs = 1000L, autoShutterHoldMs = 1200L)
        val s1 = stabilizer.update(CoachTip.READY, nowMs = 0L, autoShutterEnabled = false)
        val s2 = stabilizer.update(CoachTip.READY, nowMs = 5000L, autoShutterEnabled = false)
        assertTrue(s1.tip.isReady)
        assertFalse(s1.triggerAutoShutter)
        assertFalse(s2.triggerAutoShutter)
        assertEquals(0f, s2.autoShutterProgress, 0.001f)
    }

    @Test
    fun autoShutterOn_firesAfterHoldAndRespectsCooldown() {
        val stabilizer = TipStabilizer(
            holdDurationMs = 1000L,
            autoShutterHoldMs = 1200L,
            autoShutterCooldownMs = 3000L
        )
        val start = stabilizer.update(CoachTip.READY, nowMs = 1000L, autoShutterEnabled = true)
        assertFalse(start.triggerAutoShutter)
        assertEquals(0f, start.autoShutterProgress, 0.001f)

        val mid = stabilizer.update(CoachTip.READY, nowMs = 1600L, autoShutterEnabled = true)
        assertFalse(mid.triggerAutoShutter)
        assertEquals(0.5f, mid.autoShutterProgress, 0.01f)

        val fire = stabilizer.update(CoachTip.READY, nowMs = 2200L, autoShutterEnabled = true)
        assertTrue(fire.triggerAutoShutter)

        // Inside cooldown: must not re-fire.
        val cooldown = stabilizer.update(CoachTip.READY, nowMs = 4000L, autoShutterEnabled = true)
        assertFalse(cooldown.triggerAutoShutter)

        // After cooldown elapses: can arm again.
        val rearm = stabilizer.update(CoachTip.READY, nowMs = 5300L, autoShutterEnabled = true)
        assertFalse(rearm.triggerAutoShutter)
        val fireAgain = stabilizer.update(CoachTip.READY, nowMs = 6600L, autoShutterEnabled = true)
        assertTrue(fireAgain.triggerAutoShutter)
    }
}

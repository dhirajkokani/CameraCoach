package com.personal.cameracoach.director

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoCaptureGateTest {

    @Test
    fun xrayLock_firesAfterShortSteadyHoldAndRespectsCooldown() {
        val gate = AutoCaptureGate(missionHoldMs = 300L, xrayHoldMs = 350L, minimalHoldMs = 450L, cooldownMs = 2500L)
        val d0 = gate.update(enabled = true, isCapturing = false, isMissionLocked = false, isXrayLocked = true, isMinimalReady = false, nowMs = 1000L)
        assertFalse(d0.shouldCapture)
        assertEquals(0f, d0.progress, 1e-4f)

        val d1 = gate.update(enabled = true, isCapturing = false, isMissionLocked = false, isXrayLocked = true, isMinimalReady = false, nowMs = 1200L)
        assertFalse(d1.shouldCapture)
        assertTrue(d1.progress > 0.5f && d1.progress < 1f)

        val d2 = gate.update(enabled = true, isCapturing = false, isMissionLocked = false, isXrayLocked = true, isMinimalReady = false, nowMs = 1360L)
        assertTrue(d2.shouldCapture)
        assertEquals(1f, d2.progress, 1e-4f)

        // Immediately afterwards inside cooldown -> must NOT fire again.
        val d3 = gate.update(enabled = true, isCapturing = false, isMissionLocked = false, isXrayLocked = true, isMinimalReady = false, nowMs = 1800L)
        assertFalse(d3.shouldCapture)
    }

    @Test
    fun missionLock_firesFasterThanMinimalReady() {
        val gate = AutoCaptureGate(missionHoldMs = 300L, xrayHoldMs = 350L, minimalHoldMs = 450L, cooldownMs = 2500L)
        gate.update(true, false, isMissionLocked = true, isXrayLocked = false, isMinimalReady = false, nowMs = 5000L)
        val fired = gate.update(true, false, isMissionLocked = true, isXrayLocked = false, isMinimalReady = false, nowMs = 5310L)
        assertTrue(fired.shouldCapture)
    }

    @Test
    fun unlockOrDisabled_resetsProgressImmediately() {
        val gate = AutoCaptureGate(missionHoldMs = 300L, xrayHoldMs = 350L, minimalHoldMs = 450L, cooldownMs = 2500L)
        gate.update(true, false, isMissionLocked = false, isXrayLocked = true, isMinimalReady = false, nowMs = 5000L)
        val mid = gate.update(true, false, isMissionLocked = false, isXrayLocked = true, isMinimalReady = false, nowMs = 5200L)
        assertTrue(mid.progress > 0f)

        val dropped = gate.update(true, false, isMissionLocked = false, isXrayLocked = false, isMinimalReady = false, nowMs = 5250L)
        assertEquals(0f, dropped.progress, 1e-4f)
        assertFalse(dropped.shouldCapture)
    }
}

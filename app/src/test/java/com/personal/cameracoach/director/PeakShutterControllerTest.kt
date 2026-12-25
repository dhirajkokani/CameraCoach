package com.personal.cameracoach.director

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PeakShutterControllerTest {

    @Test
    fun blinkDetected_delaysAndFiresWhenEyesOpen() {
        val ctrl = PeakShutterController(blinkThreshold = 0.55f, motionThreshold = 0.45f, maxWaitMs = 450L)
        val immediate = ctrl.onShutterPressed(
            enabled = true,
            nowMs = 1000L,
            hasFace = true,
            blinkLeft = 0.80f,
            blinkRight = 0.75f,
            motionMagnitude = 0.1f
        )
        assertFalse(immediate)
        assertTrue(ctrl.isWaiting)

        // Still blinking at +150 ms
        assertFalse(ctrl.poll(1150L, hasFace = true, blinkLeft = 0.65f, blinkRight = 0.70f, motionMagnitude = 0.1f))
        // Eyes open at +220 ms -> fire immediately
        assertTrue(ctrl.poll(1220L, hasFace = true, blinkLeft = 0.10f, blinkRight = 0.12f, motionMagnitude = 0.1f))
        assertFalse(ctrl.isWaiting)
    }

    @Test
    fun sustainedBlink_alwaysFiresAt450msMaxTimeout() {
        val ctrl = PeakShutterController(blinkThreshold = 0.55f, motionThreshold = 0.45f, maxWaitMs = 450L)
        assertFalse(ctrl.onShutterPressed(true, 2000L, true, 0.9f, 0.9f, 0.1f))
        assertFalse(ctrl.poll(2449L, true, 0.9f, 0.9f, 0.1f))
        assertTrue(ctrl.poll(2450L, true, 0.9f, 0.9f, 0.1f))
        assertFalse(ctrl.isWaiting)
    }

    @Test
    fun peakDisabled_capturesImmediatelyEvenDuringBlink() {
        val ctrl = PeakShutterController()
        assertTrue(ctrl.onShutterPressed(false, 3000L, true, 0.95f, 0.95f, 2.0f))
        assertFalse(ctrl.isWaiting)
    }
}

package com.personal.cameracoach.sensor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class LevelCalculatorTest {

    private val g = 9.81f

    @Test
    fun uprightLevel_isHorizonAndGreen() {
        val state = LevelCalculator.calculate(0f, g, 0f, LevelMode.HORIZON)
        assertTrue(state.hasReading)
        assertEquals(LevelMode.HORIZON, state.mode)
        assertEquals(0f, state.horizonTiltDeg, 0.01f)
        assertTrue(state.isLevel)
    }

    @Test
    fun uprightWithin1Point5Deg_turnsGreen() {
        val angleRad = Math.toRadians(1.4)
        // Top tilted slightly right/clockwise -> ax < 0, ay > 0
        val state = LevelCalculator.calculate(
            (-g * sin(angleRad)).toFloat(),
            (g * cos(angleRad)).toFloat(),
            0f,
            LevelMode.HORIZON
        )
        assertEquals(LevelMode.HORIZON, state.mode)
        assertEquals(1.4f, state.horizonTiltDeg, 0.05f)
        assertTrue(state.isLevel)
    }

    @Test
    fun uprightOutside1Point5Deg_isNotGreen() {
        val angleRad = Math.toRadians(2.2)
        val state = LevelCalculator.calculate(
            (g * sin(angleRad)).toFloat(),
            (g * cos(angleRad)).toFloat(),
            0f,
            LevelMode.HORIZON
        )
        assertEquals(LevelMode.HORIZON, state.mode)
        assertEquals(-2.2f, state.horizonTiltDeg, 0.05f)
        assertFalse(state.isLevel)
    }

    @Test
    fun landscapeLevel_foldsToCardinalAndIsGreen() {
        val state = LevelCalculator.calculate(g, 0f, 0f, LevelMode.HORIZON)
        assertEquals(LevelMode.HORIZON, state.mode)
        assertEquals(0f, state.horizonTiltDeg, 0.05f)
        assertTrue(state.isLevel)
    }

    @Test
    fun tiltedDownPast60Deg_switchesToFlatLay() {
        val pitchRad = Math.toRadians(65.0)
        val state = LevelCalculator.calculate(
            0f,
            (g * cos(pitchRad)).toFloat(),
            (g * sin(pitchRad)).toFloat(),
            LevelMode.HORIZON
        )
        assertEquals(LevelMode.FLAT_LAY, state.mode)
        assertEquals(65f, state.pitchDownDeg, 0.1f)
        assertFalse(state.isLevel)
    }

    @Test
    fun flatLayHysteresis_staysFlatLayBetween55And60() {
        val pitchRad = Math.toRadians(57.0)
        val stayFlat = LevelCalculator.calculate(
            0f,
            (g * cos(pitchRad)).toFloat(),
            (g * sin(pitchRad)).toFloat(),
            LevelMode.FLAT_LAY
        )
        assertEquals(LevelMode.FLAT_LAY, stayFlat.mode)

        val exitRad = Math.toRadians(52.0)
        val backToHorizon = LevelCalculator.calculate(
            0f,
            (g * cos(exitRad)).toFloat(),
            (g * sin(exitRad)).toFloat(),
            LevelMode.FLAT_LAY
        )
        assertEquals(LevelMode.HORIZON, backToHorizon.mode)
    }

    @Test
    fun flatLayStraightDown_isCenteredAndGreen() {
        val state = LevelCalculator.calculate(0f, 0f, g, LevelMode.FLAT_LAY)
        assertEquals(LevelMode.FLAT_LAY, state.mode)
        assertEquals(0f, state.flatLayTiltDeg, 0.01f)
        assertEquals(0f, state.bubbleX, 0.01f)
        assertEquals(0f, state.bubbleY, 0.01f)
        assertTrue(state.isLevel)
    }

    @Test
    fun flatLayTilt_movesBubbleTowardHigherEdge() {
        // Left edge tilted down -> +ax (right edge higher) -> bubble moves right (+X)
        // Bottom edge tilted down -> +ay (top edge higher) -> bubble moves up (-Y in Canvas)
        val tiltRad = Math.toRadians(10.0)
        val state = LevelCalculator.calculate(
            (g * sin(tiltRad)).toFloat(),
            (g * sin(tiltRad)).toFloat(),
            (g * cos(tiltRad)).toFloat(),
            LevelMode.FLAT_LAY
        )
        assertEquals(LevelMode.FLAT_LAY, state.mode)
        assertTrue("Expected bubbleX > 0, got ${state.bubbleX}", state.bubbleX > 0.2f)
        assertTrue("Expected bubbleY < 0, got ${state.bubbleY}", state.bubbleY < -0.2f)
        assertFalse(state.isLevel)
    }

    @Test
    fun zeroVector_returnsNoReading() {
        val state = LevelCalculator.calculate(0f, 0f, 0f, LevelMode.HORIZON)
        assertFalse(state.hasReading)
    }
}

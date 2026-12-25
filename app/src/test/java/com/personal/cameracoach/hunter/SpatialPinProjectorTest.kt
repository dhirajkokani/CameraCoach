package com.personal.cameracoach.hunter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpatialPinProjectorTest {

    @Test
    fun shortestAngleDelta_wrapsAcross180Boundary() {
        assertEquals(10f, SpatialPinProjector.shortestAngleDeltaDeg(175f, -175f), 0.01f)
        assertEquals(-10f, SpatialPinProjector.shortestAngleDeltaDeg(-175f, 175f), 0.01f)
        assertEquals(0f, SpatialPinProjector.shortestAngleDeltaDeg(180f, -180f), 0.01f)
    }

    @Test
    fun project_centeredAndWrapAroundPin_staysVisible() {
        val p = SpatialPinProjector.project(
            pinAzimuthDeg = -175f,
            pinPitchDeg = 0f,
            currentAzimuthDeg = 175f,
            currentPitchDeg = 0f,
            hFovDeg = 60f,
            vFovDeg = 70f
        )
        assertTrue(p.isVisible)
        assertEquals(0, p.offscreenDirection)
        assertTrue(p.point.x > 0.5f)
        assertEquals(0.5f, p.point.y, 0.01f)
    }

    @Test
    fun project_behindCamera_reportsOffscreenDirection() {
        val rightOff = SpatialPinProjector.project(
            pinAzimuthDeg = 90f,
            pinPitchDeg = 0f,
            currentAzimuthDeg = 0f,
            currentPitchDeg = 0f
        )
        assertFalse(rightOff.isVisible)
        assertEquals(1, rightOff.offscreenDirection)

        val leftOff = SpatialPinProjector.project(
            pinAzimuthDeg = -90f,
            pinPitchDeg = 0f,
            currentAzimuthDeg = 0f,
            currentPitchDeg = 0f
        )
        assertFalse(leftOff.isVisible)
        assertEquals(-1, leftOff.offscreenDirection)
    }
}

package com.personal.cameracoach.director

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeometryStabilizerTest {

    @Test
    fun deadzoneAndEma_smoothsSmallNoiseAndHoldsOnDropout() {
        val stab = GeometryStabilizer(emaAlpha = 0.25f, deadzone = 0.015f, holdDurationMs = 500L)
        val initial = SceneGeometryState(portal = PortalBounds(0.20f, 0.20f, 0.80f, 0.80f, 0.9f))
        val s0 = stab.update(initial, nowMs = 1000L)
        assertNotNull(s0.portal)

        // Tiny jitter (< deadzone) stays rock-solid.
        val jitter = SceneGeometryState(portal = PortalBounds(0.205f, 0.204f, 0.796f, 0.802f, 0.9f))
        val s1 = stab.update(jitter, nowMs = 1150L)
        assertEquals(0.20f, s1.portal!!.left, 1e-4f)

        // Larger real shift moves smoothly (25% EMA toward target).
        val shifted = SceneGeometryState(portal = PortalBounds(0.30f, 0.20f, 0.80f, 0.80f, 0.9f))
        val s2 = stab.update(shifted, nowMs = 1300L)
        assertTrue(s2.portal!!.left > 0.20f && s2.portal!!.left < 0.26f)

        // Brief dropout within hold window preserves portal.
        val s3 = stab.update(SceneGeometryState(), nowMs = 1600L)
        assertNotNull(s3.portal)

        // Extended dropout expires portal cleanly.
        val s4 = stab.update(SceneGeometryState(), nowMs = 2000L)
        assertNull(s4.portal)
    }
}

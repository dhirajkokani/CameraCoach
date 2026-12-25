package com.personal.cameracoach.director

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BorderLightCompassTest {

    @Test
    fun brightTopEdge_detectsTopSectorAndBacklightCue() {
        val w = 16; val h = 16
        val luma = FloatArray(w * h) { idx ->
            val y = idx / w
            val x = idx % w
            when {
                y < 3 -> 0.95f
                x > 12 -> 0.55f // brighter right flank for side-light cue
                else -> 0.25f
            }
        }
        val state = BorderLightCompass.compute(
            lumaGrid = luma,
            width = w,
            height = h,
            subjectLuminance = 0.25f,
            backgroundLuminance = 0.78f,
            isFrontCamera = false
        )
        assertTrue(state.isBacklit)
        assertTrue(state.glowIntensity > 0.2f)
        assertEquals(1, state.rotateDirectionForSideLight) // rotate right toward brighter right flank
    }
}

package com.personal.cameracoach.hunter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SobelBlueprintExtractorTest {

    @Test
    fun extractArgbContours_producesTransparentBackgroundAndWhiteEdges() {
        val w = 16; val h = 16
        val luma = FloatArray(w * h) { idx ->
            val x = idx % w
            if (x >= 8) 1f else 0f // vertical step edge right down the middle
        }
        val argb = SobelBlueprintExtractor.extractArgbContours(luma, w, h, threshold = 0.2f)
        assertEquals(w * h, argb.size)
        // Far-left flat area must remain transparent (alpha = 0).
        assertEquals(0, (argb[4 * w + 2] ushr 24) and 0xFF)
        // Middle vertical edge pixel must be opaque/translucent white.
        val edgePixel = argb[8 * w + 8]
        val alpha = (edgePixel ushr 24) and 0xFF
        val rgb = edgePixel and 0x00FFFFFF
        assertTrue("Expected contour alpha > 128, got $alpha", alpha > 128)
        assertEquals(0x00FFFFFF, rgb)
    }

    @Test
    fun extractArgbContours_handlesTinyBuffersSafely() {
        assertEquals(0, SobelBlueprintExtractor.extractArgbContours(FloatArray(4), 2, 2).size)
    }
}

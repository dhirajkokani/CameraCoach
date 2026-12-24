package com.personal.cameracoach.coach

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameMetricsExtractorTest {

    @Test
    fun extractLighting_distinguishesDarkSubjectFromBrightBackground() {
        val w = 10
        val h = 10
        val values = FloatArray(w * h) { idx ->
            val x = (idx % w + 0.5f) / w
            val y = (idx / w + 0.5f) / h
            if (x in 0.3f..0.7f && y in 0.3f..0.7f) 0.20f else 0.90f
        }
        val grid = FrameMetricsExtractor.LumaGrid(w, h, values)
        val lighting = FrameMetricsExtractor.extractLighting(
            grid,
            FrameMetricsExtractor.SubjectBox(0.3f, 0.7f, 0.3f, 0.7f)
        )
        assertEquals(0.20f, lighting.subjectLuminance, 0.01f)
        assertEquals(0.90f, lighting.backgroundLuminance, 0.01f)
        assertTrue(lighting.backgroundLuminance - lighting.subjectLuminance > 0.6f)
    }

    @Test
    fun extractSaliency_findsHorizonBand() {
        val w = 16
        val h = 12
        val values = FloatArray(w * h) { idx ->
            val y = idx / w
            // Sharp sky-to-ground step right between row 5 and row 6 (~0.50).
            if (y < 6) 0.90f else 0.15f
        }
        val grid = FrameMetricsExtractor.LumaGrid(w, h, values)
        val saliency = FrameMetricsExtractor.extractSaliency(grid)
        assertTrue(saliency.horizonStrength > 0.5f)
        assertEquals(0.5f, saliency.strongestHorizonY ?: -1f, 0.1f)
    }

    @Test
    fun sampleLumaGridFromRgba_handlesRotation90() {
        // 2x2 raw RGBA: left column bright white, right column black.
        // Rotating 90 deg CW puts the bright column on the TOP row!
        val rgba = byteArrayOf(
            // row 0: (0,0)=white, (1,0)=black
            255.toByte(), 255.toByte(), 255.toByte(), 255.toByte(),
            0, 0, 0, 255.toByte(),
            // row 1: (0,1)=white, (1,1)=black
            255.toByte(), 255.toByte(), 255.toByte(), 255.toByte(),
            0, 0, 0, 255.toByte()
        )
        val grid = FrameMetricsExtractor.sampleLumaGridFromRgba(rgba, 2, 2, rotationDegrees = 90)
        assertEquals(FrameMetricsExtractor.GRID_W, grid.width)
        assertEquals(FrameMetricsExtractor.GRID_H, grid.height)
        val topMean = (0 until grid.width).map { grid.values[it] }.average()
        val bottomMean = (0 until grid.width).map { grid.values[(grid.height - 1) * grid.width + it] }.average()
        assertTrue("Expected bright top row ($topMean) > dark bottom row ($bottomMean)", topMean > 0.9 && bottomMean < 0.1)
    }
}

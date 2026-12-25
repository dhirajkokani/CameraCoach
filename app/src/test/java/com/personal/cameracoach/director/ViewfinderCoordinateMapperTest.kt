package com.personal.cameracoach.director

import org.junit.Assert.assertEquals
import org.junit.Test

class ViewfinderCoordinateMapperTest {

    @Test
    fun fillCenter_4by3SensorTo20by9Screen_cropsHorizontallyAndPreservesCenter() {
        // 4:3 portrait sensor after 90° rotation -> upright 320x480? Wait: test 480x640 rotated 0° (3:4) on 1080x2400 (9:20).
        val center = ViewfinderCoordinateMapper.mapNormalizedToView(
            nx = 0.5f,
            ny = 0.5f,
            rawImageWidth = 640,
            rawImageHeight = 480,
            rotationDegrees = 90,
            isFrontCamera = false,
            viewWidth = 1080f,
            viewHeight = 2400f
        )
        assertEquals(540f, center.x, 0.5f)
        assertEquals(1200f, center.y, 0.5f)

        // With 480x640 (3:4) filling 1080x2400 (9:20), height scales to 2400 (scale = 3.75), width becomes 1800, offsetX = -360.
        val topLeft = ViewfinderCoordinateMapper.mapNormalizedToView(
            nx = 0f,
            ny = 0f,
            rawImageWidth = 640,
            rawImageHeight = 480,
            rotationDegrees = 90,
            isFrontCamera = false,
            viewWidth = 1080f,
            viewHeight = 2400f
        )
        assertEquals(-360f, topLeft.x, 0.5f)
        assertEquals(0f, topLeft.y, 0.5f)
    }

    @Test
    fun frontCamera_mirrorsHorizontallyAndRoundTrips() {
        val rawX = 0.25f
        val rawY = 0.40f
        val rearPt = ViewfinderCoordinateMapper.mapNormalizedToView(
            rawX, rawY, 480, 320, 90, isFrontCamera = false, viewWidth = 1080f, viewHeight = 2400f
        )
        val frontPt = ViewfinderCoordinateMapper.mapNormalizedToView(
            rawX, rawY, 480, 320, 90, isFrontCamera = true, viewWidth = 1080f, viewHeight = 2400f
        )
        // Symmetrical around horizontal center (540px).
        assertEquals(1080f - rearPt.x, frontPt.x, 0.5f)
        assertEquals(rearPt.y, frontPt.y, 0.5f)

        val backToNorm = ViewfinderCoordinateMapper.mapViewToNormalized(
            frontPt.x, frontPt.y, 480, 320, 90, isFrontCamera = true, viewWidth = 1080f, viewHeight = 2400f
        )
        assertEquals(rawX, backToNorm.x, 0.002f)
        assertEquals(rawY, backToNorm.y, 0.002f)
    }

    @Test
    fun screenRect_frontCameraFlipsLeftRight() {
        val raw = NormalizedRect(0.10f, 0.20f, 0.35f, 0.60f)
        val mirrored = ViewfinderCoordinateMapper.toScreenNormalized(raw, isFrontCamera = true)
        assertEquals(0.65f, mirrored.left, 1e-4f)
        assertEquals(0.90f, mirrored.right, 1e-4f)
        assertEquals(0.20f, mirrored.top, 1e-4f)
        assertEquals(0.60f, mirrored.bottom, 1e-4f)
    }
}

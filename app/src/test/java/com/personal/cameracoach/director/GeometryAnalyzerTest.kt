package com.personal.cameracoach.director

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeometryAnalyzerTest {

    @Test
    fun orthogonalFrame_detectsPortalBounds() {
        val segs = listOf(
            LineSegment(0.15f, 0.18f, 0.85f, 0.18f, 0.9f), // top
            LineSegment(0.15f, 0.82f, 0.85f, 0.82f, 0.9f), // bottom
            LineSegment(0.18f, 0.15f, 0.18f, 0.85f, 0.9f), // left
            LineSegment(0.82f, 0.15f, 0.82f, 0.85f, 0.9f)  // right
        )
        val portal = GeometryAnalyzer.detectPortal(segs)
        assertNotNull(portal)
        assertEquals(0.18f, portal!!.left, 0.02f)
        assertEquals(0.82f, portal.right, 0.02f)
        assertEquals(0.18f, portal.top, 0.02f)
        assertEquals(0.82f, portal.bottom, 0.02f)
    }

    @Test
    fun parallelVerticalWalls_lockKeystoneEmerald() {
        val segs = listOf(
            LineSegment(0.20f, 0.10f, 0.20f, 0.90f, 0.9f),
            LineSegment(0.80f, 0.10f, 0.80f, 0.90f, 0.9f)
        )
        val keystone = GeometryAnalyzer.detectKeystone(segs)
        assertNotNull(keystone)
        assertTrue(keystone!!.isVerticalLocked)
        assertEquals(0f, keystone.leanDegrees, 0.5f)
    }

    @Test
    fun diagonalRays_intersectVanishingPoint() {
        val segs = listOf(
            LineSegment(0.05f, 0.90f, 0.65f, 0.35f, 0.9f),
            LineSegment(0.95f, 0.90f, 0.65f, 0.35f, 0.9f)
        )
        val vp = GeometryAnalyzer.detectVanishingPoint(segs)
        assertNotNull(vp)
        assertEquals(0.65f, vp!!.point.x, 0.03f)
        assertEquals(0.35f, vp.point.y, 0.03f)
        assertTrue(vp.isAligned) // Near upper-right third (0.667, 0.333)
    }

    @Test
    fun noSubjectNoLines_computesGravityOrb() {
        val w = 16; val h = 16
        val luma = FloatArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            if (x in 10..13 && y in 4..7) 0.95f else 0.1f
        }
        val state = GeometryAnalyzer.analyze(
            rawSegments = emptyList(),
            lumaGrid = luma,
            gridWidth = w,
            gridHeight = h,
            hasSubject = false,
            isFrontCamera = false
        )
        assertNotNull(state.gravityOrb)
        assertTrue(state.gravityOrb!!.orb.x > 0.55f)
        assertTrue(state.gravityOrb!!.orb.y < 0.50f)
    }
}

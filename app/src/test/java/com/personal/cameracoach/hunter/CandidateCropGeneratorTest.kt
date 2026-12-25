package com.personal.cameracoach.hunter

import com.personal.cameracoach.director.DetectedSubject
import com.personal.cameracoach.director.NormalizedRect
import com.personal.cameracoach.director.PortalBounds
import com.personal.cameracoach.director.SubjectKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CandidateCropGeneratorTest {

    @Test
    fun instantCandidates_generates6to8ClampedCrops() {
        val subj = DetectedSubject(
            id = "obj_0",
            kind = SubjectKind.OBJECT,
            label = "Cup",
            box = NormalizedRect(0.02f, 0.05f, 0.25f, 0.35f), // edge subject tests clamping
            confidence = 0.9f
        )
        val portal = PortalBounds(0.15f, 0.12f, 0.85f, 0.88f, 0.85f)
        val crops = CandidateCropGenerator.generateInstantCandidates(listOf(subj), portal, maxZoomRatio = 2.4f)
        assertTrue("Expected 6..8 crops, got ${crops.size}", crops.size in 6..8)
        for (c in crops) {
            assertTrue(c.rect.left >= 0f && c.rect.top >= 0f)
            assertTrue(c.rect.right <= 1f && c.rect.bottom <= 1f)
            assertTrue(c.rect.width > 0.2f && c.rect.height > 0.2f)
            assertTrue(c.zoomRatio in 1.0f..2.4f)
        }
    }

    @Test
    fun scoutZoomCrops_returnsThreeLevels() {
        val crops = CandidateCropGenerator.generateScoutZoomCrops("kf_1", hasPortal = true, maxZoomRatio = 3.0f)
        assertEquals(3, crops.size)
        assertEquals(1.0f, crops[0].zoomRatio, 0.01f)
        assertEquals(1.5f, crops[1].zoomRatio, 0.01f)
        assertEquals(2.0f, crops[2].zoomRatio, 0.01f)
        assertEquals("Portal", crops[0].styleTag)
    }
}

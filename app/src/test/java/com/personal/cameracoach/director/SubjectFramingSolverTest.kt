package com.personal.cameracoach.director

import com.personal.cameracoach.coach.CoachMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubjectFramingSolverTest {

    @Test
    fun facingRight_placesGhostBoxOnLeftThirdForNoseRoom() {
        val face = DetectedSubject(
            id = "face_0",
            kind = SubjectKind.FACE,
            label = "Face",
            box = NormalizedRect(0.35f, 0.25f, 0.55f, 0.60f),
            confidence = 0.95f,
            facingDirectionX = 0.5f // looking toward raw-right
        )
        val guide = SubjectFramingSolver.computeGuide(
            subject = face,
            mode = CoachMode.PORTRAIT,
            isLevel = true,
            isFrontCamera = false,
            currentZoomRatio = 1f,
            minZoomRatio = 1f,
            maxZoomRatio = 4f
        )
        // Looking right -> subject placed on left third (~0.333), leaving extra room on the right.
        assertTrue(guide.targetBox.centerX < 0.42f)
    }

    @Test
    fun smallSubject_suggestsClampedZoomInRatio() {
        val farSubject = DetectedSubject(
            id = "obj_0",
            kind = SubjectKind.OBJECT,
            label = "Cup",
            box = NormalizedRect(0.42f, 0.45f, 0.52f, 0.60f), // height 0.15 vs ideal 0.46
            confidence = 0.85f
        )
        val guide = SubjectFramingSolver.computeGuide(
            subject = farSubject,
            mode = CoachMode.FOOD,
            isLevel = true,
            isFrontCamera = false,
            currentZoomRatio = 1.0f,
            minZoomRatio = 1.0f,
            maxZoomRatio = 2.0f
        )
        assertEquals(ZoomAction.ZOOM_IN, guide.zoomAction)
        assertNotNull(guide.suggestedZoomRatio)
        assertTrue(guide.suggestedZoomRatio!! <= 2.0f)
        assertTrue(guide.suggestedZoomRatio!! >= 1.0f)
    }

    @Test
    fun alignedAndLevelSubject_locksEmerald() {
        val face = DetectedSubject(
            id = "face_0",
            kind = SubjectKind.FACE,
            label = "Face",
            box = NormalizedRect(0.28f, 0.21f, 0.49f, 0.57f), // height 0.36, centered near golden left 0.382
            confidence = 0.95f
        )
        val guide = SubjectFramingSolver.computeGuide(
            subject = face,
            mode = CoachMode.PORTRAIT,
            isLevel = true,
            isFrontCamera = false,
            currentZoomRatio = 1f,
            minZoomRatio = 1f,
            maxZoomRatio = 4f
        )
        assertTrue("Expected subject to lock", guide.isLocked)
        assertEquals("LOCKED", guide.cueLabel)
    }
}

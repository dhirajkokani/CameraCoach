package com.personal.cameracoach.director

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AttentionAnalyzerTest {

    @Test
    fun subjectCommandsMajority_remainsCalmWithNoDistraction() {
        val w = 16
        val h = 16
        val sal = FloatArray(w * h) { idx ->
            val x = (idx % w + 0.5f) / w
            val y = (idx / w + 0.5f) / h
            if (x in 0.3f..0.7f && y in 0.3f..0.7f) 1f else 0.02f
        }
        val state = AttentionAnalyzer.analyze(
            saliency = sal,
            width = w,
            height = h,
            subjectBoxRaw = NormalizedRect(0.3f, 0.3f, 0.7f, 0.7f),
            isFrontCamera = false
        )
        assertTrue(state.subjectShare > 0.75f)
        assertNull(state.distraction)
    }

    @Test
    fun offSubjectBrightCluster_triggersDistractionAndCropOut() {
        val w = 16
        val h = 16
        val sal = FloatArray(w * h) { idx ->
            val x = (idx % w + 0.5f) / w
            val y = (idx / w + 0.5f) / h
            when {
                x in 0.1f..0.4f && y in 0.3f..0.7f -> 0.5f // subject
                x in 0.76f..0.96f && y in 0.2f..0.5f -> 2.0f // strong distraction on right
                else -> 0f
            }
        }
        val state = AttentionAnalyzer.analyze(
            saliency = sal,
            width = w,
            height = h,
            subjectBoxRaw = NormalizedRect(0.1f, 0.3f, 0.4f, 0.7f),
            isFrontCamera = false,
            currentZoomRatio = 1f,
            minZoomRatio = 1f,
            maxZoomRatio = 4f
        )
        assertNotNull(state.distraction)
        val dist = state.distraction!!
        assertTrue(dist.center.x > 0.70f)
        assertTrue(dist.cropOutFrame.right < dist.center.x)
        assertTrue("Right side heavier -> positive seesaw", state.seesawBalance > 0.2f)
    }
}

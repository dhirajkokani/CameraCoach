package com.personal.cameracoach.hunter

import com.personal.cameracoach.director.NormalizedRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineAestheticTournamentTest {

    @Test
    fun rankDeterministic_ordersTop3AndLabelsCleanly() {
        val crops = listOf(
            CandidateCrop("c1", NormalizedRect(0.0f, 0.0f, 0.5f, 0.5f), 1.8f, "Tight Thirds") to 62f,
            CandidateCrop("c2", NormalizedRect(0.5f, 0.5f, 1.0f, 1.0f), 1.7f, "Portal") to 88f,
            CandidateCrop("c3", NormalizedRect(0.2f, 0.2f, 0.7f, 0.7f), 1.4f, "Clean Frame") to 75f,
            CandidateCrop("c4", NormalizedRect(0.1f, 0.5f, 0.45f, 0.9f), 2.1f, "Detail") to 54f
        )
        val winners = OfflineAestheticTournament.rankDeterministic(crops, usedModel = false)
        assertEquals(3, winners.size)
        assertEquals("c2", winners[0].id)
        assertEquals("c3", winners[1].id)
        assertEquals("c1", winners[2].id)
        assertTrue(winners[0].label.startsWith("#1 · "))
        assertEquals(88, winners[0].score)
    }

    @Test
    fun deterministicScore_prefersCleanSubjectInsideCropOverNoisyBorder() {
        val w = 20; val h = 20
        val sal = FloatArray(w * h) { idx ->
            val x = idx % w; val y = idx / w
            if (x in 6..13 && y in 6..13) 1f else 0.02f
        }
        val clean = CandidateCrop("clean", NormalizedRect(0.15f, 0.15f, 0.85f, 0.85f), 1.4f, "Clean Frame")
        val messy = CandidateCrop("messy", NormalizedRect(0.0f, 0.0f, 0.42f, 0.42f), 1.4f, "Clean Frame")
        val sClean = OfflineAestheticTournament.computeDeterministicCropScore(clean, sal, w, h, hasPortal = false)
        val sMessy = OfflineAestheticTournament.computeDeterministicCropScore(messy, sal, w, h, hasPortal = false)
        assertTrue("Clean ($sClean) should outscore messy ($sMessy)", sClean > sMessy)
    }
}

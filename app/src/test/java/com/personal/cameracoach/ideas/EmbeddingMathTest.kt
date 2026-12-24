package com.personal.cameracoach.ideas

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.sqrt

class EmbeddingMathTest {

    @Test
    fun l2NormalizeProducesUnitVector() {
        val v = EmbeddingMath.l2Normalize(floatArrayOf(3f, 4f))
        assertEquals(0.6f, v[0], 1e-5f)
        assertEquals(0.8f, v[1], 1e-5f)
        val norm = sqrt(v[0] * v[0] + v[1] * v[1])
        assertEquals(1f, norm, 1e-5f)
    }

    @Test
    fun cosineSimilarityHandlesIdenticalOrthogonalOpposite() {
        assertEquals(1f, EmbeddingMath.cosineSimilarity(floatArrayOf(1f, 2f), floatArrayOf(2f, 4f)), 1e-5f)
        assertEquals(0f, EmbeddingMath.cosineSimilarity(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f)), 1e-5f)
        assertEquals(-1f, EmbeddingMath.cosineSimilarity(floatArrayOf(1f, 0f), floatArrayOf(-1f, 0f)), 1e-5f)
    }

    @Test
    fun topKReturnsHighestMatchesInDescendingOrder() {
        val query = floatArrayOf(1f, 0f, 0f)
        val candidates = listOf(
            "low" to floatArrayOf(0f, 1f, 0f),
            "best" to floatArrayOf(0.95f, 0.05f, 0f),
            "second" to floatArrayOf(0.7f, 0.7f, 0f),
            "third" to floatArrayOf(0.5f, 0.5f, 0.5f)
        )
        val top3 = EmbeddingMath.topK(query, candidates, k = 3)
        assertEquals(listOf("best", "second", "third"), top3.map { it.item })
    }
}

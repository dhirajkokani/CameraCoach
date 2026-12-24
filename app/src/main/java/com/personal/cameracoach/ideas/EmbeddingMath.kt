package com.personal.cameracoach.ideas

import kotlin.math.sqrt

data class RankedMatch<T>(
    val item: T,
    val score: Float
)

/**
 * Pure Kotlin vector similarity and top-K ranking helpers for offline recipe & style matching.
 */
object EmbeddingMath {

    fun l2Normalize(vector: FloatArray): FloatArray {
        var sumSq = 0.0
        for (v in vector) {
            sumSq += v.toDouble() * v.toDouble()
        }
        val norm = sqrt(sumSq)
        if (norm < 1e-12) return vector.copyOf()
        val inv = (1.0 / norm).toFloat()
        return FloatArray(vector.size) { i -> vector[i] * inv }
    }

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        if (a.isEmpty() || b.isEmpty() || a.size != b.size) return -1f
        var dot = 0.0
        var normASq = 0.0
        var normBSq = 0.0
        for (i in a.indices) {
            val av = a[i].toDouble()
            val bv = b[i].toDouble()
            dot += av * bv
            normASq += av * av
            normBSq += bv * bv
        }
        val denom = sqrt(normASq * normBSq)
        if (denom < 1e-12) return 0f
        return (dot / denom).toFloat().coerceIn(-1f, 1f)
    }

    fun <T> topK(
        query: FloatArray,
        candidates: List<Pair<T, FloatArray>>,
        k: Int = 3
    ): List<RankedMatch<T>> {
        if (k <= 0 || query.isEmpty() || candidates.isEmpty()) return emptyList()
        return candidates
            .mapNotNull { (item, vec) ->
                if (vec.size != query.size) null
                else RankedMatch(item, cosineSimilarity(query, vec))
            }
            .sortedByDescending { it.score }
            .take(k)
    }
}

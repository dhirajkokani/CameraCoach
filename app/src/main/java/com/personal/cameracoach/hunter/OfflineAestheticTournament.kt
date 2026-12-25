package com.personal.cameracoach.hunter

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.personal.cameracoach.director.NormalizedRect
import com.personal.cameracoach.director.SubjectFramingSolver
import com.personal.cameracoach.ideas.EmbeddingMath
import com.personal.cameracoach.ideas.EmbeddingModelManager
import com.personal.cameracoach.ideas.StyleGalleryStore
import com.personal.cameracoach.ideas.VectorCacheStore
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Shared Offline Aesthetic Tournament used by both Instant Frame Hunt and 360° Room Scout.
 *
 * Combines:
 * 1. UniSal attention purity (crop saliency vs. border distraction)
 * 2. Geometry / portal / rule-of-thirds margin score
 * 3. Optional contrastive editorial vectors via imported `EmbeddingGemma 2 Text-Vision 440M`
 *    (positive editorial prompts MINUS negative cluttered/flat snapshot prompts), OR direct
 *    cosine match against saved **My Style** private reference vectors.
 *
 * Releases `EmbeddingGemma 2` immediately after scoring. If no `.litertlm` is imported, fails,
 * or runs low on memory, falls back cleanly to deterministic CV scoring so both hunters always work.
 */
class OfflineAestheticTournament(
    private val context: Context,
    private val modelManager: EmbeddingModelManager = EmbeddingModelManager(context.applicationContext),
    private val cacheStore: VectorCacheStore = VectorCacheStore(File(context.applicationContext.filesDir, "vector_cache")),
    private val styleStore: StyleGalleryStore = StyleGalleryStore(context.applicationContext)
) {

    data class TournamentOutcome(
        val ranked: List<CandidateCrop>,
        val usedEmbeddingModel: Boolean,
        val skippedReason: String? = null
    )

    fun hasImportedModel(): Boolean = modelManager.getImportedModel() != null

    /**
     * Checks free RAM before ever attempting to load the 440M EmbeddingGemma 2 model so a 4–6 GB
     * phone never swaps/hangs during `Find Shots`.
     */
    fun hasSafeRamForEmbeddingModel(): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager ?: return false
        val info = android.app.ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return !info.lowMemory && info.availMem >= MIN_AVAIL_RAM_BYTES
    }

    fun scoreAndRank(
        baseBitmap: Bitmap,
        candidates: List<CandidateCrop>,
        saliency: FloatArray,
        saliencyW: Int,
        saliencyH: Int,
        hasPortal: Boolean,
        useMyStyle: Boolean,
        enableEmbeddingModel: Boolean = false
    ): TournamentOutcome {
        if (candidates.isEmpty()) return TournamentOutcome(emptyList(), false)

        // Step 1: Always compute fast deterministic CV score (0..100) in <50 ms.
        val baseScored = candidates.map { c ->
            val cv = computeDeterministicCropScore(c, saliency, saliencyW, saliencyH, hasPortal)
            c to cv
        }

        // Step 2: Optional EmbeddingGemma 2 boost ONLY when explicitly requested by the user AND RAM is safe.
        var usedModel = false
        var skippedReason: String? = null
        val embedBoosts = HashMap<String, Float>(candidates.size)

        if (enableEmbeddingModel) {
            val modelInfo = modelManager.getImportedModel()
            when {
                modelInfo == null -> skippedReason = "Import model in Style to use AI Rank"
                !hasSafeRamForEmbeddingModel() -> skippedReason = "Low free RAM — kept Fast CV"
                else -> {
                    val embedResult = modelManager.withEmbedder { embedder ->
                        val targetVector: FloatArray? = if (useMyStyle) {
                            val photos = styleStore.listPhotos()
                            if (photos.isEmpty()) null else {
                                val cached = cacheStore.loadVectors(VectorCacheStore.STYLE_CACHE_FILE, modelInfo.fingerprint)
                                val vectors = photos.mapNotNull { p ->
                                    cached[p.id] ?: run {
                                        val bmp = BitmapFactory.decodeFile(p.filePath) ?: return@mapNotNull null
                                        try {
                                            modelManager.embedImageVector(embedder, bmp)
                                        } finally {
                                            if (!bmp.isRecycled) bmp.recycle()
                                        }
                                    }
                                }
                                if (vectors.isEmpty()) null else averageNormalized(vectors)
                            }
                        } else {
                            val cached = cacheStore.loadVectors(EDITORIAL_CACHE_FILE, modelInfo.fingerprint)
                            val posKey = "editorial_pos_v1"
                            val negKey = "editorial_neg_v1"
                            val posVec = cached[posKey] ?: averageNormalized(
                                POSITIVE_PROMPTS.map { modelManager.embedTextVector(embedder, it) }
                            )
                            val negVec = cached[negKey] ?: averageNormalized(
                                NEGATIVE_PROMPTS.map { modelManager.embedTextVector(embedder, it) }
                            )
                            val updated = cached.toMutableMap().apply {
                                put(posKey, posVec)
                                put(negKey, negVec)
                            }
                            cacheStore.saveVectors(EDITORIAL_CACHE_FILE, modelInfo.fingerprint, updated)
                            val diff = FloatArray(posVec.size) { i -> posVec[i] - negVec[i] }
                            EmbeddingMath.l2Normalize(diff)
                        }

                        if (targetVector != null) {
                            // Cap to top 5 CV candidates so AI ranking finishes promptly.
                            for ((c, _) in baseScored.sortedByDescending { it.second }.take(5)) {
                                val cropBmp = sliceCrop(baseBitmap, c.rect) ?: continue
                                try {
                                    val vec = modelManager.embedImageVector(embedder, cropBmp)
                                    embedBoosts[c.id] = EmbeddingMath.cosineSimilarity(vec, targetVector)
                                } finally {
                                    if (!cropBmp.isRecycled) cropBmp.recycle()
                                }
                            }
                            true
                        } else {
                            false
                        }
                    }
                    usedModel = embedResult.getOrDefault(false) && embedBoosts.isNotEmpty()
                    if (!usedModel) {
                        skippedReason = "AI Rank unavailable — kept Fast CV"
                    }
                }
            }
        }

        val finalRanked = rankDeterministic(baseScored, embedBoosts, usedModel)
        return TournamentOutcome(finalRanked, usedModel, skippedReason)
    }

    private fun sliceCrop(src: Bitmap, rect: NormalizedRect): Bitmap? {
        return runCatching {
            val w = src.width
            val h = src.height
            val x = (rect.left * w).toInt().coerceIn(0, (w - 2).coerceAtLeast(0))
            val y = (rect.top * h).toInt().coerceIn(0, (h - 2).coerceAtLeast(0))
            val cw = (rect.width * w).toInt().coerceIn(1, w - x)
            val ch = (rect.height * h).toInt().coerceIn(1, h - y)
            val sliced = Bitmap.createBitmap(src, x, y, cw, ch)
            val scaled = Bitmap.createScaledBitmap(sliced, minOf(cw, 256), minOf(ch, 256), true)
            if (scaled !== sliced) sliced.recycle()
            scaled
        }.getOrNull()
    }

    private fun averageNormalized(vectors: List<FloatArray>): FloatArray {
        val dim = vectors.firstOrNull()?.size ?: return FloatArray(0)
        val sum = FloatArray(dim)
        for (v in vectors) {
            if (v.size == dim) {
                for (i in 0 until dim) sum[i] += v[i]
            }
        }
        return EmbeddingMath.l2Normalize(sum)
    }

    companion object {
        private const val MIN_AVAIL_RAM_BYTES = 1_500L * 1024L * 1024L // 1.5 GB free RAM required
        private const val EDITORIAL_CACHE_FILE = "editorial_vectors_v1.bin"
        private val POSITIVE_PROMPTS = listOf(
            "minimalist editorial photography clean negative space dramatic directional light",
            "leica street photography rule of thirds strong architectural framing balanced composition",
            "award winning portrait soft side light uncluttered background shallow depth"
        )
        private val NEGATIVE_PROMPTS = listOf(
            "cluttered messy snapshot harsh flat flash distracting bright background edges",
            "accidental blurry crooked phone photo poor framing awkward crop"
        )

        /**
         * Pure-Kotlin deterministic crop scorer (0..100) for fast offline ranking and unit testing.
         */
        fun computeDeterministicCropScore(
            crop: CandidateCrop,
            saliency: FloatArray,
            width: Int,
            height: Int,
            hasPortal: Boolean
        ): Float {
            val r = crop.rect
            var innerSum = 0.0
            var innerCount = 0
            var borderSum = 0.0
            var borderCount = 0

            if (width > 0 && height > 0 && saliency.size >= width * height) {
                val x0 = (r.left * width).toInt().coerceIn(0, width - 1)
                val x1 = (r.right * width).toInt().coerceIn(x0, width - 1)
                val y0 = (r.top * height).toInt().coerceIn(0, height - 1)
                val y1 = (r.bottom * height).toInt().coerceIn(y0, height - 1)

                val marginX = maxOf(1, ((x1 - x0) * 0.14f).toInt())
                val marginY = maxOf(1, ((y1 - y0) * 0.14f).toInt())
                for (y in y0..y1) {
                    val row = y * width
                    for (x in x0..x1) {
                        val v = saliency[row + x].toDouble()
                        val onBorder = x < x0 + marginX || x > x1 - marginX || y < y0 + marginY || y > y1 - marginY
                        if (onBorder) {
                            borderSum += v; borderCount++
                        } else {
                            innerSum += v; innerCount++
                        }
                    }
                }
            }

            val innerAvg = if (innerCount > 0) (innerSum / innerCount).toFloat() else 0.4f
            val borderAvg = if (borderCount > 0) (borderSum / borderCount).toFloat() else 0.2f
            val purity = (innerAvg / (innerAvg + borderAvg + 0.05f)).coerceIn(0f, 1f)

            // Prefer crops aligned near a rule-of-thirds power point and moderate zoom (1.4x–2.0x).
            val thirdDist = minOf(
                hypot(r.centerX - 0.333f, r.centerY - 0.333f),
                hypot(r.centerX - 0.667f, r.centerY - 0.333f),
                hypot(r.centerX - 0.333f, r.centerY - 0.667f),
                hypot(r.centerX - 0.667f, r.centerY - 0.667f)
            )
            val compScore = (1f - (thirdDist / 0.45f)).coerceIn(0f, 1f)
            val zoomSweetSpot = (1f - abs(crop.zoomRatio - 1.7f) / 1.5f).coerceIn(0f, 1f)
            val portalBonus = if (hasPortal && crop.styleTag.equals("Portal", true)) 0.16f else 0f

            return (0.48f * purity + 0.30f * compScore + 0.22f * zoomSweetSpot + portalBonus)
                .coerceIn(0f, 1f) * 100f
        }

        fun rankDeterministic(
            baseScored: List<Pair<CandidateCrop, Float>>,
            embedCosines: Map<String, Float> = emptyMap(),
            usedModel: Boolean = false
        ): List<CandidateCrop> {
            val ranked = baseScored.map { (crop, cvScore) ->
                val finalFloat = if (usedModel && embedCosines.containsKey(crop.id)) {
                    val emb = ((embedCosines[crop.id] ?: 0f) + 1f) * 50f // map -1..1 -> 0..100
                    (0.55f * cvScore + 0.45f * emb).coerceIn(0f, 99f)
                } else {
                    cvScore.coerceIn(0f, 99f)
                }
                val score = finalFloat.roundToInt()
                val zText = "${SubjectFramingSolver.formatZoom(crop.zoomRatio)}x"
                crop.copy(score = score)
            }.sortedByDescending { it.score }

            // Deduplicate heavily overlapping boxes while keeping up to 3 winners.
            val winners = ArrayList<CandidateCrop>(3)
            for (c in ranked) {
                if (winners.size >= 3) break
                if (winners.none { it.rect.iou(c.rect) > 0.55f }) {
                    val rankNum = winners.size + 1
                    winners.add(c.copy(label = "#$rankNum · ${SubjectFramingSolver.formatZoom(c.zoomRatio)}x ${c.styleTag}"))
                }
            }
            return winners
        }
    }
}

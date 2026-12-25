package com.personal.cameracoach.hunter

import android.content.Context
import android.graphics.Bitmap
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.TensorBuffer
import com.personal.cameracoach.CrashReporter
import com.personal.cameracoach.director.NormalizedPoint
import java.io.Closeable
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * On-demand CPU runner for `xfeat.tflite` (~1.41 MB, Apache-2.0):
 * - Inspected INPUT  [0]: `serving_default_args_0`, shape `[1, 480, 640, 1]` FLOAT32 NHWC
 *   host instance-normalized grayscale `(g - mean) / sqrt(var + 1e-5)`.
 * - Inspected OUTPUT [0]: `serving_default_output_0_output`, `[1, 64, 60, 80]` dense descriptors.
 * - Inspected OUTPUT [1]: `serving_default_output_1_output`, `[1, 65, 60, 80]` keypoint cell logits.
 * - Inspected OUTPUT [2]: `serving_default_output_2_output`, `[1, 1, 60, 80]` reliability heatmap.
 *
 * Outputs are matched by tensor element count so ordering differences across runtimes remain safe.
 * Loaded strictly during an active 360° Room Scout session and released when pins are cleared.
 */
class XFeatRunner(private val context: Context) : Closeable {

    private var compiledModel: CompiledModel? = null
    private var inputBuffers: List<TensorBuffer> = emptyList()
    private var outputBuffers: List<TensorBuffer> = emptyList()
    private var failed = false
    private var closed = false
    private val inputGray = FloatArray(IN_H * IN_W)

    fun isAvailable(): Boolean = !failed && !closed &&
        !CrashReporter.isStageDisabled(context, STAGE_INIT) &&
        !CrashReporter.isStageDisabled(context, STAGE_RUN)

    private fun ensureInitialized(): Boolean {
        if (compiledModel != null) return true
        if (!isAvailable()) return false
        return try {
            CrashReporter.markStage(context, STAGE_INIT)
            val options = CompiledModel.Options(Accelerator.CPU).apply {
                cpuOptions = CompiledModel.CpuOptions(numThreads = 2)
            }
            val model = CompiledModel.create(context.assets, MODEL_ASSET, options)
            val ins = model.createInputBuffers()
            val outs = model.createOutputBuffers()
            CrashReporter.clearActiveStage(context)
            if (ins.isNotEmpty() && outs.size >= 3) {
                compiledModel = model
                inputBuffers = ins
                outputBuffers = outs
                true
            } else {
                model.close()
                failed = true
                false
            }
        } catch (_: Throwable) {
            CrashReporter.clearActiveStage(context)
            releaseNative()
            failed = true
            false
        }
    }

    fun extractKeypoints(bitmap: Bitmap, maxKeypoints: Int = 64): List<XFeatKeypoint> {
        if (!ensureInitialized()) return emptyList()
        val model = compiledModel ?: return emptyList()
        return try {
            fillNormalizedGray(bitmap)
            CrashReporter.markStage(context, STAGE_RUN)
            inputBuffers[0].writeFloat(inputGray)
            model.run(inputBuffers, outputBuffers)
            val o0 = outputBuffers[0].readFloat()
            val o1 = outputBuffers[1].readFloat()
            val o2 = outputBuffers[2].readFloat()
            CrashReporter.clearActiveStage(context)

            val all = listOf(o0, o1, o2)
            val feats = all.firstOrNull { it.size == FEAT_CH * GRID_H * GRID_W } ?: return emptyList()
            val klog = all.firstOrNull { it.size == KLOG_CH * GRID_H * GRID_W } ?: return emptyList()
            val heat = all.firstOrNull { it.size == GRID_H * GRID_W } ?: return emptyList()

            decodeKeypoints(feats, klog, heat, maxKeypoints)
        } catch (_: Throwable) {
            CrashReporter.clearActiveStage(context)
            releaseNative()
            failed = true
            emptyList()
        }
    }

    private fun fillNormalizedGray(bitmap: Bitmap) {
        val scaled = if (bitmap.width == IN_W && bitmap.height == IN_H) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(bitmap, IN_W, IN_H, false)
        }
        val pixels = IntArray(IN_W * IN_H)
        scaled.getPixels(pixels, 0, IN_W, 0, 0, IN_W, IN_H)
        if (scaled !== bitmap && !scaled.isRecycled) scaled.recycle()

        var sum = 0.0
        for (i in pixels.indices) {
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val lum = 0.299f * r + 0.587f * g + 0.114f * b
            inputGray[i] = lum
            sum += lum
        }
        val mean = (sum / pixels.size).toFloat()
        var varSum = 0.0
        for (i in inputGray.indices) {
            val d = inputGray[i] - mean
            varSum += d * d
        }
        val invStd = 1f / sqrt((varSum / pixels.size).toFloat() + 1e-5f)
        for (i in inputGray.indices) {
            inputGray[i] = (inputGray[i] - mean) * invStd
        }
    }

    private fun decodeKeypoints(
        feats: FloatArray,
        klog: FloatArray,
        heat: FloatArray,
        maxKeypoints: Int
    ): List<XFeatKeypoint> {
        val cellCount = GRID_H * GRID_W
        val scores = FloatArray(cellCount)
        val bestSubX = IntArray(cellCount)
        val bestSubY = IntArray(cellCount)

        for (cy in 0 until GRID_H) {
            for (cx in 0 until GRID_W) {
                val cellIdx = cy * GRID_W + cx
                // Max-stable softmax over 65 logits (64 sub-cell pixels + dustbin channel 64).
                var maxLogit = Float.NEGATIVE_INFINITY
                for (c in 0 until KLOG_CH) {
                    val v = klog[c * cellCount + cellIdx]
                    if (v > maxLogit) maxLogit = v
                }
                var sumExp = 0f
                var bestProb = 0f
                var bestPos = 0
                for (c in 0 until KLOG_CH) {
                    val e = exp(klog[c * cellCount + cellIdx] - maxLogit)
                    sumExp += e
                    if (c < 64 && e > bestProb) {
                        bestProb = e
                        bestPos = c
                    }
                }
                val prob = if (sumExp > 1e-6f) bestProb / sumExp else 0f
                val rel = heat[cellIdx].coerceIn(0f, 1f)
                scores[cellIdx] = prob * rel
                bestSubY[cellIdx] = bestPos / 8
                bestSubX[cellIdx] = bestPos % 8
            }
        }

        // 5×5 NMS peak picking across the 60×80 grid
        val candidates = ArrayList<Int>(128)
        for (cy in 2 until GRID_H - 2) {
            for (cx in 2 until GRID_W - 2) {
                val idx = cy * GRID_W + cx
                val s = scores[idx]
                if (s < 0.015f) continue
                var isMax = true
                for (dy in -2..2) {
                    for (dx in -2..2) {
                        if (dx == 0 && dy == 0) continue
                        if (scores[(cy + dy) * GRID_W + (cx + dx)] > s) {
                            isMax = false
                            break
                        }
                    }
                    if (!isMax) break
                }
                if (isMax) candidates.add(idx)
            }
        }

        val top = candidates.sortedByDescending { scores[it] }.take(maxKeypoints)
        val kps = ArrayList<XFeatKeypoint>(top.size)
        for (idx in top) {
            val cy = idx / GRID_W
            val cx = idx % GRID_W
            val desc = FloatArray(FEAT_CH)
            var normSq = 0f
            for (c in 0 until FEAT_CH) {
                val v = feats[c * cellCount + idx]
                desc[c] = v
                normSq += v * v
            }
            val invNorm = if (normSq > 1e-8f) 1f / sqrt(normSq) else 0f
            if (invNorm == 0f) continue
            for (c in 0 until FEAT_CH) desc[c] *= invNorm

            val nx = ((cx * 8f + bestSubX[idx]) / IN_W).coerceIn(0f, 1f)
            val ny = ((cy * 8f + bestSubY[idx]) / IN_H).coerceIn(0f, 1f)
            kps.add(XFeatKeypoint(nx, ny, desc))
        }
        return kps
    }

    private fun releaseNative() {
        inputBuffers.forEach { runCatching { it.close() } }
        outputBuffers.forEach { runCatching { it.close() } }
        inputBuffers = emptyList()
        outputBuffers = emptyList()
        runCatching { compiledModel?.close() }
        compiledModel = null
    }

    override fun close() {
        if (closed) return
        closed = true
        releaseNative()
    }

    companion object {
        const val MODEL_ASSET = "xfeat.tflite"
        private const val STAGE_INIT = "xfeat_init"
        private const val STAGE_RUN = "xfeat_run"
        private const val IN_W = 640
        private const val IN_H = 480
        private const val GRID_W = 80
        private const val GRID_H = 60
        private const val FEAT_CH = 64
        private const val KLOG_CH = 65

        /**
         * Mutual nearest-neighbor matching (`cos >= 0.82`) returning median `(dx, dy)` drift
         * correction in normalized screen space when facing a previously scouted pin.
         */
        fun estimateDriftCorrection(
            reference: List<XFeatKeypoint>,
            live: List<XFeatKeypoint>,
            minCosine: Float = 0.82f
        ): NormalizedPoint? {
            if (reference.size < 4 || live.size < 4) return null
            val refToLive = IntArray(reference.size) { -1 }
            for (i in reference.indices) {
                var bestJ = -1
                var bestCos = minCosine
                val rd = reference[i].descriptor
                for (j in live.indices) {
                    val c = dot(rd, live[j].descriptor)
                    if (c > bestCos) {
                        bestCos = c
                        bestJ = j
                    }
                }
                refToLive[i] = bestJ
            }

            val dxs = ArrayList<Float>()
            val dys = ArrayList<Float>()
            for (i in reference.indices) {
                val j = refToLive[i]
                if (j < 0) continue
                // Check reciprocal best match
                val ld = live[j].descriptor
                var bestI = -1
                var bestCos = minCosine
                for (k in reference.indices) {
                    val c = dot(ld, reference[k].descriptor)
                    if (c > bestCos) {
                        bestCos = c
                        bestI = k
                    }
                }
                if (bestI == i) {
                    dxs.add((live[j].x - reference[i].x).coerceIn(-0.22f, 0.22f))
                    dys.add((live[j].y - reference[i].y).coerceIn(-0.22f, 0.22f))
                }
            }
            if (dxs.size < 4) return null
            dxs.sort()
            dys.sort()
            return NormalizedPoint(dxs[dxs.size / 2], dys[dys.size / 2])
        }

        private fun dot(a: FloatArray, b: FloatArray): Float {
            var s = 0f
            val n = minOf(a.size, b.size)
            for (i in 0 until n) s += a[i] * b[i]
            return s
        }
    }
}

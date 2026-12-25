package com.personal.cameracoach.director

import kotlin.math.abs
import kotlin.math.max

/**
 * Evaluates predicted eye-gaze saliency (from `unisal_fp16.tflite` or a fast pure-Kotlin
 * center-surround contrast fallback) to compute:
 * - Subject attention purity (>75% = calm, distraction >20% = crimson X reticle + crop-out frame)
 * - Left-vs-right visual-weight seesaw balance (-1..+1)
 */
object AttentionAnalyzer {

    const val SUBJECT_CALM_SHARE = 0.75f
    const val DISTRACTION_SHARE_THRESHOLD = 0.20f

    /**
     * Converts raw model saliency logits `[H*W]` into a normalized non-negative attention map `[0..1]`.
     */
    fun normalizeSaliencyMap(raw: FloatArray, width: Int, height: Int): FloatArray {
        val n = width * height
        if (n <= 0 || raw.size < n) return FloatArray(0)
        var minV = Float.POSITIVE_INFINITY
        var maxV = Float.NEGATIVE_INFINITY
        for (i in 0 until n) {
            val v = raw[i]
            if (v.isFinite()) {
                if (v < minV) minV = v
                if (v > maxV) maxV = v
            }
        }
        val out = FloatArray(n)
        val span = maxV - minV
        if (!span.isFinite() || span < 1e-6f) return out
        for (i in 0 until n) {
            val v = if (raw[i].isFinite()) (raw[i] - minV) / span else 0f
            // Mild sharpening emphasizes real gaze peaks over diffuse background floor.
            out[i] = v * v
        }
        return out
    }

    /**
     * Fast pure-Kotlin fallback saliency map when UniSal cannot run on CPU.
     * Uses local edge contrast + bright highlight emphasis on a downsampled luma grid.
     */
    fun computeFallbackSaliency(luma: FloatArray, width: Int, height: Int): FloatArray {
        if (width < 4 || height < 4 || luma.size < width * height) return FloatArray(0)
        val out = FloatArray(width * height)
        var mean = 0f
        for (i in 0 until width * height) mean += luma[i]
        mean /= (width * height)

        for (y in 1 until height - 1) {
            val row = y * width
            for (x in 1 until width - 1) {
                val idx = row + x
                val gx = abs(luma[idx + 1] - luma[idx - 1])
                val gy = abs(luma[idx + width] - luma[idx - width])
                val centerDiff = abs(luma[idx] - mean)
                val highlight = if (luma[idx] > 0.88f) (luma[idx] - 0.88f) * 2.5f else 0f
                out[idx] = (gx + gy) * 0.65f + centerDiff * 0.35f + highlight
            }
        }
        return normalizeSaliencyMap(out, width, height)
    }

    /**
     * Analyzes the normalized saliency map against the optional locked [subjectBoxRaw]
     * (in upright UNMIRRORED coordinates). Returns screen-oriented coordinates.
     */
    fun analyze(
        saliency: FloatArray,
        width: Int,
        height: Int,
        subjectBoxRaw: NormalizedRect?,
        isFrontCamera: Boolean,
        currentZoomRatio: Float = 1f,
        minZoomRatio: Float = 1f,
        maxZoomRatio: Float = 4f,
        isFallbackCv: Boolean = false
    ): AttentionState {
        if (width <= 0 || height <= 0 || saliency.size < width * height) {
            return AttentionState(isFallbackCv = isFallbackCv)
        }

        val subjectBox = subjectBoxRaw?.clamped()
        var totalMass = 0.0
        var leftMass = 0.0
        var rightMass = 0.0
        var subjectMass = 0.0

        // Coarse 8x8 grid accumulates off-subject gaze steals cleanly.
        val cellsX = 8
        val cellsY = 8
        val cellMass = DoubleArray(cellsX * cellsY)

        for (y in 0 until height) {
            val ny = (y + 0.5f) / height
            val cy = (ny * cellsY).toInt().coerceIn(0, cellsY - 1)
            val rowOff = y * width
            for (x in 0 until width) {
                val w = saliency[rowOff + x].toDouble()
                if (w <= 0.0) continue
                val nx = (x + 0.5f) / width
                totalMass += w
                if (nx < 0.5f) leftMass += w else rightMass += w

                val insideSubject = subjectBox?.contains(nx, ny, padding = 0.03f) == true
                if (insideSubject) {
                    subjectMass += w
                } else {
                    val cx = (nx * cellsX).toInt().coerceIn(0, cellsX - 1)
                    cellMass[cy * cellsX + cx] += w
                }
            }
        }

        if (totalMass < 1e-4) {
            return AttentionState(subjectShare = 1f, seesawBalance = 0f, isFallbackCv = isFallbackCv)
        }

        val rawBalance = ((rightMass - leftMass) / totalMass).toFloat().coerceIn(-1f, 1f)
        val screenBalance = if (isFrontCamera) -rawBalance else rawBalance

        val subjectShare = if (subjectBox != null) {
            (subjectMass / totalMass).toFloat().coerceIn(0f, 1f)
        } else {
            1f
        }

        var distraction: DistractionAlert? = null
        if (subjectBox != null && subjectShare < SUBJECT_CALM_SHARE) {
            // Find the strongest off-subject 2x2 cluster to avoid single-pixel noise.
            var bestMass = 0.0
            var bestCx = 0f
            var bestCy = 0f
            for (cy in 0 until cellsY - 1) {
                for (cx in 0 until cellsX - 1) {
                    val m = cellMass[cy * cellsX + cx] +
                        cellMass[cy * cellsX + cx + 1] +
                        cellMass[(cy + 1) * cellsX + cx] +
                        cellMass[(cy + 1) * cellsX + cx + 1]
                    if (m > bestMass) {
                        bestMass = m
                        bestCx = (cx + 1f) / cellsX
                        bestCy = (cy + 1f) / cellsY
                    }
                }
            }
            val clusterShare = (bestMass / totalMass).toFloat()
            if (clusterShare >= DISTRACTION_SHARE_THRESHOLD) {
                val cropOutRaw = computeCropOutFrame(subjectBox, bestCx, bestCy)
                val zoomFactor = 1f / max(cropOutRaw.width, cropOutRaw.height).coerceIn(0.42f, 0.95f)
                val safeZoom = (currentZoomRatio.coerceAtLeast(minZoomRatio) * zoomFactor)
                    .coerceIn(minZoomRatio.coerceAtLeast(0.5f), maxZoomRatio.coerceAtLeast(1f))
                val roundedZoom = kotlin.math.round(safeZoom * 10f) / 10f

                val screenX = if (isFrontCamera) 1f - bestCx else bestCx
                val screenCrop = ViewfinderCoordinateMapper.toScreenNormalized(cropOutRaw, isFrontCamera)
                distraction = DistractionAlert(
                    center = NormalizedPoint(screenX, bestCy),
                    share = clusterShare,
                    cropOutFrame = screenCrop,
                    suggestedZoomRatio = if (roundedZoom - currentZoomRatio >= 0.15f) roundedZoom else null
                )
            }
        }

        return AttentionState(
            subjectShare = subjectShare,
            seesawBalance = screenBalance,
            distraction = distraction,
            isFallbackCv = isFallbackCv
        )
    }

    /**
     * Computes a clean dashed crop-out rectangle that keeps the locked [subject] with generous
     * margin while trimming past the distraction peak at `(distX, distY)`.
     */
    fun computeCropOutFrame(
        subject: NormalizedRect,
        distX: Float,
        distY: Float
    ): NormalizedRect {
        val marginX = (subject.width * 0.30f).coerceAtLeast(0.06f)
        val marginY = (subject.height * 0.25f).coerceAtLeast(0.06f)
        var left = (subject.left - marginX).coerceAtLeast(0f)
        var right = (subject.right + marginX).coerceAtMost(1f)
        var top = (subject.top - marginY).coerceAtLeast(0f)
        var bottom = (subject.bottom + marginY).coerceAtMost(1f)

        val dx = distX - subject.centerX
        val dy = distY - subject.centerY
        if (abs(dx) >= abs(dy)) {
            if (dx > 0f) {
                right = minOf(right, (distX - 0.04f).coerceAtLeast(subject.right + 0.03f))
            } else {
                left = maxOf(left, (distX + 0.04f).coerceAtMost(subject.left - 0.03f))
            }
        } else {
            if (dy > 0f) {
                bottom = minOf(bottom, (distY - 0.04f).coerceAtLeast(subject.bottom + 0.03f))
            } else {
                top = maxOf(top, (distY + 0.04f).coerceAtMost(subject.top - 0.03f))
            }
        }

        return NormalizedRect(left, top, right, bottom).clamped()
    }
}

package com.personal.cameracoach.coach

import android.graphics.Bitmap
import kotlin.math.abs

/**
 * Computes fast, offline lighting and edge-contrast saliency metrics from an upright bitmap.
 * Downsamples to a small grid (max 48x36) so analysis runs in under 1 ms per frame on CPU.
 */
object FrameMetricsExtractor {

    data class SubjectBox(
        val minX: Float,
        val maxX: Float,
        val minY: Float,
        val maxY: Float
    )

    fun extractLighting(
        bitmap: Bitmap,
        subjectBox: SubjectBox? = null
    ): LightingMetrics {
        val gridW = 32
        val gridH = 24
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return LightingMetrics()

        val box = subjectBox ?: SubjectBox(0.30f, 0.70f, 0.28f, 0.72f)
        var totalSum = 0.0
        var totalCount = 0
        var subjectSum = 0.0
        var subjectCount = 0
        var bgSum = 0.0
        var bgCount = 0
        var clippedCount = 0

        for (gy in 0 until gridH) {
            val ny = (gy + 0.5f) / gridH
            val py = (ny * (h - 1)).toInt().coerceIn(0, h - 1)
            for (gx in 0 until gridW) {
                val nx = (gx + 0.5f) / gridW
                val px = (nx * (w - 1)).toInt().coerceIn(0, w - 1)
                val lum = pixelLuminance(bitmap.getPixel(px, py))

                totalSum += lum
                totalCount++
                if (lum > 0.93f) clippedCount++

                val inSubject = nx in box.minX..box.maxX && ny in box.minY..box.maxY
                if (inSubject) {
                    subjectSum += lum
                    subjectCount++
                } else {
                    bgSum += lum
                    bgCount++
                }
            }
        }

        val mean = if (totalCount > 0) (totalSum / totalCount).toFloat() else 0.5f
        val subject = if (subjectCount > 0) (subjectSum / subjectCount).toFloat() else mean
        val bg = if (bgCount > 0) (bgSum / bgCount).toFloat() else mean
        val clipped = if (totalCount > 0) clippedCount.toFloat() / totalCount.toFloat() else 0f

        return LightingMetrics(
            meanLuminance = mean,
            subjectLuminance = subject,
            backgroundLuminance = bg,
            clippedBrightFraction = clipped
        )
    }

    fun extractSaliency(bitmap: Bitmap): SaliencyMetrics {
        val gridW = 32
        val gridH = 24
        val w = bitmap.width
        val h = bitmap.height
        if (w < 4 || h < 4) return SaliencyMetrics()

        val luma = Array(gridH) { FloatArray(gridW) }
        for (gy in 0 until gridH) {
            val py = (((gy + 0.5f) / gridH) * (h - 1)).toInt().coerceIn(0, h - 1)
            for (gx in 0 until gridW) {
                val px = (((gx + 0.5f) / gridW) * (w - 1)).toInt().coerceIn(0, w - 1)
                luma[gy][gx] = pixelLuminance(bitmap.getPixel(px, py))
            }
        }

        var weightedX = 0.0
        var weightedY = 0.0
        var totalEnergy = 0.0
        var bestRowEnergy = 0f
        var bestRowY = 0.5f

        for (gy in 1 until gridH - 1) {
            val ny = (gy + 0.5f) / gridH
            var rowHorizEdge = 0f
            for (gx in 1 until gridW - 1) {
                val nx = (gx + 0.5f) / gridW
                val gxDiff = abs(luma[gy][gx + 1] - luma[gy][gx - 1])
                val gyDiff = abs(luma[gy + 1][gx] - luma[gy - 1][gx])
                val energy = gxDiff + gyDiff
                // Light center emphasis ignores stray frame-edge noise.
                if (energy > 0.06f) {
                    weightedX += nx * energy
                    weightedY += ny * energy
                    totalEnergy += energy
                }
                rowHorizEdge += gyDiff
            }
            // Ignore extreme top/bottom edge rows when estimating a scenery horizon band.
            if (gy in 3 until gridH - 3) {
                val rowAvg = rowHorizEdge / (gridW - 2)
                if (rowAvg > bestRowEnergy) {
                    bestRowEnergy = rowAvg
                    bestRowY = ny
                }
            }
        }

        val cellCount = (gridW - 2) * (gridH - 2)
        val avgContrast = if (cellCount > 0) (totalEnergy / cellCount).toFloat() else 0f

        val cx = if (totalEnergy > 1e-4) (weightedX / totalEnergy).toFloat() else 0.5f
        val cy = if (totalEnergy > 1e-4) (weightedY / totalEnergy).toFloat() else 0.5f

        return SaliencyMetrics(
            centroidRawX = cx.coerceIn(0f, 1f),
            centroidY = cy.coerceIn(0f, 1f),
            totalContrast = avgContrast,
            strongestHorizonY = bestRowY,
            horizonStrength = bestRowEnergy
        )
    }

    private fun pixelLuminance(argb: Int): Float {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        // Rec. 709 relative luminance normalized to 0..1.
        return (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f
    }
}

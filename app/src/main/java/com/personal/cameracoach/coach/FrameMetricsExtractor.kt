package com.personal.cameracoach.coach

import android.graphics.Bitmap
import kotlin.math.abs

/**
 * Computes fast, offline lighting and edge-contrast saliency metrics from a tiny 32×24 luminance
 * grid sampled once before MediaPipe runs, avoiding extra Bitmap copies and never touching a
 * Bitmap after [com.google.mediapipe.framework.image.MPImage.close] may recycle it.
 */
object FrameMetricsExtractor {
    const val GRID_W = 32
    const val GRID_H = 24

    data class SubjectBox(
        val minX: Float,
        val maxX: Float,
        val minY: Float,
        val maxY: Float
    )

    data class LumaGrid(
        val width: Int,
        val height: Int,
        val values: FloatArray
    )

    /**
     * Fast path: reads directly from a packed RGBA_8888 [ByteArray] matching upright orientation
     * (or rotated logically in-place) with zero Bitmap.getPixel() JNI overhead.
     */
    fun sampleLumaGridFromRgba(
        rgbaBytes: ByteArray,
        rawWidth: Int,
        rawHeight: Int,
        rotationDegrees: Int
    ): LumaGrid {
        if (rawWidth <= 0 || rawHeight <= 0 || rgbaBytes.size < rawWidth * rawHeight * 4) {
            return LumaGrid(0, 0, FloatArray(0))
        }
        val values = FloatArray(GRID_W * GRID_H)
        val rot = ((rotationDegrees % 360) + 360) % 360
        val outW = if (rot == 90 || rot == 270) rawHeight else rawWidth
        val outH = if (rot == 90 || rot == 270) rawWidth else rawHeight

        for (gy in 0 until GRID_H) {
            val oy = (((gy + 0.5f) / GRID_H) * outH).toInt().coerceIn(0, outH - 1)
            val rowOffset = gy * GRID_W
            for (gx in 0 until GRID_W) {
                val ox = (((gx + 0.5f) / GRID_W) * outW).toInt().coerceIn(0, outW - 1)
                // Map upright coordinate (ox, oy) back to raw unrotated buffer coordinate (rx, ry).
                val rx: Int
                val ry: Int
                when (rot) {
                    90 -> {
                        rx = oy
                        ry = rawHeight - 1 - ox
                    }
                    180 -> {
                        rx = rawWidth - 1 - ox
                        ry = rawHeight - 1 - oy
                    }
                    270 -> {
                        rx = rawWidth - 1 - oy
                        ry = ox
                    }
                    else -> {
                        rx = ox
                        ry = oy
                    }
                }
                val idx = (ry * rawWidth + rx) * 4
                val r = rgbaBytes[idx].toInt() and 0xFF
                val g = rgbaBytes[idx + 1].toInt() and 0xFF
                val b = rgbaBytes[idx + 2].toInt() and 0xFF
                values[rowOffset + gx] = (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f
            }
        }
        return LumaGrid(GRID_W, GRID_H, values)
    }

    fun sampleLumaGrid(bitmap: Bitmap): LumaGrid {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) {
            return LumaGrid(0, 0, FloatArray(0))
        }
        val values = FloatArray(GRID_W * GRID_H)
        for (gy in 0 until GRID_H) {
            val py = (((gy + 0.5f) / GRID_H) * h).toInt().coerceIn(0, h - 1)
            val rowOffset = gy * GRID_W
            for (gx in 0 until GRID_W) {
                val px = (((gx + 0.5f) / GRID_W) * w).toInt().coerceIn(0, w - 1)
                values[rowOffset + gx] = pixelLuminance(bitmap.getPixel(px, py))
            }
        }
        return LumaGrid(GRID_W, GRID_H, values)
    }

    fun extractLighting(
        grid: LumaGrid,
        subjectBox: SubjectBox? = null
    ): LightingMetrics {
        if (grid.width <= 0 || grid.height <= 0 || grid.values.size < grid.width * grid.height) {
            return LightingMetrics()
        }

        val box = subjectBox ?: SubjectBox(0.30f, 0.70f, 0.28f, 0.72f)
        var totalSum = 0.0
        var totalCount = 0
        var subjectSum = 0.0
        var subjectCount = 0
        var bgSum = 0.0
        var bgCount = 0
        var clippedCount = 0

        for (gy in 0 until grid.height) {
            val ny = (gy + 0.5f) / grid.height
            val rowOffset = gy * grid.width
            for (gx in 0 until grid.width) {
                val nx = (gx + 0.5f) / grid.width
                val lum = grid.values[rowOffset + gx]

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

    fun extractSaliency(grid: LumaGrid): SaliencyMetrics {
        if (grid.width < 4 || grid.height < 4 || grid.values.size < grid.width * grid.height) {
            return SaliencyMetrics()
        }

        val gridW = grid.width
        val gridH = grid.height
        val luma = grid.values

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
                val gxDiff = abs(luma[gy * gridW + (gx + 1)] - luma[gy * gridW + (gx - 1)])
                val gyDiff = abs(luma[(gy + 1) * gridW + gx] - luma[(gy - 1) * gridW + gx])
                val energy = gxDiff + gyDiff
                if (energy > 0.06f) {
                    weightedX += nx * energy
                    weightedY += ny * energy
                    totalEnergy += energy
                }
                rowHorizEdge += gyDiff
            }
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

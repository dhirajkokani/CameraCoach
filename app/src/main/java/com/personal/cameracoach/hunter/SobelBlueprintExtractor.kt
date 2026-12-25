package com.personal.cameracoach.hunter

import android.graphics.Bitmap
import kotlin.math.abs

/**
 * Extracts crisp, ultra-thin translucent white Sobel contour blueprints (transparent background)
 * from saved private **My Style** reference photo thumbnails for physical onion-skin alignment.
 */
object SobelBlueprintExtractor {

    /**
     * Pure-Kotlin Sobel edge contour generator over a grayscale luma array (`0..1`).
     * Returns transparent-background ARGB pixels (`0x00FFFFFF` or translucent white `0xAAFFFFFF`..`0xFFFFFFFF`).
     */
    fun extractArgbContours(
        luma: FloatArray,
        width: Int,
        height: Int,
        threshold: Float = 0.20f
    ): IntArray {
        val n = width * height
        if (width < 3 || height < 3 || luma.size < n) {
            return IntArray(0)
        }
        val out = IntArray(n)
        val mags = FloatArray(n)
        var maxMag = 0f

        for (y in 1 until height - 1) {
            val row = y * width
            for (x in 1 until width - 1) {
                val tl = luma[(y - 1) * width + (x - 1)]
                val tc = luma[(y - 1) * width + x]
                val tr = luma[(y - 1) * width + (x + 1)]
                val ml = luma[row + (x - 1)]
                val mr = luma[row + (x + 1)]
                val bl = luma[(y + 1) * width + (x - 1)]
                val bc = luma[(y + 1) * width + x]
                val br = luma[(y + 1) * width + (x + 1)]

                val gx = -tl + tr - 2f * ml + 2f * mr - bl + br
                val gy = -tl - 2f * tc - tr + bl + 2f * bc + br
                val mag = abs(gx) + abs(gy)
                mags[row + x] = mag
                if (mag > maxMag) maxMag = mag
            }
        }

        if (maxMag < 1e-4f) return out
        val adaptiveThresh = maxOf(threshold, maxMag * 0.20f)
        for (i in 0 until n) {
            val norm = (mags[i] / maxMag).coerceIn(0f, 1f)
            if (mags[i] >= adaptiveThresh) {
                val alpha = (140 + (norm * 115f).toInt()).coerceIn(0, 255)
                out[i] = (alpha shl 24) or 0x00FFFFFF
            } else {
                out[i] = 0x00000000
            }
        }
        return out
    }

    /**
     * Produces a transparent-background contour blueprint [Bitmap] sized to at most [maxDimPx].
     */
    fun extractBlueprintBitmap(source: Bitmap, maxDimPx: Int = 360): Bitmap {
        val longest = maxOf(source.width, source.height).coerceAtLeast(1)
        val scale = if (longest > maxDimPx) maxDimPx.toFloat() / longest.toFloat() else 1f
        val w = (source.width * scale).toInt().coerceAtLeast(4)
        val h = (source.height * scale).toInt().coerceAtLeast(4)
        val scaled = if (scale < 1f) Bitmap.createScaledBitmap(source, w, h, true) else source

        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        if (scaled !== source && !scaled.isRecycled) scaled.recycle()

        val luma = FloatArray(w * h) { i ->
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f
        }
        val contours = extractArgbContours(luma, w, h)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(contours, 0, w, 0, 0, w, h)
        return out
    }
}

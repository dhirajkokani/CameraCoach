package com.personal.cameracoach.director

/**
 * Samples 8 perimeter luminance sectors around the frame edges (<1 ms pure Kotlin) to render a
 * subtle amber edge light compass and detect harsh backlighting behind the locked subject.
 *
 * Sector order (clockwise from top, screen-oriented):
 * 0 = Top, 1 = Top-Right, 2 = Right, 3 = Bottom-Right,
 * 4 = Bottom, 5 = Bottom-Left, 6 = Left, 7 = Top-Left.
 */
object BorderLightCompass {

    fun compute(
        lumaGrid: FloatArray,
        width: Int,
        height: Int,
        subjectLuminance: Float,
        backgroundLuminance: Float,
        isFrontCamera: Boolean
    ): LightCompassState {
        if (width < 4 || height < 4 || lumaGrid.size < width * height) {
            return LightCompassState()
        }

        val sums = FloatArray(8)
        val counts = IntArray(8)
        val borderBandX = (width * 0.16f).toInt().coerceAtLeast(1)
        val borderBandY = (height * 0.16f).toInt().coerceAtLeast(1)

        for (y in 0 until height) {
            val isTop = y < borderBandY
            val isBottom = y >= height - borderBandY
            val rowOff = y * width
            for (x in 0 until width) {
                val screenX = if (isFrontCamera) width - 1 - x else x
                val isLeft = screenX < borderBandX
                val isRight = screenX >= width - borderBandX
                if (!isTop && !isBottom && !isLeft && !isRight) continue

                val lum = lumaGrid[rowOff + x]
                val sector = when {
                    isTop && isRight -> 1
                    isBottom && isRight -> 3
                    isBottom && isLeft -> 5
                    isTop && isLeft -> 7
                    isTop -> 0
                    isRight -> 2
                    isBottom -> 4
                    else -> 6
                }
                sums[sector] += lum
                counts[sector]++
            }
        }

        val sectors = FloatArray(8) { i ->
            if (counts[i] > 0) sums[i] / counts[i] else 0f
        }

        var maxIdx = 0
        var maxVal = sectors[0]
        var minVal = sectors[0]
        for (i in 1 until 8) {
            if (sectors[i] > maxVal) {
                maxVal = sectors[i]
                maxIdx = i
            }
            if (sectors[i] < minVal) {
                minVal = sectors[i]
            }
        }

        val contrast = (maxVal - minVal).coerceIn(0f, 1f)
        val glowIntensity = if (contrast > 0.10f) ((contrast - 0.10f) / 0.45f).coerceIn(0.15f, 1f) else 0f
        val strongestAngleDeg = maxIdx * 45f

        val isBacklit = (backgroundLuminance - subjectLuminance > 0.24f && maxVal > 0.68f) ||
            (sectors[0] > 0.78f && subjectLuminance < 0.42f)

        // Recommend rotating ~45° toward the brighter flank for flattering side-light.
        val rotateDir = if (!isBacklit) {
            0
        } else {
            val leftBrightness = sectors[6] + sectors[7]
            val rightBrightness = sectors[2] + sectors[1]
            if (rightBrightness >= leftBrightness) 1 else -1
        }

        return LightCompassState(
            sectors = sectors,
            strongestSector = maxIdx,
            strongestAngleDeg = strongestAngleDeg,
            glowIntensity = glowIntensity,
            isBacklit = isBacklit,
            rotateDirectionForSideLight = rotateDir
        )
    }
}

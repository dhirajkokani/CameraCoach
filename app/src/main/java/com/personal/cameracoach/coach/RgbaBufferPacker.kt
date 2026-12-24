package com.personal.cameracoach.coach

import java.nio.ByteBuffer

/**
 * Pure Kotlin RGBA_8888 plane packer that handles padded [rowStride] buffers,
 * non-4-byte-aligned row padding, and buffers that omit trailing padding on the last row.
 * Supports optional reusable output/row scratch buffers to eliminate per-frame GC churn.
 */
object RgbaBufferPacker {
    fun pack(
        buffer: ByteBuffer,
        width: Int,
        height: Int,
        pixelStride: Int,
        rowStride: Int,
        reusableOutput: ByteArray? = null,
        reusableRow: ByteArray? = null
    ): ByteArray? {
        if (width <= 0 || height <= 0 || pixelStride < 4 || rowStride < width * pixelStride) {
            return null
        }

        val duplicate = buffer.duplicate()
        duplicate.clear()
        val limit = duplicate.limit()
        val outputRowBytes = width * 4
        val requiredSize = outputRowBytes * height
        val output = if (reusableOutput != null && reusableOutput.size == requiredSize) {
            reusableOutput
        } else {
            ByteArray(requiredSize)
        }

        if (pixelStride == 4 && rowStride == outputRowBytes) {
            if (limit < output.size) return null
            duplicate.get(output, 0, output.size)
            return output
        }

        if (pixelStride == 4) {
            val rowTmp = if (reusableRow != null && reusableRow.size == outputRowBytes) {
                reusableRow
            } else {
                ByteArray(outputRowBytes)
            }
            for (y in 0 until height) {
                val rowStart = y * rowStride
                if (rowStart + outputRowBytes > limit) return null
                duplicate.position(rowStart)
                duplicate.get(rowTmp, 0, outputRowBytes)
                System.arraycopy(rowTmp, 0, output, y * outputRowBytes, outputRowBytes)
            }
            return output
        }

        // General pixelStride fallback (>4 bytes per pixel).
        val minRowSpan = (width - 1) * pixelStride + 4
        var outIndex = 0
        for (y in 0 until height) {
            val rowStart = y * rowStride
            if (rowStart + minRowSpan > limit) return null
            for (x in 0 until width) {
                val srcIndex = rowStart + x * pixelStride
                output[outIndex++] = duplicate.get(srcIndex)
                output[outIndex++] = duplicate.get(srcIndex + 1)
                output[outIndex++] = duplicate.get(srcIndex + 2)
                output[outIndex++] = duplicate.get(srcIndex + 3)
            }
        }
        return output
    }
}

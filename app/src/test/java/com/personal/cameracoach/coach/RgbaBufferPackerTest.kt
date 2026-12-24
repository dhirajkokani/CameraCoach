package com.personal.cameracoach.coach

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.ByteBuffer

class RgbaBufferPackerTest {

    @Test
    fun packsTightlyPackedRgbaBuffer() {
        val width = 2
        val height = 2
        val bytes = ByteArray(16) { it.toByte() }
        val packed = RgbaBufferPacker.pack(
            buffer = ByteBuffer.wrap(bytes),
            width = width,
            height = height,
            pixelStride = 4,
            rowStride = 8
        )
        assertNotNull(packed)
        assertEquals(16, packed!!.size)
        for (i in bytes.indices) {
            assertEquals(bytes[i], packed[i])
        }
    }

    @Test
    fun packsPaddedRowStrideWhenLastRowOmitsTrailingPadding() {
        // 2x2 RGBA (rowBytes = 8), rowStride = 16 (8 bytes padding per row),
        // last row omits the trailing 8 bytes -> total buffer size = 16 + 8 = 24 bytes (NOT 32!).
        val buffer = ByteBuffer.allocate(24)
        // Row 0: pixels + 8 bytes padding
        for (i in 0 until 8) buffer.put((10 + i).toByte())
        for (i in 0 until 8) buffer.put(0x7F.toByte())
        // Row 1: pixels only (no trailing padding!)
        for (i in 0 until 8) buffer.put((20 + i).toByte())
        buffer.flip()

        val packed = RgbaBufferPacker.pack(
            buffer = buffer,
            width = 2,
            height = 2,
            pixelStride = 4,
            rowStride = 16
        )
        assertNotNull(packed)
        assertEquals(16, packed!!.size)
        for (i in 0 until 8) assertEquals((10 + i).toByte(), packed[i])
        for (i in 0 until 8) assertEquals((20 + i).toByte(), packed[8 + i])
    }

    @Test
    fun returnsNullWhenBufferTooSmallForLastRow() {
        val buffer = ByteBuffer.allocate(20)
        val packed = RgbaBufferPacker.pack(
            buffer = buffer,
            width = 2,
            height = 2,
            pixelStride = 4,
            rowStride = 16
        )
        assertNull(packed)
    }
}

package com.personal.cameracoach.director

import android.content.Context
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.TensorBuffer
import org.tensorflow.lite.Interpreter
import java.io.Closeable
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

/**
 * Runs `mlsd_fp16.tflite` strictly on CPU (XNNPACK) via LiteRT 2.5.0:
 * - Inspected input  [0]: `serving_default_args_0`, shape `[1, 4, 512, 512]`, FLOAT32 NCHW,
 *   RGB + constant 1.0 channel scaled as `(x / 127.5f) - 1.0f`.
 * - Inspected output [0]: `serving_default_output_0_output`, shape `[1, 9, 256, 256]`, FLOAT32 TP map.
 *
 * Falls back cleanly to pure-Kotlin Sobel + Hough line detection on luma if the fp16 graph
 * cannot execute on CPU.
 */
class MlsdLineRunner(private val context: Context) : Closeable {

    data class LineResult(
        val segments: List<LineSegment>,
        val isFallbackCv: Boolean
    )

    private enum class Backend { UNINITIALIZED, COMPILED_MODEL, INTERPRETER, FALLBACK_CV }

    private var backend = Backend.UNINITIALIZED
    private var compiledModel: CompiledModel? = null
    private var inputBuffers: List<TensorBuffer> = emptyList()
    private var outputBuffers: List<TensorBuffer> = emptyList()
    private var interpreter: Interpreter? = null
    private var closed = false

    // Preallocated NCHW input buffer (`[1, 4, 512, 512]`), allocated lazily on first X-Ray tick.
    private var inputChw: FloatArray? = null
    private var directInputBuf: ByteBuffer? = null
    private var interpreterOutput: ByteBuffer? = null
    private var interpreterOutputFloats: FloatArray? = null

    private fun ensureInitialized() {
        if (backend != Backend.UNINITIALIZED || closed) return
        // 1. Primary: LiteRT CompiledModel on CPU (2 XNNPACK threads).
        try {
            val options = CompiledModel.Options(Accelerator.CPU).apply {
                cpuOptions = CompiledModel.CpuOptions(numThreads = 2)
            }
            val model = CompiledModel.create(context.assets, MODEL_ASSET, options)
            val ins = model.createInputBuffers()
            val outs = model.createOutputBuffers()
            if (ins.isNotEmpty() && outs.isNotEmpty()) {
                compiledModel = model
                inputBuffers = ins
                outputBuffers = outs
                backend = Backend.COMPILED_MODEL
                return
            } else {
                model.close()
            }
        } catch (_: Throwable) {
            runCatching { compiledModel?.close() }
            compiledModel = null
        }

        // 2. Secondary: LiteRT Interpreter on CPU with XNNPACK.
        try {
            val mapped = mapAsset(MODEL_ASSET)
            val opts = Interpreter.Options().apply {
                setNumThreads(2)
                setUseXNNPACK(true)
            }
            val interp = Interpreter(mapped, opts)
            interp.allocateTensors()
            interpreter = interp
            val outCount = GeometryAnalyzer.TP_CHANNELS * GeometryAnalyzer.TP_SIZE * GeometryAnalyzer.TP_SIZE
            interpreterOutput = ByteBuffer.allocateDirect(outCount * 4).order(ByteOrder.nativeOrder())
            interpreterOutputFloats = FloatArray(outCount)
            backend = Backend.INTERPRETER
            return
        } catch (_: Throwable) {
            runCatching { interpreter?.close() }
            interpreter = null
        }

        backend = Backend.FALLBACK_CV
    }

    fun inferFromPackedRgba(
        packedRgba: ByteArray,
        rawWidth: Int,
        rawHeight: Int,
        rotationDegrees: Int,
        fallbackLuma: FloatArray,
        fallbackW: Int,
        fallbackH: Int
    ): LineResult {
        if (closed) {
            return fallbackResult(fallbackLuma, fallbackW, fallbackH)
        }
        ensureInitialized()
        if (backend == Backend.FALLBACK_CV) {
            return fallbackResult(fallbackLuma, fallbackW, fallbackH)
        }

        return try {
            val chw = inputChw ?: FloatArray(4 * SIZE * SIZE).also {
                inputChw = it
                // Fill the 4th constant channel once: (1.0 / 127.5) - 1.0 per model card.
                val onesScaled = (1f / 127.5f) - 1f
                val plane = SIZE * SIZE
                val ch3Offset = 3 * plane
                for (i in 0 until plane) {
                    it[ch3Offset + i] = onesScaled
                }
            }
            fillRgbChannels(chw, packedRgba, rawWidth, rawHeight, rotationDegrees)

            val tp = when (backend) {
                Backend.COMPILED_MODEL -> {
                    val model = compiledModel ?: return fallbackResult(fallbackLuma, fallbackW, fallbackH)
                    inputBuffers[0].writeFloat(chw)
                    model.run(inputBuffers, outputBuffers)
                    outputBuffers[0].readFloat()
                }
                Backend.INTERPRETER -> {
                    val interp = interpreter ?: return fallbackResult(fallbackLuma, fallbackW, fallbackH)
                    val outBuf = interpreterOutput ?: return fallbackResult(fallbackLuma, fallbackW, fallbackH)
                    val outFloats = interpreterOutputFloats ?: return fallbackResult(fallbackLuma, fallbackW, fallbackH)
                    val inBuf = toDirectBuffer(chw)
                    outBuf.rewind()
                    interp.run(inBuf, outBuf)
                    outBuf.rewind()
                    outBuf.asFloatBuffer().get(outFloats)
                    outFloats
                }
                else -> return fallbackResult(fallbackLuma, fallbackW, fallbackH)
            }
            val segments = GeometryAnalyzer.decodeMlsdTpMap(tp, GeometryAnalyzer.TP_SIZE)
            LineResult(segments, isFallbackCv = false)
        } catch (_: Throwable) {
            releaseNative()
            backend = Backend.FALLBACK_CV
            fallbackResult(fallbackLuma, fallbackW, fallbackH)
        }
    }

    private fun toDirectBuffer(src: FloatArray): ByteBuffer {
        val needed = src.size * 4
        val buf = directInputBuf?.takeIf { it.capacity() == needed }
            ?: ByteBuffer.allocateDirect(needed).order(ByteOrder.nativeOrder()).also { directInputBuf = it }
        buf.rewind()
        buf.asFloatBuffer().put(src)
        buf.rewind()
        return buf
    }

    private fun fillRgbChannels(chw: FloatArray, rgba: ByteArray, rawW: Int, rawH: Int, rotationDegrees: Int) {
        val rot = ((rotationDegrees % 360) + 360) % 360
        val outW = if (rot == 90 || rot == 270) rawH else rawW
        val outH = if (rot == 90 || rot == 270) rawW else rawH
        val plane = SIZE * SIZE

        for (dy in 0 until SIZE) {
            val oy = (((dy + 0.5f) / SIZE) * outH).toInt().coerceIn(0, outH - 1)
            val dstRow = dy * SIZE
            for (dx in 0 until SIZE) {
                val ox = (((dx + 0.5f) / SIZE) * outW).toInt().coerceIn(0, outW - 1)
                val rx: Int
                val ry: Int
                when (rot) {
                    90 -> { rx = oy; ry = rawH - 1 - ox }
                    180 -> { rx = rawW - 1 - ox; ry = rawH - 1 - oy }
                    270 -> { rx = rawW - 1 - oy; ry = ox }
                    else -> { rx = ox; ry = oy }
                }
                val idx = (ry * rawW + rx) * 4
                val p = dstRow + dx
                chw[p] = ((rgba[idx].toInt() and 0xFF) / 127.5f) - 1f
                chw[plane + p] = ((rgba[idx + 1].toInt() and 0xFF) / 127.5f) - 1f
                chw[2 * plane + p] = ((rgba[idx + 2].toInt() and 0xFF) / 127.5f) - 1f
            }
        }
    }

    private fun fallbackResult(luma: FloatArray, w: Int, h: Int): LineResult {
        val segs = GeometryAnalyzer.detectLinesFallback(luma, w, h)
        return LineResult(segs, isFallbackCv = true)
    }

    private fun mapAsset(assetName: String): MappedByteBuffer {
        context.assets.openFd(assetName).use { afd ->
            FileInputStream(afd.fileDescriptor).use { fis ->
                return fis.channel.map(FileChannel.MapMode.READ_ONLY, afd.startOffset, afd.declaredLength)
            }
        }
    }

    private fun releaseNative() {
        inputBuffers.forEach { runCatching { it.close() } }
        outputBuffers.forEach { runCatching { it.close() } }
        inputBuffers = emptyList()
        outputBuffers = emptyList()
        runCatching { compiledModel?.close() }
        compiledModel = null
        runCatching { interpreter?.close() }
        interpreter = null
        inputChw = null
        directInputBuf = null
        interpreterOutput = null
        interpreterOutputFloats = null
    }

    override fun close() {
        if (closed) return
        closed = true
        releaseNative()
    }

    companion object {
        const val MODEL_ASSET = "mlsd_fp16.tflite"
        private const val SIZE = 512
    }
}

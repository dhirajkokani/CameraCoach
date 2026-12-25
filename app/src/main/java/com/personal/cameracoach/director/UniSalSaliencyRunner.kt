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
 * Runs `unisal_fp16.tflite` strictly on CPU (XNNPACK) via LiteRT 2.5.0:
 * - Inspected input  [0]: `serving_default_args_0`, shape `[1, 3, 256, 256]`, FLOAT32 NCHW, ImageNet normalized.
 * - Inspected output [0]: `serving_default_output_0_output`, shape `[1, 1, 256, 256]`, FLOAT32 saliency logits.
 *
 * Samples directly from packed RGBA bytes (zero Bitmap allocations). Falls back gracefully to
 * pure-Kotlin center-surround saliency if the runtime cannot load/execute the fp16 graph on CPU.
 */
class UniSalSaliencyRunner(private val context: Context) : Closeable {

    data class SaliencyMapResult(
        val values: FloatArray,
        val width: Int,
        val height: Int,
        val isFallbackCv: Boolean
    )

    private enum class Backend { UNINITIALIZED, COMPILED_MODEL, INTERPRETER, FALLBACK_CV }

    private var backend = Backend.UNINITIALIZED
    private var compiledModel: CompiledModel? = null
    private var inputBuffers: List<TensorBuffer> = emptyList()
    private var outputBuffers: List<TensorBuffer> = emptyList()
    private var interpreter: Interpreter? = null
    private var closed = false

    // Reusable preallocated buffers (analyzer thread only).
    private val inputChw = FloatArray(3 * SIZE * SIZE)
    private var interpreterOutput: ByteBuffer? = null
    private var interpreterOutputFloats: FloatArray? = null
    private var lumaScratch: FloatArray? = null

    private fun ensureInitialized() {
        if (backend != Backend.UNINITIALIZED || closed) return
        // 1. Primary: LiteRT CompiledModel on CPU (2 XNNPACK threads — gentle on Dimensity 6300 thermals).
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

        // 2. Secondary: LiteRT Interpreter API on CPU with XNNPACK.
        try {
            val mapped = mapAsset(MODEL_ASSET)
            val opts = Interpreter.Options().apply {
                setNumThreads(2)
                setUseXNNPACK(true)
            }
            val interp = Interpreter(mapped, opts)
            interp.allocateTensors()
            interpreter = interp
            interpreterOutput = ByteBuffer.allocateDirect(SIZE * SIZE * 4).order(ByteOrder.nativeOrder())
            interpreterOutputFloats = FloatArray(SIZE * SIZE)
            backend = Backend.INTERPRETER
            return
        } catch (_: Throwable) {
            runCatching { interpreter?.close() }
            interpreter = null
        }

        // 3. Safe pure-Kotlin fallback (never crashes Live Coach).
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
    ): SaliencyMapResult {
        if (closed) {
            return fallbackResult(fallbackLuma, fallbackW, fallbackH)
        }
        ensureInitialized()

        if (backend == Backend.FALLBACK_CV) {
            return fallbackResult(fallbackLuma, fallbackW, fallbackH)
        }

        return try {
            fillInputChw(packedRgba, rawWidth, rawHeight, rotationDegrees)
            when (backend) {
                Backend.COMPILED_MODEL -> {
                    val model = compiledModel ?: return fallbackResult(fallbackLuma, fallbackW, fallbackH)
                    inputBuffers[0].writeFloat(inputChw)
                    model.run(inputBuffers, outputBuffers)
                    val rawOut = outputBuffers[0].readFloat()
                    // Downsample 256×256 -> 64×64 for super fast attention & distraction scoring.
                    val ds = downsampleNormalized(rawOut, SIZE, SIZE, OUT_SIZE, OUT_SIZE)
                    SaliencyMapResult(ds, OUT_SIZE, OUT_SIZE, isFallbackCv = false)
                }
                Backend.INTERPRETER -> {
                    val interp = interpreter ?: return fallbackResult(fallbackLuma, fallbackW, fallbackH)
                    val outBuf = interpreterOutput ?: return fallbackResult(fallbackLuma, fallbackW, fallbackH)
                    val outFloats = interpreterOutputFloats ?: return fallbackResult(fallbackLuma, fallbackW, fallbackH)
                    outBuf.rewind()
                    interp.run(inputChwToByteBuffer(), outBuf)
                    outBuf.rewind()
                    outBuf.asFloatBuffer().get(outFloats)
                    val ds = downsampleNormalized(outFloats, SIZE, SIZE, OUT_SIZE, OUT_SIZE)
                    SaliencyMapResult(ds, OUT_SIZE, OUT_SIZE, isFallbackCv = false)
                }
                else -> fallbackResult(fallbackLuma, fallbackW, fallbackH)
            }
        } catch (_: Throwable) {
            // If runtime execution fails (e.g. XNNPACK delegate op rejection or OOM), downgrade permanently.
            releaseNative()
            backend = Backend.FALLBACK_CV
            fallbackResult(fallbackLuma, fallbackW, fallbackH)
        }
    }

    private var directInputBuf: ByteBuffer? = null

    private fun inputChwToByteBuffer(): ByteBuffer {
        val needed = inputChw.size * 4
        val buf = directInputBuf?.takeIf { it.capacity() == needed }
            ?: ByteBuffer.allocateDirect(needed).order(ByteOrder.nativeOrder()).also { directInputBuf = it }
        buf.rewind()
        buf.asFloatBuffer().put(inputChw)
        buf.rewind()
        return buf
    }

    private fun fillInputChw(rgba: ByteArray, rawW: Int, rawH: Int, rotationDegrees: Int) {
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
                val r = (rgba[idx].toInt() and 0xFF) / 255f
                val g = (rgba[idx + 1].toInt() and 0xFF) / 255f
                val b = (rgba[idx + 2].toInt() and 0xFF) / 255f
                val p = dstRow + dx
                inputChw[p] = (r - MEAN_R) / STD_R
                inputChw[plane + p] = (g - MEAN_G) / STD_G
                inputChw[2 * plane + p] = (b - MEAN_B) / STD_B
            }
        }
    }

    private fun downsampleNormalized(raw: FloatArray, srcW: Int, srcH: Int, dstW: Int, dstH: Int): FloatArray {
        val out = FloatArray(dstW * dstH)
        val stepX = srcW / dstW
        val stepY = srcH / dstH
        val count = (stepX * stepY).toFloat().coerceAtLeast(1f)
        for (dy in 0 until dstH) {
            val sy0 = dy * stepY
            for (dx in 0 until dstW) {
                val sx0 = dx * stepX
                var sum = 0f
                for (yy in sy0 until sy0 + stepY) {
                    val row = yy * srcW
                    for (xx in sx0 until sx0 + stepX) {
                        sum += raw[row + xx]
                    }
                }
                out[dy * dstW + dx] = sum / count
            }
        }
        return AttentionAnalyzer.normalizeSaliencyMap(out, dstW, dstH)
    }

    private fun fallbackResult(luma: FloatArray, w: Int, h: Int): SaliencyMapResult {
        val sal = AttentionAnalyzer.computeFallbackSaliency(luma, w, h)
        return SaliencyMapResult(sal, w, h, isFallbackCv = true)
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
        interpreterOutput = null
        interpreterOutputFloats = null
        directInputBuf = null
    }

    override fun close() {
        if (closed) return
        closed = true
        releaseNative()
    }

    companion object {
        const val MODEL_ASSET = "unisal_fp16.tflite"
        private const val SIZE = 256
        private const val OUT_SIZE = 64
        private const val MEAN_R = 0.485f
        private const val MEAN_G = 0.456f
        private const val MEAN_B = 0.406f
        private const val STD_R = 0.229f
        private const val STD_G = 0.224f
        private const val STD_B = 0.225f
    }
}

package com.personal.cameracoach.director

import android.content.Context
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.TensorBuffer
import com.personal.cameracoach.CrashReporter
import java.io.Closeable

/**
 * Runs `mlsd_fp16.tflite` strictly on CPU (XNNPACK) via LiteRT 2.5.0 `CompiledModel`:
 * - Inspected input  [0]: `serving_default_args_0`, shape `[1, 4, 512, 512]`, FLOAT32 NCHW,
 *   RGB + constant 1.0 channel scaled as `(x / 127.5f) - 1.0f`.
 * - Inspected output [0]: `serving_default_output_0_output`, shape `[1, 9, 256, 256]`, FLOAT32 TP map.
 *
 * Protected by [CrashReporter] native-stage breadcrumbs: if LiteRT rejects the fp16 graph, hits
 * OOM, or dies natively, this runner automatically switches to pure-Kotlin Sobel + Hough lines.
 */
class MlsdLineRunner(private val context: Context) : Closeable {

    data class LineResult(
        val segments: List<LineSegment>,
        val isFallbackCv: Boolean
    )

    private enum class Backend { UNINITIALIZED, COMPILED_MODEL, FALLBACK_CV }

    private var backend = Backend.UNINITIALIZED
    private var compiledModel: CompiledModel? = null
    private var inputBuffers: List<TensorBuffer> = emptyList()
    private var outputBuffers: List<TensorBuffer> = emptyList()
    private var closed = false

    // Preallocated NCHW input buffer (`[1, 4, 512, 512]`), allocated lazily on first X-Ray tick.
    private var inputChw: FloatArray? = null

    private fun ensureInitialized() {
        if (backend != Backend.UNINITIALIZED || closed) return
        if (CrashReporter.isStageDisabled(context, STAGE_INIT) ||
            CrashReporter.isStageDisabled(context, STAGE_RUN)
        ) {
            backend = Backend.FALLBACK_CV
            return
        }

        try {
            CrashReporter.markStage(context, STAGE_INIT)
            val options = CompiledModel.Options(Accelerator.CPU).apply {
                cpuOptions = CompiledModel.CpuOptions(numThreads = 2)
            }
            val model = CompiledModel.create(context.assets, MODEL_ASSET, options)
            val ins = model.createInputBuffers()
            val outs = model.createOutputBuffers()
            CrashReporter.clearActiveStage(context)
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
            CrashReporter.clearActiveStage(context)
            runCatching { compiledModel?.close() }
            compiledModel = null
        }

        // Classic TFLite Interpreter XNNPACK rejects these fp16 graphs; use fast pure-Kotlin Sobel+Hough fallback.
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
        if (backend != Backend.COMPILED_MODEL) {
            return fallbackResult(fallbackLuma, fallbackW, fallbackH)
        }

        return try {
            val model = compiledModel ?: return fallbackResult(fallbackLuma, fallbackW, fallbackH)
            val chw = inputChw ?: FloatArray(4 * SIZE * SIZE).also {
                inputChw = it
                val onesScaled = (1f / 127.5f) - 1f
                val plane = SIZE * SIZE
                val ch3Offset = 3 * plane
                for (i in 0 until plane) {
                    it[ch3Offset + i] = onesScaled
                }
            }
            fillRgbChannels(chw, packedRgba, rawWidth, rawHeight, rotationDegrees)

            CrashReporter.markStage(context, STAGE_RUN)
            inputBuffers[0].writeFloat(chw)
            model.run(inputBuffers, outputBuffers)
            val tp = outputBuffers[0].readFloat()
            CrashReporter.clearActiveStage(context)
            val segments = GeometryAnalyzer.decodeMlsdTpMap(tp, GeometryAnalyzer.TP_SIZE)
            LineResult(segments, isFallbackCv = false)
        } catch (_: Throwable) {
            CrashReporter.clearActiveStage(context)
            releaseNative()
            backend = Backend.FALLBACK_CV
            fallbackResult(fallbackLuma, fallbackW, fallbackH)
        }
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

    private fun releaseNative() {
        inputBuffers.forEach { runCatching { it.close() } }
        outputBuffers.forEach { runCatching { it.close() } }
        inputBuffers = emptyList()
        outputBuffers = emptyList()
        runCatching { compiledModel?.close() }
        compiledModel = null
        inputChw = null
    }

    override fun close() {
        if (closed) return
        closed = true
        releaseNative()
    }

    companion object {
        const val MODEL_ASSET = "mlsd_fp16.tflite"
        private const val STAGE_INIT = "mlsd_compiled_init"
        private const val STAGE_RUN = "mlsd_compiled_run"
        private const val SIZE = 512
    }
}

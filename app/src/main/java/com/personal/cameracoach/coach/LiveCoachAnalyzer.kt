package com.personal.cameracoach.coach

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.personal.cameracoach.sensor.LevelState
import java.io.Closeable
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * CameraX [ImageAnalysis.Analyzer] running at ~6 fps with stale frames dropped via
 * [ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST].
 *
 * Optimized for smooth preview FPS on MediaTek Dimensity 6300:
 * - Reuses RGBA byte buffers across frames (minimal GC churn).
 * - Samples luminance directly from the packed ByteArray (zero getPixel JNI calls).
 * - Skips Bitmap creation altogether in Food/Scenery modes unless a "Coach Me" snapshot is requested.
 * - Uses fast nearest-neighbor rotation when feeding MediaPipe's internal 192–256px models.
 */
class LiveCoachAnalyzer(
    private val context: Context,
    private val levelStateProvider: () -> LevelState,
    private val onFrameAnalyzed: (CoachFrameInput) -> Unit,
    private val onModelError: (String) -> Unit
) : ImageAnalysis.Analyzer, Closeable {

    private val currentMode = AtomicReference(CoachMode.PORTRAIT)
    private val isFrontCamera = AtomicBoolean(false)
    private val isEnabled = AtomicBoolean(true)
    private val isPaused = AtomicBoolean(false)
    private val closed = AtomicBoolean(false)
    private val frameErrorReported = AtomicBoolean(false)

    private var lastAnalyzedAtMs = 0L
    private val modelLock = Any()
    private val snapshotLock = Any()
    private var faceLandmarker: FaceLandmarker? = null
    private var poseLandmarker: PoseLandmarker? = null
    private var faceLoadFailed = false
    private var poseLoadFailed = false

    // Reusable analysis scratch buffers (single-thread analyzer executor only).
    private var reusablePackedBytes: ByteArray? = null
    private var reusableRowBytes: ByteArray? = null

    // Latest raw frame snapshot retained for instant "Coach Me" capture (capped copy on demand).
    private var latestRgbaCopy: ByteArray? = null
    private var latestWidth = 0
    private var latestHeight = 0
    private var latestRotation = 0
    private var latestFront = false

    fun updateConfig(mode: CoachMode, frontCamera: Boolean, enabled: Boolean) {
        currentMode.set(mode)
        isFrontCamera.set(frontCamera)
        isEnabled.set(enabled)
    }

    fun setPausedForIdeas(paused: Boolean) {
        isPaused.set(paused)
    }

    /**
     * Returns an upright, screen-oriented snapshot of the most recent live camera frame,
     * resized so its longest edge is at most [maxDimensionPx].
     */
    fun captureLatestFrame(maxDimensionPx: Int = 512): Bitmap? {
        val bytes: ByteArray
        val width: Int
        val height: Int
        val rotation: Int
        val mirror: Boolean

        synchronized(snapshotLock) {
            val src = latestRgbaCopy ?: return null
            if (latestWidth <= 0 || latestHeight <= 0) return null
            bytes = src.copyOf()
            width = latestWidth
            height = latestHeight
            rotation = latestRotation
            mirror = latestFront
        }

        val rawBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            copyPixelsFromBuffer(ByteBuffer.wrap(bytes))
        }

        val rotW = if (rotation == 90 || rotation == 270) height else width
        val rotH = if (rotation == 90 || rotation == 270) width else height
        val longest = max(rotW, rotH)
        val scale = if (longest > maxDimensionPx) maxDimensionPx.toFloat() / longest.toFloat() else 1f

        val matrix = Matrix().apply {
            if (rotation != 0) postRotate(rotation.toFloat())
            if (mirror) postScale(-1f, 1f)
            if (scale < 1f) postScale(scale, scale)
        }

        val result = if (matrix.isIdentity) {
            rawBitmap
        } else {
            val transformed = Bitmap.createBitmap(
                rawBitmap,
                0,
                0,
                rawBitmap.width,
                rawBitmap.height,
                matrix,
                true
            )
            if (transformed !== rawBitmap) {
                rawBitmap.recycle()
            }
            transformed
        }

        // Guard rounding edge cases so output never exceeds maxDimensionPx.
        val finalMax = max(result.width, result.height)
        if (finalMax > maxDimensionPx) {
            val downScale = maxDimensionPx.toFloat() / finalMax.toFloat()
            val nw = (result.width * downScale).roundToInt().coerceAtLeast(1)
            val nh = (result.height * downScale).roundToInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(result, nw, nh, true)
            if (scaled !== result) result.recycle()
            return scaled
        }
        return result
    }

    override fun analyze(imageProxy: ImageProxy) {
        try {
            if (closed.get() || !isEnabled.get() || isPaused.get()) return

            val now = SystemClock.elapsedRealtime()
            // 165 ms minimum gap targets ~6.0 fps (middle of 5–8 fps range) for higher preview smoothness.
            if (now - lastAnalyzedAtMs < MIN_ANALYSIS_INTERVAL_MS) return
            lastAnalyzedAtMs = now

            val plane = imageProxy.planes.firstOrNull() ?: return
            val width = imageProxy.width
            val height = imageProxy.height
            val rotation = imageProxy.imageInfo.rotationDegrees
            val requiredSize = width * height * 4
            val rowLen = width * 4

            if (reusablePackedBytes?.size != requiredSize) {
                reusablePackedBytes = ByteArray(requiredSize)
            }
            if (reusableRowBytes?.size != rowLen) {
                reusableRowBytes = ByteArray(rowLen)
            }

            val packed = RgbaBufferPacker.pack(
                buffer = plane.buffer,
                width = width,
                height = height,
                pixelStride = plane.pixelStride,
                rowStride = plane.rowStride,
                reusableOutput = reusablePackedBytes,
                reusableRow = reusableRowBytes
            ) ?: return

            val front = isFrontCamera.get()
            synchronized(snapshotLock) {
                if (latestRgbaCopy?.size != packed.size) {
                    latestRgbaCopy = ByteArray(packed.size)
                }
                System.arraycopy(packed, 0, latestRgbaCopy!!, 0, packed.size)
                latestWidth = width
                latestHeight = height
                latestRotation = rotation
                latestFront = front
            }

            val mode = currentMode.get()
            // Fast direct byte-array luma grid (zero Bitmap.getPixel calls, immune to MPImage recycling).
            val lumaGrid = FrameMetricsExtractor.sampleLumaGridFromRgba(
                rgbaBytes = packed,
                rawWidth = width,
                rawHeight = height,
                rotationDegrees = rotation
            )

            var faceMetrics: FaceMetrics? = null
            var poseMetrics: PoseMetrics? = null
            var subjectBox: FrameMetricsExtractor.SubjectBox? = null

            if (mode.usesFaceModel || mode.usesPoseModel) {
                val uprightBitmap = packedRgbaToUprightBitmap(packed, width, height, rotation)
                try {
                    if (mode.usesFaceModel) {
                        faceMetrics = runFaceLandmarker(uprightBitmap)
                        faceMetrics?.let {
                            subjectBox = FrameMetricsExtractor.SubjectBox(
                                minX = it.minRawX,
                                maxX = it.maxRawX,
                                minY = it.minY,
                                maxY = it.maxY
                            )
                        }
                    } else {
                        poseMetrics = runPoseLandmarker(uprightBitmap)
                        poseMetrics?.let {
                            subjectBox = FrameMetricsExtractor.SubjectBox(
                                minX = it.minRawX,
                                maxX = it.maxRawX,
                                minY = it.minY,
                                maxY = it.maxY
                            )
                        }
                    }
                } finally {
                    if (!uprightBitmap.isRecycled) {
                        uprightBitmap.recycle()
                    }
                }
            }

            val lighting = FrameMetricsExtractor.extractLighting(lumaGrid, subjectBox)
            val saliency = if (!mode.usesFaceModel && !mode.usesPoseModel) {
                FrameMetricsExtractor.extractSaliency(lumaGrid)
            } else {
                SaliencyMetrics()
            }

            if (!closed.get() && !isPaused.get()) {
                onFrameAnalyzed(
                    CoachFrameInput(
                        mode = mode,
                        isFrontCamera = front,
                        levelState = levelStateProvider(),
                        lighting = lighting,
                        saliency = saliency,
                        face = faceMetrics,
                        pose = poseMetrics
                    )
                )
            }
        } catch (t: Throwable) {
            if (frameErrorReported.compareAndSet(false, true)) {
                onModelError("Coach frame error: ${t.javaClass.simpleName}: ${t.localizedMessage ?: "unknown"}")
            }
        } finally {
            imageProxy.close()
        }
    }

    private fun runFaceLandmarker(bitmap: Bitmap): FaceMetrics? = synchronized(modelLock) {
        if (faceLoadFailed || closed.get()) return null
        val detector = faceLandmarker ?: try {
            val options = FaceLandmarker.FaceLandmarkerOptions.builder()
                .setBaseOptions(
                    BaseOptions.builder()
                        .setModelAssetPath(FACE_MODEL_ASSET)
                        .setDelegate(Delegate.CPU)
                        .build()
                )
                .setRunningMode(RunningMode.IMAGE)
                .setNumFaces(1)
                .setMinFaceDetectionConfidence(0.5f)
                .setMinFacePresenceConfidence(0.5f)
                .build()
            FaceLandmarker.createFromOptions(context, options).also { faceLandmarker = it }
        } catch (t: Throwable) {
            faceLoadFailed = true
            onModelError("Face coach unavailable: ${t.javaClass.simpleName}: ${t.localizedMessage ?: "model load failed"}")
            return null
        }

        return try {
            val argbBitmap = ensureArgb8888(bitmap)
            val mpImage = BitmapImageBuilder(argbBitmap).build()
            val result = try {
                detector.detect(mpImage)
            } finally {
                mpImage.close()
                if (argbBitmap !== bitmap) {
                    argbBitmap.recycle()
                }
            }
            val landmarks = result.faceLandmarks().firstOrNull() ?: return null
            if (landmarks.size < 264) return null

            var minX = 1f
            var maxX = 0f
            var minY = 1f
            var maxY = 0f
            for (lm in landmarks) {
                val x = lm.x()
                val y = lm.y()
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }

            val faceSpanY = (maxY - minY).coerceAtLeast(0.05f)
            val crownTopY = minY - faceSpanY * 0.14f
            val eyeLineY = (landmarks[33].y() + landmarks[263].y()) * 0.5f

            FaceMetrics(
                minRawX = minX,
                maxRawX = maxX,
                minY = crownTopY,
                maxY = maxY,
                eyeLineY = eyeLineY
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun runPoseLandmarker(bitmap: Bitmap): PoseMetrics? = synchronized(modelLock) {
        if (poseLoadFailed || closed.get()) return null
        val detector = poseLandmarker ?: try {
            val options = PoseLandmarker.PoseLandmarkerOptions.builder()
                .setBaseOptions(
                    BaseOptions.builder()
                        .setModelAssetPath(POSE_MODEL_ASSET)
                        .setDelegate(Delegate.CPU)
                        .build()
                )
                .setRunningMode(RunningMode.IMAGE)
                .setNumPoses(1)
                .setMinPoseDetectionConfidence(0.5f)
                .setMinPosePresenceConfidence(0.5f)
                .build()
            PoseLandmarker.createFromOptions(context, options).also { poseLandmarker = it }
        } catch (t: Throwable) {
            poseLoadFailed = true
            onModelError("Pose coach unavailable: ${t.javaClass.simpleName}: ${t.localizedMessage ?: "model load failed"}")
            return null
        }

        return try {
            val argbBitmap = ensureArgb8888(bitmap)
            val mpImage = BitmapImageBuilder(argbBitmap).build()
            val result = try {
                detector.detect(mpImage)
            } finally {
                mpImage.close()
                if (argbBitmap !== bitmap) {
                    argbBitmap.recycle()
                }
            }
            val landmarks = result.landmarks().firstOrNull() ?: return null
            if (landmarks.size < 33) return null

            var minX = 1f
            var maxX = 0f
            var minY = 1f
            var maxY = 0f
            var anyVisible = false

            val keyBodyIndices = intArrayOf(
                0, 7, 8, 11, 12, 13, 14, 15, 16, 23, 24, 25, 26, 27, 28, 29, 30, 31, 32
            )
            var leftCut = false
            var rightCut = false
            var feetCut = false

            for (idx in keyBodyIndices) {
                val lm = landmarks[idx]
                val vis = lm.visibility().orElse(1f)
                if (vis < 0.35f) continue
                anyVisible = true
                val x = lm.x()
                val y = lm.y()
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y

                if (x < CoachEngine.EDGE_MARGIN_SIDE) leftCut = true
                if (x > 1f - CoachEngine.EDGE_MARGIN_SIDE) rightCut = true
                if (idx >= 27 && y > CoachEngine.EDGE_MARGIN_BOTTOM) feetCut = true
            }
            if (!anyVisible) return null

            val nose = landmarks[0]
            val shoulderMidY = (landmarks[11].y() + landmarks[12].y()) * 0.5f
            val approxHeadHeight = ((shoulderMidY - nose.y()) * 0.75f).coerceIn(0.03f, 0.14f)
            val headTopY = nose.y() - approxHeadHeight

            val ankleLeftVis = landmarks[27].visibility().orElse(0f)
            val ankleRightVis = landmarks[28].visibility().orElse(0f)
            val kneeLeftVis = landmarks[25].visibility().orElse(0f)
            val kneeRightVis = landmarks[26].visibility().orElse(0f)
            val missingFeet = (ankleLeftVis < 0.4f && ankleRightVis < 0.4f) &&
                (kneeLeftVis > 0.45f || kneeRightVis > 0.45f)

            PoseMetrics(
                minRawX = minX,
                maxRawX = maxX,
                minY = headTopY,
                maxY = maxY,
                headY = headTopY,
                hasHeadCutOff = headTopY < CoachEngine.EDGE_MARGIN_TOP,
                hasFeetCutOff = feetCut || missingFeet,
                hasLeftJointCutOff = leftCut,
                hasRightJointCutOff = rightCut
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun ensureArgb8888(bitmap: Bitmap): Bitmap {
        if (bitmap.config == Bitmap.Config.ARGB_8888) return bitmap
        return bitmap.copy(Bitmap.Config.ARGB_8888, false)
    }

    private fun packedRgbaToUprightBitmap(
        packed: ByteArray,
        width: Int,
        height: Int,
        rotation: Int
    ): Bitmap {
        val rawBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            copyPixelsFromBuffer(ByteBuffer.wrap(packed))
        }
        if (rotation == 0) return rawBitmap

        val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
        // filter = false is significantly faster for CPU-bound MediaPipe downscaled input.
        val rotated = Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, false)
        if (rotated !== rawBitmap) {
            rawBitmap.recycle()
        }
        return rotated
    }

    override fun close() {
        if (closed.getAndSet(true)) return
        synchronized(modelLock) {
            try {
                faceLandmarker?.close()
            } catch (_: Throwable) {
            }
            try {
                poseLandmarker?.close()
            } catch (_: Throwable) {
            }
            faceLandmarker = null
            poseLandmarker = null
        }
        synchronized(snapshotLock) {
            latestRgbaCopy = null
        }
    }

    companion object {
        const val MIN_ANALYSIS_INTERVAL_MS = 165L
        private const val FACE_MODEL_ASSET = "face_landmarker.task"
        private const val POSE_MODEL_ASSET = "pose_landmarker_lite.task"
    }
}

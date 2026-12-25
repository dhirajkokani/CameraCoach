package com.personal.cameracoach.coach

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.personal.cameracoach.CrashReporter
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.personal.cameracoach.director.AttentionAnalyzer
import com.personal.cameracoach.director.AttentionState
import com.personal.cameracoach.director.BorderLightCompass
import com.personal.cameracoach.director.DetectedSubject
import com.personal.cameracoach.director.DirectorSnapshot
import com.personal.cameracoach.director.GeometryAnalyzer
import com.personal.cameracoach.director.GeometryStabilizer
import com.personal.cameracoach.director.HudMode
import com.personal.cameracoach.director.LightCompassState
import com.personal.cameracoach.director.MlsdLineRunner
import com.personal.cameracoach.director.NormalizedRect
import com.personal.cameracoach.director.SceneGeometryState
import com.personal.cameracoach.director.SubjectFramingSolver
import com.personal.cameracoach.director.SubjectKind
import com.personal.cameracoach.director.UniSalSaliencyRunner
import com.personal.cameracoach.director.ViewfinderCoordinateMapper
import com.personal.cameracoach.sensor.LevelState
import java.io.Closeable
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * CameraX [ImageAnalysis.Analyzer] running at ~6–7 fps total with stale frames dropped via
 * [ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST].
 *
 * Uses a round-robin scheduler across ticks to keep MediaTek Dimensity 6300 thermals cool and
 * preview silky smooth:
 * - Tick A (0): Subject detection (Face with blendshapes / Pose / EfficientDet-Lite0 on CPU).
 * - Tick B (1): UniSal eye-gaze saliency (or pure-Kotlin fallback) + 8-sector Border Light Compass.
 * - Tick C (2): M-LSD line/portal geometry (or Sobel+Hough fallback) when in X-Ray mode.
 */
class LiveCoachAnalyzer(
    private val context: Context,
    private val levelStateProvider: () -> LevelState,
    private val zoomStateProvider: () -> Triple<Float, Float, Float>,
    private val onFrameAnalyzed: (CoachFrameInput) -> Unit,
    private val onDirectorUpdate: (DirectorSnapshot) -> Unit,
    private val onModelError: (String) -> Unit
) : ImageAnalysis.Analyzer, Closeable {

    private val currentMode = AtomicReference(CoachMode.PORTRAIT)
    private val currentHudMode = AtomicReference(HudMode.X_RAY)
    private val isFrontCamera = AtomicBoolean(false)
    private val isEnabled = AtomicBoolean(true)
    private val isPaused = AtomicBoolean(false)
    private val closed = AtomicBoolean(false)
    private val frameErrorReported = AtomicBoolean(false)
    private val pinnedSubjectId = AtomicReference<String?>(null)

    private var lastAnalyzedAtMs = 0L
    private var tickCounter = 0
    private val modelLock = Any()
    private val snapshotLock = Any()

    private var faceLandmarker: FaceLandmarker? = null
    private var poseLandmarker: PoseLandmarker? = null
    private var objectDetector: ObjectDetector? = null
    private var uniSalRunner: UniSalSaliencyRunner? = null
    private var mlsdRunner: MlsdLineRunner? = null

    private var faceLoadFailed = false
    private var poseLoadFailed = false
    private var objectLoadFailed = false

    // Reusable analysis scratch buffers (single-thread analyzer executor only).
    private var reusablePackedBytes: ByteArray? = null
    private var reusableRowBytes: ByteArray? = null

    // Cached round-robin state so every tick emits a smooth, complete DirectorSnapshot.
    private var lastRawSubjects: List<DetectedSubject> = emptyList()
    private var lastFaceMetrics: FaceMetrics? = null
    private var lastPoseMetrics: PoseMetrics? = null
    private var lastBlinkLeft: Float = 0f
    private var lastBlinkRight: Float = 0f
    private var lastAttention: AttentionState = AttentionState()
    private var lastGeometry: SceneGeometryState = SceneGeometryState()
    private var lastLightCompass: LightCompassState = LightCompassState()
    private val geometryStabilizer = GeometryStabilizer()
    private var lastLockedRawSubject: DetectedSubject? = null
    private var lastLockedSeenMs: Long = 0L
    private var lastTargetSide: Int? = null

    // Latest raw frame snapshot retained for instant "Coach Me" / Shot Hunter capture.
    private var latestRgbaCopy: ByteArray? = null
    private var latestWidth = 0
    private var latestHeight = 0
    private var latestRotation = 0
    private var latestFront = false
    private var latestSaliencyValues: FloatArray? = null
    private var latestSaliencyW = 0
    private var latestSaliencyH = 0

    data class SaliencySnapshot(val values: FloatArray, val width: Int, val height: Int)

    fun latestSaliencySnapshot(): SaliencySnapshot? = synchronized(snapshotLock) {
        val vals = latestSaliencyValues ?: return null
        if (latestSaliencyW <= 0 || latestSaliencyH <= 0) return null
        SaliencySnapshot(vals.copyOf(), latestSaliencyW, latestSaliencyH)
    }

    fun updateConfig(mode: CoachMode, hudMode: HudMode, frontCamera: Boolean, enabled: Boolean) {
        val prevMode = currentMode.getAndSet(mode)
        currentHudMode.set(hudMode)
        val prevFront = isFrontCamera.getAndSet(frontCamera)
        isEnabled.set(enabled)
        if (prevMode != mode || prevFront != frontCamera) {
            pinnedSubjectId.set(null)
            lastRawSubjects = emptyList()
            lastFaceMetrics = null
            lastPoseMetrics = null
            lastBlinkLeft = 0f
            lastBlinkRight = 0f
            lastLockedRawSubject = null
            lastLockedSeenMs = 0L
            lastTargetSide = null
            geometryStabilizer.reset()
        }
    }

    fun setPausedForIdeas(paused: Boolean) {
        isPaused.set(paused)
    }

    /**
     * Hit-tests a screen tap in PreviewView pixel coordinates against the most recent detected
     * subjects. Returns `true` if a subject was locked/pinned by the tap.
     */
    fun onTapAtScreen(viewX: Float, viewY: Float, viewWidth: Float, viewHeight: Float): Boolean {
        val width: Int
        val height: Int
        val rotation: Int
        val front: Boolean
        synchronized(snapshotLock) {
            width = latestWidth
            height = latestHeight
            rotation = latestRotation
            front = latestFront
        }
        if (width <= 0 || height <= 0 || viewWidth <= 0f || viewHeight <= 0f) return false

        val rawPt = ViewfinderCoordinateMapper.mapViewToNormalized(
            viewX = viewX,
            viewY = viewY,
            rawImageWidth = width,
            rawImageHeight = height,
            rotationDegrees = rotation,
            isFrontCamera = front,
            viewWidth = viewWidth,
            viewHeight = viewHeight
        )
        val hit = SubjectFramingSolver.findSubjectAtTap(lastRawSubjects, rawPt.x, rawPt.y)
        return if (hit != null) {
            pinnedSubjectId.set(hit.id)
            true
        } else {
            pinnedSubjectId.set(null)
            false
        }
    }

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
                rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true
            )
            if (transformed !== rawBitmap) rawBitmap.recycle()
            transformed
        }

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
            // ~6.8 fps total; interleaved round-robin across 3 ticks keeps CPU cool.
            if (now - lastAnalyzedAtMs < MIN_ANALYSIS_INTERVAL_MS) return
            lastAnalyzedAtMs = now

            val plane = imageProxy.planes.firstOrNull() ?: return
            val width = imageProxy.width
            val height = imageProxy.height
            val rotation = imageProxy.imageInfo.rotationDegrees
            val requiredSize = width * height * 4
            val rowLen = width * 4

            if (reusablePackedBytes?.size != requiredSize) reusablePackedBytes = ByteArray(requiredSize)
            if (reusableRowBytes?.size != rowLen) reusableRowBytes = ByteArray(rowLen)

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
                if (latestRgbaCopy?.size != packed.size) latestRgbaCopy = ByteArray(packed.size)
                System.arraycopy(packed, 0, latestRgbaCopy!!, 0, packed.size)
                latestWidth = width
                latestHeight = height
                latestRotation = rotation
                latestFront = front
            }

            val mode = currentMode.get()
            val hudMode = currentHudMode.get()
            val levelState = levelStateProvider()
            val (curZoom, minZoom, maxZoom) = zoomStateProvider()

            // Fast byte-array luma grid (32×24, zero Bitmap.getPixel calls).
            val lumaGrid = FrameMetricsExtractor.sampleLumaGridFromRgba(packed, width, height, rotation)

            val tickSlot = tickCounter % 3
            tickCounter++

            // Tick A (0): Subject Detection (Face with blendshapes / Pose / EfficientDet-Lite0)
            if (tickSlot == 0 || lastRawSubjects.isEmpty() && mode != CoachMode.SCENERY) {
                val uprightBitmap = packedRgbaToUprightBitmap(packed, width, height, rotation)
                try {
                    val detected = ArrayList<DetectedSubject>(6)
                    var faceMetrics: FaceMetrics? = null
                    var poseMetrics: PoseMetrics? = null
                    var blinkL = 0f
                    var blinkR = 0f

                    if (mode.usesFaceModel) {
                        val faceOutcome = runFaceLandmarker(uprightBitmap)
                        if (faceOutcome != null) {
                            faceMetrics = faceOutcome.metrics
                            blinkL = faceOutcome.blinkLeft
                            blinkR = faceOutcome.blinkRight
                            detected.add(
                                DetectedSubject(
                                    id = "face_0",
                                    kind = SubjectKind.FACE,
                                    label = "Face",
                                    box = NormalizedRect(
                                        faceOutcome.metrics.minRawX,
                                        faceOutcome.metrics.minY,
                                        faceOutcome.metrics.maxRawX,
                                        faceOutcome.metrics.maxY
                                    ).clamped(),
                                    confidence = 0.95f,
                                    facingDirectionX = faceOutcome.facingDirectionX
                                )
                            )
                        }
                    } else if (mode.usesPoseModel) {
                        val poseOutcome = runPoseLandmarker(uprightBitmap)
                        if (poseOutcome != null) {
                            poseMetrics = poseOutcome.metrics
                            detected.add(
                                DetectedSubject(
                                    id = "person_0",
                                    kind = SubjectKind.PERSON,
                                    label = "Person",
                                    box = NormalizedRect(
                                        poseOutcome.metrics.minRawX,
                                        poseOutcome.metrics.minY,
                                        poseOutcome.metrics.maxRawX,
                                        poseOutcome.metrics.maxY
                                    ).clamped(),
                                    confidence = 0.92f,
                                    facingDirectionX = poseOutcome.facingDirectionX
                                )
                            )
                        }
                    }

                    // Run EfficientDet-Lite0 for universal subjects in Food/Scenery OR when Portrait/Full Body has no face/pose.
                    val needObjectDet = (!mode.usesFaceModel && !mode.usesPoseModel) || detected.isEmpty()
                    if (needObjectDet) {
                        detected.addAll(runObjectDetector(uprightBitmap))
                    }

                    lastFaceMetrics = faceMetrics
                    lastPoseMetrics = poseMetrics
                    lastBlinkLeft = blinkL
                    lastBlinkRight = blinkR
                    lastRawSubjects = detected
                } finally {
                    if (!uprightBitmap.isRecycled) uprightBitmap.recycle()
                }
            }

            val candidateRawSubject = SubjectFramingSolver.selectStickySubject(
                subjects = lastRawSubjects,
                pinnedSubjectId = pinnedSubjectId.get(),
                previousSubject = lastLockedRawSubject
            )
            val activeRawSubject = if (candidateRawSubject != null) {
                lastLockedRawSubject = candidateRawSubject
                lastLockedSeenMs = now
                candidateRawSubject
            } else if (lastLockedRawSubject != null && now - lastLockedSeenMs <= 700L) {
                lastLockedRawSubject
            } else {
                lastLockedRawSubject = null
                lastTargetSide = null
                if (pinnedSubjectId.get() != null) {
                    pinnedSubjectId.set(null)
                }
                null
            }

            val subjectBoxForLighting = activeRawSubject?.let {
                FrameMetricsExtractor.SubjectBox(it.box.left, it.box.right, it.box.top, it.box.bottom)
            }
            val lighting = FrameMetricsExtractor.extractLighting(lumaGrid, subjectBoxForLighting)
            val saliencyMetrics = if (!mode.usesFaceModel && !mode.usesPoseModel) {
                FrameMetricsExtractor.extractSaliency(lumaGrid)
            } else {
                SaliencyMetrics()
            }

            // Tick B (1): Eye-Steal Radar (UniSal CPU or CV fallback) + 8-sector Border Light Compass
            if (tickSlot == 1) {
                val runner = synchronized(modelLock) {
                    uniSalRunner ?: UniSalSaliencyRunner(context).also { uniSalRunner = it }
                }
                val salMap = runner.inferFromPackedRgba(
                    packedRgba = packed,
                    rawWidth = width,
                    rawHeight = height,
                    rotationDegrees = rotation,
                    fallbackLuma = lumaGrid.values,
                    fallbackW = lumaGrid.width,
                    fallbackH = lumaGrid.height
                )
                synchronized(snapshotLock) {
                    latestSaliencyValues = salMap.values.copyOf()
                    latestSaliencyW = salMap.width
                    latestSaliencyH = salMap.height
                }
                lastAttention = AttentionAnalyzer.analyze(
                    saliency = salMap.values,
                    width = salMap.width,
                    height = salMap.height,
                    subjectBoxRaw = activeRawSubject?.box,
                    isFrontCamera = front,
                    currentZoomRatio = curZoom,
                    minZoomRatio = minZoom,
                    maxZoomRatio = maxZoom,
                    isFallbackCv = salMap.isFallbackCv
                )
                lastLightCompass = BorderLightCompass.compute(
                    lumaGrid = lumaGrid.values,
                    width = lumaGrid.width,
                    height = lumaGrid.height,
                    subjectLuminance = lighting.subjectLuminance,
                    backgroundLuminance = lighting.backgroundLuminance,
                    isFrontCamera = front
                )
            }

            // Tick C (2): Portal, Keystone & Vanishing Point Geometry (M-LSD CPU or Sobel+Hough fallback)
            if (tickSlot == 2 && (hudMode == HudMode.X_RAY || mode == CoachMode.SCENERY)) {
                val runner = synchronized(modelLock) {
                    mlsdRunner ?: MlsdLineRunner(context).also { mlsdRunner = it }
                }
                val lineResult = runner.inferFromPackedRgba(
                    packedRgba = packed,
                    rawWidth = width,
                    rawHeight = height,
                    rotationDegrees = rotation,
                    fallbackLuma = lumaGrid.values,
                    fallbackW = lumaGrid.width,
                    fallbackH = lumaGrid.height
                )
                val rawGeometry = GeometryAnalyzer.analyze(
                    rawSegments = lineResult.segments,
                    lumaGrid = lumaGrid.values,
                    gridWidth = lumaGrid.width,
                    gridHeight = lumaGrid.height,
                    hasSubject = activeRawSubject != null,
                    isFrontCamera = front,
                    isFallbackCv = lineResult.isFallbackCv
                )
                lastGeometry = geometryStabilizer.update(rawGeometry, now)
            }

            // Build target ghost box & convergence score with left/right hysteresis.
            val targetGuide = activeRawSubject?.let {
                val guide = SubjectFramingSolver.computeGuide(
                    subject = it,
                    mode = mode,
                    isLevel = levelState.isLevel,
                    isFrontCamera = front,
                    currentZoomRatio = curZoom,
                    minZoomRatio = minZoom,
                    maxZoomRatio = maxZoom,
                    preferredTargetSide = lastTargetSide
                )
                val rawTargetCx = if (front) 1f - guide.targetBox.centerX else guide.targetBox.centerX
                lastTargetSide = when {
                    rawTargetCx < 0.45f -> -1
                    rawTargetCx > 0.55f -> 1
                    else -> 0
                }
                guide
            }

            val screenSubjects = lastRawSubjects.map { s ->
                s.copy(box = ViewfinderCoordinateMapper.toScreenNormalized(s.box, front))
            }

            val convergence = when {
                targetGuide != null -> {
                    val purityBoost = if (lastAttention.distraction == null) 1f else 0.65f
                    (targetGuide.alignmentScore * 0.8f + (if (levelState.isLevel) 0.2f else 0f)) * purityBoost
                }
                lastGeometry.vanishingPoint != null -> if (lastGeometry.vanishingPoint!!.isAligned) 1f else 0.55f
                lastGeometry.keystone != null -> if (lastGeometry.keystone!!.isVerticalLocked) 1f else 0.55f
                lastGeometry.gravityOrb != null -> if (lastGeometry.gravityOrb!!.isAligned) 1f else 0.55f
                else -> 0f
            }.coerceIn(0f, 1f)

            val isFullyLocked = targetGuide?.isLocked == true && lastAttention.distraction == null
            val activeChip = when {
                isFullyLocked -> "LOCKED"
                lastAttention.distraction != null && lastAttention.distraction?.suggestedZoomRatio != null ->
                    "Zoom ${SubjectFramingSolver.formatZoom(lastAttention.distraction!!.suggestedZoomRatio!!)}x"
                targetGuide?.cueLabel != null -> targetGuide.cueLabel
                lastGeometry.portal != null -> "PORTAL"
                lastGeometry.keystone?.isVerticalLocked == true -> "LEVEL WALLS"
                else -> null
            }

            if (!closed.get() && !isPaused.get()) {
                onDirectorUpdate(
                    DirectorSnapshot(
                        timestampMs = now,
                        analysisWidth = width,
                        analysisHeight = height,
                        rotationDegrees = rotation,
                        isFrontCamera = front,
                        subjects = screenSubjects,
                        lockedSubjectId = activeRawSubject?.id,
                        targetGuide = targetGuide,
                        attention = lastAttention,
                        geometry = lastGeometry,
                        lightCompass = lastLightCompass,
                        blinkLeft = lastBlinkLeft,
                        blinkRight = lastBlinkRight,
                        hasFaceDetected = lastFaceMetrics != null,
                        isLevel = levelState.isLevel,
                        motionMagnitude = levelState.motionMagnitude,
                        convergenceScore = convergence,
                        isFullyLocked = isFullyLocked,
                        activeChipLabel = activeChip
                    )
                )
                onFrameAnalyzed(
                    CoachFrameInput(
                        mode = mode,
                        isFrontCamera = front,
                        levelState = levelState,
                        lighting = lighting,
                        saliency = saliencyMetrics,
                        face = lastFaceMetrics,
                        pose = lastPoseMetrics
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

    private data class FaceOutcome(
        val metrics: FaceMetrics,
        val blinkLeft: Float,
        val blinkRight: Float,
        val facingDirectionX: Float
    )

    private data class PoseOutcome(
        val metrics: PoseMetrics,
        val facingDirectionX: Float
    )

    private fun runFaceLandmarker(bitmap: Bitmap): FaceOutcome? = synchronized(modelLock) {
        if (faceLoadFailed || closed.get() ||
            CrashReporter.isStageDisabled(context, "face_init") ||
            CrashReporter.isStageDisabled(context, "face_detect")
        ) return null
        val detector = faceLandmarker ?: try {
            CrashReporter.markStage(context, "face_init")
            val options = FaceLandmarker.FaceLandmarkerOptions.builder()
                .setBaseOptions(
                    BaseOptions.builder()
                        .setModelAssetPath(FACE_MODEL_ASSET)
                        .setDelegate(Delegate.CPU)
                        .build()
                )
                .setRunningMode(RunningMode.IMAGE)
                .setNumFaces(1)
                .setOutputFaceBlendshapes(true)
                .setMinFaceDetectionConfidence(0.5f)
                .setMinFacePresenceConfidence(0.5f)
                .build()
            FaceLandmarker.createFromOptions(context, options).also {
                faceLandmarker = it
                CrashReporter.clearActiveStage(context)
            }
        } catch (t: Throwable) {
            CrashReporter.clearActiveStage(context)
            faceLoadFailed = true
            onModelError("Face coach unavailable: ${t.javaClass.simpleName}: ${t.localizedMessage ?: "model load failed"}")
            return null
        }

        return try {
            CrashReporter.markStage(context, "face_detect")
            val argbBitmap = ensureArgb8888(bitmap)
            val mpImage = BitmapImageBuilder(argbBitmap).build()
            val result = try {
                detector.detect(mpImage)
            } finally {
                mpImage.close()
                if (argbBitmap !== bitmap) argbBitmap.recycle()
                CrashReporter.clearActiveStage(context)
            }
            val landmarks = result.faceLandmarks().firstOrNull() ?: return null
            if (landmarks.size < 264) return null

            var minX = 1f; var maxX = 0f; var minY = 1f; var maxY = 0f
            for (lm in landmarks) {
                val x = lm.x(); val y = lm.y()
                if (x < minX) minX = x; if (x > maxX) maxX = x
                if (y < minY) minY = y; if (y > maxY) maxY = y
            }
            val faceSpanY = (maxY - minY).coerceAtLeast(0.05f)
            val faceSpanX = (maxX - minX).coerceAtLeast(0.05f)
            val crownTopY = minY - faceSpanY * 0.14f
            val eyeMidX = (landmarks[33].x() + landmarks[263].x()) * 0.5f
            val eyeLineY = (landmarks[33].y() + landmarks[263].y()) * 0.5f
            val noseX = landmarks[1].x()
            val facingX = ((noseX - eyeMidX) / (faceSpanX * 0.5f)).coerceIn(-1f, 1f)

            var blinkL = 0f
            var blinkR = 0f
            val blendshapes = result.faceBlendshapes().orElse(emptyList()).firstOrNull()
            if (blendshapes != null) {
                for (cat in blendshapes) {
                    when (cat.categoryName()) {
                        "eyeBlinkLeft" -> blinkL = cat.score()
                        "eyeBlinkRight" -> blinkR = cat.score()
                    }
                }
            }

            FaceOutcome(
                metrics = FaceMetrics(minX, maxX, crownTopY, maxY, eyeLineY),
                blinkLeft = blinkL,
                blinkRight = blinkR,
                facingDirectionX = facingX
            )
        } catch (_: Throwable) {
            CrashReporter.clearActiveStage(context)
            null
        }
    }

    private fun runPoseLandmarker(bitmap: Bitmap): PoseOutcome? = synchronized(modelLock) {
        if (poseLoadFailed || closed.get() ||
            CrashReporter.isStageDisabled(context, "pose_init") ||
            CrashReporter.isStageDisabled(context, "pose_detect")
        ) return null
        val detector = poseLandmarker ?: try {
            CrashReporter.markStage(context, "pose_init")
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
            PoseLandmarker.createFromOptions(context, options).also {
                poseLandmarker = it
                CrashReporter.clearActiveStage(context)
            }
        } catch (t: Throwable) {
            CrashReporter.clearActiveStage(context)
            poseLoadFailed = true
            onModelError("Pose coach unavailable: ${t.javaClass.simpleName}: ${t.localizedMessage ?: "model load failed"}")
            return null
        }

        return try {
            CrashReporter.markStage(context, "pose_detect")
            val argbBitmap = ensureArgb8888(bitmap)
            val mpImage = BitmapImageBuilder(argbBitmap).build()
            val result = try {
                detector.detect(mpImage)
            } finally {
                mpImage.close()
                if (argbBitmap !== bitmap) argbBitmap.recycle()
                CrashReporter.clearActiveStage(context)
            }
            val landmarks = result.landmarks().firstOrNull() ?: return null
            if (landmarks.size < 33) return null

            var minX = 1f; var maxX = 0f; var minY = 1f; var maxY = 0f
            var anyVisible = false
            val keyBodyIndices = intArrayOf(
                0, 7, 8, 11, 12, 13, 14, 15, 16, 23, 24, 25, 26, 27, 28, 29, 30, 31, 32
            )
            var leftCut = false; var rightCut = false; var feetCut = false
            for (idx in keyBodyIndices) {
                val lm = landmarks[idx]
                if (lm.visibility().orElse(1f) < 0.35f) continue
                anyVisible = true
                val x = lm.x(); val y = lm.y()
                if (x < minX) minX = x; if (x > maxX) maxX = x
                if (y < minY) minY = y; if (y > maxY) maxY = y
                if (x < CoachEngine.EDGE_MARGIN_SIDE) leftCut = true
                if (x > 1f - CoachEngine.EDGE_MARGIN_SIDE) rightCut = true
                if (idx >= 27 && y > CoachEngine.EDGE_MARGIN_BOTTOM) feetCut = true
            }
            if (!anyVisible) return null

            val nose = landmarks[0]
            val shoulderMidX = (landmarks[11].x() + landmarks[12].x()) * 0.5f
            val shoulderMidY = (landmarks[11].y() + landmarks[12].y()) * 0.5f
            val approxHeadHeight = ((shoulderMidY - nose.y()) * 0.75f).coerceIn(0.03f, 0.14f)
            val headTopY = nose.y() - approxHeadHeight
            val missingFeet = (landmarks[27].visibility().orElse(0f) < 0.4f &&
                landmarks[28].visibility().orElse(0f) < 0.4f) &&
                (landmarks[25].visibility().orElse(0f) > 0.45f ||
                    landmarks[26].visibility().orElse(0f) > 0.45f)

            val spanX = (maxX - minX).coerceAtLeast(0.08f)
            val facingX = ((nose.x() - shoulderMidX) / (spanX * 0.4f)).coerceIn(-1f, 1f)

            PoseOutcome(
                metrics = PoseMetrics(
                    minRawX = minX,
                    maxRawX = maxX,
                    minY = headTopY,
                    maxY = maxY,
                    headY = headTopY,
                    hasHeadCutOff = headTopY < CoachEngine.EDGE_MARGIN_TOP,
                    hasFeetCutOff = feetCut || missingFeet,
                    hasLeftJointCutOff = leftCut,
                    hasRightJointCutOff = rightCut
                ),
                facingDirectionX = facingX
            )
        } catch (_: Throwable) {
            CrashReporter.clearActiveStage(context)
            null
        }
    }

    private fun runObjectDetector(bitmap: Bitmap): List<DetectedSubject> = synchronized(modelLock) {
        if (objectLoadFailed || closed.get() ||
            CrashReporter.isStageDisabled(context, "obj_init") ||
            CrashReporter.isStageDisabled(context, "obj_detect")
        ) return emptyList()
        val detector = objectDetector ?: try {
            CrashReporter.markStage(context, "obj_init")
            val options = ObjectDetector.ObjectDetectorOptions.builder()
                .setBaseOptions(
                    BaseOptions.builder()
                        .setModelAssetPath(OBJECT_MODEL_ASSET)
                        .setDelegate(Delegate.CPU)
                        .build()
                )
                .setRunningMode(RunningMode.IMAGE)
                .setMaxResults(5)
                .setScoreThreshold(0.42f)
                .build()
            ObjectDetector.createFromOptions(context, options).also {
                objectDetector = it
                CrashReporter.clearActiveStage(context)
            }
        } catch (t: Throwable) {
            CrashReporter.clearActiveStage(context)
            objectLoadFailed = true
            onModelError("Object lock unavailable: ${t.javaClass.simpleName}: ${t.localizedMessage ?: "model load failed"}")
            return emptyList()
        }

        return try {
            CrashReporter.markStage(context, "obj_detect")
            val argbBitmap = ensureArgb8888(bitmap)
            val mpImage = BitmapImageBuilder(argbBitmap).build()
            val result = try {
                detector.detect(mpImage)
            } finally {
                mpImage.close()
                if (argbBitmap !== bitmap) argbBitmap.recycle()
                CrashReporter.clearActiveStage(context)
            }
            val w = bitmap.width.toFloat().coerceAtLeast(1f)
            val h = bitmap.height.toFloat().coerceAtLeast(1f)
            result.detections().mapIndexedNotNull { index, det ->
                val cat = det.categories().firstOrNull() ?: return@mapIndexedNotNull null
                val box = det.boundingBox()
                val rect = NormalizedRect(
                    left = box.left / w,
                    top = box.top / h,
                    right = box.right / w,
                    bottom = box.bottom / h
                ).clamped()
                if (rect.area < 0.015f) return@mapIndexedNotNull null
                val label = cat.categoryName()?.ifBlank { "Subject" } ?: "Subject"
                val kind = if (label.equals("person", ignoreCase = true)) SubjectKind.PERSON else SubjectKind.OBJECT
                DetectedSubject(
                    id = "obj_${label}_$index",
                    kind = kind,
                    label = label.replaceFirstChar { it.uppercase() },
                    box = rect,
                    confidence = cat.score()
                )
            }
        } catch (_: Throwable) {
            CrashReporter.clearActiveStage(context)
            emptyList()
        }
    }

    /**
     * Always returns a **fresh owned** ARGB_8888 Bitmap copy because MediaPipe's `MPImage.close()`
     * may recycle the wrapped Bitmap — passing a shared `uprightBitmap` from Face/Pose detection
     * into ObjectDetector caused the native `obj_detect` crash on v0.4.0/0.4.1.
     */
    private fun ensureArgb8888(bitmap: Bitmap): Bitmap {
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
        val rotated = Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, false)
        if (rotated !== rawBitmap) rawBitmap.recycle()
        return rotated
    }

    override fun close() {
        if (closed.getAndSet(true)) return
        synchronized(modelLock) {
            runCatching { faceLandmarker?.close() }
            runCatching { poseLandmarker?.close() }
            runCatching { objectDetector?.close() }
            runCatching { uniSalRunner?.close() }
            runCatching { mlsdRunner?.close() }
            faceLandmarker = null
            poseLandmarker = null
            objectDetector = null
            uniSalRunner = null
            mlsdRunner = null
        }
        synchronized(snapshotLock) {
            latestRgbaCopy = null
        }
    }

    companion object {
        const val MIN_ANALYSIS_INTERVAL_MS = 145L
        private const val FACE_MODEL_ASSET = "face_landmarker.task"
        private const val POSE_MODEL_ASSET = "pose_landmarker_lite.task"
        private const val OBJECT_MODEL_ASSET = "efficientdet_lite0_int8.tflite"
    }
}

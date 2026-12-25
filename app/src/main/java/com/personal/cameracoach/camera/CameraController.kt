package com.personal.cameracoach.camera

import android.content.Context
import android.net.Uri
import android.util.Size
import android.view.OrientationEventListener
import android.view.Surface
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

data class CameraCapabilities(
    val hasFlashUnit: Boolean,
    val exposureMinIndex: Int,
    val exposureMaxIndex: Int,
    val exposureStepEv: Float,
    val minZoomRatio: Float = 1f,
    val maxZoomRatio: Float = 1f,
    val zoomRatio: Float = 1f
)

/**
 * Manages CameraX lifecycle binding, full-resolution JPEG capture, flash, tap-to-focus,
 * exposure compensation, and physical rotation tracking for EXIF orientation.
 */
class CameraController(private val context: Context) {

    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var previewView: PreviewView? = null
    private var lastBoundLens: Int = CameraSelector.LENS_FACING_BACK
    private var targetRotation: Int = Surface.ROTATION_0

    private val mainExecutor = ContextCompat.getMainExecutor(context)
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private val orientationListener = object : OrientationEventListener(context) {
        override fun onOrientationChanged(orientation: Int) {
            if (orientation == ORIENTATION_UNKNOWN) return
            val rotation = when (orientation) {
                in 45 until 135 -> Surface.ROTATION_270
                in 135 until 225 -> Surface.ROTATION_180
                in 225 until 315 -> Surface.ROTATION_90
                else -> Surface.ROTATION_0
            }
            if (rotation != targetRotation) {
                targetRotation = rotation
                imageCapture?.targetRotation = rotation
                imageAnalysis?.targetRotation = rotation
            }
        }
    }

    fun startOrientationTracking() {
        if (orientationListener.canDetectOrientation()) {
            orientationListener.enable()
        }
    }

    fun stopOrientationTracking() {
        orientationListener.disable()
    }

    fun bind(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        lensFacing: Int,
        flashOption: FlashOption,
        analyzer: ImageAnalysis.Analyzer? = null,
        onCapabilitiesReady: (CameraCapabilities) -> Unit,
        onError: (Throwable) -> Unit
    ) {
        this.previewView = previewView
        this.lastBoundLens = lensFacing

        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                cameraProvider = provider

                val preview = Preview.Builder()
                    .build()
                    .also { it.surfaceProvider = previewView.surfaceProvider }

                // Request highest available capture resolution for full-resolution JPEGs.
                val captureResolutionSelector = ResolutionSelector.Builder()
                    .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                    .build()

                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .setResolutionSelector(captureResolutionSelector)
                    .setTargetRotation(targetRotation)
                    .setFlashMode(flashOption.imageCaptureMode)
                    .build()

                val analysis = analyzer?.let { frameAnalyzer ->
                    val analysisResolutionSelector = ResolutionSelector.Builder()
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                Size(320, 480),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                            )
                        )
                        .build()
                    ImageAnalysis.Builder()
                        .setResolutionSelector(analysisResolutionSelector)
                        .setTargetRotation(targetRotation)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                        .build()
                        .also { it.setAnalyzer(analysisExecutor, frameAnalyzer) }
                }

                val selector = resolveSelector(provider, lensFacing)

                provider.unbindAll()
                val boundCamera = if (analysis != null) {
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        selector,
                        preview,
                        capture,
                        analysis
                    )
                } else {
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        selector,
                        preview,
                        capture
                    )
                }
                camera = boundCamera
                imageCapture = capture
                imageAnalysis = analysis

                val exposureState = boundCamera.cameraInfo.exposureState
                val range = exposureState.exposureCompensationRange
                val step = if (exposureState.isExposureCompensationSupported) {
                    exposureState.exposureCompensationStep.toFloat()
                } else {
                    0f
                }

                // Reset exposure to 0 on fresh bind.
                if (exposureState.isExposureCompensationSupported) {
                    boundCamera.cameraControl.setExposureCompensationIndex(0)
                }

                val zoomState = boundCamera.cameraInfo.zoomState.value
                val minZoom = zoomState?.minZoomRatio ?: 1f
                val maxZoom = zoomState?.maxZoomRatio ?: 1f
                val currentZoom = zoomState?.zoomRatio ?: 1f

                onCapabilitiesReady(
                    CameraCapabilities(
                        hasFlashUnit = boundCamera.cameraInfo.hasFlashUnit(),
                        exposureMinIndex = if (exposureState.isExposureCompensationSupported) range.lower else 0,
                        exposureMaxIndex = if (exposureState.isExposureCompensationSupported) range.upper else 0,
                        exposureStepEv = step,
                        minZoomRatio = minZoom,
                        maxZoomRatio = maxZoom,
                        zoomRatio = currentZoom
                    )
                )
            } catch (t: Throwable) {
                onError(t)
            }
        }, mainExecutor)
    }

    private fun resolveSelector(provider: ProcessCameraProvider, preferredLens: Int): CameraSelector {
        val preferred = CameraSelector.Builder().requireLensFacing(preferredLens).build()
        if (provider.hasCamera(preferred)) return preferred

        val fallbackLens = if (preferredLens == CameraSelector.LENS_FACING_BACK) {
            CameraSelector.LENS_FACING_FRONT
        } else {
            CameraSelector.LENS_FACING_BACK
        }
        val fallback = CameraSelector.Builder().requireLensFacing(fallbackLens).build()
        return if (provider.hasCamera(fallback)) fallback else CameraSelector.DEFAULT_BACK_CAMERA
    }

    fun setFlashOption(flashOption: FlashOption) {
        val capture = imageCapture ?: return
        val hasFlash = camera?.cameraInfo?.hasFlashUnit() == true
        capture.flashMode = if (hasFlash) flashOption.imageCaptureMode else ImageCapture.FLASH_MODE_OFF
    }

    fun setExposureIndex(index: Int) {
        val boundCamera = camera ?: return
        if (!boundCamera.cameraInfo.exposureState.isExposureCompensationSupported) return
        val range = boundCamera.cameraInfo.exposureState.exposureCompensationRange
        val clamped = index.coerceIn(range.lower, range.upper)
        boundCamera.cameraControl.setExposureCompensationIndex(clamped)
    }

    fun setZoomRatio(ratio: Float): Float? {
        val boundCamera = camera ?: return null
        val state = boundCamera.cameraInfo.zoomState.value ?: return null
        val clamped = ratio.coerceIn(state.minZoomRatio, state.maxZoomRatio)
        boundCamera.cameraControl.setZoomRatio(clamped)
        return clamped
    }

    fun currentZoomRange(): Triple<Float, Float, Float> {
        val state = camera?.cameraInfo?.zoomState?.value
        return Triple(
            state?.zoomRatio ?: 1f,
            state?.minZoomRatio ?: 1f,
            state?.maxZoomRatio ?: 1f
        )
    }

    fun focusAt(x: Float, y: Float) {
        val view = previewView ?: return
        val boundCamera = camera ?: return
        val point = view.meteringPointFactory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(
            point,
            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
        )
            .setAutoCancelDuration(3, TimeUnit.SECONDS)
            .build()
        boundCamera.cameraControl.startFocusAndMetering(action)
    }

    fun capturePhoto(
        onSaved: (Uri) -> Unit,
        onError: (ImageCaptureException) -> Unit
    ) {
        val capture = imageCapture ?: return
        val outputOptions = MediaStorePhotoSaver.createOutputOptions(context.contentResolver)

        capture.takePicture(
            outputOptions,
            mainExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    val uri = outputFileResults.savedUri
                    if (uri != null) {
                        onSaved(uri)
                    } else {
                        onError(
                            ImageCaptureException(
                                ImageCapture.ERROR_FILE_IO,
                                "Saved photo URI was null",
                                null
                            )
                        )
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    onError(exception)
                }
            }
        )
    }

    fun unbind() {
        imageAnalysis?.clearAnalyzer()
        cameraProvider?.unbindAll()
        camera = null
        imageCapture = null
        imageAnalysis = null
    }

    fun release() {
        unbind()
        analysisExecutor.shutdown()
    }
}

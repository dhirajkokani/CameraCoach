package com.personal.cameracoach.camera

import android.net.Uri
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import com.personal.cameracoach.coach.CoachMode
import com.personal.cameracoach.coach.CoachTip
import com.personal.cameracoach.director.DirectorSnapshot
import com.personal.cameracoach.director.HudMode

enum class FlashOption(val imageCaptureMode: Int, val label: String) {
    OFF(ImageCapture.FLASH_MODE_OFF, "Off"),
    ON(ImageCapture.FLASH_MODE_ON, "On"),
    AUTO(ImageCapture.FLASH_MODE_AUTO, "Auto");

    fun next(): FlashOption = when (this) {
        OFF -> ON
        ON -> AUTO
        AUTO -> OFF
    }
}

data class FocusIndicatorState(
    val x: Float,
    val y: Float,
    val id: Long
)

data class CameraUiState(
    val lensFacing: Int = CameraSelector.LENS_FACING_BACK,
    val flashOption: FlashOption = FlashOption.OFF,
    val hasFlashUnit: Boolean = false,
    val showGrid: Boolean = true,
    val showLevel: Boolean = true,
    val coachMode: CoachMode = CoachMode.PORTRAIT,
    val coachEnabled: Boolean = true,
    val hudMode: HudMode = HudMode.X_RAY,
    val hapticsEnabled: Boolean = true,
    val peakShutterEnabled: Boolean = true,
    val isWaitingPeakShutter: Boolean = false,
    val activeTip: CoachTip? = null,
    val directorSnapshot: DirectorSnapshot = DirectorSnapshot(),
    val zoomRatio: Float = 1f,
    val minZoomRatio: Float = 1f,
    val maxZoomRatio: Float = 1f,
    val autoShutterEnabled: Boolean = false,
    val autoShutterProgress: Float = 0f,
    val exposureIndex: Int = 0,
    val exposureMinIndex: Int = 0,
    val exposureMaxIndex: Int = 0,
    val exposureStepEv: Float = 0f,
    val isCapturing: Boolean = false,
    val shutterFlashTick: Long = 0L,
    val lastCapturedUri: Uri? = null,
    val focusIndicator: FocusIndicatorState? = null,
    val message: String? = null,
    val isErrorMessage: Boolean = false
) {
    val supportsExposureCompensation: Boolean
        get() = exposureMaxIndex > exposureMinIndex && exposureStepEv > 0f

    val exposureEv: Float
        get() = exposureIndex * exposureStepEv
}

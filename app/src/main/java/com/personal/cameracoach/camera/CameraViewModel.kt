package com.personal.cameracoach.camera

import android.net.Uri
import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.personal.cameracoach.coach.CoachEngine
import com.personal.cameracoach.coach.CoachFrameInput
import com.personal.cameracoach.coach.CoachMode
import com.personal.cameracoach.coach.TipStabilizer
import com.personal.cameracoach.director.DirectorSnapshot
import com.personal.cameracoach.director.HudMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CameraViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private val tipStabilizer = TipStabilizer(
        holdDurationMs = 1000L,
        autoShutterHoldMs = 1200L,
        autoShutterCooldownMs = 3000L
    )

    private var focusIdCounter = 0L

    fun onCapabilitiesReady(capabilities: CameraCapabilities) {
        _uiState.update { current ->
            current.copy(
                hasFlashUnit = capabilities.hasFlashUnit,
                flashOption = if (capabilities.hasFlashUnit) current.flashOption else FlashOption.OFF,
                exposureMinIndex = capabilities.exposureMinIndex,
                exposureMaxIndex = capabilities.exposureMaxIndex,
                exposureStepEv = capabilities.exposureStepEv,
                exposureIndex = 0,
                minZoomRatio = capabilities.minZoomRatio,
                maxZoomRatio = capabilities.maxZoomRatio,
                zoomRatio = capabilities.zoomRatio
            )
        }
    }

    fun onZoomRatioChanged(ratio: Float) {
        _uiState.update { it.copy(zoomRatio = ratio) }
    }

    fun cycleHudMode(): HudMode {
        var next = HudMode.X_RAY
        _uiState.update {
            next = it.hudMode.next()
            it.copy(
                hudMode = next,
                coachEnabled = next != HudMode.OFF
            )
        }
        return next
    }

    fun toggleHaptics(): Boolean {
        var updated = true
        _uiState.update {
            updated = !it.hapticsEnabled
            it.copy(hapticsEnabled = updated)
        }
        return updated
    }

    fun togglePeakShutter(): Boolean {
        var updated = true
        _uiState.update {
            updated = !it.peakShutterEnabled
            it.copy(peakShutterEnabled = updated)
        }
        return updated
    }

    fun setWaitingPeakShutter(waiting: Boolean) {
        _uiState.update { it.copy(isWaitingPeakShutter = waiting) }
    }

    fun onDirectorSnapshot(snapshot: DirectorSnapshot) {
        _uiState.update { it.copy(directorSnapshot = snapshot) }
    }

    fun toggleFlash(): FlashOption {
        var updated = FlashOption.OFF
        _uiState.update { current ->
            if (!current.hasFlashUnit) return@update current
            updated = current.flashOption.next()
            current.copy(flashOption = updated)
        }
        return updated
    }

    fun switchCamera() {
        tipStabilizer.reset()
        _uiState.update { current ->
            val nextLens = if (current.lensFacing == CameraSelector.LENS_FACING_BACK) {
                CameraSelector.LENS_FACING_FRONT
            } else {
                CameraSelector.LENS_FACING_BACK
            }
            current.copy(
                lensFacing = nextLens,
                exposureIndex = 0,
                zoomRatio = 1f,
                focusIndicator = null,
                activeTip = null,
                directorSnapshot = DirectorSnapshot(),
                autoShutterProgress = 0f
            )
        }
    }

    fun selectCoachMode(mode: CoachMode) {
        tipStabilizer.reset()
        _uiState.update {
            it.copy(
                coachMode = mode,
                activeTip = null,
                autoShutterProgress = 0f,
                peakShutterEnabled = mode.usesFaceModel || mode.usesPoseModel
            )
        }
    }

    fun toggleAutoShutter() {
        tipStabilizer.reset()
        _uiState.update {
            it.copy(
                autoShutterEnabled = !it.autoShutterEnabled,
                autoShutterProgress = 0f
            )
        }
    }

    /**
     * Evaluates a single frame from LiveCoachAnalyzer and stabilizes the tip for ~1 s.
     * Returns true when optional auto-shutter should fire right now.
     */
    fun onCoachFrame(input: CoachFrameInput): Boolean {
        val snapshot = _uiState.value
        if (!snapshot.coachEnabled) return false

        val candidate = CoachEngine.evaluate(input)
        val stabilized = tipStabilizer.update(
            candidate = candidate,
            nowMs = SystemClock.elapsedRealtime(),
            autoShutterEnabled = false // Unified AutoCaptureGate handles instant auto-capture across all modes.
        )

        _uiState.update {
            it.copy(
                activeTip = stabilized.tip
            )
        }
        return false
    }

    fun updateAutoShutterProgress(progress: Float) {
        val clamped = progress.coerceIn(0f, 1f)
        _uiState.update { current ->
            if (current.autoShutterProgress == clamped) current
            else current.copy(autoShutterProgress = clamped)
        }
    }

    fun toggleGrid() {
        _uiState.update { it.copy(showGrid = !it.showGrid) }
    }

    fun toggleLevel() {
        _uiState.update { it.copy(showLevel = !it.showLevel) }
    }

    fun setExposureIndex(index: Int) {
        _uiState.update { current ->
            if (!current.supportsExposureCompensation) return@update current
            val clamped = index.coerceIn(current.exposureMinIndex, current.exposureMaxIndex)
            current.copy(exposureIndex = clamped)
        }
    }

    fun resetExposure() {
        _uiState.update { it.copy(exposureIndex = 0) }
    }

    fun onTapToFocus(x: Float, y: Float) {
        val id = ++focusIdCounter
        _uiState.update { it.copy(focusIndicator = FocusIndicatorState(x, y, id)) }
        viewModelScope.launch {
            delay(1400L)
            _uiState.update { current ->
                if (current.focusIndicator?.id == id) {
                    current.copy(focusIndicator = null)
                } else {
                    current
                }
            }
        }
    }

    fun onCaptureStarted() {
        _uiState.update { current ->
            current.copy(
                isCapturing = true,
                autoShutterProgress = 0f,
                shutterFlashTick = current.shutterFlashTick + 1L
            )
        }
    }

    fun onPhotoSaved(uri: Uri, confirmationMessage: String) {
        _uiState.update {
            it.copy(
                isCapturing = false,
                lastCapturedUri = uri,
                message = confirmationMessage,
                isErrorMessage = false
            )
        }
    }

    fun onCaptureError(errorMessage: String) {
        _uiState.update {
            it.copy(
                isCapturing = false,
                message = errorMessage,
                isErrorMessage = true
            )
        }
    }

    fun showError(errorMessage: String) {
        _uiState.update {
            it.copy(
                message = errorMessage,
                isErrorMessage = true
            )
        }
    }

    fun showInfo(infoMessage: String) {
        _uiState.update {
            it.copy(
                message = infoMessage,
                isErrorMessage = false
            )
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null, isErrorMessage = false) }
    }
}

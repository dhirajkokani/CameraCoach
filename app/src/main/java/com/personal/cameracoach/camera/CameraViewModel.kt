package com.personal.cameracoach.camera

import android.net.Uri
import androidx.camera.core.CameraSelector
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CameraViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private var focusIdCounter = 0L

    fun onCapabilitiesReady(capabilities: CameraCapabilities) {
        _uiState.update { current ->
            current.copy(
                hasFlashUnit = capabilities.hasFlashUnit,
                flashOption = if (capabilities.hasFlashUnit) current.flashOption else FlashOption.OFF,
                exposureMinIndex = capabilities.exposureMinIndex,
                exposureMaxIndex = capabilities.exposureMaxIndex,
                exposureStepEv = capabilities.exposureStepEv,
                exposureIndex = 0
            )
        }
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
        _uiState.update { current ->
            val nextLens = if (current.lensFacing == CameraSelector.LENS_FACING_BACK) {
                CameraSelector.LENS_FACING_FRONT
            } else {
                CameraSelector.LENS_FACING_BACK
            }
            current.copy(
                lensFacing = nextLens,
                exposureIndex = 0,
                focusIndicator = null
            )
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

    fun clearMessage() {
        _uiState.update { it.copy(message = null, isErrorMessage = false) }
    }
}

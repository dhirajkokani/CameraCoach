package com.personal.cameracoach.hunter

import android.graphics.Bitmap
import com.personal.cameracoach.director.NormalizedPoint
import com.personal.cameracoach.director.NormalizedRect

enum class HunterMode {
    IDLE,
    HUNT_FROZEN,
    SCOUTING_360,
    PINS_ACTIVE,
    MISSION
}

data class CandidateCrop(
    val id: String,
    /** Normalized screen-oriented crop rect inside the 1x reference frame (0..1). */
    val rect: NormalizedRect,
    /** Equivalent zoom ratio relative to the 1x base frame (e.g. 1.3f..2.4f). */
    val zoomRatio: Float,
    /** Short label such as "Tight Thirds", "Clean Frame", "Portal", "Detail". */
    val styleTag: String,
    /** Combined 0..100 aesthetic score populated by [OfflineAestheticTournament]. */
    val score: Int = 0,
    val label: String = ""
)

data class XFeatKeypoint(
    val x: Float,
    val y: Float,
    val descriptor: FloatArray
)

data class ScoutKeyframe(
    val id: String,
    val bitmap512: Bitmap,
    val azimuthDeg: Float,
    val pitchDeg: Float,
    val keypoints: List<XFeatKeypoint> = emptyList(),
    val saliencyValues: FloatArray = FloatArray(0),
    val saliencyW: Int = 0,
    val saliencyH: Int = 0,
    val geometryBonus: Float = 0f,
    val hasPortal: Boolean = false
)

data class ScoutPin(
    val id: String,
    val label: String,
    val tag: String,
    val score: Int,
    val zoomRatio: Float,
    val cropRect: NormalizedRect,
    val azimuthDeg: Float,
    val pitchDeg: Float,
    val referenceKeypoints: List<XFeatKeypoint> = emptyList(),
    val screenPoint: NormalizedPoint? = null,
    val isVisibleInView: Boolean = false,
    val offscreenDirection: Int = 0 // -1 left, +1 right, 0 in view
)

data class LockOnMission(
    val id: String,
    val title: String,
    val targetZoomRatio: Float,
    val targetCropRect: NormalizedRect,
    val targetAzimuthDeg: Float? = null,
    val targetPitchDeg: Float? = null,
    val isFrom360: Boolean = false,
    val isLocked: Boolean = false
)

data class HunterUiState(
    val mode: HunterMode = HunterMode.IDLE,
    val frozenBitmap: Bitmap? = null,
    val topCrops: List<CandidateCrop> = emptyList(),
    val scoutProgress: Float = 0f,
    val scoutKeyframeCount: Int = 0,
    val pins: List<ScoutPin> = emptyList(),
    val activeMission: LockOnMission? = null,
    val isScoring: Boolean = false,
    val statusText: String? = null,
    val useMyStyle: Boolean = false,
    val usedEmbeddingModel: Boolean = false,
    val canAiRank: Boolean = false,
    val isAutoCaptureLocked: Boolean = false
)

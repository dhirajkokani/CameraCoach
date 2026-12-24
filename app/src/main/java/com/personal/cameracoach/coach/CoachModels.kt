package com.personal.cameracoach.coach

import com.personal.cameracoach.sensor.LevelState

enum class CoachMode(val label: String, val usesFaceModel: Boolean, val usesPoseModel: Boolean) {
    PORTRAIT("Portrait", usesFaceModel = true, usesPoseModel = false),
    FULL_BODY("Full body", usesFaceModel = false, usesPoseModel = true),
    FOOD("Food", usesFaceModel = false, usesPoseModel = false),
    SCENERY("Scenery", usesFaceModel = false, usesPoseModel = false)
}

/**
 * Exact priority order (lowest ordinal = highest priority).
 */
enum class TipCategory {
    LIGHTING,
    TILT,
    CUTOFF,
    DISTANCE,
    PLACEMENT,
    STEADINESS,
    READY
}

enum class TipArrow {
    NONE,
    LEFT,
    RIGHT,
    UP,
    DOWN,
    ROTATE_LEFT,
    ROTATE_RIGHT,
    BACK,
    CLOSER,
    STEADY,
    CHECK
}

data class CoachTip(
    val category: TipCategory,
    val message: String,
    val arrow: TipArrow
) {
    val isReady: Boolean
        get() = category == TipCategory.READY

    companion object {
        val READY = CoachTip(
            category = TipCategory.READY,
            message = "Ready",
            arrow = TipArrow.CHECK
        )
    }
}

data class LightingMetrics(
    val meanLuminance: Float = 0.5f,
    val subjectLuminance: Float = 0.5f,
    val backgroundLuminance: Float = 0.5f,
    val clippedBrightFraction: Float = 0f
)

/**
 * Edge-contrast saliency centroid in upright UNMIRRORED image coordinates (0..1).
 * Used for Food and Scenery grid alignment without running face/pose models.
 */
data class SaliencyMetrics(
    val centroidRawX: Float = 0.5f,
    val centroidY: Float = 0.5f,
    val totalContrast: Float = 0f,
    /** Normalized vertical position of the strongest horizontal edge band (0..1). */
    val strongestHorizonY: Float? = null,
    val horizonStrength: Float = 0f
)

/**
 * Face bounding geometry in upright UNMIRRORED normalized image coordinates (0..1).
 */
data class FaceMetrics(
    val minRawX: Float,
    val maxRawX: Float,
    val minY: Float,
    val maxY: Float,
    val eyeLineY: Float
) {
    val centerRawX: Float get() = (minRawX + maxRawX) * 0.5f
    val height: Float get() = (maxY - minY).coerceAtLeast(0f)
}

/**
 * Full-body pose geometry in upright UNMIRRORED normalized image coordinates (0..1).
 */
data class PoseMetrics(
    val minRawX: Float,
    val maxRawX: Float,
    val minY: Float,
    val maxY: Float,
    val headY: Float,
    val hasHeadCutOff: Boolean,
    val hasFeetCutOff: Boolean,
    val hasLeftJointCutOff: Boolean,
    val hasRightJointCutOff: Boolean
) {
    val centerRawX: Float get() = (minRawX + maxRawX) * 0.5f
    val height: Float get() = (maxY - minY).coerceAtLeast(0f)
}

data class CoachFrameInput(
    val mode: CoachMode,
    val isFrontCamera: Boolean,
    val levelState: LevelState,
    val lighting: LightingMetrics,
    val saliency: SaliencyMetrics = SaliencyMetrics(),
    val face: FaceMetrics? = null,
    val pose: PoseMetrics? = null
)

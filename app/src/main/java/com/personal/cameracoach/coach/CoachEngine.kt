package com.personal.cameracoach.coach

import com.personal.cameracoach.sensor.LevelMode
import kotlin.math.abs

/**
 * Pure Kotlin coaching evaluator that produces ONE prioritized tip at a time:
 * 1. Low light or backlight
 * 2. Tilt
 * 3. Cut-off head / feet / joints
 * 4. Distance
 * 5. Placement
 * 6. Hold steady
 * 7. Green "Ready" state
 *
 * All landmark/saliency X coordinates passed in [CoachFrameInput] are UNMIRRORED upright
 * image coordinates (0..1). [toScreenX] converts them to viewer/preview space so physical
 * "move" / "tilt" directions match what the user sees on both front (mirrored) and back cameras.
 */
object CoachEngine {
    // Priority 1: Lighting thresholds
    const val LOW_LIGHT_MEAN_THRESHOLD = 0.20f
    const val LOW_LIGHT_SUBJECT_THRESHOLD = 0.18f
    const val BACKLIGHT_DIFF_THRESHOLD = 0.24f
    const val BACKLIGHT_BG_THRESHOLD = 0.56f
    const val BACKLIGHT_CLIP_THRESHOLD = 0.18f
    const val BACKLIGHT_SUBJECT_MAX = 0.36f

    // Priority 2: Tilt thresholds
    const val HORIZON_TILT_THRESHOLD_DEG = 2.5f
    const val FLAT_LAY_TILT_THRESHOLD_DEG = 2.5f

    // Priority 3: Cut-off edge margins
    const val EDGE_MARGIN_TOP = 0.04f
    const val EDGE_MARGIN_BOTTOM = 0.96f
    const val EDGE_MARGIN_SIDE = 0.04f

    // Priority 4: Distance thresholds
    const val PORTRAIT_MIN_FACE_HEIGHT = 0.18f
    const val PORTRAIT_MAX_FACE_HEIGHT = 0.52f
    const val FULL_BODY_MIN_HEIGHT = 0.50f
    const val FULL_BODY_MAX_HEIGHT = 0.90f

    // Priority 5: Placement thresholds
    const val PORTRAIT_EYE_TARGET_Y = 0.34f
    const val PORTRAIT_EYE_TOLERANCE_Y = 0.11f
    const val PORTRAIT_CENTER_TOLERANCE_X = 0.14f

    const val FULL_BODY_CENTER_TOLERANCE_X = 0.15f
    const val FULL_BODY_MIN_HEAD_Y = 0.07f
    const val FULL_BODY_MAX_HEAD_Y = 0.25f

    const val FOOD_CENTER_TOLERANCE = 0.18f
    const val FOOD_MIN_CONTRAST = 0.025f

    const val SCENERY_HORIZON_STRENGTH_MIN = 0.08f
    const val SCENERY_HORIZON_TOLERANCE = 0.09f

    // Priority 6: Steadiness threshold (m/s^2 rolling sensor delta)
    const val MOTION_SHAKE_THRESHOLD = 0.42f

    /**
     * Converts unmirrored upright image X (0..1) into preview screen X (0..1).
     * Front camera previews are mirrored horizontally like a bathroom mirror.
     */
    fun toScreenX(rawX: Float, isFrontCamera: Boolean): Float =
        if (isFrontCamera) 1f - rawX else rawX

    fun evaluate(input: CoachFrameInput): CoachTip {
        // 1. Low light or backlight
        checkLighting(input.lighting)?.let { return it }

        // 2. Tilt (horizon or flat-lay)
        checkTilt(input)?.let { return it }

        // 3. Cut-off head / feet / joints (Portrait & Full body only)
        checkCutOff(input)?.let { return it }

        // 4. Distance (Portrait & Full body only)
        checkDistance(input)?.let { return it }

        // 5. Placement (grid alignment)
        checkPlacement(input)?.let { return it }

        // 6. Hold steady
        checkSteadiness(input)?.let { return it }

        return CoachTip.READY
    }

    private fun checkLighting(lighting: LightingMetrics): CoachTip? {
        if (lighting.meanLuminance < LOW_LIGHT_MEAN_THRESHOLD ||
            lighting.subjectLuminance < LOW_LIGHT_SUBJECT_THRESHOLD
        ) {
            return CoachTip(
                category = TipCategory.LIGHTING,
                message = "Low light · move toward light",
                arrow = TipArrow.UP
            )
        }

        val strongBacklight =
            (lighting.backgroundLuminance - lighting.subjectLuminance > BACKLIGHT_DIFF_THRESHOLD &&
                lighting.backgroundLuminance > BACKLIGHT_BG_THRESHOLD) ||
                (lighting.clippedBrightFraction > BACKLIGHT_CLIP_THRESHOLD &&
                    lighting.subjectLuminance < BACKLIGHT_SUBJECT_MAX)

        if (strongBacklight) {
            return CoachTip(
                category = TipCategory.LIGHTING,
                message = "Backlight · move to face light",
                arrow = TipArrow.RIGHT
            )
        }

        return null
    }

    private fun checkTilt(input: CoachFrameInput): CoachTip? {
        val level = input.levelState
        if (!level.hasReading) return null

        return when (level.mode) {
            LevelMode.HORIZON -> {
                if (abs(level.horizonTiltDeg) > HORIZON_TILT_THRESHOLD_DEG) {
                    // Positive horizonTiltDeg = top tilted right/CW -> rotate/tilt left (CCW).
                    if (level.horizonTiltDeg > 0f) {
                        CoachTip(
                            category = TipCategory.TILT,
                            message = "Tilt phone left",
                            arrow = TipArrow.ROTATE_LEFT
                        )
                    } else {
                        CoachTip(
                            category = TipCategory.TILT,
                            message = "Tilt phone right",
                            arrow = TipArrow.ROTATE_RIGHT
                        )
                    }
                } else {
                    null
                }
            }

            LevelMode.FLAT_LAY -> {
                if (level.flatLayTiltDeg > FLAT_LAY_TILT_THRESHOLD_DEG) {
                    // bubbleX > 0: right edge higher (left edge low) -> tilt left edge up.
                    // bubbleY < 0: top edge higher (bottom edge low) -> tilt bottom edge up.
                    if (abs(level.bubbleX) >= abs(level.bubbleY)) {
                        if (level.bubbleX > 0f) {
                            CoachTip(
                                category = TipCategory.TILT,
                                message = "Tilt left side up",
                                arrow = TipArrow.LEFT
                            )
                        } else {
                            CoachTip(
                                category = TipCategory.TILT,
                                message = "Tilt right side up",
                                arrow = TipArrow.RIGHT
                            )
                        }
                    } else {
                        if (level.bubbleY < 0f) {
                            CoachTip(
                                category = TipCategory.TILT,
                                message = "Tilt bottom up",
                                arrow = TipArrow.DOWN
                            )
                        } else {
                            CoachTip(
                                category = TipCategory.TILT,
                                message = "Tilt top up",
                                arrow = TipArrow.UP
                            )
                        }
                    }
                } else {
                    null
                }
            }
        }
    }

    private fun checkCutOff(input: CoachFrameInput): CoachTip? = when (input.mode) {
        CoachMode.PORTRAIT -> {
            val face = input.face ?: return null
            val screenLeft = minOf(
                toScreenX(face.minRawX, input.isFrontCamera),
                toScreenX(face.maxRawX, input.isFrontCamera)
            )
            val screenRight = maxOf(
                toScreenX(face.minRawX, input.isFrontCamera),
                toScreenX(face.maxRawX, input.isFrontCamera)
            )

            when {
                face.minY < EDGE_MARGIN_TOP -> CoachTip(
                    category = TipCategory.CUTOFF,
                    message = "Head cut off · tilt phone up",
                    arrow = TipArrow.UP
                )
                face.maxY > EDGE_MARGIN_BOTTOM -> CoachTip(
                    category = TipCategory.CUTOFF,
                    message = "Chin cut off · tilt phone down",
                    arrow = TipArrow.DOWN
                )
                screenLeft < EDGE_MARGIN_SIDE -> CoachTip(
                    category = TipCategory.CUTOFF,
                    message = "Move phone left",
                    arrow = TipArrow.LEFT
                )
                screenRight > 1f - EDGE_MARGIN_SIDE -> CoachTip(
                    category = TipCategory.CUTOFF,
                    message = "Move phone right",
                    arrow = TipArrow.RIGHT
                )
                else -> null
            }
        }

        CoachMode.FULL_BODY -> {
            val pose = input.pose ?: return null
            // Convert raw left/right edge flags into preview screen left/right directions.
            val screenLeftCut = if (input.isFrontCamera) pose.hasRightJointCutOff else pose.hasLeftJointCutOff
            val screenRightCut = if (input.isFrontCamera) pose.hasLeftJointCutOff else pose.hasRightJointCutOff

            when {
                pose.hasHeadCutOff && pose.hasFeetCutOff -> CoachTip(
                    category = TipCategory.CUTOFF,
                    message = "Move phone back to fit body",
                    arrow = TipArrow.BACK
                )
                pose.hasHeadCutOff -> CoachTip(
                    category = TipCategory.CUTOFF,
                    message = "Head cut off · tilt phone up",
                    arrow = TipArrow.UP
                )
                pose.hasFeetCutOff -> CoachTip(
                    category = TipCategory.CUTOFF,
                    message = "Feet cut off · tilt phone down",
                    arrow = TipArrow.DOWN
                )
                screenLeftCut -> CoachTip(
                    category = TipCategory.CUTOFF,
                    message = "Joint cut off · move phone left",
                    arrow = TipArrow.LEFT
                )
                screenRightCut -> CoachTip(
                    category = TipCategory.CUTOFF,
                    message = "Joint cut off · move phone right",
                    arrow = TipArrow.RIGHT
                )
                else -> null
            }
        }

        CoachMode.FOOD, CoachMode.SCENERY -> null
    }

    private fun checkDistance(input: CoachFrameInput): CoachTip? = when (input.mode) {
        CoachMode.PORTRAIT -> {
            val face = input.face ?: return null
            when {
                face.height > PORTRAIT_MAX_FACE_HEIGHT -> CoachTip(
                    category = TipCategory.DISTANCE,
                    message = "Move phone back",
                    arrow = TipArrow.BACK
                )
                face.height < PORTRAIT_MIN_FACE_HEIGHT -> CoachTip(
                    category = TipCategory.DISTANCE,
                    message = "Move phone closer",
                    arrow = TipArrow.CLOSER
                )
                else -> null
            }
        }

        CoachMode.FULL_BODY -> {
            val pose = input.pose ?: return null
            when {
                pose.height > FULL_BODY_MAX_HEIGHT -> CoachTip(
                    category = TipCategory.DISTANCE,
                    message = "Move phone back",
                    arrow = TipArrow.BACK
                )
                pose.height < FULL_BODY_MIN_HEIGHT -> CoachTip(
                    category = TipCategory.DISTANCE,
                    message = "Move phone closer",
                    arrow = TipArrow.CLOSER
                )
                else -> null
            }
        }

        CoachMode.FOOD, CoachMode.SCENERY -> null
    }

    private fun checkPlacement(input: CoachFrameInput): CoachTip? {
        return when (input.mode) {
        CoachMode.PORTRAIT -> {
            val face = input.face ?: return CoachTip(
                category = TipCategory.PLACEMENT,
                message = "No face in frame · move phone",
                arrow = TipArrow.NONE
            )
            val screenCenterX = toScreenX(face.centerRawX, input.isFrontCamera)
            val offsetX = screenCenterX - 0.5f
            val offsetEyeY = face.eyeLineY - PORTRAIT_EYE_TARGET_Y

            when {
                // Eyes too high in frame -> tilt camera up to drop them toward upper third.
                offsetEyeY < -PORTRAIT_EYE_TOLERANCE_Y -> CoachTip(
                    category = TipCategory.PLACEMENT,
                    message = "Tilt phone up",
                    arrow = TipArrow.UP
                )
                // Eyes too low in frame -> tilt camera down to raise them toward upper third.
                offsetEyeY > PORTRAIT_EYE_TOLERANCE_Y -> CoachTip(
                    category = TipCategory.PLACEMENT,
                    message = "Tilt phone down",
                    arrow = TipArrow.DOWN
                )
                // Subject appears on left side of preview -> move phone left to center.
                offsetX < -PORTRAIT_CENTER_TOLERANCE_X -> CoachTip(
                    category = TipCategory.PLACEMENT,
                    message = "Move phone left",
                    arrow = TipArrow.LEFT
                )
                // Subject appears on right side of preview -> move phone right to center.
                offsetX > PORTRAIT_CENTER_TOLERANCE_X -> CoachTip(
                    category = TipCategory.PLACEMENT,
                    message = "Move phone right",
                    arrow = TipArrow.RIGHT
                )
                else -> null
            }
        }

        CoachMode.FULL_BODY -> {
            val pose = input.pose ?: return CoachTip(
                category = TipCategory.PLACEMENT,
                message = "Step into frame",
                arrow = TipArrow.NONE
            )
            val screenCenterX = toScreenX(pose.centerRawX, input.isFrontCamera)
            val offsetX = screenCenterX - 0.5f

            when {
                offsetX < -FULL_BODY_CENTER_TOLERANCE_X -> CoachTip(
                    category = TipCategory.PLACEMENT,
                    message = "Move phone left",
                    arrow = TipArrow.LEFT
                )
                offsetX > FULL_BODY_CENTER_TOLERANCE_X -> CoachTip(
                    category = TipCategory.PLACEMENT,
                    message = "Move phone right",
                    arrow = TipArrow.RIGHT
                )
                pose.headY > FULL_BODY_MAX_HEAD_Y -> CoachTip(
                    category = TipCategory.PLACEMENT,
                    message = "Tilt phone down",
                    arrow = TipArrow.DOWN
                )
                pose.headY < FULL_BODY_MIN_HEAD_Y -> CoachTip(
                    category = TipCategory.PLACEMENT,
                    message = "Tilt phone up",
                    arrow = TipArrow.UP
                )
                else -> null
            }
        }

        CoachMode.FOOD -> {
            val saliency = input.saliency
            if (saliency.totalContrast < FOOD_MIN_CONTRAST) return null
            val screenX = toScreenX(saliency.centroidRawX, input.isFrontCamera)
            val offsetX = screenX - 0.5f
            val offsetY = saliency.centroidY - 0.5f

            when {
                abs(offsetX) >= abs(offsetY) && offsetX < -FOOD_CENTER_TOLERANCE -> CoachTip(
                    category = TipCategory.PLACEMENT,
                    message = "Move phone left",
                    arrow = TipArrow.LEFT
                )
                abs(offsetX) >= abs(offsetY) && offsetX > FOOD_CENTER_TOLERANCE -> CoachTip(
                    category = TipCategory.PLACEMENT,
                    message = "Move phone right",
                    arrow = TipArrow.RIGHT
                )
                offsetY < -FOOD_CENTER_TOLERANCE -> CoachTip(
                    category = TipCategory.PLACEMENT,
                    message = "Move phone up",
                    arrow = TipArrow.UP
                )
                offsetY > FOOD_CENTER_TOLERANCE -> CoachTip(
                    category = TipCategory.PLACEMENT,
                    message = "Move phone down",
                    arrow = TipArrow.DOWN
                )
                else -> null
            }
        }

        CoachMode.SCENERY -> {
            val saliency = input.saliency
            val horizonY = saliency.strongestHorizonY
            if (horizonY != null && saliency.horizonStrength >= SCENERY_HORIZON_STRENGTH_MIN) {
                val distUpperThird = abs(horizonY - (1f / 3f))
                val distLowerThird = abs(horizonY - (2f / 3f))
                val nearestThird = minOf(distUpperThird, distLowerThird)
                if (nearestThird > SCENERY_HORIZON_TOLERANCE) {
                    // Horizon stuck near middle: nudge gently toward the closer rule-of-thirds line.
                    return if (horizonY < 0.5f) {
                        // Push horizon up toward upper third (1/3) -> tilt phone down.
                        CoachTip(
                            category = TipCategory.PLACEMENT,
                            message = "Tilt phone down for thirds",
                            arrow = TipArrow.DOWN
                        )
                    } else {
                        // Drop horizon down toward lower third (2/3) -> tilt phone up.
                        CoachTip(
                            category = TipCategory.PLACEMENT,
                            message = "Tilt phone up for thirds",
                            arrow = TipArrow.UP
                        )
                    }
                }
            }
            null
        }
        }
    }

    private fun checkSteadiness(input: CoachFrameInput): CoachTip? {
        if (!input.levelState.hasReading) return null
        return if (input.levelState.motionMagnitude > MOTION_SHAKE_THRESHOLD) {
            CoachTip(
                category = TipCategory.STEADINESS,
                message = "Hold phone steady",
                arrow = TipArrow.STEADY
            )
        } else {
            null
        }
    }
}

package com.personal.cameracoach.coach

import com.personal.cameracoach.sensor.LevelMode
import com.personal.cameracoach.sensor.LevelState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoachEngineTest {

    private val goodLight = LightingMetrics(
        meanLuminance = 0.55f,
        subjectLuminance = 0.55f,
        backgroundLuminance = 0.55f,
        clippedBrightFraction = 0.02f
    )

    private val levelHorizon = LevelState(
        mode = LevelMode.HORIZON,
        horizonTiltDeg = 0.2f,
        motionMagnitude = 0.08f,
        hasReading = true
    )

    private val centeredPortraitFace = FaceMetrics(
        minRawX = 0.36f,
        maxRawX = 0.64f,
        minY = 0.22f,
        maxY = 0.54f,
        eyeLineY = 0.34f
    )

    private val centeredPose = PoseMetrics(
        minRawX = 0.32f,
        maxRawX = 0.68f,
        minY = 0.12f,
        maxY = 0.86f,
        headY = 0.12f,
        hasHeadCutOff = false,
        hasFeetCutOff = false,
        hasLeftJointCutOff = false,
        hasRightJointCutOff = false
    )

    @Test
    fun priority1_lightingBeatsTiltCutoffDistancePlacementSteadiness() {
        val input = CoachFrameInput(
            mode = CoachMode.PORTRAIT,
            isFrontCamera = false,
            levelState = levelHorizon.copy(horizonTiltDeg = 12f, motionMagnitude = 1.5f),
            lighting = LightingMetrics(
                meanLuminance = 0.10f,
                subjectLuminance = 0.09f,
                backgroundLuminance = 0.12f
            ),
            face = FaceMetrics(0.01f, 0.90f, -0.1f, 1.1f, 0.10f)
        )
        val tip = CoachEngine.evaluate(input)
        assertEquals(TipCategory.LIGHTING, tip.category)
    }

    @Test
    fun priority1_backlightDetectedWhenBackgroundMuchBrighterThanSubject() {
        val input = CoachFrameInput(
            mode = CoachMode.PORTRAIT,
            isFrontCamera = false,
            levelState = levelHorizon,
            lighting = LightingMetrics(
                meanLuminance = 0.55f,
                subjectLuminance = 0.24f,
                backgroundLuminance = 0.78f,
                clippedBrightFraction = 0.10f
            ),
            face = centeredPortraitFace
        )
        val tip = CoachEngine.evaluate(input)
        assertEquals(TipCategory.LIGHTING, tip.category)
        assertTrue(tip.message.contains("Backlight", ignoreCase = true))
    }

    @Test
    fun priority2_tiltBeatsCutoffAndMatchesDirectionForBothCameras() {
        // Positive horizonTiltDeg = top tilted right/CW -> tilt phone left.
        for (isFront in listOf(false, true)) {
            val tip = CoachEngine.evaluate(
                CoachFrameInput(
                    mode = CoachMode.PORTRAIT,
                    isFrontCamera = isFront,
                    levelState = levelHorizon.copy(horizonTiltDeg = 6.0f),
                    lighting = goodLight,
                    face = FaceMetrics(0.1f, 0.6f, -0.05f, 0.5f, 0.25f)
                )
            )
            assertEquals(TipCategory.TILT, tip.category)
            assertEquals(TipArrow.ROTATE_LEFT, tip.arrow)
            assertTrue(tip.message.contains("Tilt phone left"))
        }

        // Negative horizonTiltDeg = top tilted left/CCW -> tilt phone right.
        for (isFront in listOf(false, true)) {
            val tip = CoachEngine.evaluate(
                CoachFrameInput(
                    mode = CoachMode.PORTRAIT,
                    isFrontCamera = isFront,
                    levelState = levelHorizon.copy(horizonTiltDeg = -6.0f),
                    lighting = goodLight,
                    face = centeredPortraitFace
                )
            )
            assertEquals(TipCategory.TILT, tip.category)
            assertEquals(TipArrow.ROTATE_RIGHT, tip.arrow)
            assertTrue(tip.message.contains("Tilt phone right"))
        }
    }

    @Test
    fun flatLayTilt_givesEdgeLiftInstruction() {
        val tipLeftLow = CoachEngine.evaluate(
            CoachFrameInput(
                mode = CoachMode.FOOD,
                isFrontCamera = false,
                levelState = LevelState(
                    mode = LevelMode.FLAT_LAY,
                    flatLayTiltDeg = 6.0f,
                    bubbleX = 0.4f,
                    bubbleY = 0.05f,
                    hasReading = true
                ),
                lighting = goodLight
            )
        )
        assertEquals(TipCategory.TILT, tipLeftLow.category)
        assertEquals(TipArrow.LEFT, tipLeftLow.arrow)
        assertTrue(tipLeftLow.message.contains("Tilt", ignoreCase = true))

        val tipBottomLow = CoachEngine.evaluate(
            CoachFrameInput(
                mode = CoachMode.FOOD,
                isFrontCamera = false,
                levelState = LevelState(
                    mode = LevelMode.FLAT_LAY,
                    flatLayTiltDeg = 6.0f,
                    bubbleX = 0.05f,
                    bubbleY = -0.4f,
                    hasReading = true
                ),
                lighting = goodLight
            )
        )
        assertEquals(TipCategory.TILT, tipBottomLow.category)
        assertEquals(TipArrow.DOWN, tipBottomLow.arrow)
    }

    @Test
    fun priority3_cutoffDirectionsAreCorrectForBackAndFrontCameras() {
        // Back camera: subject clipped on raw LEFT -> screen LEFT -> Move phone left.
        val backLeft = CoachEngine.evaluate(
            CoachFrameInput(
                mode = CoachMode.FULL_BODY,
                isFrontCamera = false,
                levelState = levelHorizon,
                lighting = goodLight,
                pose = centeredPose.copy(hasLeftJointCutOff = true)
            )
        )
        assertEquals(TipCategory.CUTOFF, backLeft.category)
        assertEquals(TipArrow.LEFT, backLeft.arrow)
        assertTrue(backLeft.message.contains("move phone left", ignoreCase = true))

        // Front camera (mirrored preview): raw LEFT edge corresponds to preview RIGHT -> Move phone right!
        val frontRawLeft = CoachEngine.evaluate(
            CoachFrameInput(
                mode = CoachMode.FULL_BODY,
                isFrontCamera = true,
                levelState = levelHorizon,
                lighting = goodLight,
                pose = centeredPose.copy(hasLeftJointCutOff = true)
            )
        )
        assertEquals(TipCategory.CUTOFF, frontRawLeft.category)
        assertEquals(TipArrow.RIGHT, frontRawLeft.arrow)
        assertTrue(frontRawLeft.message.contains("move phone right", ignoreCase = true))

        // Head cut off -> Tilt phone up.
        val headCut = CoachEngine.evaluate(
            CoachFrameInput(
                mode = CoachMode.FULL_BODY,
                isFrontCamera = false,
                levelState = levelHorizon,
                lighting = goodLight,
                pose = centeredPose.copy(hasHeadCutOff = true)
            )
        )
        assertEquals(TipCategory.CUTOFF, headCut.category)
        assertEquals(TipArrow.UP, headCut.arrow)
        assertTrue(headCut.message.contains("tilt phone up", ignoreCase = true))
    }

    @Test
    fun portraitPlacement_mirrorsCorrectlyForFrontVsBackCamera() {
        // Raw face sits on the LEFT side of unmirrored camera frame (rawX center = 0.20).
        val rawLeftFace = FaceMetrics(
            minRawX = 0.08f,
            maxRawX = 0.32f,
            minY = 0.22f,
            maxY = 0.54f,
            eyeLineY = 0.34f
        )

        // Back camera: appears on LEFT of preview -> Move phone left.
        val backTip = CoachEngine.evaluate(
            CoachFrameInput(
                mode = CoachMode.PORTRAIT,
                isFrontCamera = false,
                levelState = levelHorizon,
                lighting = goodLight,
                face = rawLeftFace
            )
        )
        assertEquals(TipCategory.PLACEMENT, backTip.category)
        assertEquals(TipArrow.LEFT, backTip.arrow)
        assertTrue(backTip.message.contains("Move phone left"))

        // Front camera (mirrored): rawX=0.20 appears at screenX=0.80 (RIGHT side of preview) -> Move phone right!
        val frontTip = CoachEngine.evaluate(
            CoachFrameInput(
                mode = CoachMode.PORTRAIT,
                isFrontCamera = true,
                levelState = levelHorizon,
                lighting = goodLight,
                face = rawLeftFace
            )
        )
        assertEquals(TipCategory.PLACEMENT, frontTip.category)
        assertEquals(TipArrow.RIGHT, frontTip.arrow)
        assertTrue(frontTip.message.contains("Move phone right"))
    }

    @Test
    fun portraitDistance_suggestsMoveBackOrCloser() {
        val tooClose = CoachEngine.evaluate(
            CoachFrameInput(
                mode = CoachMode.PORTRAIT,
                isFrontCamera = true,
                levelState = levelHorizon,
                lighting = goodLight,
                face = FaceMetrics(0.25f, 0.75f, 0.14f, 0.78f, 0.34f)
            )
        )
        assertEquals(TipCategory.DISTANCE, tooClose.category)
        assertEquals(TipArrow.BACK, tooClose.arrow)
        assertTrue(tooClose.message.contains("Move phone back"))

        val tooFar = CoachEngine.evaluate(
            CoachFrameInput(
                mode = CoachMode.PORTRAIT,
                isFrontCamera = false,
                levelState = levelHorizon,
                lighting = goodLight,
                face = FaceMetrics(0.45f, 0.55f, 0.28f, 0.40f, 0.34f)
            )
        )
        assertEquals(TipCategory.DISTANCE, tooFar.category)
        assertEquals(TipArrow.CLOSER, tooFar.arrow)
        assertTrue(tooFar.message.contains("Move phone closer"))
    }

    @Test
    fun portraitAndFullBody_verticalPlacementUsesTilt() {
        // Eyes too high (0.16 vs 0.34 target) -> Tilt phone up.
        val eyesHigh = CoachEngine.evaluate(
            CoachFrameInput(
                mode = CoachMode.PORTRAIT,
                isFrontCamera = false,
                levelState = levelHorizon,
                lighting = goodLight,
                face = centeredPortraitFace.copy(eyeLineY = 0.16f)
            )
        )
        assertEquals(TipCategory.PLACEMENT, eyesHigh.category)
        assertEquals(TipArrow.UP, eyesHigh.arrow)
        assertTrue(eyesHigh.message.contains("Tilt phone up"))
    }

    @Test
    fun priority6_holdSteadyFiresOnlyWhenOtherChecksPass() {
        val tip = CoachEngine.evaluate(
            CoachFrameInput(
                mode = CoachMode.PORTRAIT,
                isFrontCamera = false,
                levelState = levelHorizon.copy(motionMagnitude = 0.9f),
                lighting = goodLight,
                face = centeredPortraitFace
            )
        )
        assertEquals(TipCategory.STEADINESS, tip.category)
        assertEquals(TipArrow.STEADY, tip.arrow)
        assertTrue(tip.message.contains("Hold phone steady"))
    }

    @Test
    fun foodAndScenery_ignoreMissingFaceAndPoseAndReturnReadyWhenBalanced() {
        val foodReady = CoachEngine.evaluate(
            CoachFrameInput(
                mode = CoachMode.FOOD,
                isFrontCamera = false,
                levelState = levelHorizon,
                lighting = goodLight,
                saliency = SaliencyMetrics(centroidRawX = 0.50f, centroidY = 0.48f, totalContrast = 0.12f),
                face = null,
                pose = null
            )
        )
        assertEquals(CoachTip.READY, foodReady)

        val sceneryReady = CoachEngine.evaluate(
            CoachFrameInput(
                mode = CoachMode.SCENERY,
                isFrontCamera = false,
                levelState = levelHorizon,
                lighting = goodLight,
                saliency = SaliencyMetrics(strongestHorizonY = 0.34f, horizonStrength = 0.15f),
                face = null,
                pose = null
            )
        )
        assertEquals(CoachTip.READY, sceneryReady)
    }

    @Test
    fun foodPlacement_mirrorsForFrontCamera() {
        // Plate on raw left (0.20) -> front camera preview right -> Move phone right.
        val tipFront = CoachEngine.evaluate(
            CoachFrameInput(
                mode = CoachMode.FOOD,
                isFrontCamera = true,
                levelState = levelHorizon,
                lighting = goodLight,
                saliency = SaliencyMetrics(centroidRawX = 0.20f, centroidY = 0.50f, totalContrast = 0.15f)
            )
        )
        assertEquals(TipCategory.PLACEMENT, tipFront.category)
        assertEquals(TipArrow.RIGHT, tipFront.arrow)
        assertTrue(tipFront.message.contains("Move phone right"))
    }

    @Test
    fun sceneryHorizonCentered_nudgesTiltForRuleOfThirds() {
        val tip = CoachEngine.evaluate(
            CoachFrameInput(
                mode = CoachMode.SCENERY,
                isFrontCamera = false,
                levelState = levelHorizon,
                lighting = goodLight,
                saliency = SaliencyMetrics(strongestHorizonY = 0.49f, horizonStrength = 0.18f)
            )
        )
        assertEquals(TipCategory.PLACEMENT, tip.category)
        assertEquals(TipArrow.DOWN, tip.arrow)
        assertTrue(tip.message.contains("Tilt phone down"))
    }
}

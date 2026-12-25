package com.personal.cameracoach.director

import com.personal.cameracoach.coach.CoachMode
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Picks the locked subject (auto or user-tapped), computes the ideal dashed Rule-of-Thirds /
 * Golden Ratio target ghost box with nose-room lead space, calculates safe clamped zoom ratios,
 * and evaluates emerald `LOCKED` convergence.
 */
object SubjectFramingSolver {

    private const val GOLDEN_LEFT = 0.382f
    private const val GOLDEN_RIGHT = 0.618f
    private const val THIRD_LEFT = 0.333f
    private const val THIRD_RIGHT = 0.667f
    private const val THIRD_TOP = 0.333f

    /**
     * Picks the user-tapped subject if still visible, otherwise prioritizes Face > Person > Object
     * weighted by confidence, area, and proximity to frame center.
     */
    fun selectActiveSubject(
        subjects: List<DetectedSubject>,
        pinnedSubjectId: String?
    ): DetectedSubject? {
        if (subjects.isEmpty()) return null
        if (pinnedSubjectId != null) {
            subjects.firstOrNull { it.id == pinnedSubjectId }?.let { return it }
        }
        return subjects.maxByOrNull { s ->
            val kindWeight = when (s.kind) {
                SubjectKind.FACE -> 1.45f
                SubjectKind.PERSON -> 1.25f
                SubjectKind.OBJECT -> 1.0f
            }
            val distFromCenter = hypot(s.box.centerX - 0.5f, s.box.centerY - 0.5f)
            val centrality = (1f - distFromCenter).coerceIn(0.25f, 1f)
            val sizeBoost = s.box.area.coerceIn(0.02f, 0.55f)
            kindWeight * s.confidence * (0.6f + centrality * 0.4f) * (0.7f + sizeBoost)
        }
    }

    /**
     * Hit-tests a normalized unmirrored tap coordinate against detected subjects.
     */
    fun findSubjectAtTap(
        subjects: List<DetectedSubject>,
        rawNormX: Float,
        rawNormY: Float
    ): DetectedSubject? {
        return subjects
            .filter { it.box.contains(rawNormX, rawNormY, padding = 0.04f) }
            .minByOrNull { hypot(it.box.centerX - rawNormX, it.box.centerY - rawNormY) }
    }

    fun computeGuide(
        subject: DetectedSubject,
        mode: CoachMode,
        isLevel: Boolean,
        isFrontCamera: Boolean,
        currentZoomRatio: Float,
        minZoomRatio: Float,
        maxZoomRatio: Float
    ): SubjectTargetGuide {
        val box = subject.box.clamped()
        val (idealHeight, idealCenterY) = when {
            subject.kind == SubjectKind.FACE || mode == CoachMode.PORTRAIT -> 0.36f to 0.39f
            subject.kind == SubjectKind.PERSON || mode == CoachMode.FULL_BODY -> 0.72f to 0.51f
            mode == CoachMode.FOOD -> 0.46f to 0.52f
            else -> 0.40f to 0.52f
        }

        // Aspect ratio preserved (clamped to keep target box well inside the frame).
        val aspect = if (box.height > 1e-4f) (box.width / box.height).coerceIn(0.45f, 1.8f) else 0.75f
        val targetH = idealHeight.coerceIn(0.20f, 0.80f)
        val targetW = (targetH * aspect).coerceIn(0.16f, 0.76f)

        // Lead/nose-room offset: if a face/person looks toward right (+X in raw space), place them
        // on the LEFT third/golden line so extra breathing room sits ahead of their gaze.
        val targetCenterX = when {
            subject.facingDirectionX > 0.12f -> THIRD_LEFT.coerceAtLeast(targetW * 0.5f + 0.06f)
            subject.facingDirectionX < -0.12f -> THIRD_RIGHT.coerceAtMost(1f - targetW * 0.5f - 0.06f)
            mode == CoachMode.PORTRAIT -> if (box.centerX < 0.5f) GOLDEN_LEFT else GOLDEN_RIGHT
            else -> if (abs(box.centerX - 0.5f) < 0.08f) 0.5f else if (box.centerX < 0.5f) THIRD_LEFT else THIRD_RIGHT
        }

        val halfW = targetW * 0.5f
        val halfH = targetH * 0.5f
        val clampedCx = targetCenterX.coerceIn(halfW + 0.04f, 1f - halfW - 0.04f)
        val clampedCy = idealCenterY.coerceIn(halfH + 0.06f, 1f - halfH - 0.06f)

        val targetBox = NormalizedRect(
            left = clampedCx - halfW,
            top = clampedCy - halfH,
            right = clampedCx + halfW,
            bottom = clampedCy + halfH
        ).clamped()

        // Scale ratio vs ideal height
        val scaleRatio = if (box.height > 1e-4f) targetH / box.height else 1f
        val safeMin = minZoomRatio.coerceAtLeast(0.5f)
        val safeMax = maxZoomRatio.coerceAtLeast(safeMin)
        val safeCurrent = currentZoomRatio.coerceIn(safeMin, safeMax)

        val zoomAction: ZoomAction
        val suggestedZoom: Float?
        val cueLabel: String?

        when {
            scaleRatio > 1.24f && safeCurrent < safeMax - 0.05f -> {
                val targetZoom = (safeCurrent * scaleRatio.coerceAtMost(2.8f))
                    .coerceIn(safeMin, safeMax)
                zoomAction = ZoomAction.ZOOM_IN
                suggestedZoom = roundTenth(targetZoom)
                cueLabel = if (targetZoom - safeCurrent >= 0.15f) {
                    "Zoom ${formatZoom(suggestedZoom)}x"
                } else {
                    "Step closer"
                }
            }
            scaleRatio < 0.78f -> {
                val targetZoom = (safeCurrent * scaleRatio.coerceAtLeast(0.5f))
                    .coerceIn(safeMin, safeMax)
                zoomAction = ZoomAction.ZOOM_OUT
                suggestedZoom = if (safeCurrent - targetZoom >= 0.15f) roundTenth(targetZoom) else null
                cueLabel = if (suggestedZoom != null) "Zoom ${formatZoom(suggestedZoom)}x" else "Step back"
            }
            else -> {
                zoomAction = ZoomAction.NONE
                suggestedZoom = null
                cueLabel = null
            }
        }

        // Alignment score combines center proximity, scale match, and horizon levelness.
        val centerDist = hypot(box.centerX - targetBox.centerX, box.centerY - targetBox.centerY)
        val centerScore = (1f - (centerDist / 0.28f)).coerceIn(0f, 1f)
        val heightErr = abs(box.height - targetBox.height) / targetBox.height.coerceAtLeast(0.1f)
        val scaleScore = (1f - (heightErr / 0.45f)).coerceIn(0f, 1f)
        val levelScore = if (isLevel) 1f else 0.65f
        val alignment = (0.50f * centerScore + 0.35f * scaleScore + 0.15f * levelScore).coerceIn(0f, 1f)

        val locked = centerDist < 0.105f && heightErr < 0.28f && isLevel && zoomAction == ZoomAction.NONE
        val screenSubject = subject.copy(
            box = ViewfinderCoordinateMapper.toScreenNormalized(box, isFrontCamera),
            facingDirectionX = if (isFrontCamera) -subject.facingDirectionX else subject.facingDirectionX
        )
        val screenTarget = ViewfinderCoordinateMapper.toScreenNormalized(targetBox, isFrontCamera)

        return SubjectTargetGuide(
            subject = screenSubject,
            targetBox = screenTarget,
            isLocked = locked,
            alignmentScore = alignment,
            zoomAction = zoomAction,
            suggestedZoomRatio = suggestedZoom,
            cueLabel = if (locked) "LOCKED" else cueLabel
        )
    }

    private fun roundTenth(value: Float): Float = (kotlin.math.round(value * 10f) / 10f)

    fun formatZoom(value: Float): String = String.format(java.util.Locale.US, "%.1f", value)
}

package com.personal.cameracoach.director

/**
 * Three-state HUD verbosity toggle for the minimalist optical viewfinder.
 */
enum class HudMode(val label: String) {
    X_RAY("X-Ray"),
    MINIMAL("Minimal"),
    OFF("Off");

    fun next(): HudMode = when (this) {
        X_RAY -> MINIMAL
        MINIMAL -> OFF
        OFF -> X_RAY
    }
}

enum class SubjectKind(val label: String) {
    FACE("Face"),
    PERSON("Person"),
    OBJECT("Object")
}

/**
 * Normalized rectangle in upright, UNMIRRORED image coordinates (0..1) unless explicitly
 * labeled as screen coordinates.
 */
data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
    val area: Float get() = width * height

    fun clamped(): NormalizedRect {
        val l = left.coerceIn(0f, 1f)
        val t = top.coerceIn(0f, 1f)
        val r = right.coerceIn(l, 1f)
        val b = bottom.coerceIn(t, 1f)
        return NormalizedRect(l, t, r, b)
    }

    fun contains(x: Float, y: Float, padding: Float = 0f): Boolean =
        x in (left - padding)..(right + padding) && y in (top - padding)..(bottom + padding)

    fun intersectionArea(other: NormalizedRect): Float {
        val il = maxOf(left, other.left)
        val it = maxOf(top, other.top)
        val ir = minOf(right, other.right)
        val ib = minOf(bottom, other.bottom)
        if (ir <= il || ib <= it) return 0f
        return (ir - il) * (ib - it)
    }

    fun iou(other: NormalizedRect): Float {
        val inter = intersectionArea(other)
        if (inter <= 0f) return 0f
        val union = area + other.area - inter
        return if (union > 1e-6f) inter / union else 0f
    }
}

data class NormalizedPoint(
    val x: Float,
    val y: Float
)

data class LineSegment(
    val x0: Float,
    val y0: Float,
    val x1: Float,
    val y1: Float,
    val score: Float = 1f
) {
    val length: Float
        get() = kotlin.math.hypot(x1 - x0, y1 - y0)

    val dx: Float get() = x1 - x0
    val dy: Float get() = y1 - y0
}

/**
 * Detected subject in upright UNMIRRORED normalized image coordinates (0..1).
 * [facingDirectionX] is negative when looking toward raw-left, positive toward raw-right, 0 unknown.
 */
data class DetectedSubject(
    val id: String,
    val kind: SubjectKind,
    val label: String,
    val box: NormalizedRect,
    val confidence: Float,
    val facingDirectionX: Float = 0f
)

enum class ZoomAction {
    NONE,
    ZOOM_IN,
    ZOOM_OUT
}

data class SubjectTargetGuide(
    val subject: DetectedSubject,
    val targetBox: NormalizedRect,
    val isLocked: Boolean,
    val alignmentScore: Float,
    val zoomAction: ZoomAction,
    val suggestedZoomRatio: Float?,
    val cueLabel: String?
)

data class DistractionAlert(
    val center: NormalizedPoint,
    val share: Float,
    val cropOutFrame: NormalizedRect,
    val suggestedZoomRatio: Float?
)

data class AttentionState(
    /** Fraction of total saliency landing inside the locked subject box (0..1). */
    val subjectShare: Float = 1f,
    /** Horizontal visual-weight balance: -1 = heavy left, +1 = heavy right (screen space). */
    val seesawBalance: Float = 0f,
    /** Non-null when an off-subject region steals >20% of predicted eye-gaze attention. */
    val distraction: DistractionAlert? = null,
    val isFallbackCv: Boolean = false
)

data class PortalBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val confidence: Float
)

data class KeystoneState(
    val leanDegrees: Float,
    val isVerticalLocked: Boolean,
    val leftRail: LineSegment,
    val rightRail: LineSegment
)

data class VanishingPointState(
    val point: NormalizedPoint,
    val targetRing: NormalizedPoint,
    val isAligned: Boolean,
    val rays: List<LineSegment>
)

data class GravityOrbState(
    val orb: NormalizedPoint,
    val targetRing: NormalizedPoint,
    val isAligned: Boolean
)

data class SceneGeometryState(
    val portal: PortalBounds? = null,
    val keystone: KeystoneState? = null,
    val vanishingPoint: VanishingPointState? = null,
    val gravityOrb: GravityOrbState? = null,
    val structuralLines: List<LineSegment> = emptyList(),
    val isFallbackCv: Boolean = false
)

data class LightCompassState(
    /** 8 normalized luminance values ordered clockwise starting at Top (0=T,1=TR,2=R,3=BR,4=B,5=BL,6=L,7=TL). */
    val sectors: FloatArray = FloatArray(8),
    /** Index 0..7 of strongest perimeter light sector. */
    val strongestSector: Int = 0,
    /** Angle in degrees clockwise from top (0=T, 90=R, 180=B, 270=L). */
    val strongestAngleDeg: Float = 0f,
    /** Normalized glow intensity 0..1. */
    val glowIntensity: Float = 0f,
    /** True when harsh light sits behind the locked subject. */
    val isBacklit: Boolean = false,
    /** Suggested yaw direction to reach ~45° side-light: -1 = rotate left, +1 = rotate right, 0 = none. */
    val rotateDirectionForSideLight: Int = 0
)

/**
 * Latest combined state pushed from the round-robin analyzer to the 60 FPS Optical HUD.
 * All normalized coordinates are in **screen-oriented** space (already mirrored when front camera
 * is active) so the Canvas only applies [ViewfinderCoordinateMapper.mapScreenNormalizedToView].
 */
data class DirectorSnapshot(
    val timestampMs: Long = 0L,
    val analysisWidth: Int = 0,
    val analysisHeight: Int = 0,
    val rotationDegrees: Int = 0,
    val isFrontCamera: Boolean = false,
    val subjects: List<DetectedSubject> = emptyList(),
    val lockedSubjectId: String? = null,
    val targetGuide: SubjectTargetGuide? = null,
    val attention: AttentionState = AttentionState(),
    val geometry: SceneGeometryState = SceneGeometryState(),
    val lightCompass: LightCompassState = LightCompassState(),
    val blinkLeft: Float = 0f,
    val blinkRight: Float = 0f,
    val hasFaceDetected: Boolean = false,
    val isLevel: Boolean = true,
    val motionMagnitude: Float = 0f,
    /** Combined convergence metric 0..1 used for proximity haptic micro-ticks. */
    val convergenceScore: Float = 0f,
    val isFullyLocked: Boolean = false,
    val activeChipLabel: String? = null
)

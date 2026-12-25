package com.personal.cameracoach.director

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Decodes M-LSD-tiny TP maps (`[1, 9, 256, 256]` NCHW), provides a fast pure-Kotlin Sobel + Hough
 * fallback on 160×120 luma, and derives:
 * - Natural Portal 4-corner frame enclosures
 * - Keystone vertical-wall lean & snap lock rails
 * - Vanishing-Point Magnet (intersecting diagonals -> nearest Rule-of-Thirds ring)
 * - Visual Weight Gravity Orb (when no subject and no strong lines dominate)
 */
object GeometryAnalyzer {

    const val TP_CHANNELS = 9
    const val TP_SIZE = 256
    private const val MLSD_INPUT_SIZE = 512f
    private const val CENTER_THRESHOLD = 0.10f
    private const val MIN_SEGMENT_LEN_TP = 20f
    private const val MAX_SEGMENTS = 120

    private val THIRD_POINTS = listOf(
        NormalizedPoint(1f / 3f, 1f / 3f),
        NormalizedPoint(2f / 3f, 1f / 3f),
        NormalizedPoint(1f / 3f, 2f / 3f),
        NormalizedPoint(2f / 3f, 2f / 3f)
    )

    /**
     * Decodes M-LSD output `[1, 9, 256, 256]` (NCHW):
     * ch0 = center logits, ch1..4 = (dxs, dys, dxe, dye).
     * Returns normalized upright UNMIRRORED line segments (0..1).
     */
    fun decodeMlsdTpMap(tp: FloatArray, size: Int = TP_SIZE): List<LineSegment> {
        val plane = size * size
        if (tp.size < 5 * plane) return emptyList()

        val candidates = ArrayList<Int>(256)
        val scores = ArrayList<Float>(256)

        // Apply sigmoid lazily only on local 3x3 logit peaks above logit(0.10) = -2.197.
        val logitThreshold = -2.1972246f
        for (y in 1 until size - 1) {
            val row = y * size
            for (x in 1 until size - 1) {
                val idx = row + x
                val v = tp[idx]
                if (v <= logitThreshold) continue
                if (v >= tp[idx - 1] && v >= tp[idx + 1] &&
                    v >= tp[idx - size] && v >= tp[idx + size] &&
                    v >= tp[idx - size - 1] && v >= tp[idx - size + 1] &&
                    v >= tp[idx + size - 1] && v >= tp[idx + size + 1]
                ) {
                    val prob = 1f / (1f + exp(-v))
                    if (prob > CENTER_THRESHOLD) {
                        candidates.add(idx)
                        scores.add(prob)
                    }
                }
            }
        }

        if (candidates.isEmpty()) return emptyList()
        val order = candidates.indices.sortedByDescending { scores[it] }.take(MAX_SEGMENTS)

        val dxsOff = 1 * plane
        val dysOff = 2 * plane
        val dxeOff = 3 * plane
        val dyeOff = 4 * plane

        val segments = ArrayList<LineSegment>(order.size)
        for (k in order) {
            val idx = candidates[k]
            val x0 = idx % size
            val y0 = idx / size
            val dxs = tp[dxsOff + idx]
            val dys = tp[dysOff + idx]
            val dxe = tp[dxeOff + idx]
            val dye = tp[dyeOff + idx]
            val lenTp = hypot(dxs - dxe, dys - dye)
            if (lenTp > MIN_SEGMENT_LEN_TP) {
                val sx = ((x0 + dxs) * 2f / MLSD_INPUT_SIZE).coerceIn(0f, 1f)
                val sy = ((y0 + dys) * 2f / MLSD_INPUT_SIZE).coerceIn(0f, 1f)
                val ex = ((x0 + dxe) * 2f / MLSD_INPUT_SIZE).coerceIn(0f, 1f)
                val ey = ((y0 + dye) * 2f / MLSD_INPUT_SIZE).coerceIn(0f, 1f)
                segments.add(LineSegment(sx, sy, ex, ey, scores[k]))
            }
        }
        return segments
    }

    /**
     * Fast pure-Kotlin Sobel + Hough line detector fallback operating on a small luma grid
     * (e.g. 160×120 or 96×72) when M-LSD cannot run on CPU.
     */
    fun detectLinesFallback(luma: FloatArray, width: Int, height: Int): List<LineSegment> {
        if (width < 12 || height < 12 || luma.size < width * height) return emptyList()

        val thetaBins = 36 // 5° resolution
        val diag = hypot(width.toFloat(), height.toFloat())
        val rhoBins = 48
        val acc = IntArray(thetaBins * rhoBins)
        val cosTable = FloatArray(thetaBins) { cos(Math.toRadians(it * 5.0)).toFloat() }
        val sinTable = FloatArray(thetaBins) { sin(Math.toRadians(it * 5.0)).toFloat() }

        var edgeCount = 0
        for (y in 2 until height - 2 step 2) {
            val row = y * width
            for (x in 2 until width - 2 step 2) {
                val idx = row + x
                val gx = luma[idx + 1] - luma[idx - 1]
                val gy = luma[idx + width] - luma[idx - width]
                val mag = abs(gx) + abs(gy)
                if (mag < 0.22f) continue
                edgeCount++
                // Vote only near the gradient normal to stay fast & sharp.
                val edgeAngleDeg = ((Math.toDegrees(atan2(gx.toDouble(), gy.toDouble())) + 180.0) % 180.0)
                val tBin = ((edgeAngleDeg / 5.0).toInt()).coerceIn(0, thetaBins - 1)
                val rho = x * cosTable[tBin] + y * sinTable[tBin]
                val rBin = (((rho + diag) / (2f * diag)) * (rhoBins - 1)).toInt().coerceIn(0, rhoBins - 1)
                acc[tBin * rhoBins + rBin]++
            }
        }
        if (edgeCount < 20) return emptyList()

        val minVotes = maxOf(10, edgeCount / 28)
        val peaks = ArrayList<Triple<Int, Int, Int>>()
        for (t in 0 until thetaBins) {
            for (r in 1 until rhoBins - 1) {
                val v = acc[t * rhoBins + r]
                if (v < minVotes) continue
                if (v >= acc[t * rhoBins + r - 1] && v >= acc[t * rhoBins + r + 1]) {
                    peaks.add(Triple(v, t, r))
                }
            }
        }

        val lines = ArrayList<LineSegment>()
        for ((votes, t, r) in peaks.sortedByDescending { it.first }.take(12)) {
            val c = cosTable[t]
            val s = sinTable[t]
            val rho = (r.toFloat() / (rhoBins - 1)) * 2f * diag - diag
            val seg = clipHoughLine(c, s, rho, width.toFloat(), height.toFloat(), votes / minVotes.toFloat())
            if (seg != null && seg.length > 0.20f) lines.add(seg)
        }
        return lines
    }

    private fun clipHoughLine(
        cosT: Float,
        sinT: Float,
        rho: Float,
        w: Float,
        h: Float,
        score: Float
    ): LineSegment? {
        val pts = ArrayList<NormalizedPoint>(4)
        if (abs(sinT) > 0.01f) {
            val yAt0 = rho / sinT
            if (yAt0 in 0f..h) pts.add(NormalizedPoint(0f, yAt0 / h))
            val yAtW = (rho - w * cosT) / sinT
            if (yAtW in 0f..h) pts.add(NormalizedPoint(1f, yAtW / h))
        }
        if (abs(cosT) > 0.01f) {
            val xAt0 = rho / cosT
            if (xAt0 in 0f..w) pts.add(NormalizedPoint(xAt0 / w, 0f))
            val xAtH = (rho - h * sinT) / cosT
            if (xAtH in 0f..w) pts.add(NormalizedPoint(xAtH / w, 1f))
        }
        if (pts.size < 2) return null
        return LineSegment(pts[0].x, pts[0].y, pts[1].x, pts[1].y, score.coerceIn(0.2f, 1f))
    }

    /**
     * Evaluates portal enclosures, keystone vertical-wall lean, vanishing-point magnet,
     * and visual-weight gravity orb (when no foreground subject and no strong lines dominate).
     */
    fun analyze(
        rawSegments: List<LineSegment>,
        lumaGrid: FloatArray,
        gridWidth: Int,
        gridHeight: Int,
        hasSubject: Boolean,
        isFrontCamera: Boolean,
        isFallbackCv: Boolean = false
    ): SceneGeometryState {
        val screenSegments = if (isFrontCamera) {
            rawSegments.map { it.copy(x0 = 1f - it.x0, x1 = 1f - it.x1) }
        } else {
            rawSegments
        }

        val portal = detectPortal(screenSegments)
        val keystone = detectKeystone(screenSegments)
        val vanishingPoint = detectVanishingPoint(screenSegments)
        val gravityOrb = if (!hasSubject && portal == null && vanishingPoint == null && keystone == null) {
            computeGravityOrb(lumaGrid, gridWidth, gridHeight, isFrontCamera)
        } else {
            null
        }

        return SceneGeometryState(
            portal = portal,
            keystone = keystone,
            vanishingPoint = vanishingPoint,
            gravityOrb = gravityOrb,
            structuralLines = screenSegments.take(16),
            isFallbackCv = isFallbackCv
        )
    }

    fun detectPortal(segments: List<LineSegment>): PortalBounds? {
        if (segments.size < 4) return null
        val horizontals = segments.filter { s ->
            s.length > 0.22f && abs(s.dy) < abs(s.dx) * 0.22f
        }
        val verticals = segments.filter { s ->
            s.length > 0.22f && abs(s.dx) < abs(s.dy) * 0.22f
        }

        val topLine = horizontals.filter { (it.y0 + it.y1) * 0.5f in 0.04f..0.42f }
            .maxByOrNull { it.length * it.score } ?: return null
        val bottomLine = horizontals.filter { (it.y0 + it.y1) * 0.5f in 0.58f..0.96f }
            .maxByOrNull { it.length * it.score } ?: return null
        val leftLine = verticals.filter { (it.x0 + it.x1) * 0.5f in 0.04f..0.42f }
            .maxByOrNull { it.length * it.score } ?: return null
        val rightLine = verticals.filter { (it.x0 + it.x1) * 0.5f in 0.58f..0.96f }
            .maxByOrNull { it.length * it.score } ?: return null

        val topY = (topLine.y0 + topLine.y1) * 0.5f
        val bottomY = (bottomLine.y0 + bottomLine.y1) * 0.5f
        val leftX = (leftLine.x0 + leftLine.x1) * 0.5f
        val rightX = (rightLine.x0 + rightLine.x1) * 0.5f

        val portalW = rightX - leftX
        val portalH = bottomY - topY
        if (portalW < 0.25f || portalH < 0.25f) return null

        val conf = ((topLine.score + bottomLine.score + leftLine.score + rightLine.score) * 0.25f)
            .coerceIn(0f, 1f)
        return PortalBounds(leftX, topY, rightX, bottomY, conf)
    }

    fun detectKeystone(segments: List<LineSegment>): KeystoneState? {
        val nearVerticals = segments.filter { s ->
            if (s.length < 0.25f) return@filter false
            val angleFromVert = abs(Math.toDegrees(atan2(s.dx.toDouble(), abs(s.dy).toDouble()))).toFloat()
            angleFromVert < 18f
        }
        val leftWalls = nearVerticals.filter { (it.x0 + it.x1) * 0.5f < 0.45f }
        val rightWalls = nearVerticals.filter { (it.x0 + it.x1) * 0.5f > 0.55f }
        if (leftWalls.isEmpty() || rightWalls.isEmpty()) return null

        val leftRail = leftWalls.maxByOrNull { it.length * it.score } ?: return null
        val rightRail = rightWalls.maxByOrNull { it.length * it.score } ?: return null

        fun signedLeanDeg(seg: LineSegment): Float {
            // Orient from top (smaller y) to bottom (larger y).
            val (tx, ty, bx, by) = if (seg.y0 <= seg.y1) {
                listOf(seg.x0, seg.y0, seg.x1, seg.y1)
            } else {
                listOf(seg.x1, seg.y1, seg.x0, seg.y0)
            }
            return Math.toDegrees(atan2((bx - tx).toDouble(), (by - ty).coerceAtLeast(1e-4f).toDouble())).toFloat()
        }

        val leftLean = signedLeanDeg(leftRail)
        val rightLean = signedLeanDeg(rightRail)
        // Average inward convergence lean: symmetric walls lean oppositely when phone pitches up/down.
        val convergenceDeg = (abs(leftLean) + abs(rightLean)) * 0.5f
        val isLocked = convergenceDeg <= 2.5f

        return KeystoneState(
            leanDegrees = convergenceDeg,
            isVerticalLocked = isLocked,
            leftRail = leftRail,
            rightRail = rightRail
        )
    }

    fun detectVanishingPoint(segments: List<LineSegment>): VanishingPointState? {
        val diagonals = segments.filter { s ->
            if (s.length < 0.22f) return@filter false
            val angle = abs(Math.toDegrees(atan2(abs(s.dy).toDouble(), abs(s.dx).toDouble()))).toFloat()
            angle in 14f..72f
        }.sortedByDescending { it.length * it.score }.take(10)

        if (diagonals.size < 2) return null

        var sumX = 0f
        var sumY = 0f
        var weightSum = 0f
        val supporting = ArrayList<LineSegment>()

        for (i in 0 until diagonals.size) {
            for (j in i + 1 until diagonals.size) {
                val p = intersect(diagonals[i], diagonals[j]) ?: continue
                if (p.x in 0.05f..0.95f && p.y in 0.05f..0.95f) {
                    val w = diagonals[i].length * diagonals[j].length
                    sumX += p.x * w
                    sumY += p.y * w
                    weightSum += w
                    if (supporting.size < 4) {
                        if (diagonals[i] !in supporting) supporting.add(diagonals[i])
                        if (diagonals[j] !in supporting) supporting.add(diagonals[j])
                    }
                }
            }
        }

        if (weightSum <= 1e-4f) return null
        val vp = NormalizedPoint(sumX / weightSum, sumY / weightSum)
        val nearestRing = THIRD_POINTS.minByOrNull { hypot(it.x - vp.x, it.y - vp.y) } ?: THIRD_POINTS[0]
        val aligned = hypot(vp.x - nearestRing.x, vp.y - nearestRing.y) < 0.07f

        return VanishingPointState(
            point = vp,
            targetRing = nearestRing,
            isAligned = aligned,
            rays = supporting
        )
    }

    fun computeGravityOrb(
        luma: FloatArray,
        width: Int,
        height: Int,
        isFrontCamera: Boolean
    ): GravityOrbState? {
        if (width < 4 || height < 4 || luma.size < width * height) return null
        var sumX = 0.0
        var sumY = 0.0
        var sumW = 0.0
        for (y in 1 until height - 1) {
            val ny = (y + 0.5f) / height
            val row = y * width
            for (x in 1 until width - 1) {
                val idx = row + x
                val energy = abs(luma[idx + 1] - luma[idx - 1]) + abs(luma[idx + width] - luma[idx - width])
                if (energy > 0.06f) {
                    val nx = (x + 0.5f) / width
                    sumX += nx * energy
                    sumY += ny * energy
                    sumW += energy
                }
            }
        }
        if (sumW < 1e-3) return null
        val rawX = (sumX / sumW).toFloat().coerceIn(0f, 1f)
        val screenX = if (isFrontCamera) 1f - rawX else rawX
        val screenY = (sumY / sumW).toFloat().coerceIn(0f, 1f)
        val orb = NormalizedPoint(screenX, screenY)
        val ring = THIRD_POINTS.minByOrNull { hypot(it.x - orb.x, it.y - orb.y) } ?: THIRD_POINTS[0]
        val aligned = hypot(orb.x - ring.x, orb.y - ring.y) < 0.08f
        return GravityOrbState(orb = orb, targetRing = ring, isAligned = aligned)
    }

    private fun intersect(a: LineSegment, b: LineSegment): NormalizedPoint? {
        val x1 = a.x0; val y1 = a.y0; val x2 = a.x1; val y2 = a.y1
        val x3 = b.x0; val y3 = b.y0; val x4 = b.x1; val y4 = b.y1
        val denom = (x1 - x2) * (y3 - y4) - (y1 - y2) * (x3 - x4)
        if (abs(denom) < 1e-3f) return null
        val t = ((x1 - x3) * (y3 - y4) - (y1 - y3) * (x3 - x4)) / denom
        val px = x1 + t * (x2 - x1)
        val py = y1 + t * (y2 - y1)
        return NormalizedPoint(px, py)
    }
}

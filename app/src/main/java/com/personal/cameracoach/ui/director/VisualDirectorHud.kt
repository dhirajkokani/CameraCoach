package com.personal.cameracoach.ui.director

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.cameracoach.director.DirectorSnapshot
import com.personal.cameracoach.director.HudMode
import com.personal.cameracoach.director.NormalizedRect
import com.personal.cameracoach.director.ViewfinderCoordinateMapper
import com.personal.cameracoach.sensor.LevelMode
import com.personal.cameracoach.ui.theme.CameraAmber
import com.personal.cameracoach.ui.theme.CameraCrimson
import com.personal.cameracoach.ui.theme.CameraCyan
import com.personal.cameracoach.ui.theme.CameraEmerald
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

private data class SmoothRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    fun lerpTo(target: NormalizedRect, alpha: Float): SmoothRect = SmoothRect(
        left = left + (target.left - left) * alpha,
        top = top + (target.top - top) * alpha,
        right = right + (target.right - right) * alpha,
        bottom = bottom + (target.bottom - bottom) * alpha
    )

    fun toNormalized(): NormalizedRect = NormalizedRect(left, top, right, bottom)
}

/**
 * Minimalist Leica/rangefinder 60 FPS gliding optical HUD rendered over `PreviewView`.
 *
 * Strictly enforces auto-declutter: in [HudMode.X_RAY] mode, draws **at most 2 active primary
 * signals** at once, yields center cleanly during flat-lay (>60° down), and keeps strokes crisp
 * at 1.5–2dp with zero rainbow heatmaps or cartoon icons.
 */
@Composable
fun VisualDirectorHud(
    snapshot: DirectorSnapshot,
    hudMode: HudMode,
    levelMode: LevelMode,
    modifier: Modifier = Modifier
) {
    if (hudMode == HudMode.OFF) return

    var frameTickNanos by remember { mutableLongStateOf(0L) }
    var pulsePhase by remember { mutableFloatStateOf(0f) }

    // Frame-independent EMA smoothed geometry (display refresh rate, zero stutter).
    var smoothSubjectBox by remember { mutableStateOf<SmoothRect?>(null) }
    var smoothTargetBox by remember { mutableStateOf<SmoothRect?>(null) }
    var smoothCropBox by remember { mutableStateOf<SmoothRect?>(null) }
    var smoothThiefX by remember { mutableFloatStateOf(0.5f) }
    var smoothThiefY by remember { mutableFloatStateOf(0.5f) }
    var smoothVpX by remember { mutableFloatStateOf(0.5f) }
    var smoothVpY by remember { mutableFloatStateOf(0.5f) }
    var smoothOrbX by remember { mutableFloatStateOf(0.5f) }
    var smoothOrbY by remember { mutableFloatStateOf(0.5f) }
    var smoothSeesaw by remember { mutableFloatStateOf(0f) }
    var smoothLightGlow by remember { mutableFloatStateOf(0f) }
    var smoothPortal by remember { mutableStateOf<SmoothRect?>(null) }
    var smoothLeftRail by remember { mutableStateOf<SmoothRect?>(null) }
    var smoothRightRail by remember { mutableStateOf<SmoothRect?>(null) }

    val latestSnapshot by rememberUpdatedState(snapshot)
    val textMeasurer = rememberTextMeasurer()

    LaunchedEffect(hudMode) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nowNanos ->
                val cur = latestSnapshot
                val dt = if (lastNanos == 0L) 1f / 60f else ((nowNanos - lastNanos) / 1e9f).coerceIn(0.001f, 0.08f)
                lastNanos = nowNanos
                frameTickNanos = nowNanos
                pulsePhase = ((pulsePhase + dt * 3.2f) % (2f * PI.toFloat()))
                val calmAlpha = 1f - exp(-dt * 5.2f)
                val alpha = 1f - exp(-dt * 6.8f)
                val fastAlpha = 1f - exp(-dt * 8.2f)

                val guide = cur.targetGuide
                if (guide != null) {
                    smoothSubjectBox = smoothSubjectBox?.lerpTo(guide.subject.box, fastAlpha)
                        ?: SmoothRect(guide.subject.box.left, guide.subject.box.top, guide.subject.box.right, guide.subject.box.bottom)
                    smoothTargetBox = smoothTargetBox?.lerpTo(guide.targetBox, calmAlpha)
                        ?: SmoothRect(guide.targetBox.left, guide.targetBox.top, guide.targetBox.right, guide.targetBox.bottom)
                } else {
                    smoothSubjectBox = null
                    smoothTargetBox = null
                }

                val thief = cur.attention.distraction
                if (thief != null) {
                    smoothThiefX += (thief.center.x - smoothThiefX) * alpha
                    smoothThiefY += (thief.center.y - smoothThiefY) * alpha
                    smoothCropBox = smoothCropBox?.lerpTo(thief.cropOutFrame, calmAlpha)
                        ?: SmoothRect(thief.cropOutFrame.left, thief.cropOutFrame.top, thief.cropOutFrame.right, thief.cropOutFrame.bottom)
                } else {
                    smoothCropBox = null
                }

                val portal = cur.geometry.portal
                smoothPortal = if (portal != null) {
                    val target = NormalizedRect(portal.left, portal.top, portal.right, portal.bottom)
                    smoothPortal?.lerpTo(target, calmAlpha)
                        ?: SmoothRect(portal.left, portal.top, portal.right, portal.bottom)
                } else null

                val ks = cur.geometry.keystone
                if (ks != null) {
                    val lr = NormalizedRect(ks.leftRail.x0, ks.leftRail.y0, ks.leftRail.x1, ks.leftRail.y1)
                    val rr = NormalizedRect(ks.rightRail.x0, ks.rightRail.y0, ks.rightRail.x1, ks.rightRail.y1)
                    smoothLeftRail = smoothLeftRail?.lerpTo(lr, calmAlpha) ?: SmoothRect(lr.left, lr.top, lr.right, lr.bottom)
                    smoothRightRail = smoothRightRail?.lerpTo(rr, calmAlpha) ?: SmoothRect(rr.left, rr.top, rr.right, rr.bottom)
                } else {
                    smoothLeftRail = null
                    smoothRightRail = null
                }

                cur.geometry.vanishingPoint?.let { vp ->
                    smoothVpX += (vp.point.x - smoothVpX) * calmAlpha
                    smoothVpY += (vp.point.y - smoothVpY) * calmAlpha
                }
                cur.geometry.gravityOrb?.let { orb ->
                    smoothOrbX += (orb.orb.x - smoothOrbX) * calmAlpha
                    smoothOrbY += (orb.orb.y - smoothOrbY) * calmAlpha
                }
                smoothSeesaw += (cur.attention.seesawBalance - smoothSeesaw) * calmAlpha
                smoothLightGlow += (cur.lightCompass.glowIntensity - smoothLightGlow) * calmAlpha
            }
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        // Touch frameTickNanos so Compose redraws smoothly on every vsync.
        @Suppress("UNUSED_EXPRESSION")
        frameTickNanos

        val rawW = snapshot.analysisWidth
        val rawH = snapshot.analysisHeight
        val rot = snapshot.rotationDegrees
        if (rawW <= 0 || rawH <= 0) return@Canvas

        val isFlatLay = levelMode == LevelMode.FLAT_LAY
        val strokePx = 1.75.dp.toPx()
        val thinPx = 1.15.dp.toPx()
        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)

        // Subtle Border Light Compass glow on screen edges (X-Ray only).
        if (hudMode == HudMode.X_RAY && smoothLightGlow > 0.08f) {
            drawBorderLightCompass(
                angleDeg = snapshot.lightCompass.strongestAngleDeg,
                intensity = smoothLightGlow,
                isBacklit = snapshot.lightCompass.isBacklit,
                rotateDir = snapshot.lightCompass.rotateDirectionForSideLight,
                textMeasurer = textMeasurer
            )
        }

        // Preserve center flat-lay crosshair cleanly when pointing down >60°.
        if (isFlatLay) {
            if (hudMode == HudMode.X_RAY) {
                drawAttentionSeesaw(balance = smoothSeesaw, strokePx = thinPx, textMeasurer = textMeasurer)
            }
            return@Canvas
        }

        var activeSignals = 0
        val maxSignals = if (hudMode == HudMode.X_RAY) 2 else 1

        // Signal Priority 1: Subject Lock-On brackets + dashed Ghost Target square
        val guide = snapshot.targetGuide
        val subjBox = smoothSubjectBox
        val targBox = smoothTargetBox
        if (guide != null && subjBox != null && targBox != null && activeSignals < maxSignals) {
            val viewSubj = ViewfinderCoordinateMapper.mapScreenRectToView(
                subjBox.toNormalized(), rawW, rawH, rot, size.width, size.height
            )
            val viewTarg = ViewfinderCoordinateMapper.mapScreenRectToView(
                targBox.toNormalized(), rawW, rawH, rot, size.width, size.height
            )
            val isLocked = snapshot.isFullyLocked || guide.isLocked
            val accent = if (isLocked) CameraEmerald else Color.White.copy(alpha = 0.88f)

            // Dashed ghost target square
            drawRoundRect(
                color = if (isLocked) CameraEmerald.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.50f),
                topLeft = Offset(viewTarg.left, viewTarg.top),
                size = Size(viewTarg.width, viewTarg.height),
                cornerRadius = CornerRadius(12f, 12f),
                style = Stroke(
                    width = if (isLocked) strokePx else thinPx,
                    pathEffect = if (isLocked) null else dashEffect
                )
            )
            // Inline label for target box
            drawHudTag(
                textMeasurer = textMeasurer,
                text = if (isLocked) "Perfect!" else "Aim here",
                x = viewTarg.left + 8f,
                y = viewTarg.top - 22.dp.toPx(),
                accent = if (isLocked) CameraEmerald else Color.White
            )

            // Corner brackets around live subject
            drawCornerBrackets(viewSubj, accent, strokeWidth = strokePx, cornerFrac = 0.20f)
            if (!isLocked) {
                drawHudTag(
                    textMeasurer = textMeasurer,
                    text = guide.subject.label.ifBlank { "Subject" },
                    x = viewSubj.left + 6f,
                    y = viewSubj.bottom + 6f,
                    accent = Color.White
                )
            }
            activeSignals++
        }

        // Signal Priority 2 (X-Ray): Eye-Steal Radar distraction X reticle + Ghost Crop-Out Frame
        val thief = snapshot.attention.distraction
        val cropBox = smoothCropBox
        if (hudMode == HudMode.X_RAY && thief != null && cropBox != null && activeSignals < maxSignals) {
            val viewCenter = ViewfinderCoordinateMapper.mapScreenNormalizedToView(
                smoothThiefX, smoothThiefY, rawW, rawH, rot, size.width, size.height
            )
            val viewCrop = ViewfinderCoordinateMapper.mapScreenRectToView(
                cropBox.toNormalized(), rawW, rawH, rot, size.width, size.height
            )
            val pulse = 0.72f + 0.28f * sin(pulsePhase)
            // Ghost Crop-Out Frame
            drawRoundRect(
                color = CameraCrimson.copy(alpha = 0.42f),
                topLeft = Offset(viewCrop.left, viewCrop.top),
                size = Size(viewCrop.width, viewCrop.height),
                cornerRadius = CornerRadius(10f, 10f),
                style = Stroke(width = thinPx, pathEffect = dashEffect)
            )
            // Pulsing crimson X reticle on distraction
            val r = 13.dp.toPx() * (0.94f + 0.10f * sin(pulsePhase))
            drawCircle(
                color = CameraCrimson.copy(alpha = 0.35f * pulse),
                radius = r * 1.45f,
                center = Offset(viewCenter.x, viewCenter.y),
                style = Stroke(width = thinPx)
            )
            val arm = r * 0.72f
            drawLine(
                color = CameraCrimson.copy(alpha = 0.92f * pulse),
                start = Offset(viewCenter.x - arm, viewCenter.y - arm),
                end = Offset(viewCenter.x + arm, viewCenter.y + arm),
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
            drawLine(
                color = CameraCrimson.copy(alpha = 0.92f * pulse),
                start = Offset(viewCenter.x + arm, viewCenter.y - arm),
                end = Offset(viewCenter.x - arm, viewCenter.y + arm),
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
            drawHudTag(
                textMeasurer = textMeasurer,
                text = "Distraction",
                x = viewCenter.x - 30.dp.toPx(),
                y = viewCenter.y + r * 1.6f,
                accent = CameraCrimson
            )
            activeSignals++
        }

        // Signal Priority 3 (X-Ray): Portal / Keystone / Vanishing-Point / Gravity Orb
        if (hudMode == HudMode.X_RAY && activeSignals < maxSignals) {
            val geom = snapshot.geometry
            when {
                geom.portal != null -> {
                    val p = smoothPortal ?: geom.portal.let { SmoothRect(it.left, it.top, it.right, it.bottom) }
                    val rect = ViewfinderCoordinateMapper.mapScreenRectToView(
                        p.toNormalized(),
                        rawW, rawH, rot, size.width, size.height
                    )
                    drawCornerBrackets(rect, CameraCyan.copy(alpha = 0.88f), strokeWidth = strokePx, cornerFrac = 0.14f)
                    drawHudTag(
                        textMeasurer = textMeasurer,
                        text = "Frame",
                        x = rect.left + 8f,
                        y = rect.top + 8f,
                        accent = CameraCyan
                    )
                    activeSignals++
                }
                geom.keystone != null -> {
                    val ks = geom.keystone
                    val railColor = if (ks.isVerticalLocked) CameraEmerald.copy(alpha = 0.90f) else CameraCyan.copy(alpha = 0.78f)
                    val lr = smoothLeftRail ?: SmoothRect(ks.leftRail.x0, ks.leftRail.y0, ks.leftRail.x1, ks.leftRail.y1)
                    val rr = smoothRightRail ?: SmoothRect(ks.rightRail.x0, ks.rightRail.y0, ks.rightRail.x1, ks.rightRail.y1)
                    listOf(lr, rr).forEach { seg ->
                        val p0 = ViewfinderCoordinateMapper.mapScreenNormalizedToView(seg.left, seg.top, rawW, rawH, rot, size.width, size.height)
                        val p1 = ViewfinderCoordinateMapper.mapScreenNormalizedToView(seg.right, seg.bottom, rawW, rawH, rot, size.width, size.height)
                        drawLine(railColor, Offset(p0.x, p0.y), Offset(p1.x, p1.y), strokeWidth = thinPx, cap = StrokeCap.Round)
                    }
                    val midLeft = ViewfinderCoordinateMapper.mapScreenNormalizedToView(
                        (lr.left + lr.right) * 0.5f, (lr.top + lr.bottom) * 0.5f, rawW, rawH, rot, size.width, size.height
                    )
                    drawHudTag(
                        textMeasurer = textMeasurer,
                        text = if (ks.isVerticalLocked) "Walls straight" else "Keep upright",
                        x = midLeft.x + 8.dp.toPx(),
                        y = midLeft.y - 10.dp.toPx(),
                        accent = if (ks.isVerticalLocked) CameraEmerald else CameraCyan
                    )
                    activeSignals++
                }
                geom.vanishingPoint != null -> {
                    val vp = geom.vanishingPoint
                    val color = if (vp.isAligned) CameraEmerald else CameraCyan
                    vp.rays.forEach { seg ->
                        val p0 = ViewfinderCoordinateMapper.mapScreenNormalizedToView(seg.x0, seg.y0, rawW, rawH, rot, size.width, size.height)
                        val p1 = ViewfinderCoordinateMapper.mapScreenNormalizedToView(seg.x1, seg.y1, rawW, rawH, rot, size.width, size.height)
                        drawLine(color.copy(alpha = 0.35f), Offset(p0.x, p0.y), Offset(p1.x, p1.y), strokeWidth = thinPx)
                    }
                    val dot = ViewfinderCoordinateMapper.mapScreenNormalizedToView(smoothVpX, smoothVpY, rawW, rawH, rot, size.width, size.height)
                    val ring = ViewfinderCoordinateMapper.mapScreenNormalizedToView(vp.targetRing.x, vp.targetRing.y, rawW, rawH, rot, size.width, size.height)
                    drawCircle(color.copy(alpha = 0.72f), radius = 14.dp.toPx(), center = Offset(ring.x, ring.y), style = Stroke(width = thinPx))
                    drawCircle(color, radius = 4.5.dp.toPx(), center = Offset(dot.x, dot.y))
                    drawHudTag(
                        textMeasurer = textMeasurer,
                        text = if (vp.isAligned) "Lines aligned" else "Dot → ring",
                        x = ring.x - 30.dp.toPx(),
                        y = ring.y + 18.dp.toPx(),
                        accent = color
                    )
                    activeSignals++
                }
                geom.gravityOrb != null -> {
                    val orbState = geom.gravityOrb
                    val color = if (orbState.isAligned) CameraEmerald else Color.White.copy(alpha = 0.88f)
                    val orb = ViewfinderCoordinateMapper.mapScreenNormalizedToView(smoothOrbX, smoothOrbY, rawW, rawH, rot, size.width, size.height)
                    val ring = ViewfinderCoordinateMapper.mapScreenNormalizedToView(orbState.targetRing.x, orbState.targetRing.y, rawW, rawH, rot, size.width, size.height)
                    drawCircle(color.copy(alpha = 0.58f), radius = 16.dp.toPx(), center = Offset(ring.x, ring.y), style = Stroke(width = thinPx))
                    drawCircle(color.copy(alpha = 0.28f), radius = 10.dp.toPx(), center = Offset(orb.x, orb.y))
                    drawCircle(color, radius = 4.dp.toPx(), center = Offset(orb.x, orb.y))
                    drawHudTag(
                        textMeasurer = textMeasurer,
                        text = if (orbState.isAligned) "Balanced" else "Balance dot",
                        x = ring.x - 30.dp.toPx(),
                        y = ring.y + 20.dp.toPx(),
                        accent = color
                    )
                    activeSignals++
                }
            }
        }

        // Razor-thin Attention Balance Seesaw along the bottom viewfinder edge (X-Ray only).
        if (hudMode == HudMode.X_RAY) {
            drawAttentionSeesaw(balance = smoothSeesaw, strokePx = thinPx, textMeasurer = textMeasurer)
        }
    }
}

private fun DrawScope.drawCornerBrackets(
    rect: ViewfinderCoordinateMapper.ScreenRect,
    color: Color,
    strokeWidth: Float,
    cornerFrac: Float
) {
    val len = min(rect.width, rect.height) * cornerFrac
    val l = rect.left; val t = rect.top; val r = rect.right; val b = rect.bottom
    // Top-left
    drawLine(color, Offset(l, t), Offset(l + len, t), strokeWidth, StrokeCap.Round)
    drawLine(color, Offset(l, t), Offset(l, t + len), strokeWidth, StrokeCap.Round)
    // Top-right
    drawLine(color, Offset(r, t), Offset(r - len, t), strokeWidth, StrokeCap.Round)
    drawLine(color, Offset(r, t), Offset(r, t + len), strokeWidth, StrokeCap.Round)
    // Bottom-left
    drawLine(color, Offset(l, b), Offset(l + len, b), strokeWidth, StrokeCap.Round)
    drawLine(color, Offset(l, b), Offset(l, b - len), strokeWidth, StrokeCap.Round)
    // Bottom-right
    drawLine(color, Offset(r, b), Offset(r - len, b), strokeWidth, StrokeCap.Round)
    drawLine(color, Offset(r, b), Offset(r, b - len), strokeWidth, StrokeCap.Round)
}

private fun DrawScope.drawHudTag(
    textMeasurer: TextMeasurer,
    text: String,
    x: Float,
    y: Float,
    accent: Color
) {
    val style = TextStyle(
        color = accent,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.2.sp
    )
    val measured = textMeasurer.measure(text, style = style)
    val padX = 6.dp.toPx()
    val padY = 2.5.dp.toPx()
    val w = measured.size.width + padX * 2f
    val h = measured.size.height + padY * 2f
    val clampedX = x.coerceIn(8.dp.toPx(), (size.width - w - 8.dp.toPx()).coerceAtLeast(8.dp.toPx()))
    val clampedY = y.coerceIn(110.dp.toPx(), (size.height - h - 180.dp.toPx()).coerceAtLeast(110.dp.toPx()))
    drawRoundRect(
        color = Color(0xBB0B0F14),
        topLeft = Offset(clampedX, clampedY),
        size = Size(w, h),
        cornerRadius = CornerRadius(h * 0.5f, h * 0.5f)
    )
    drawRoundRect(
        color = accent.copy(alpha = 0.45f),
        topLeft = Offset(clampedX, clampedY),
        size = Size(w, h),
        cornerRadius = CornerRadius(h * 0.5f, h * 0.5f),
        style = Stroke(width = 0.8.dp.toPx())
    )
    drawText(
        textLayoutResult = measured,
        topLeft = Offset(clampedX + padX, clampedY + padY)
    )
}

private fun DrawScope.drawBorderLightCompass(
    angleDeg: Float,
    intensity: Float,
    isBacklit: Boolean,
    rotateDir: Int,
    textMeasurer: TextMeasurer
) {
    val rad = Math.toRadians((angleDeg - 90.0)).toFloat()
    val cx = size.width * 0.5f + cos(rad) * (size.width * 0.52f)
    val cy = size.height * 0.5f + sin(rad) * (size.height * 0.48f)
    val glowRadius = min(size.width, size.height) * 0.46f
    val alpha = (intensity * (if (isBacklit) 0.34f else 0.22f)).coerceIn(0f, 0.38f)

    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(CameraAmber.copy(alpha = alpha), Color.Transparent),
            center = Offset(cx, cy),
            radius = glowRadius
        ),
        radius = glowRadius,
        center = Offset(cx, cy)
    )

    // Subtle curved arrow on the edge showing which way to rotate ~45° for flattering side-light.
    if (isBacklit && rotateDir != 0) {
        val dir = rotateDir.toFloat()
        val ay = size.height * 0.22f
        val startX = size.width * 0.5f
        val endX = startX + dir * 28.dp.toPx()
        val path = Path().apply {
            moveTo(startX, ay)
            quadraticTo(startX + dir * 16.dp.toPx(), ay - 6.dp.toPx(), endX, ay + 4.dp.toPx())
        }
        drawPath(path, CameraAmber.copy(alpha = 0.85f), style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round))
        drawLine(
            CameraAmber.copy(alpha = 0.85f),
            Offset(endX, ay + 4.dp.toPx()),
            Offset(endX - dir * 6.dp.toPx(), ay + 1.dp.toPx()),
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            CameraAmber.copy(alpha = 0.85f),
            Offset(endX, ay + 4.dp.toPx()),
            Offset(endX - dir * 2.dp.toPx(), ay - 3.dp.toPx()),
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawHudTag(
            textMeasurer = textMeasurer,
            text = "Turn for side-light",
            x = startX - 46.dp.toPx(),
            y = ay + 10.dp.toPx(),
            accent = CameraAmber
        )
    }
}

private fun DrawScope.drawAttentionSeesaw(
    balance: Float,
    strokePx: Float,
    textMeasurer: TextMeasurer
) {
    val barHalfW = size.width * 0.20f
    val cx = size.width * 0.5f
    val y = size.height - 236.dp.toPx()
    val tiltY = balance.coerceIn(-1f, 1f) * 5.dp.toPx()

    // Base hairline rail
    drawLine(
        color = Color.White.copy(alpha = 0.22f),
        start = Offset(cx - barHalfW, y),
        end = Offset(cx + barHalfW, y),
        strokeWidth = 1.dp.toPx(),
        cap = StrokeCap.Round
    )
    // Tilting seesaw beam
    val balanced = kotlin.math.abs(balance) < 0.14f
    val beamColor = if (balanced) CameraEmerald.copy(alpha = 0.80f) else Color.White.copy(alpha = 0.70f)
    drawLine(
        color = beamColor,
        start = Offset(cx - barHalfW * 0.85f, y - tiltY),
        end = Offset(cx + barHalfW * 0.85f, y + tiltY),
        strokeWidth = strokePx,
        cap = StrokeCap.Round
    )
    // Center fulcrum tick
    drawCircle(
        color = beamColor,
        radius = 2.dp.toPx(),
        center = Offset(cx, y)
    )
    val style = TextStyle(
        color = beamColor.copy(alpha = 0.85f),
        fontSize = 9.sp,
        fontWeight = FontWeight.Medium
    )
    val label = textMeasurer.measure(if (balanced) "L/R Balanced" else "Balance L/R", style = style)
    drawText(
        textLayoutResult = label,
        topLeft = Offset(cx - label.size.width * 0.5f, y + 6.dp.toPx())
    )
}

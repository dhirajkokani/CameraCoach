package com.personal.cameracoach.ui.hunter

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.cameracoach.director.SubjectFramingSolver
import com.personal.cameracoach.hunter.CandidateCrop
import com.personal.cameracoach.hunter.DeviceOrientation
import com.personal.cameracoach.hunter.HunterMode
import com.personal.cameracoach.hunter.HunterUiState
import com.personal.cameracoach.hunter.ScoutPin
import com.personal.cameracoach.hunter.SpatialPinProjector
import com.personal.cameracoach.ui.theme.CameraAmber
import com.personal.cameracoach.ui.theme.CameraCyan
import com.personal.cameracoach.ui.theme.CameraEmerald
import com.personal.cameracoach.ui.theme.CameraSurface
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Renders all Shot Hunter overlays over the viewfinder:
 * - Mode A (**Instant Frame Hunt**): softly dimmed frozen snapshot + top 2–3 glowing selectable rectangles + optional AI Rank button.
 * - Mode B (**360° Scout**): circular compass sweep ring, then real-time 3D AR diamond pins with guide line.
 * - **Live Lock-On Mission**: telescoping framing target box + directional guidance arrow +
 *   1-tap `Match Zoom (X.Xx)` + emerald `SHOT LOCKED`.
 */
@Composable
fun ShotHunterOverlay(
    state: HunterUiState,
    orientation: DeviceOrientation,
    currentZoomRatio: Float,
    yawDeltaDeg: Float,
    pitchDeltaDeg: Float,
    onSelectCrop: (CandidateCrop) -> Unit,
    onDismissHunt: () -> Unit,
    onAiRank: () -> Unit,
    onSelectPin: (ScoutPin) -> Unit,
    onClearPins: () -> Unit,
    onMatchZoom: (Float) -> Unit,
    onCancelMission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pulse by rememberInfiniteTransition(label = "hunterPulse").animateFloat(
        initialValue = 0.72f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulseAlpha"
    )

    when (state.mode) {
        HunterMode.IDLE -> Unit

        HunterMode.HUNT_FROZEN -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
            ) {
                state.frozenBitmap?.takeIf { !it.isRecycled }?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Frozen scene for frame hunt",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.42f))
                    )
                }

                // Glowing selectable winner rectangles
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(state.topCrops) {
                            detectTapGestures { offset ->
                                val nx = offset.x / size.width.toFloat().coerceAtLeast(1f)
                                val ny = offset.y / size.height.toFloat().coerceAtLeast(1f)
                                val hit = state.topCrops.firstOrNull { it.rect.contains(nx, ny, padding = 0.02f) }
                                if (hit != null) onSelectCrop(hit)
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        state.topCrops.forEachIndexed { idx, crop ->
                            val r = crop.rect
                            val left = r.left * size.width
                            val top = r.top * size.height
                            val w = r.width * size.width
                            val h = r.height * size.height
                            val col = if (idx == 0) CameraEmerald else CameraCyan
                            drawRoundRect(
                                color = col.copy(alpha = (if (idx == 0) 0.95f else 0.78f) * pulse),
                                topLeft = Offset(left, top),
                                size = Size(w, h),
                                cornerRadius = CornerRadius(14f, 14f),
                                style = Stroke(width = (if (idx == 0) 2.5.dp else 1.8.dp).toPx())
                            )
                        }
                    }

                    // Labels positioned neatly at top-left of each winning crop
                    val density = LocalDensity.current
                    androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val cwPx = with(density) { maxWidth.toPx() }
                        val chPx = with(density) { maxHeight.toPx() }
                        state.topCrops.forEachIndexed { idx, crop ->
                            val col = if (idx == 0) CameraEmerald else CameraCyan
                            Surface(
                                color = Color(0xDD0B0F14),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            x = (crop.rect.left * cwPx + 8f).roundToInt(),
                                            y = (crop.rect.top * chPx + 8f).roundToInt()
                                        )
                                    }
                                    .border(1.dp, col.copy(alpha = 0.8f), RoundedCornerShape(999.dp))
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { onSelectCrop(crop) }
                            ) {
                                Text(
                                    text = "${crop.label} (${crop.score})",
                                    color = col,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // Bottom bar inside frozen hunt (instant Fast CV + optional AI Rank + Close)
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 148.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = CameraSurface,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                    ) {
                        Text(
                            text = if (state.isScoring) {
                                state.statusText ?: "Scoring…"
                            } else if (state.usedEmbeddingModel) {
                                "Tap a box · AI Rank"
                            } else {
                                "Tap a box · Fast CV"
                            },
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                        )
                    }

                    if (!state.isScoring && state.canAiRank && !state.usedEmbeddingModel) {
                        Surface(
                            color = Color(0xDD0B1520),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .border(1.dp, CameraAmber.copy(alpha = 0.70f), RoundedCornerShape(999.dp))
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onAiRank() }
                        ) {
                            Text(
                                text = "AI Rank",
                                color = CameraAmber,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }

                    Surface(
                        color = Color(0xDD111827),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onDismissHunt() }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close frame hunt",
                            tint = Color.White,
                            modifier = Modifier
                                .padding(7.dp)
                                .size(18.dp)
                        )
                    }
                }
            }
        }

        HunterMode.SCOUTING_360 -> {
            Box(modifier = modifier.fillMaxSize()) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val radius = 84.dp.toPx()
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    // Compass dial tick marks
                    for (i in 0 until 12) {
                        val a = Math.toRadians((i * 30).toDouble()).toFloat()
                        val inner = radius - if (i % 3 == 0) 9.dp.toPx() else 5.dp.toPx()
                        val outer = radius + 4.dp.toPx()
                        drawLine(
                            color = Color.White.copy(alpha = if (i % 3 == 0) 0.55f else 0.25f),
                            start = Offset(cx + cos(a) * inner, cy + sin(a) * inner),
                            end = Offset(cx + cos(a) * outer, cy + sin(a) * outer),
                            strokeWidth = if (i % 3 == 0) 2.dp.toPx() else 1.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    drawCircle(
                        color = Color.White.copy(alpha = 0.22f),
                        radius = radius,
                        center = Offset(cx, cy),
                        style = Stroke(width = 4.dp.toPx())
                    )
                    drawArc(
                        color = CameraCyan,
                        startAngle = -90f,
                        sweepAngle = 360f * state.scoutProgress.coerceIn(0f, 1f),
                        useCenter = false,
                        topLeft = Offset(cx - radius, cy - radius),
                        size = Size(radius * 2f, radius * 2f),
                        style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        color = CameraSurface,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.border(1.dp, CameraCyan.copy(alpha = 0.72f), RoundedCornerShape(999.dp))
                    ) {
                        Text(
                            text = if (state.isScoring) "Finding best angles…" else "Turn slowly · ${state.scoutKeyframeCount}/6",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        HunterMode.PINS_ACTIVE -> {
            val density = LocalDensity.current
            androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier.fillMaxSize()) {
                val wPx = with(density) { maxWidth.toPx() }
                val hPx = with(density) { maxHeight.toPx() }
                val projections = state.pins.map { pin ->
                    val proj = SpatialPinProjector.project(
                        pinAzimuthDeg = pin.azimuthDeg,
                        pinPitchDeg = pin.pitchDeg,
                        currentAzimuthDeg = orientation.azimuthDeg,
                        currentPitchDeg = orientation.pitchDeg
                    )
                    pin to proj
                }
                val nearest = projections.minByOrNull { (_, p) ->
                    hypot(p.yawDeltaDeg, p.pitchDeltaDeg)
                }

                // Draw AR diamond reticles + dashed guide line from screen center to nearest pin
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)

                    nearest?.let { (_, p) ->
                        val tx = (p.point.x * size.width).coerceIn(28f, size.width - 28f)
                        val ty = (p.point.y * size.height).coerceIn(150f, size.height - 260f)
                        val dist = hypot(tx - cx, ty - cy)
                        if (dist > 34.dp.toPx()) {
                            drawLine(
                                color = (if (p.isVisible) CameraEmerald else CameraCyan).copy(alpha = 0.58f),
                                start = Offset(cx, cy),
                                end = Offset(tx, ty),
                                strokeWidth = 1.6.dp.toPx(),
                                pathEffect = dash,
                                cap = StrokeCap.Round
                            )
                        }
                        // Center aim reticle
                        drawCircle(
                            color = Color.White.copy(alpha = 0.45f),
                            radius = 6.dp.toPx(),
                            center = Offset(cx, cy),
                            style = Stroke(width = 1.3.dp.toPx())
                        )
                    }

                    projections.forEach { (_, p) ->
                        val px = (p.point.x * size.width).coerceIn(28f, size.width - 28f)
                        val py = (p.point.y * size.height).coerceIn(150f, size.height - 260f)
                        val col = if (p.isVisible) CameraEmerald else CameraCyan
                        val dSize = (if (p.isVisible) 18.dp else 13.dp).toPx()
                        // Pulsing outer halo
                        drawCircle(
                            color = col.copy(alpha = 0.25f * pulse),
                            radius = dSize * 1.45f,
                            center = Offset(px, py),
                            style = Stroke(width = 1.3.dp.toPx())
                        )
                        // Rotated 45° AR diamond marker
                        rotate(degrees = 45f, pivot = Offset(px, py)) {
                            drawRoundRect(
                                color = col.copy(alpha = 0.90f),
                                topLeft = Offset(px - dSize * 0.5f, py - dSize * 0.5f),
                                size = Size(dSize, dSize),
                                cornerRadius = CornerRadius(3f, 3f),
                                style = Stroke(width = 2.dp.toPx())
                            )
                        }
                        drawCircle(
                            color = col,
                            radius = 3.dp.toPx(),
                            center = Offset(px, py)
                        )
                    }
                }

                // Tappable score & zoom badges beneath each floating diamond
                projections.forEach { (pin, p) ->
                    val col = if (p.isVisible) CameraEmerald else CameraCyan
                    val px = (p.point.x * wPx).coerceIn(28f, wPx - 28f)
                    val py = (p.point.y * hPx).coerceIn(150f, hPx - 260f)
                    val x = (px - 52f).coerceIn(12f, wPx - 116f).roundToInt()
                    val y = (py + 22.dp.value * density.density).coerceIn(160f, hPx - 255f).roundToInt()
                    val prefix = when (p.offscreenDirection) {
                        -1 -> "◂ "
                        1 -> "▸ "
                        else -> "◆ "
                    }
                    Surface(
                        color = Color(0xDD0B0F14),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .offset { IntOffset(x, y) }
                            .border(1.dp, col.copy(alpha = 0.85f * pulse), RoundedCornerShape(999.dp))
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onSelectPin(pin) }
                    ) {
                        Text(
                            text = "$prefix${pin.score} · ${SubjectFramingSolver.formatZoom(pin.zoomRatio)}x",
                            color = col,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                // Plain-English hint + 1-tap Clear Pins chip
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 186.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = Color(0xCC0D1117),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.border(1.dp, CameraCyan.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                    ) {
                        Text(
                            text = if (nearest != null && abs(nearest.second.yawDeltaDeg) < 12f) {
                                "Tap ◆ pin to lock on"
                            } else {
                                "Turn phone toward ◆ pin"
                            },
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        color = CameraSurface,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onClearPins() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Clear Pins", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(Icons.Outlined.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                        }
                    }
                }
            }
        }

        HunterMode.MISSION -> {
            val mission = state.activeMission ?: return
            val locked = mission.isLocked
            val color = if (locked) CameraEmerald else CameraCyan
            Box(modifier = modifier.fillMaxSize()) {
                // Telescoping framing target box + directional guidance arrow
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val zoomErr = kotlin.math.abs(currentZoomRatio - mission.targetZoomRatio)
                    val scaleHint = (mission.targetZoomRatio / currentZoomRatio.coerceAtLeast(0.5f)).coerceIn(0.45f, 1.0f)
                    val boxW = size.width * (if (locked) 0.78f else (0.78f * scaleHint).coerceIn(0.40f, 0.84f))
                    val boxH = size.height * (if (locked) 0.62f else (0.62f * scaleHint).coerceIn(0.32f, 0.68f))
                    val left = (size.width - boxW) * 0.5f
                    val top = (size.height - boxH) * 0.5f
                    val dash = PathEffect.dashPathEffect(floatArrayOf(16f, 10f), 0f)
                    drawRoundRect(
                        color = color.copy(alpha = if (locked) 0.95f else 0.75f * pulse),
                        topLeft = Offset(left, top),
                        size = Size(boxW, boxH),
                        cornerRadius = CornerRadius(14f, 14f),
                        style = Stroke(width = 2.dp.toPx(), pathEffect = if (locked) null else dash)
                    )

                    // Directional yaw arrow when aiming back toward a 360° pin
                    if (mission.isFrom360 && !locked && kotlin.math.abs(yawDeltaDeg) > 4f) {
                        val dir = if (yawDeltaDeg > 0f) 1f else -1f
                        val cy = size.height * 0.5f
                        val startX = size.width * 0.5f - dir * 18.dp.toPx()
                        val endX = size.width * 0.5f + dir * 24.dp.toPx()
                        val p = Path().apply {
                            moveTo(startX, cy)
                            lineTo(endX, cy)
                            moveTo(endX - dir * 10.dp.toPx(), cy - 9.dp.toPx())
                            lineTo(endX, cy)
                            lineTo(endX - dir * 10.dp.toPx(), cy + 9.dp.toPx())
                        }
                        drawPath(p, color, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round))
                    }
                    // Silence unused warning if pitch small
                    @Suppress("UNUSED_EXPRESSION")
                    zoomErr + pitchDeltaDeg
                }

                // Mission action bar: status + 1-tap Match Zoom + Cancel Mission
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 176.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (locked) {
                            Surface(
                                color = Color(0xDD052E16),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.border(1.dp, CameraEmerald, RoundedCornerShape(999.dp))
                            ) {
                                Text(
                                    text = "SHOT LOCKED",
                                    color = CameraEmerald,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        } else if (kotlin.math.abs(currentZoomRatio - mission.targetZoomRatio) > 0.12f) {
                            Surface(
                                color = CameraSurface,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .border(1.dp, CameraEmerald.copy(alpha = 0.75f), RoundedCornerShape(999.dp))
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { onMatchZoom(mission.targetZoomRatio) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Outlined.ZoomIn, contentDescription = null, tint = CameraEmerald, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Match Zoom (${SubjectFramingSolver.formatZoom(mission.targetZoomRatio)}x)",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        Surface(
                            color = Color(0xCC111827),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(999.dp))
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onCancelMission() }
                        ) {
                            Text(
                                text = "Cancel Mission",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.cameracoach.director.SubjectFramingSolver
import com.personal.cameracoach.hunter.CandidateCrop
import com.personal.cameracoach.hunter.HunterMode
import com.personal.cameracoach.hunter.HunterUiState
import com.personal.cameracoach.hunter.ScoutPin
import com.personal.cameracoach.ui.theme.CameraCyan
import com.personal.cameracoach.ui.theme.CameraEmerald
import com.personal.cameracoach.ui.theme.CameraSurface
import kotlin.math.roundToInt

/**
 * Renders all Milestone 5 Shot Hunter overlays over the viewfinder:
 * - Mode A (**Instant Frame Hunt**): softly dimmed frozen snapshot + top 2–3 glowing selectable rectangles.
 * - Mode B (**360° Room Scout**): circular sweep progress ring, then floating 3D diamond pins.
 * - **Live Lock-On Mission**: telescoping framing target box + directional guidance arrow +
 *   1-tap `Match Zoom (X.Xx)` + emerald `SHOT LOCKED`.
 */
@Composable
fun ShotHunterOverlay(
    state: HunterUiState,
    currentZoomRatio: Float,
    yawDeltaDeg: Float,
    pitchDeltaDeg: Float,
    onSelectCrop: (CandidateCrop) -> Unit,
    onDismissHunt: () -> Unit,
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

                // Bottom bar inside frozen hunt
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 140.dp),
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
                                state.statusText ?: "Scoring crops…"
                            } else if (state.usedEmbeddingModel) {
                                "Tap a box · Editorial AI"
                            } else {
                                "Tap a box · Fast CV"
                            },
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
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
                    val radius = 78.dp.toPx()
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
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
                Surface(
                    color = CameraSurface,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .border(1.dp, CameraCyan.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                ) {
                    Text(
                        text = if (state.isScoring) "Ranking…" else "Sweep 360° (${state.scoutKeyframeCount})",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
        }

        HunterMode.PINS_ACTIVE -> {
            val density = LocalDensity.current
            androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier.fillMaxSize()) {
                val wPx = with(density) { maxWidth.toPx() }
                val hPx = with(density) { maxHeight.toPx() }

                state.pins.forEach { pin ->
                    val pt = pin.screenPoint ?: return@forEach
                    val col = if (pin.isVisibleInView) CameraEmerald else CameraCyan
                    val x = (pt.x * wPx - 56f).coerceIn(12f, wPx - 124f).roundToInt()
                    val y = (pt.y * hPx - 20f).coerceIn(140f, hPx - 260f).roundToInt()
                    val prefix = when (pin.offscreenDirection) {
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
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                // 1-tap Clear Pins chip
                Surface(
                    color = CameraSurface,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 178.dp)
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

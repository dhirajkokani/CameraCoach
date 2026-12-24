package com.personal.cameracoach.ui.camera

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.cameracoach.sensor.LevelMode
import com.personal.cameracoach.sensor.LevelState
import com.personal.cameracoach.ui.theme.CameraEmerald
import java.util.Locale
import kotlin.math.abs

/**
 * Displays either a standard horizon line (upright/landscape) or a 2-axis crosshair/bubble target
 * (flat-lay when pointed down >60°). Turns emerald green when within 1.5 degrees of level.
 */
@Composable
fun LevelIndicator(
    levelState: LevelState,
    modifier: Modifier = Modifier
) {
    if (!levelState.hasReading) return

    val activeColor by animateColorAsState(
        targetValue = if (levelState.isLevel) CameraEmerald else Color.White.copy(alpha = 0.88f),
        label = "levelColor"
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        when (levelState.mode) {
            LevelMode.HORIZON -> HorizonLevelOverlay(
                tiltDeg = levelState.horizonTiltDeg,
                isLevel = levelState.isLevel,
                color = activeColor
            )

            LevelMode.FLAT_LAY -> FlatLayLevelOverlay(
                bubbleX = levelState.bubbleX,
                bubbleY = levelState.bubbleY,
                tiltDeg = levelState.flatLayTiltDeg,
                isLevel = levelState.isLevel,
                color = activeColor
            )
        }
    }
}

@Composable
private fun HorizonLevelOverlay(
    tiltDeg: Float,
    isLevel: Boolean,
    color: Color
) {
    val smoothedTilt by animateFloatAsState(
        targetValue = tiltDeg,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "horizonTilt"
    )

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(modifier = Modifier.size(width = 220.dp, height = 64.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val referenceHalf = size.width * 0.44f
            val tickLen = 10.dp.toPx()

            // Fixed outer reference ticks
            drawLine(
                color = Color.White.copy(alpha = 0.55f),
                start = Offset(center.x - referenceHalf, center.y),
                end = Offset(center.x - referenceHalf + tickLen, center.y),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color.White.copy(alpha = 0.55f),
                start = Offset(center.x + referenceHalf - tickLen, center.y),
                end = Offset(center.x + referenceHalf, center.y),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            // Fixed tiny center dot
            drawCircle(
                color = color.copy(alpha = 0.9f),
                radius = 2.5.dp.toPx(),
                center = center
            )

            // Rotating horizon bar stays aligned with the real-world horizon.
            // Positive roll (top tilted right/CW) rotates the world line counter-clockwise (-angle).
            val barHalf = size.width * 0.30f
            val gap = 14.dp.toPx()
            rotate(degrees = -smoothedTilt, pivot = center) {
                val stroke = if (isLevel) 2.5.dp.toPx() else 2.dp.toPx()
                drawLine(
                    color = Color.Black.copy(alpha = 0.35f),
                    start = Offset(center.x - barHalf, center.y),
                    end = Offset(center.x - gap, center.y),
                    strokeWidth = stroke + 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color.Black.copy(alpha = 0.35f),
                    start = Offset(center.x + gap, center.y),
                    end = Offset(center.x + barHalf, center.y),
                    strokeWidth = stroke + 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = color,
                    start = Offset(center.x - barHalf, center.y),
                    end = Offset(center.x - gap, center.y),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = color,
                    start = Offset(center.x + gap, center.y),
                    end = Offset(center.x + barHalf, center.y),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }
        }

        AnglePill(
            text = String.format(Locale.US, "%.1f°", abs(tiltDeg)),
            isLevel = isLevel
        )
    }
}

@Composable
private fun FlatLayLevelOverlay(
    bubbleX: Float,
    bubbleY: Float,
    tiltDeg: Float,
    isLevel: Boolean,
    color: Color
) {
    val smoothX by animateFloatAsState(
        targetValue = bubbleX,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "bubbleX"
    )
    val smoothY by animateFloatAsState(
        targetValue = bubbleY,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "bubbleY"
    )

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(modifier = Modifier.size(156.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = size.minDimension * 0.44f
            val innerTargetRadius = 15.dp.toPx()
            val bubbleRadius = 11.dp.toPx()
            val crossHalf = outerRadius * 0.85f

            // Outer boundary ring
            drawCircle(
                color = Color.White.copy(alpha = 0.25f),
                radius = outerRadius,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Fixed crosshair
            drawLine(
                color = Color.White.copy(alpha = 0.45f),
                start = Offset(center.x - crossHalf, center.y),
                end = Offset(center.x + crossHalf, center.y),
                strokeWidth = 1.25.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color.White.copy(alpha = 0.45f),
                start = Offset(center.x, center.y - crossHalf),
                end = Offset(center.x, center.y + crossHalf),
                strokeWidth = 1.25.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Center target ring
            drawCircle(
                color = color,
                radius = innerTargetRadius,
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )

            // Moving bubble offset
            val maxTravel = outerRadius - bubbleRadius - 4.dp.toPx()
            val bubbleCenter = Offset(
                x = center.x + smoothX * maxTravel,
                y = center.y + smoothY * maxTravel
            )

            // Shadow ring for visibility over bright surfaces
            drawCircle(
                color = Color.Black.copy(alpha = 0.35f),
                radius = bubbleRadius + 2.dp.toPx(),
                center = bubbleCenter
            )
            drawCircle(
                color = color.copy(alpha = if (isLevel) 0.90f else 0.72f),
                radius = bubbleRadius,
                center = bubbleCenter
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.55f),
                radius = bubbleRadius * 0.32f,
                center = Offset(
                    x = bubbleCenter.x - bubbleRadius * 0.28f,
                    y = bubbleCenter.y - bubbleRadius * 0.28f
                )
            )
        }

        Spacer(modifier = Modifier.height(4.dp))
        AnglePill(
            text = String.format(Locale.US, "FLAT %.1f°", tiltDeg),
            isLevel = isLevel
        )
    }
}

@Composable
private fun AnglePill(
    text: String,
    isLevel: Boolean
) {
    val bgColor = if (isLevel) {
        CameraEmerald.copy(alpha = 0.22f)
    } else {
        Color.Black.copy(alpha = 0.45f)
    }
    val textColor = if (isLevel) CameraEmerald else Color.White.copy(alpha = 0.92f)

    Text(
        text = text,
        color = textColor,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.4.sp,
        modifier = Modifier
            .background(bgColor, RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    )
}

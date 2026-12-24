package com.personal.cameracoach.ui.camera

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.personal.cameracoach.camera.FocusIndicatorState
import com.personal.cameracoach.ui.theme.CameraAmber

@Composable
fun RuleOfThirdsGrid(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val lineColor = Color.White.copy(alpha = 0.34f)
        val shadowColor = Color.Black.copy(alpha = 0.22f)
        val stroke = 1.dp.toPx()

        val xPositions = listOf(w / 3f, w * 2f / 3f)
        val yPositions = listOf(h / 3f, h * 2f / 3f)

        xPositions.forEach { x ->
            drawLine(shadowColor, Offset(x, 0f), Offset(x, h), strokeWidth = stroke + 1.dp.toPx())
            drawLine(lineColor, Offset(x, 0f), Offset(x, h), strokeWidth = stroke)
        }
        yPositions.forEach { y ->
            drawLine(shadowColor, Offset(0f, y), Offset(w, y), strokeWidth = stroke + 1.dp.toPx())
            drawLine(lineColor, Offset(0f, y), Offset(w, y), strokeWidth = stroke)
        }
    }
}

@Composable
fun FocusReticleOverlay(
    focusIndicator: FocusIndicatorState?,
    modifier: Modifier = Modifier
) {
    if (focusIndicator == null) return

    val scale = remember(focusIndicator.id) { Animatable(1.35f) }
    val alpha = remember(focusIndicator.id) { Animatable(1f) }

    LaunchedEffect(focusIndicator.id) {
        scale.animateTo(targetValue = 1.0f, animationSpec = tween(durationMillis = 180))
        alpha.animateTo(targetValue = 0.65f, animationSpec = tween(durationMillis = 500))
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val center = Offset(focusIndicator.x, focusIndicator.y)
        val radius = 34.dp.toPx() * scale.value
        val strokeWidth = 2.dp.toPx()

        drawCircle(
            color = Color.Black.copy(alpha = 0.35f * alpha.value),
            radius = radius,
            center = center,
            style = Stroke(width = strokeWidth + 2.dp.toPx())
        )
        drawCircle(
            color = CameraAmber.copy(alpha = alpha.value),
            radius = radius,
            center = center,
            style = Stroke(width = strokeWidth)
        )
        drawCircle(
            color = CameraAmber.copy(alpha = alpha.value),
            radius = 2.5.dp.toPx(),
            center = center
        )
    }
}

@Composable
fun ShutterFlashOverlay(
    flashTick: Long,
    modifier: Modifier = Modifier
) {
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(flashTick) {
        if (flashTick > 0L) {
            alpha.snapTo(0.65f)
            alpha.animateTo(0f, animationSpec = tween(durationMillis = 170))
        }
    }

    if (alpha.value > 0.01f) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.White.copy(alpha = alpha.value))
        )
    }
}

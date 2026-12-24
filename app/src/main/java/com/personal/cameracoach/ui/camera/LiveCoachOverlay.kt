package com.personal.cameracoach.ui.camera

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CenterFocusWeak
import androidx.compose.material.icons.outlined.RotateLeft
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.cameracoach.coach.CoachMode
import com.personal.cameracoach.coach.CoachTip
import com.personal.cameracoach.coach.TipArrow
import com.personal.cameracoach.coach.TipCategory
import com.personal.cameracoach.ui.theme.CameraAmber
import com.personal.cameracoach.ui.theme.CameraEmerald
import com.personal.cameracoach.ui.theme.CameraSurface

@Composable
fun CoachModeSelector(
    selectedMode: CoachMode,
    onSelectMode: (CoachMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = CameraSurface,
        shape = RoundedCornerShape(999.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CoachMode.entries.forEach { mode ->
                val isSelected = mode == selectedMode
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) CameraEmerald else Color.Transparent,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "modeChipBg"
                )
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) Color(0xFF052E16) else Color.White.copy(alpha = 0.85f),
                    label = "modeChipText"
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(bgColor)
                        .clickable { onSelectMode(mode) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = mode.label,
                        color = textColor,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun LiveCoachTipPill(
    tip: CoachTip?,
    autoShutterEnabled: Boolean,
    autoShutterProgress: Float,
    modifier: Modifier = Modifier
) {
    if (tip == null) return

    val isReady = tip.isReady
    val containerColor by animateColorAsState(
        targetValue = when {
            isReady -> CameraEmerald.copy(alpha = 0.92f)
            tip.category == TipCategory.LIGHTING -> Color(0xDD7C2D12)
            tip.category == TipCategory.CUTOFF -> Color(0xDD991B1B)
            else -> Color(0xDD111827)
        },
        label = "tipBg"
    )
    val contentColor = if (isReady) Color(0xFF052E16) else Color.White
    val iconTint = when {
        isReady -> Color(0xFF052E16)
        tip.category == TipCategory.LIGHTING || tip.category == TipCategory.TILT -> CameraAmber
        else -> Color.White
    }

    val progress by animateFloatAsState(
        targetValue = autoShutterProgress,
        label = "readyHold"
    )

    val labelText = if (isReady && autoShutterEnabled && progress > 0.02f) {
        "Ready · capturing…"
    } else {
        tip.message
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(999.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val icon = tipArrowIcon(tip.arrow)
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = labelText,
                color = contentColor,
                fontSize = 14.sp,
                fontWeight = if (isReady) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

private fun tipArrowIcon(arrow: TipArrow): ImageVector? = when (arrow) {
    TipArrow.NONE -> null
    TipArrow.LEFT -> Icons.AutoMirrored.Outlined.ArrowBack
    TipArrow.RIGHT -> Icons.AutoMirrored.Outlined.ArrowForward
    TipArrow.UP -> Icons.Outlined.ArrowUpward
    TipArrow.DOWN -> Icons.Outlined.ArrowDownward
    TipArrow.ROTATE_LEFT -> Icons.Outlined.RotateLeft
    TipArrow.ROTATE_RIGHT -> Icons.Outlined.RotateRight
    TipArrow.BACK -> Icons.Outlined.UnfoldLess
    TipArrow.CLOSER -> Icons.Outlined.UnfoldMore
    TipArrow.STEADY -> Icons.Outlined.CenterFocusWeak
    TipArrow.CHECK -> Icons.Outlined.CheckCircle
}

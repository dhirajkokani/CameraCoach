package com.personal.cameracoach.ui.director

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.cameracoach.ui.theme.CameraAmber
import com.personal.cameracoach.ui.theme.CameraCrimson
import com.personal.cameracoach.ui.theme.CameraCyan
import com.personal.cameracoach.ui.theme.CameraEmerald

private data class LegendItem(
    val color: Color,
    val badge: String,
    val title: String,
    val meaning: String
)

private val LEGEND_ITEMS = listOf(
    LegendItem(Color.White, "[  ]", "Subject brackets", "Shows what CameraCoach locked onto. Tap any person or object to lock it manually."),
    LegendItem(Color.White, "□", "Dashed box — Aim here", "Move or zoom until your subject fits inside. Both turn green (Perfect!) when framed and level."),
    LegendItem(CameraEmerald, "✓", "Green LOCKED / Auto", "Shot fits nicely! With Auto ON, the camera snaps the photo automatically after a brief steady hold."),
    LegendItem(CameraCrimson, "✕", "Red X — Distraction", "A bright object or edge is pulling eyes away from your subject. Zoom or pan to crop it out."),
    LegendItem(CameraCyan, "⌜ ⌝", "Cyan corners — Frame", "A doorway, window, or arch found. Use it as a natural frame around your subject."),
    LegendItem(CameraCyan, "│ │", "Vertical rails — Keep upright", "Tilt phone slightly until the lines turn green so walls stand straight."),
    LegendItem(CameraCyan, "• ○", "Dot & ring — Align lines", "Leading lines meet at the dot. Aim so the dot sits inside the hollow ring."),
    LegendItem(Color.White, "● ○", "Balance dot & ring", "Shows visual weight in empty scenes. Shift slightly to put the dot inside the ring."),
    LegendItem(Color.White, "──", "Bottom seesaw (L / R)", "Weighs left vs. right side of the frame. Turns green when balanced."),
    LegendItem(CameraAmber, "◐", "Amber edge glow", "Shows the brightest light direction. If curved arrow appears, turn slightly for side-light."),
    LegendItem(CameraCyan, "◆", "360° Scout pins", "Floating AR spots found during a 360° sweep. Turn toward a diamond and tap it to lock on.")
)

@Composable
fun HudLegendSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = Color(0xF011161D),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 48.dp)
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
                .clickable(enabled = false) {}
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "HUD Visual Guide",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "What every line, box, and dot means",
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 12.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .clickable { onDismiss() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close guide",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                LEGEND_ITEMS.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .width(42.dp)
                                .height(26.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(item.color.copy(alpha = 0.14f))
                                .border(1.dp, item.color.copy(alpha = 0.45f), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = item.badge,
                                color = item.color,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = item.meaning,
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

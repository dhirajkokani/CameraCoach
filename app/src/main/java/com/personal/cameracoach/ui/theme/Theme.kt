package com.personal.cameracoach.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val CameraEmerald = Color(0xFF4ADE80)
val CameraAmber = Color(0xFFFBBF24)
val CameraScrim = Color(0x99000000)
val CameraSurface = Color(0xCC121418)
val CameraOnDark = Color(0xFFF8FAFC)
val CameraMuted = Color(0xFFCBD5E1)

private val CameraCoachColorScheme = darkColorScheme(
    primary = CameraEmerald,
    onPrimary = Color(0xFF052E16),
    secondary = CameraAmber,
    onSecondary = Color(0xFF1F1600),
    background = Color.Black,
    onBackground = CameraOnDark,
    surface = Color(0xFF111318),
    onSurface = CameraOnDark,
    surfaceVariant = Color(0xFF1E222A),
    onSurfaceVariant = CameraMuted
)

@Composable
fun CameraCoachTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CameraCoachColorScheme,
        content = content
    )
}

package com.nexus.studiorecorder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val NexusBgLight = Color(0xFFF5F3FF)
val NexusCardLight = Color(0xFFFFFFFF)
val NexusPurple = Color(0xFF6D28D9)
val NexusPurpleLight = Color(0xFF8B5CF6)
val NexusIndigo = Color(0xFF1E1B4B)
val NexusSubtext = Color(0xFF64748B)
val NexusIconTintBg = Color(0xFFEDE9FE)
val NexusRedDot = Color(0xFFFB7185)

val NexusPurpleGradient = Brush.linearGradient(
    colors = listOf(Color(0xFF9333EA), Color(0xFF6D28D9), Color(0xFF4F46E5))
)

@Composable
fun NexusTheme(darkTheme: Boolean = false, content: @Composable () -> Unit) {
    val colors = if (darkTheme) {
        darkColorScheme(
            primary = NexusPurpleLight,
            background = Color(0xFF0F1020),
            surface = Color(0xFF1B1C31),
            onBackground = Color(0xFFF8FAFC),
            onSurface = Color(0xFFF8FAFC)
        )
    } else {
        lightColorScheme(
            primary = NexusPurple,
            background = NexusBgLight,
            surface = NexusCardLight,
            onBackground = NexusIndigo,
            onSurface = NexusIndigo
        )
    }
    MaterialTheme(colorScheme = colors, content = content)
}

@Composable
fun NexusBrandLogo(compact: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(if (compact) 30.dp else 38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(NexusPurpleGradient),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "N",
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = if (compact) 16.sp else 20.sp
            )
        }
        Spacer(Modifier.width(8.dp))
        Column {
            Text(
                text = "NEXUS",
                fontWeight = FontWeight.ExtraBold,
                fontSize = if (compact) 14.sp else 18.sp,
                color = MaterialTheme.colorScheme.onBackground,
                letterSpacing = 1.2.sp
            )
            Text(
                text = "STUDIO RECORDER",
                fontWeight = FontWeight.SemiBold,
                fontSize = if (compact) 8.sp else 10.sp,
                color = NexusPurple,
                letterSpacing = 1.sp
            )
        }
    }
}

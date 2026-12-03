package com.dave.futurepc.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Минимализм: чёрное на белом
val Ink = Color(0xFF0A0A0A)
val Ink2 = Color(0xFF3A3A3A)
val Mute = Color(0xFF8A8A8A)
val Line = Color(0xFFE6E6E6)
val Soft = Color(0xFFF5F5F5)
val Paper = Color.White
val Dashed = Color(0xFFBBBBBB)

private val Square = RoundedCornerShape(0.dp)

val Mono = FontFamily.Monospace

object T {
    val brand = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, letterSpacing = (-0.8).sp, color = Ink)
    val h1 = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, letterSpacing = (-1.2).sp, color = Ink)
    val h2 = TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = (-0.6).sp, color = Ink)
    val title = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 15.sp, letterSpacing = (-0.2).sp, color = Ink)
    val body = TextStyle(fontSize = 14.sp, color = Ink2, lineHeight = 19.sp)
    val small = TextStyle(fontSize = 12.sp, color = Mute)
    val caps = TextStyle(fontSize = 10.sp, letterSpacing = 1.2.sp, color = Mute, fontWeight = FontWeight.Medium)
    val code = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 0.5.sp, color = Ink)
    val price = TextStyle(fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = (-0.4).sp, color = Ink)
}

@Composable
fun FuturePcTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Ink, onPrimary = Paper, secondary = Ink, onSecondary = Paper,
            background = Paper, onBackground = Ink, surface = Paper, onSurface = Ink,
            surfaceVariant = Soft, onSurfaceVariant = Ink2, outline = Ink, outlineVariant = Line,
            surfaceContainer = Paper, surfaceContainerLow = Paper, surfaceContainerHigh = Paper,
            surfaceContainerHighest = Soft, surfaceContainerLowest = Paper,
            inverseSurface = Ink, inverseOnSurface = Paper, error = Ink,
        ),
        shapes = Shapes(Square, Square, Square, Square, Square),
        typography = Typography(),
        content = content,
    )
}

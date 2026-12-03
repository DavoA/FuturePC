package com.dave.futurepc.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Палитра: минимализм чёрное на белом, а в тёмной теме — белое на чёрном.
 * Цвета — свойства с геттерами: при переключении темы всё, что их читает, перерисуется.
 */
object Palette {
    var dark by mutableStateOf(false)
}

val Ink: Color get() = if (Palette.dark) Color(0xFFF2F2F2) else Color(0xFF0A0A0A)
val Ink2: Color get() = if (Palette.dark) Color(0xFFBDBDBD) else Color(0xFF3A3A3A)
val Mute: Color get() = if (Palette.dark) Color(0xFF8A8A8A) else Color(0xFF8A8A8A)
val Line: Color get() = if (Palette.dark) Color(0xFF2A2A2A) else Color(0xFFE6E6E6)
val Soft: Color get() = if (Palette.dark) Color(0xFF161616) else Color(0xFFF5F5F5)
val Paper: Color get() = if (Palette.dark) Color(0xFF0A0A0A) else Color.White
val Dashed: Color get() = if (Palette.dark) Color(0xFF555555) else Color(0xFFBBBBBB)
val Grid: Color get() = if (Palette.dark) Color(0xFF262626) else Color(0xFFDADADA)

private val Square = RoundedCornerShape(0.dp)

val Mono = FontFamily.Monospace

object T {
    val brand get() = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, letterSpacing = (-0.8).sp, color = Ink)
    val h1 get() = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, letterSpacing = (-1.2).sp, color = Ink)
    val h2 get() = TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = (-0.6).sp, color = Ink)
    val title get() = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 15.sp, letterSpacing = (-0.2).sp, color = Ink)
    val body get() = TextStyle(fontSize = 14.sp, color = Ink2, lineHeight = 19.sp)
    val small get() = TextStyle(fontSize = 12.sp, color = Mute)
    val caps get() = TextStyle(fontSize = 10.sp, letterSpacing = 1.2.sp, color = Mute, fontWeight = FontWeight.Medium)
    val code get() = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 0.5.sp, color = Ink)
    val price get() = TextStyle(fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = (-0.4).sp, color = Ink)
}

@Composable
fun FuturePcTheme(content: @Composable () -> Unit) {
    val scheme = if (Palette.dark) darkColorScheme(
        primary = Ink, onPrimary = Paper, secondary = Ink, onSecondary = Paper,
        background = Paper, onBackground = Ink, surface = Paper, onSurface = Ink,
        surfaceVariant = Soft, onSurfaceVariant = Ink2, outline = Ink, outlineVariant = Line,
        surfaceContainer = Paper, surfaceContainerLow = Paper, surfaceContainerHigh = Paper,
        surfaceContainerHighest = Soft, surfaceContainerLowest = Paper,
        inverseSurface = Ink, inverseOnSurface = Paper, error = Ink,
    ) else lightColorScheme(
        primary = Ink, onPrimary = Paper, secondary = Ink, onSecondary = Paper,
        background = Paper, onBackground = Ink, surface = Paper, onSurface = Ink,
        surfaceVariant = Soft, onSurfaceVariant = Ink2, outline = Ink, outlineVariant = Line,
        surfaceContainer = Paper, surfaceContainerLow = Paper, surfaceContainerHigh = Paper,
        surfaceContainerHighest = Soft, surfaceContainerLowest = Paper,
        inverseSurface = Ink, inverseOnSurface = Paper, error = Ink,
    )
    MaterialTheme(
        colorScheme = scheme,
        shapes = Shapes(Square, Square, Square, Square, Square),
        typography = Typography(),
        content = content,
    )
}

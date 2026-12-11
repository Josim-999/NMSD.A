package com.nmsd.clipforge.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Brand = Color(0xFF7C3AED)
val BrandPink = Color(0xFFEC4899)
val Bg = Color(0xFF0B0B12)
val Surface1 = Color(0xFF14141F)
val Surface2 = Color(0xFF1C1C2B)
val Muted = Color(0xFF9CA3AF)
val Good = Color(0xFF22C55E)
val Warn = Color(0xFFF59E0B)
val Bad = Color(0xFFEF4444)
val YtRed = Color(0xFFFF0033)
val BrandGradient = Brush.linearGradient(listOf(Brand, BrandPink))

private val scheme = darkColorScheme(
    primary = Brand, onPrimary = Color.White,
    secondary = BrandPink, onSecondary = Color.White,
    background = Bg, onBackground = Color.White,
    surface = Surface1, onSurface = Color.White,
    surfaceVariant = Surface2, onSurfaceVariant = Color(0xFFD1D5DB),
    surfaceContainer = Surface1, surfaceContainerHigh = Surface2, surfaceContainerHighest = Color(0xFF26263A),
    outline = Color(0xFF3A3A52), error = Bad,
)

private val type = Typography(
    headlineMedium = TextStyle(fontWeight = FontWeight.Black, fontSize = 26.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
)

@Composable
fun ClipForgeTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = scheme, typography = type, content = content)

package com.acousticlab.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val SlateBg = Color(0xFF0B1117)
val SlateSurface = Color(0xFF121B24)
val SlateCard = Color(0xFF182430)
val SlateBorder = Color(0xFF253445)
val CyanAccent = Color(0xFF22D3EE)
val AmberAccent = Color(0xFFF59E0B)
val EmeraldPass = Color(0xFF10B981)
val RoseAlert = Color(0xFFF43F5E)
val TextPrimary = Color(0xFFF1F5F9)
val TextSecondary = Color(0xFF94A3B8)

private val AcousticDarkColorScheme = darkColorScheme(
    primary = CyanAccent,
    onPrimary = Color(0xFF052028),
    secondary = AmberAccent,
    onSecondary = Color(0xFF2B1900),
    tertiary = EmeraldPass,
    background = SlateBg,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateCard,
    onSurfaceVariant = TextSecondary,
    outline = SlateBorder,
    error = RoseAlert,
    onError = Color.White
)

private val AcousticTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        color = TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        color = TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = TextSecondary
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        color = TextPrimary
    )
)

@Composable
fun AcousticLabTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AcousticDarkColorScheme,
        typography = AcousticTypography,
        content = content
    )
}

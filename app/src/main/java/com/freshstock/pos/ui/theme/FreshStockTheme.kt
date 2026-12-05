package com.freshstock.pos.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

object FreshStockColors {
    val NavyDark = Color(0xFF0F2544)
    val NavyMid = Color(0xFF1A365D)
    val NavyMuted = Color(0xFF93A8C7)

    val GreenPrimary = Color(0xFF15803D)
    val GreenBright = Color(0xFF16A34A)
    val GreenTeal = Color(0xFF0E7490)
    val GreenSoft = Color(0xFFDCFCE7)
    val GreenOnSoft = Color(0xFF14532D)

    val BrandBurgundy = Color(0xFF7A1C24)
    val BrandCream = Color(0xFFFAF7F2)

    val Background = Color(0xFFEEF4F7)
    val BackdropStart = Color(0xFFEAF5F0)
    val BackdropMid = Color(0xFFF3F7FA)
    val BackdropEnd = Color(0xFFEBEFF9)
    val SurfaceWhite = Color(0xFFFFFFFF)
    val GlassSurface = Color(0xF7FFFFFF)
    val GlassTint = Color(0xDCEEF6F4)
    val SurfaceMuted = Color(0xFFF7FAFC)
    val BorderLight = Color(0xFFD8E3EC)
    val TextPrimary = Color(0xFF0F172A)
    val TextSecondary = Color(0xFF475569)

    val ErrorRed = Color(0xFFDC2626)
    val ErrorSoft = Color(0xFFFEE2E2)
    val WarningAmber = Color(0xFFB45309)
    val WarningSoft = Color(0xFFFEF3C7)

    val ScreenBackdropBrush: Brush
        get() = Brush.linearGradient(listOf(BackdropStart, BackdropMid, BackdropEnd))
}

private val FreshStockShapes = Shapes(
    extraSmall = ContinuousRoundedCornerShape(6.dp),
    small = ContinuousRoundedCornerShape(10.dp),
    medium = ContinuousRoundedCornerShape(16.dp),
    large = ContinuousRoundedCornerShape(22.dp),
    extraLarge = ContinuousRoundedCornerShape(28.dp)
)

private val FreshStockLightScheme = lightColorScheme(
    primary = FreshStockColors.GreenPrimary,
    onPrimary = Color.White,
    primaryContainer = FreshStockColors.GreenSoft,
    onPrimaryContainer = FreshStockColors.GreenOnSoft,
    secondary = FreshStockColors.NavyDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE2E8F0),
    onSecondaryContainer = FreshStockColors.NavyDark,
    background = FreshStockColors.Background,
    onBackground = FreshStockColors.TextPrimary,
    surface = FreshStockColors.SurfaceWhite,
    onSurface = FreshStockColors.TextPrimary,
    surfaceVariant = FreshStockColors.SurfaceMuted,
    onSurfaceVariant = FreshStockColors.TextSecondary,
    outline = FreshStockColors.BorderLight,
    error = FreshStockColors.ErrorRed,
    onError = Color.White,
    errorContainer = FreshStockColors.ErrorSoft,
    onErrorContainer = Color(0xFF7F1D1D)
)

@Composable
fun FreshStockTheme(
    fontScale: Float = 1.0f,
    content: @Composable () -> Unit
) {
    val currentDensity = LocalDensity.current
    val scaledDensity = Density(
        density = currentDensity.density,
        fontScale = (currentDensity.fontScale * fontScale).coerceIn(0.75f, 1.5f)
    )
    CompositionLocalProvider(LocalDensity provides scaledDensity) {
        MaterialTheme(
            colorScheme = FreshStockLightScheme,
            shapes = FreshStockShapes,
            content = content
        )
    }
}

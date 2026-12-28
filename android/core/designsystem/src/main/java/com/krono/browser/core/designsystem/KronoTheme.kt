package com.krono.browser.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Krono Browser Design Tokens
 *
 * Archetype: Precision Telemetry × Structured Modular Workbench.
 * Warm-carbon graphite surfaces + decisive Chrono Amber accent for long-running tasks.
 * Zero muddy navy, zero purple gradients, zero nested-card clutter.
 */
object KronoColors {
    val Canvas = Color(0xFF101110)
    val Surface = Color(0xFF161816)
    val SurfaceElevated = Color(0xFF1E211E)
    val SurfacePressed = Color(0xFF262A26)
    val Hairline = Color(0xFF2B2F2B)
    val HairlineStrong = Color(0xFF3C413C)

    val InkPrimary = Color(0xFFF2F2EE)
    val InkSecondary = Color(0xFFA0A69E)
    val InkMuted = Color(0xFF6E746D)

    // Signature brand & functional signals
    val ChronoAmber = Color(0xFFE89B2D)
    val ChronoAmberDim = Color(0xFF2B2010)
    val SignalEmerald = Color(0xFF34B87A)
    val SignalEmeraldDim = Color(0xFF11261C)
    val FrozenAsh = Color(0xFF7B837C)
    val FrozenAshDim = Color(0xFF1B1E1B)
    val AlertTerracotta = Color(0xFFDF5A49)
    val AlertTerracottaDim = Color(0xFF2D1614)
}

object KronoRadii {
    val Control = 6.dp
    val Surface = 10.dp
    val Sheet = 16.dp
    val Pill = 999.dp
}

object KronoType {
    val MonoData = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontFeatureSettings = "tnum",
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    )

    val MonoMetric = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontFeatureSettings = "tnum",
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 20.sp,
    )

    val SectionLabel = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        letterSpacing = 0.8.sp,
        lineHeight = 14.sp,
    )
}

private val KronoColorScheme = darkColorScheme(
    primary = KronoColors.ChronoAmber,
    onPrimary = Color(0xFF141008),
    secondary = KronoColors.SignalEmerald,
    onSecondary = Color(0xFF071910),
    background = KronoColors.Canvas,
    onBackground = KronoColors.InkPrimary,
    surface = KronoColors.Surface,
    onSurface = KronoColors.InkPrimary,
    surfaceVariant = KronoColors.SurfaceElevated,
    onSurfaceVariant = KronoColors.InkSecondary,
    outline = KronoColors.Hairline,
    outlineVariant = KronoColors.HairlineStrong,
    error = KronoColors.AlertTerracotta,
)

private val KronoTypography = Typography(
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.2).sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)

@Composable
fun KronoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KronoColorScheme,
        typography = KronoTypography,
        content = content,
    )
}

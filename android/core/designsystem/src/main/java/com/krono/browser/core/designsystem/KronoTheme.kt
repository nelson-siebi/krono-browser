package com.krono.browser.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Krono Browser Flagship v2 Design Tokens (Adaptive Dark & Light).
 *
 * Inspired by One UI 8.5 / Material 3 Expressive / Arc / Opera One:
 * layered surfaces, floating pill geometry, generous squircle radii,
 * crisp iconography, and decisive functional accents.
 */
@Immutable
data class KronoPalette(
    val isDark: Boolean,
    val canvas: Color,
    val surface: Color,
    val surface2: Color,
    val surface3: Color,
    val glass: Color,
    val border: Color,
    val borderStrong: Color,
    val ink: Color,
    val ink2: Color,
    val ink3: Color,
    val accent: Color,
    val accentSoft: Color,
    val emerald: Color,
    val emeraldSoft: Color,
    val ice: Color,
    val iceSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
)

val KronoDarkPalette = KronoPalette(
    isDark = true,
    canvas = Color(0xFF090B10),
    surface = Color(0xFF12161F),
    surface2 = Color(0xFF1A202D),
    surface3 = Color(0xFF232B3B),
    glass = Color(0xEB141923),
    border = Color(0x16FFFFFF),
    borderStrong = Color(0x28FFFFFF),
    ink = Color(0xFFF6F8FC),
    ink2 = Color(0xFF98A4B8),
    ink3 = Color(0xFF667388),
    accent = Color(0xFF6366F1),
    accentSoft = Color(0x2B6366F1),
    emerald = Color(0xFF10B981),
    emeraldSoft = Color(0x2610B981),
    ice = Color(0xFF22D3EE),
    iceSoft = Color(0x2422D3EE),
    danger = Color(0xFFF43F5E),
    dangerSoft = Color(0x26F43F5E),
)

val KronoLightPalette = KronoPalette(
    isDark = false,
    canvas = Color(0xFFF5F7FB),
    surface = Color(0xFFFFFFFF),
    surface2 = Color(0xFFEDF1F8),
    surface3 = Color(0xFFE1E7F2),
    glass = Color(0xF2FFFFFF),
    border = Color(0x140F172A),
    borderStrong = Color(0x240F172A),
    ink = Color(0xFF0F172A),
    ink2 = Color(0xFF475569),
    ink3 = Color(0xFF7B879B),
    accent = Color(0xFF4F46E5),
    accentSoft = Color(0x1F4F46E5),
    emerald = Color(0xFF059669),
    emeraldSoft = Color(0x1F059669),
    ice = Color(0xFF0891B2),
    iceSoft = Color(0x1F0891B2),
    danger = Color(0xFFE11D48),
    dangerSoft = Color(0x1FE11D48),
)

val LocalKronoPalette = staticCompositionLocalOf { KronoDarkPalette }

object KronoThemeTokens {
    val colors: KronoPalette
        @Composable get() = LocalKronoPalette.current
}

/**
 * Backward-compatible alias used by feature modules; reads dynamically from [LocalKronoPalette]
 * or provides dark defaults where non-composable constants are referenced.
 */
object KronoColors {
    val Canvas: Color @Composable get() = LocalKronoPalette.current.canvas
    val Surface: Color @Composable get() = LocalKronoPalette.current.surface
    val SurfaceElevated: Color @Composable get() = LocalKronoPalette.current.surface2
    val SurfacePressed: Color @Composable get() = LocalKronoPalette.current.surface3
    val Glass: Color @Composable get() = LocalKronoPalette.current.glass
    val Hairline: Color @Composable get() = LocalKronoPalette.current.border
    val HairlineStrong: Color @Composable get() = LocalKronoPalette.current.borderStrong

    val InkPrimary: Color @Composable get() = LocalKronoPalette.current.ink
    val InkSecondary: Color @Composable get() = LocalKronoPalette.current.ink2
    val InkMuted: Color @Composable get() = LocalKronoPalette.current.ink3

    val ChronoAmber: Color @Composable get() = LocalKronoPalette.current.accent
    val ChronoAmberDim: Color @Composable get() = LocalKronoPalette.current.accentSoft
    val SignalEmerald: Color @Composable get() = LocalKronoPalette.current.emerald
    val SignalEmeraldDim: Color @Composable get() = LocalKronoPalette.current.emeraldSoft
    val FrozenIce: Color @Composable get() = LocalKronoPalette.current.ice
    val FrozenIceDim: Color @Composable get() = LocalKronoPalette.current.iceSoft
    val FrozenAsh: Color @Composable get() = LocalKronoPalette.current.ink3
    val AlertTerracotta: Color @Composable get() = LocalKronoPalette.current.danger
    val AlertTerracottaDim: Color @Composable get() = LocalKronoPalette.current.dangerSoft
}

object KronoRadii {
    val Control = 12.dp
    val Squircle = 18.dp
    val Card = 20.dp
    val Surface = 22.dp
    val Sheet = 28.dp
    val Pill = 999.dp
}

object KronoType {
    val MonoData = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontFeatureSettings = "tnum",
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
    )

    val MonoMetric = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontFeatureSettings = "tnum",
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    )

    val SectionLabel = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        letterSpacing = 0.6.sp,
        lineHeight = 14.sp,
    )
}

private val KronoTypography = Typography(
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.3).sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)

@Composable
fun KronoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) KronoDarkPalette else KronoLightPalette
    val materialScheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = Color(0xFF111111),
            secondary = palette.emerald,
            background = palette.canvas,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.surface2,
            onSurfaceVariant = palette.ink2,
            outline = palette.border,
            error = palette.danger,
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
            secondary = palette.emerald,
            background = palette.canvas,
            onBackground = palette.ink,
            surface = palette.surface,
            onSurface = palette.ink,
            surfaceVariant = palette.surface2,
            onSurfaceVariant = palette.ink2,
            outline = palette.border,
            error = palette.danger,
        )
    }

    CompositionLocalProvider(LocalKronoPalette provides palette) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = KronoTypography,
            content = content,
        )
    }
}

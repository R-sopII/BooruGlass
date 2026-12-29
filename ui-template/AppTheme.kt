package com.example.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Swiss-Editorial Glass & Kinetic UI — Portable Jetpack Compose Theme Template
 * Neutral Graphite Dark / Crisp Pure-White Editorial Light + Warm Amber Gold (#E79821)
 */
@Immutable
data class AppPalette(
    val isDark: Boolean,
    val bgCanvas: Color,
    val bgBase: Color,
    val bgSurface: Color,
    val bgElevated: Color,
    val bgHover: Color,
    val bgHeader: Color,
    val glassCapsule: Color,
    val glassPill: Color,
    val border: Color,
    val borderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val ctaBg: Color,
    val ctaText: Color,
    val accent: Color,
    val accentText: Color,
    val accentSoft: Color,
    val emerald: Color,
    val emeraldDark: Color,
    val emeraldText: Color,
    val emeraldSoft: Color,
    val sky: Color,
    val skySoft: Color,
    val amber: Color,
    val amberSoft: Color,
    val rose: Color,
    val roseText: Color,
    val roseSoft: Color
)

val DarkAppPalette = AppPalette(
    isDark = true,
    bgCanvas = Color(0xFF121317),
    bgBase = Color(0xFF17181D),
    bgSurface = Color(0xFF1D1E24),
    bgElevated = Color(0xFF25262D),
    bgHover = Color(0xFF2E3038),
    bgHeader = Color(0xFF16171C),
    glassCapsule = Color(0xE61D1E24),
    glassPill = Color(0xDD2E2F36),
    border = Color(0xFF2E3037),
    borderStrong = Color(0xFF43454E),
    textPrimary = Color(0xFFF4F4F6),
    textSecondary = Color(0xFFA1A3AA),
    textMuted = Color(0xFF6C6E76),
    ctaBg = Color(0xFFF4F4F6),
    ctaText = Color(0xFF111111),
    accent = Color(0xFFE79821),
    accentText = Color(0xFFF3B14A),
    accentSoft = Color(0x2BE79821),
    emerald = Color(0xFF28A745),
    emeraldDark = Color(0xFF1F8B39),
    emeraldText = Color(0xFF5CD67A),
    emeraldSoft = Color(0x2B28A745),
    sky = Color(0xFF38BDF8),
    skySoft = Color(0x2638BDF8),
    amber = Color(0xFFE79821),
    amberSoft = Color(0x2BE79821),
    rose = Color(0xFFE5484D),
    roseText = Color(0xFFFF8589),
    roseSoft = Color(0x2BE5484D)
)

val LightAppPalette = AppPalette(
    isDark = false,
    bgCanvas = Color(0xFFFFFFFF),
    bgBase = Color(0xFFFFFFFF),
    bgSurface = Color(0xFFFFFFFF),
    bgElevated = Color(0xFFF4F3F0),
    bgHover = Color(0xFFEAE8E3),
    bgHeader = Color(0xFFFFFFFF),
    glassCapsule = Color(0xE8ECECEA),
    glassPill = Color(0xEFFFFFFF),
    border = Color(0xFFE8E7E4),
    borderStrong = Color(0xFFD4D3CE),
    textPrimary = Color(0xFF111111),
    textSecondary = Color(0xFF5E6066),
    textMuted = Color(0xFF98999E),
    ctaBg = Color(0xFF111111),
    ctaText = Color(0xFFFFFFFF),
    accent = Color(0xFFE79821),
    accentText = Color(0xFFB8730B),
    accentSoft = Color(0x21E79821),
    emerald = Color(0xFF188038),
    emeraldDark = Color(0xFF136D2F),
    emeraldText = Color(0xFF188038),
    emeraldSoft = Color(0xFFE6F4EA),
    sky = Color(0xFF0284C7),
    skySoft = Color(0xFFE0F2FE),
    amber = Color(0xFFD48614),
    amberSoft = Color(0xFFFEF6E6),
    rose = Color(0xFFD93025),
    roseText = Color(0xFFC5221F),
    roseSoft = Color(0xFFFCE8E6)
)

val LocalAppPalette = staticCompositionLocalOf { DarkAppPalette }

object AppColors {
    val IsDark: Boolean @Composable @ReadOnlyComposable get() = LocalAppPalette.current.isDark
    val BgCanvas: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.bgCanvas
    val BgBase: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.bgBase
    val BgSurface: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.bgSurface
    val BgElevated: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.bgElevated
    val BgHover: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.bgHover
    val BgHeader: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.bgHeader
    val GlassCapsule: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.glassCapsule
    val GlassPill: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.glassPill
    val Border: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.border
    val BorderStrong: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.borderStrong
    val TextPrimary: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.textPrimary
    val TextSecondary: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.textSecondary
    val TextMuted: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.textMuted
    val CtaBg: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.ctaBg
    val CtaText: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.ctaText
    val Accent: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.accent
    val AccentText: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.accentText
    val AccentSoft: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.accentSoft
    val Emerald: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.emerald
    val EmeraldDark: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.emeraldDark
    val EmeraldText: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.emeraldText
    val EmeraldSoft: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.emeraldSoft
    val Sky: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.sky
    val SkySoft: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.skySoft
    val Amber: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.amber
    val AmberSoft: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.amberSoft
    val Rose: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.rose
    val RoseText: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.roseText
    val RoseSoft: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.roseSoft
}

@Composable
fun SwissEditorialTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val target = if (darkTheme) DarkAppPalette else LightAppPalette
    val animSpec = tween<Color>(durationMillis = 360)

    val animatedPalette = target.copy(
        bgCanvas = animateColorAsState(target.bgCanvas, animSpec, label = "bgCanvas").value,
        bgBase = animateColorAsState(target.bgBase, animSpec, label = "bgBase").value,
        bgSurface = animateColorAsState(target.bgSurface, animSpec, label = "bgSurface").value,
        bgElevated = animateColorAsState(target.bgElevated, animSpec, label = "bgElevated").value,
        bgHeader = animateColorAsState(target.bgHeader, animSpec, label = "bgHeader").value,
        glassCapsule = animateColorAsState(target.glassCapsule, animSpec, label = "glassCapsule").value,
        glassPill = animateColorAsState(target.glassPill, animSpec, label = "glassPill").value,
        border = animateColorAsState(target.border, animSpec, label = "border").value,
        borderStrong = animateColorAsState(target.borderStrong, animSpec, label = "borderStrong").value,
        textPrimary = animateColorAsState(target.textPrimary, animSpec, label = "textPrimary").value,
        textSecondary = animateColorAsState(target.textSecondary, animSpec, label = "textSecondary").value,
        ctaBg = animateColorAsState(target.ctaBg, animSpec, label = "ctaBg").value,
        ctaText = animateColorAsState(target.ctaText, animSpec, label = "ctaText").value
    )

    val materialScheme = if (darkTheme) {
        darkColorScheme(
            primary = animatedPalette.accent,
            onPrimary = Color.White,
            secondary = animatedPalette.emerald,
            onSecondary = Color.White,
            background = animatedPalette.bgCanvas,
            onBackground = animatedPalette.textPrimary,
            surface = animatedPalette.bgSurface,
            onSurface = animatedPalette.textPrimary,
            surfaceVariant = animatedPalette.bgElevated,
            onSurfaceVariant = animatedPalette.textSecondary,
            outline = animatedPalette.border,
            error = animatedPalette.rose
        )
    } else {
        lightColorScheme(
            primary = animatedPalette.accent,
            onPrimary = Color.White,
            secondary = animatedPalette.emerald,
            onSecondary = Color.White,
            background = animatedPalette.bgCanvas,
            onBackground = animatedPalette.textPrimary,
            surface = animatedPalette.bgSurface,
            onSurface = animatedPalette.textPrimary,
            surfaceVariant = animatedPalette.bgElevated,
            onSurfaceVariant = animatedPalette.textSecondary,
            outline = animatedPalette.border,
            error = animatedPalette.rose
        )
    }

    CompositionLocalProvider(LocalAppPalette provides animatedPalette) {
        MaterialTheme(
            colorScheme = materialScheme,
            content = content
        )
    }
}

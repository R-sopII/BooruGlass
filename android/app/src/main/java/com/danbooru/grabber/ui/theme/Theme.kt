package com.danbooru.grabber.ui.theme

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
    val roseSoft: Color,
    val purple: Color,
    // iOS 26 Liquid Glass material tokens (aligned with PC web/static/style.css)
    val lgBgTop: Color,
    val lgBgMid: Color,
    val lgBgBottom: Color,
    val lgPanelTop: Color,
    val lgPanelMid: Color,
    val lgPanelBottom: Color,
    val lgBorder: Color,
    val lgBorderStrong: Color,
    val lgSpecularTop: Color,
    val lgSpecularBottom: Color,
    val lgLensTop: Color,
    val lgLensMid: Color,
    val lgLensBottom: Color,
    val lgLensDragTop: Color,
    val lgLensDragMid: Color,
    val lgLensDragBottom: Color,
    val lgCyanRim: Color,
    val lgAmberRim: Color
)

/** Neutral graphite dark palette + warm amber gold (#E79821) + iOS 26 Liquid Glass */
val DarkAppPalette = AppPalette(
    isDark = true,
    bgCanvas = Color(0xFF121317),
    bgBase = Color(0xFF17181D),
    bgSurface = Color(0xFF1D1E24),
    bgElevated = Color(0xFF25262D),
    bgHover = Color(0xFF2E3038),
    bgHeader = Color(0xFF16171C),
    glassCapsule = Color(0xCC1A1C24),
    glassPill = Color(0x24FFFFFF),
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
    roseSoft = Color(0x2BE5484D),
    purple = Color(0xFFE79821),
    lgBgTop = Color(0x36FFFFFF),
    lgBgMid = Color(0xC2181A24),
    lgBgBottom = Color(0xDC11131B),
    lgPanelTop = Color(0x2AFFFFFF),
    lgPanelMid = Color(0xEB151720),
    lgPanelBottom = Color(0xF50E1017),
    lgBorder = Color(0x4CFFFFFF),
    lgBorderStrong = Color(0x82FFFFFF),
    lgSpecularTop = Color(0x94FFFFFF),
    lgSpecularBottom = Color(0x2AFFFFFF),
    lgLensTop = Color(0x60FFFFFF),
    lgLensMid = Color(0x22FFFFFF),
    lgLensBottom = Color(0x45E79821),
    lgLensDragTop = Color(0x7CFFFFFF),
    lgLensDragMid = Color(0x3678D7FF),
    lgLensDragBottom = Color(0x52E79821),
    lgCyanRim = Color(0x6678D4FF),
    lgAmberRim = Color(0x88E79821)
)

/** Crisp pure-white editorial light palette + warm amber gold (#E79821) + iOS 26 Liquid Glass */
val LightAppPalette = AppPalette(
    isDark = false,
    bgCanvas = Color(0xFFFFFFFF),
    bgBase = Color(0xFFFFFFFF),
    bgSurface = Color(0xFFFFFFFF),
    bgElevated = Color(0xFFF4F3F0),
    bgHover = Color(0xFFEAE8E3),
    bgHeader = Color(0xFFFFFFFF),
    glassCapsule = Color(0xD8F4F5FA),
    glassPill = Color(0x14111111),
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
    roseSoft = Color(0xFFFCE8E6),
    purple = Color(0xFFE79821),
    lgBgTop = Color(0xCCFFFFFF),
    lgBgMid = Color(0xB8F3F5FB),
    lgBgBottom = Color(0xCCE6EAF4),
    lgPanelTop = Color(0xF5FFFFFF),
    lgPanelMid = Color(0xEEF5F7FC),
    lgPanelBottom = Color(0xF5ECEFF7),
    lgBorder = Color(0xEBFFFFFF),
    lgBorderStrong = Color(0xFFFFFFFF),
    lgSpecularTop = Color(0xFFFFFFFF),
    lgSpecularBottom = Color(0x22121622),
    lgLensTop = Color(0xF2FFFFFF),
    lgLensMid = Color(0x98FFFFFF),
    lgLensBottom = Color(0x42E79821),
    lgLensDragTop = Color(0xFAFFFFFF),
    lgLensDragMid = Color(0x486ECEFF),
    lgLensDragBottom = Color(0x4CE79821),
    lgCyanRim = Color(0x7048C0FF),
    lgAmberRim = Color(0x7AE79821)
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
    val Purple: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.purple

    // iOS 26 Liquid Glass Material Accessors
    val LgBgTop: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.lgBgTop
    val LgBgMid: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.lgBgMid
    val LgBgBottom: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.lgBgBottom
    val LgPanelTop: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.lgPanelTop
    val LgPanelMid: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.lgPanelMid
    val LgPanelBottom: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.lgPanelBottom
    val LgBorder: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.lgBorder
    val LgBorderStrong: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.lgBorderStrong
    val LgSpecularTop: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.lgSpecularTop
    val LgSpecularBottom: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.lgSpecularBottom
    val LgLensTop: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.lgLensTop
    val LgLensMid: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.lgLensMid
    val LgLensBottom: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.lgLensBottom
    val LgLensDragTop: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.lgLensDragTop
    val LgLensDragMid: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.lgLensDragMid
    val LgLensDragBottom: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.lgLensDragBottom
    val LgCyanRim: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.lgCyanRim
    val LgAmberRim: Color @Composable @ReadOnlyComposable get() = LocalAppPalette.current.lgAmberRim

    @Composable
    @ReadOnlyComposable
    fun tagCategoryColor(category: Int): Color {
        val dark = LocalAppPalette.current.isDark
        return if (dark) {
            when (category) {
                1 -> Color(0xFFFF8589) // Artist
                3 -> Color(0xFFC79BFF) // Copyright
                4 -> Color(0xFF5CD67A) // Character
                5 -> Color(0xFF7DD3FC) // Meta
                else -> Color(0xFFF3B14A) // General
            }
        } else {
            when (category) {
                1 -> Color(0xFFC5221F)
                3 -> Color(0xFF7B2CBF)
                4 -> Color(0xFF188038)
                5 -> Color(0xFF0369A1)
                else -> Color(0xFFB8730B)
            }
        }
    }

    @Composable
    @ReadOnlyComposable
    fun ratingColor(rating: String): Color = when (rating.lowercase()) {
        "g" -> Emerald
        "s" -> Sky
        "q" -> Amber
        "e" -> Rose
        else -> TextMuted
    }
}

@Composable
fun DanbooruGrabberTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val target = if (darkTheme) DarkAppPalette else LightAppPalette
    val animSpec = tween<Color>(durationMillis = 360)

    val bgCanvas by animateColorAsState(target.bgCanvas, animSpec, label = "bgCanvas")
    val bgBase by animateColorAsState(target.bgBase, animSpec, label = "bgBase")
    val bgSurface by animateColorAsState(target.bgSurface, animSpec, label = "bgSurface")
    val bgElevated by animateColorAsState(target.bgElevated, animSpec, label = "bgElevated")
    val bgHeader by animateColorAsState(target.bgHeader, animSpec, label = "bgHeader")
    val glassCapsule by animateColorAsState(target.glassCapsule, animSpec, label = "glassCapsule")
    val glassPill by animateColorAsState(target.glassPill, animSpec, label = "glassPill")
    val border by animateColorAsState(target.border, animSpec, label = "border")
    val borderStrong by animateColorAsState(target.borderStrong, animSpec, label = "borderStrong")
    val textPrimary by animateColorAsState(target.textPrimary, animSpec, label = "textPrimary")
    val textSecondary by animateColorAsState(target.textSecondary, animSpec, label = "textSecondary")
    val ctaBg by animateColorAsState(target.ctaBg, animSpec, label = "ctaBg")
    val ctaText by animateColorAsState(target.ctaText, animSpec, label = "ctaText")
    val lgBgTop by animateColorAsState(target.lgBgTop, animSpec, label = "lgBgTop")
    val lgBgMid by animateColorAsState(target.lgBgMid, animSpec, label = "lgBgMid")
    val lgBgBottom by animateColorAsState(target.lgBgBottom, animSpec, label = "lgBgBottom")
    val lgPanelTop by animateColorAsState(target.lgPanelTop, animSpec, label = "lgPanelTop")
    val lgPanelMid by animateColorAsState(target.lgPanelMid, animSpec, label = "lgPanelMid")
    val lgPanelBottom by animateColorAsState(target.lgPanelBottom, animSpec, label = "lgPanelBottom")
    val lgBorder by animateColorAsState(target.lgBorder, animSpec, label = "lgBorder")
    val lgBorderStrong by animateColorAsState(target.lgBorderStrong, animSpec, label = "lgBorderStrong")

    val animatedPalette = target.copy(
        bgCanvas = bgCanvas,
        bgBase = bgBase,
        bgSurface = bgSurface,
        bgElevated = bgElevated,
        bgHeader = bgHeader,
        glassCapsule = glassCapsule,
        glassPill = glassPill,
        border = border,
        borderStrong = borderStrong,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        ctaBg = ctaBg,
        ctaText = ctaText,
        lgBgTop = lgBgTop,
        lgBgMid = lgBgMid,
        lgBgBottom = lgBgBottom,
        lgPanelTop = lgPanelTop,
        lgPanelMid = lgPanelMid,
        lgPanelBottom = lgPanelBottom,
        lgBorder = lgBorder,
        lgBorderStrong = lgBorderStrong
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

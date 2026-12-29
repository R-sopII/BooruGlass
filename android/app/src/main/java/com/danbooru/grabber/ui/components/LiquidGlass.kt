package com.danbooru.grabber.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.danbooru.grabber.ui.theme.AppColors

enum class LiquidGlassTone {
    CAPSULE, // Translucent floating pills, search bar, bottom dock
    PANEL,   // Elevated dropdown popovers, download trays, sheets
    LENS,    // Active/pressed refractive glass droplet highlight (never turns solid black!)
    LENS_DRAG // Inflated chromatic cyan-amber lens while sliding
}

/**
 * Shared iOS 26 Liquid Glass container matching PC's `--lg-bg` / `--lg-panel-bg` / `--lg-lens-bg`:
 * - Diagonal translucent glass fill
 * - Crisp specular top/bottom rim highlight
 * - Subtle refractive inner sheen & ambient shadow
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(999.dp),
    cornerRadiusDp: Dp = 999.dp,
    tone: LiquidGlassTone = LiquidGlassTone.CAPSULE,
    elevation: Dp = if (AppColors.IsDark) 14.dp else 10.dp,
    accentRim: Boolean = false,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = AppColors.IsDark
    val fillColors = when (tone) {
        LiquidGlassTone.CAPSULE -> listOf(AppColors.LgBgTop, AppColors.LgBgMid, AppColors.LgBgBottom)
        LiquidGlassTone.PANEL -> listOf(AppColors.LgPanelTop, AppColors.LgPanelMid, AppColors.LgPanelBottom)
        LiquidGlassTone.LENS -> listOf(AppColors.LgLensTop, AppColors.LgLensMid, AppColors.LgLensBottom)
        LiquidGlassTone.LENS_DRAG -> listOf(AppColors.LgLensDragTop, AppColors.LgLensDragMid, AppColors.LgLensDragBottom)
    }

    val borderBrush = when {
        tone == LiquidGlassTone.LENS_DRAG -> Brush.horizontalGradient(
            listOf(AppColors.LgCyanRim, AppColors.LgBorderStrong, AppColors.LgAmberRim)
        )
        accentRim -> Brush.linearGradient(
            listOf(AppColors.LgSpecularTop, AppColors.Accent.copy(alpha = 0.72f), AppColors.LgSpecularBottom)
        )
        tone == LiquidGlassTone.LENS -> Brush.linearGradient(
            listOf(AppColors.LgSpecularTop, AppColors.LgBorderStrong, AppColors.LgAmberRim)
        )
        else -> Brush.verticalGradient(
            listOf(AppColors.LgSpecularTop, AppColors.LgBorder, AppColors.LgSpecularBottom)
        )
    }

    val topSheen = AppColors.LgSpecularTop.copy(alpha = if (isDark) 0.30f else 0.72f)
    val bottomSheen = AppColors.LgSpecularBottom.copy(alpha = if (isDark) 0.16f else 0.14f)
    val ambientColor = if (isDark) Color(0x99000000) else Color(0x28121622)

    Box(
        modifier = modifier
            .shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = ambientColor,
                spotColor = ambientColor
            )
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = fillColors,
                    start = Offset(0f, 0f),
                    end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                )
            )
            .border(
                width = if (tone == LiquidGlassTone.LENS_DRAG) 1.25.dp else 1.dp,
                brush = borderBrush,
                shape = shape
            )
            .drawWithContent {
                drawContent()
                val strokePx = 1.dp.toPx()
                val inset = strokePx * 1.1f
                val maxR = minOf(size.width, size.height) / 2f
                val r = minOf(cornerRadiusDp.toPx(), maxR)
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        0f to topSheen,
                        0.28f to Color.Transparent,
                        0.76f to Color.Transparent,
                        1f to bottomSheen
                    ),
                    topLeft = Offset(inset, inset),
                    size = Size(
                        (size.width - inset * 2f).coerceAtLeast(0f),
                        (size.height - inset * 2f).coerceAtLeast(0f)
                    ),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = strokePx)
                )
            },
        contentAlignment = contentAlignment,
        content = content
    )
}

/**
 * Interactive Liquid Glass Pill Button that transitions into the refractive glass lens on press/active
 * (exact PC material parity — never turns solid black in Light mode!).
 */
@Composable
fun LiquidGlassPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(999.dp),
    cornerRadiusDp: Dp = 999.dp,
    elevation: Dp = if (AppColors.IsDark) 12.dp else 8.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.95f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "lgPillScale"
    )
    val tone = when {
        !enabled -> LiquidGlassTone.CAPSULE
        active && pressed -> LiquidGlassTone.LENS_DRAG
        active || pressed -> LiquidGlassTone.LENS
        else -> LiquidGlassTone.CAPSULE
    }

    LiquidGlassSurface(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.45f
            }
            .clip(shape)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        shape = shape,
        cornerRadiusDp = cornerRadiusDp,
        tone = tone,
        elevation = elevation,
        accentRim = active && enabled,
        contentAlignment = Alignment.Center,
        content = content
    )
}

package com.danbooru.grabber.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.danbooru.grabber.ui.AppTab
import com.danbooru.grabber.ui.theme.AppColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private data class NavTabSpec(
    val tab: AppTab,
    val label: String,
    val icon: ImageVector
)

private val NAV_TABS = listOf(
    NavTabSpec(AppTab.HOME, "首页", Icons.Rounded.Home),
    NavTabSpec(AppTab.SEARCH, "搜索", Icons.Rounded.Search),
    NavTabSpec(AppTab.SETTINGS, "设置", Icons.Rounded.Settings)
)

/**
 * Floating iOS 26 Liquid Glass 3-Tab Bottom Dock (首页 · 搜索 · 设置):
 * - Supports BOTH instant tap-to-switch AND press-and-drag horizontal glass lens sliding
 *   with zero pointer-capture tap swallowing bugs!
 * - Uses identical Liquid Glass + chromatic cyan-amber refractive lens material as PC.
 */
@Composable
fun LiquidGlassBottomBar(
    activeTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val viewConfig = LocalViewConfiguration.current
    val scope = rememberCoroutineScope()

    val horizontalPadPx = with(density) { 6.dp.toPx() }
    var dockWidthPx by remember { mutableIntStateOf(0) }
    var isDragging by remember { mutableStateOf(false) }
    var dragHoveredIdx by remember { mutableIntStateOf(-1) }
    var dragLensX by remember { mutableFloatStateOf(0f) }

    val activeIdx = NAV_TABS.indexOfFirst { it.tab == activeTab }.coerceAtLeast(0)
    val lensAnimX = remember { Animatable(0f) }
    var initialized by remember { mutableStateOf(false) }

    val innerWidthPx = (dockWidthPx - horizontalPadPx * 2f).coerceAtLeast(0f)
    val slotWidthPx = if (NAV_TABS.isNotEmpty()) innerWidthPx / NAV_TABS.size else 0f

    val activeIdxState = rememberUpdatedState(activeIdx)
    val slotWidthState = rememberUpdatedState(slotWidthPx)
    val onSelectTabState = rememberUpdatedState(onSelectTab)

    LaunchedEffect(activeIdx, slotWidthPx, isDragging) {
        if (slotWidthPx <= 0f || isDragging) return@LaunchedEffect
        val targetX = activeIdx * slotWidthPx
        if (!initialized) {
            lensAnimX.snapTo(targetX)
            initialized = true
        } else {
            lensAnimX.animateTo(
                targetValue = targetX,
                animationSpec = spring(
                    dampingRatio = 0.72f,
                    stiffness = 440f
                )
            )
        }
    }

    val lensScaleX by animateFloatAsState(
        targetValue = if (isDragging) 1.13f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "lensScaleX"
    )
    val lensScaleY by animateFloatAsState(
        targetValue = if (isDragging) 1.15f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "lensScaleY"
    )
    val dockScale by animateFloatAsState(
        targetValue = if (isDragging) 1.022f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "dockScale"
    )

    Box(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 10.dp)
            .widthIn(max = 356.dp)
            .fillMaxWidth()
            .height(62.dp)
            .graphicsLayer {
                scaleX = dockScale
                scaleY = dockScale
            },
        contentAlignment = Alignment.Center
    ) {
        LiquidGlassSurface(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { sz -> dockWidthPx = sz.width }
                .pointerInput(Unit) {
                    val touchSlop = viewConfig.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val sw = slotWidthState.value
                        if (sw <= 1f) return@awaitEachGesture

                        val minX = 0f
                        val maxX = sw * (NAV_TABS.size - 1)
                        val startPos = down.position
                        var pointerDragging = false
                        var currentHover = ((startPos.x - horizontalPadPx) / sw).toInt().coerceIn(0, NAV_TABS.lastIndex)

                        fun updateLensAt(posX: Float) {
                            var rawX = posX - horizontalPadPx - sw / 2f
                            if (rawX < minX) rawX = minX - (minX - rawX) * 0.22f
                            else if (rawX > maxX) rawX = maxX + (rawX - maxX) * 0.22f
                            dragLensX = rawX
                            val centerX = rawX + sw / 2f
                            currentHover = (centerX / sw).toInt().coerceIn(0, NAV_TABS.lastIndex)
                            dragHoveredIdx = currentHover
                        }

                        var released = false
                        val holdJob = scope.launch {
                            delay(175L)
                            if (!released && !pointerDragging) {
                                pointerDragging = true
                                isDragging = true
                                updateLensAt(startPos.x)
                            }
                        }

                        var cancelled = false
                        var lastPos = startPos
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            lastPos = change.position
                            if (!change.pressed) {
                                break
                            }
                            val dx = change.position.x - startPos.x
                            val dy = change.position.y - startPos.y
                            if (!pointerDragging) {
                                if (abs(dx) >= touchSlop && abs(dx) >= abs(dy) * 0.85f) {
                                    holdJob.cancel()
                                    pointerDragging = true
                                    isDragging = true
                                    updateLensAt(change.position.x)
                                    change.consume()
                                } else if (abs(dy) >= touchSlop * 2.2f) {
                                    // Vertical swipe away -> cancel cleanly
                                    cancelled = true
                                    holdJob.cancel()
                                    break
                                }
                            } else {
                                updateLensAt(change.position.x)
                                change.consume()
                            }
                        }

                        released = true
                        holdJob.cancel()

                        if (pointerDragging) {
                            val commitIdx = currentHover.coerceIn(0, NAV_TABS.lastIndex)
                            val fromX = dragLensX
                            isDragging = false
                            dragHoveredIdx = -1
                            scope.launch {
                                lensAnimX.snapTo(fromX)
                                if (!cancelled) {
                                    onSelectTabState.value(NAV_TABS[commitIdx].tab)
                                    lensAnimX.animateTo(
                                        commitIdx * sw,
                                        spring(dampingRatio = 0.72f, stiffness = 440f)
                                    )
                                } else {
                                    lensAnimX.animateTo(
                                        activeIdxState.value * sw,
                                        spring(dampingRatio = 0.72f, stiffness = 440f)
                                    )
                                }
                            }
                        } else if (!cancelled) {
                            // Direct crisp tap-to-switch (always responsive, zero capture conflicts!)
                            val tapIdx = ((lastPos.x - horizontalPadPx) / sw).toInt().coerceIn(0, NAV_TABS.lastIndex)
                            onSelectTabState.value(NAV_TABS[tapIdx].tab)
                        }
                    }
                },
            shape = RoundedCornerShape(999.dp),
            cornerRadiusDp = 999.dp,
            tone = LiquidGlassTone.CAPSULE,
            elevation = if (AppColors.IsDark) 18.dp else 12.dp,
            accentRim = isDragging,
            contentAlignment = Alignment.CenterStart
        ) {
            // Layer 1: Physical Sliding Refractive Liquid Glass Lens Droplet
            if (slotWidthPx > 0f) {
                val lensWidthDp = with(density) { slotWidthPx.toDp() }
                val currentX = if (isDragging) dragLensX else lensAnimX.value
                val lensBrush = if (isDragging) {
                    Brush.linearGradient(
                        listOf(AppColors.LgLensDragTop, AppColors.LgLensDragMid, AppColors.LgLensDragBottom)
                    )
                } else {
                    Brush.linearGradient(
                        listOf(AppColors.LgLensTop, AppColors.LgLensMid, AppColors.LgLensBottom)
                    )
                }
                val rimBrush = if (isDragging) {
                    Brush.horizontalGradient(
                        listOf(AppColors.LgCyanRim, AppColors.LgSpecularTop, AppColors.LgAmberRim)
                    )
                } else {
                    Brush.linearGradient(
                        listOf(AppColors.LgSpecularTop, AppColors.LgBorderStrong, AppColors.LgAmberRim)
                    )
                }
                val topSheen = AppColors.LgSpecularTop.copy(alpha = if (AppColors.IsDark) 0.44f else 0.85f)
                val bottomGlow = AppColors.LgAmberRim.copy(alpha = 0.28f)

                Box(
                    modifier = Modifier
                        .padding(horizontal = 6.dp)
                        .offset { IntOffset(currentX.roundToInt(), 0) }
                        .width(lensWidthDp)
                        .height(50.dp)
                        .graphicsLayer {
                            scaleX = lensScaleX
                            scaleY = lensScaleY
                        }
                        .clip(RoundedCornerShape(999.dp))
                        .background(lensBrush)
                        .border(if (isDragging) 1.4.dp else 1.dp, rimBrush, RoundedCornerShape(999.dp))
                        .drawWithContent {
                            drawContent()
                            val strokePx = 1.1.dp.toPx()
                            val r = size.height / 2f
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    0f to topSheen,
                                    0.45f to Color.Transparent,
                                    1f to bottomGlow
                                ),
                                topLeft = Offset(strokePx, strokePx),
                                size = Size(size.width - strokePx * 2f, size.height - strokePx * 2f),
                                cornerRadius = CornerRadius(r, r),
                                style = Stroke(width = strokePx)
                            )
                        }
                )
            }

            // Layer 2: 3 Tab Slots (首页 / 搜索 / 设置)
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NAV_TABS.forEachIndexed { idx, spec ->
                    val highlighted = if (isDragging) dragHoveredIdx == idx else activeIdx == idx
                    val itemColor by animateColorAsState(
                        targetValue = if (highlighted) AppColors.AccentText else AppColors.TextSecondary,
                        animationSpec = tween(180),
                        label = "navItemColor"
                    )
                    val itemScale by animateFloatAsState(
                        targetValue = if (highlighted) 1.06f else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                        label = "navItemScale"
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics {
                                role = Role.Tab
                                selected = activeIdx == idx
                            }
                            .graphicsLayer {
                                scaleX = itemScale
                                scaleY = itemScale
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = spec.icon,
                            contentDescription = spec.label,
                            tint = itemColor,
                            modifier = Modifier.size(21.dp)
                        )
                        Text(
                            text = spec.label,
                            color = itemColor,
                            fontSize = 10.5.sp,
                            fontWeight = if (highlighted) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

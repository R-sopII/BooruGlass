package com.danbooru.grabber.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.danbooru.grabber.data.BooruSources
import com.danbooru.grabber.data.PostItem
import com.danbooru.grabber.data.TagFilter
import com.danbooru.grabber.ui.components.FloatingDownloadHub
import com.danbooru.grabber.ui.components.FloatingSearchHub
import com.danbooru.grabber.ui.components.LightboxDialog
import com.danbooru.grabber.ui.components.LiquidGlassBottomBar
import com.danbooru.grabber.ui.components.LiquidGlassPillButton
import com.danbooru.grabber.ui.components.LiquidGlassSurface
import com.danbooru.grabber.ui.components.LiquidGlassTone
import com.danbooru.grabber.ui.components.RightBookmarkDrawerContent
import com.danbooru.grabber.ui.components.SettingsPageContent
import com.danbooru.grabber.ui.theme.AppColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

private data class FlyCartParticle(
    val id: Long,
    val thumbUrl: String,
    val start: Offset
)

@Composable
fun MainScreen(
    vm: MainViewModel,
    onPickCustomFolder: () -> Unit
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val dlProgress by vm.downloadProgress.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current

    // Hoisted masonry scroll state so switching Home <-> Search <-> Settings preserves scroll position!
    val masonryGridState = rememberLazyStaggeredGridState()

    var filterOpen by remember { mutableStateOf(false) }
    var showJumpDialog by remember { mutableStateOf(false) }
    var lastLightboxIdx by remember { mutableStateOf(0) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    var cartTargetPos by remember { mutableStateOf(Offset.Zero) }
    var morphOrigin by remember { mutableStateOf(TransformOrigin.Center) }
    var flySeed by remember { mutableLongStateOf(0L) }
    val cardCenters = remember { mutableStateMapOf<Long, Offset>() }
    val flyParticles = remember { mutableStateListOf<FlyCartParticle>() }

    // Right-side swipe Bookmarks drawer (0f = closed, 1f = open) triggered by deliberate left-swipe on 搜索 page
    val rightDrawerWidthPx = remember(density) { with(density) { 324.dp.toPx() } }
    val rightProgress = remember { Animatable(0f) }
    val drawerSpring = remember {
        spring<Float>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        )
    }
    val bookmarksOpen by remember { derivedStateOf { rightProgress.value > 0.05f } }

    fun closeBookmarks() {
        scope.launch { rightProgress.animateTo(0f, drawerSpring) }
    }

    val statusTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val queryTokenCount = remember(state.tagQuery) { TagFilter.splitQueryTokens(state.tagQuery).size }
    val hasMultiTagBar = queryTokenCount >= 2 && !filterOpen && state.searchAutocomplete.isEmpty()
    val searchTopInset by animateDpAsState(
        targetValue = statusTopPadding + if (hasMultiTagBar) 102.dp else 68.dp,
        animationSpec = tween(180),
        label = "searchTopInset"
    )
    val topGuardPx = with(density) { (statusTopPadding + if (hasMultiTagBar) 108.dp else 72.dp).toPx() }
    val bottomGuardPx = with(density) { (navBottomPadding + 100.dp).toPx() }

    val showScrollTop by remember(state.activeTab, state.hasSearched, state.posts) {
        derivedStateOf {
            state.activeTab == AppTab.SEARCH &&
                state.hasSearched &&
                state.posts.isNotEmpty() &&
                masonryGridState.firstVisibleItemIndex > 1
        }
    }

    // Reset masonry scroll to top on fresh page loads
    val resultsIdentity = Triple(state.currentPage, state.posts.firstOrNull()?.id ?: -1L, state.posts.size)
    LaunchedEffect(resultsIdentity) {
        if (state.hasSearched && state.posts.isNotEmpty() && masonryGridState.firstVisibleItemIndex > 0) {
            masonryGridState.scrollToItem(0)
        }
    }

    // Auto-close overlays when leaving Search or entering Settings
    LaunchedEffect(state.activeTab) {
        if (state.activeTab != AppTab.SEARCH && rightProgress.value > 0.001f) {
            rightProgress.animateTo(0f, drawerSpring)
        }
        if (state.activeTab == AppTab.SETTINGS) {
            filterOpen = false
            keyboard?.hide()
            focusManager.clearFocus()
        }
    }

    fun selectTabClean(tab: AppTab) {
        if (filterOpen) filterOpen = false
        if (rightProgress.value > 0.001f) closeBookmarks()
        vm.clearSearchAutocomplete()
        if (tab == AppTab.SETTINGS) {
            keyboard?.hide()
            focusManager.clearFocus()
        }
        vm.selectTab(tab)
    }

    // Hierarchical Back handling
    val interceptBack = state.lightboxIndex == null && (
        state.searchAutocomplete.isNotEmpty() ||
            filterOpen ||
            bookmarksOpen ||
            state.activeTab != AppTab.HOME
        )
    BackHandler(enabled = interceptBack) {
        when {
            state.searchAutocomplete.isNotEmpty() -> {
                vm.clearSearchAutocomplete()
                keyboard?.hide()
                focusManager.clearFocus()
            }
            filterOpen -> filterOpen = false
            bookmarksOpen -> closeBookmarks()
            state.activeTab != AppTab.HOME -> selectTabClean(AppTab.HOME)
        }
    }

    fun updateMorphOriginForPost(postId: Long) {
        val center = cardCenters[postId]
        if (center != null && rootSize.width > 0 && rootSize.height > 0) {
            morphOrigin = TransformOrigin(
                pivotFractionX = (center.x / rootSize.width).coerceIn(0.08f, 0.92f),
                pivotFractionY = (center.y / rootSize.height).coerceIn(0.08f, 0.92f)
            )
        } else {
            morphOrigin = TransformOrigin.Center
        }
    }

    LaunchedEffect(state.lightboxIndex) {
        state.lightboxIndex?.let { idx ->
            lastLightboxIdx = idx
            state.posts.getOrNull(idx)?.let { updateMorphOriginForPost(it.id) }
        }
    }

    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage
        if (!msg.isNullOrEmpty()) {
            snackbarHostState.showSnackbar(msg)
            vm.clearToast()
        }
    }

    val latestTab by rememberUpdatedState(state.activeTab)
    val latestFilterOpen by rememberUpdatedState(filterOpen)
    val latestLightboxOpen by rememberUpdatedState(state.lightboxIndex != null)
    val latestAcOpen by rememberUpdatedState(state.searchAutocomplete.isNotEmpty())
    val latestTopGuardPx by rememberUpdatedState(topGuardPx)
    val latestBottomGuardPx by rememberUpdatedState(bottomGuardPx)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.BgCanvas)
            .onGloballyPositioned { coords -> rootSize = coords.size }
            .pointerInput(rightDrawerWidthPx) {
                val edgeRightPx = with(density) { 48.dp.toPx() }
                val edgeMinDistPx = with(density) { 40.dp.toPx() }
                val midMinDistPx = with(density) { 78.dp.toPx() }
                val closeMinDistPx = with(density) { 26.dp.toPx() }
                val verticalCancelPx = with(density) { 22.dp.toPx() }
                val flingVelPx = with(density) { 720.dp.toPx() }

                awaitPointerEventScope {
                    while (true) {
                        val downEvent = awaitPointerEvent()
                        if (downEvent.changes.size != 1) continue
                        val down = downEvent.changes[0]
                        if (!down.pressed || down.previousPressed) continue

                        val drawerWasOpen = rightProgress.value > 0.05f
                        if (latestLightboxOpen || latestFilterOpen || latestAcOpen) continue
                        val startPos = down.position
                        if (!drawerWasOpen) {
                            if (latestTab != AppTab.SEARCH) continue
                            // Keep top search bar (cursor dragging + chips) and bottom 3-tab dock 100% untouched!
                            if (startPos.y < latestTopGuardPx || startPos.y > size.height - latestBottomGuardPx) continue
                        }

                        val pointerId = down.id
                        val startTime = down.uptimeMillis
                        var engaged = false
                        var dragStartX = startPos.x
                        var dragStartProg = rightProgress.value
                        var lastX = startPos.x
                        var lastT = startTime
                        var smoothVel = 0f

                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.size > 1) break
                            val cur = event.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!cur.pressed) {
                                if (engaged) {
                                    cur.consume()
                                    val prog = rightProgress.value
                                    val shouldOpen = when {
                                        smoothVel <= -flingVelPx -> true
                                        smoothVel >= flingVelPx -> false
                                        drawerWasOpen -> prog > 0.72f
                                        else -> prog >= 0.28f
                                    }
                                    scope.launch {
                                        rightProgress.animateTo(if (shouldOpen) 1f else 0f, drawerSpring)
                                    }
                                }
                                break
                            }

                            if (!engaged) {
                                if (cur.isConsumed) break
                                val dx = cur.position.x - startPos.x
                                val dy = cur.position.y - startPos.y
                                val absDx = abs(dx)
                                val absDy = abs(dy)
                                val elapsed = cur.uptimeMillis - startTime
                                if (absDy > verticalCancelPx && absDy > absDx * 1.15f) break

                                if (!drawerWasOpen) {
                                    val fromEdge = startPos.x >= size.width - edgeRightPx
                                    val minDist = if (fromEdge) edgeMinDistPx else midMinDistPx
                                    val minAspect = if (fromEdge) 1.8f else 2.35f
                                    val minHoldMs = if (fromEdge) 40L else 85L
                                    if (dx < -minDist && absDx > absDy * minAspect && elapsed >= minHoldMs) {
                                        engaged = true
                                        dragStartX = cur.position.x
                                        dragStartProg = rightProgress.value
                                        lastX = cur.position.x
                                        lastT = cur.uptimeMillis
                                        keyboard?.hide()
                                        focusManager.clearFocus()
                                        cur.consume()
                                    }
                                } else {
                                    if (dx > closeMinDistPx && absDx > absDy * 1.4f) {
                                        engaged = true
                                        dragStartX = cur.position.x
                                        dragStartProg = rightProgress.value
                                        lastX = cur.position.x
                                        lastT = cur.uptimeMillis
                                        cur.consume()
                                    }
                                }
                            } else {
                                val dt = (cur.uptimeMillis - lastT).coerceAtLeast(1L)
                                val instVel = (cur.position.x - lastX) * 1000f / dt
                                smoothVel = smoothVel * 0.45f + instVel * 0.55f
                                lastX = cur.position.x
                                lastT = cur.uptimeMillis
                                val nextProg = (dragStartProg - (cur.position.x - dragStartX) / rightDrawerWidthPx)
                                    .coerceIn(0f, 1f)
                                scope.launch { rightProgress.snapTo(nextProg) }
                                cur.consume()
                            }
                        }
                    }
                }
            }
    ) {
        // 3 Independent Pages (首页 / 搜索 / 设置)
        AnimatedContent(
            targetState = state.activeTab,
            transitionSpec = {
                val forward = targetState.ordinal >= initialState.ordinal
                val enterX: (Int) -> Int = { if (forward) it / 8 else -it / 8 }
                val exitX: (Int) -> Int = { if (forward) -it / 10 else it / 10 }
                (fadeIn(tween(220)) + slideInHorizontally(tween(260, easing = FastOutSlowInEasing), initialOffsetX = enterX)) togetherWith
                    (fadeOut(tween(150)) + slideOutHorizontally(tween(180), targetOffsetX = exitX))
            },
            modifier = Modifier.fillMaxSize(),
            label = "mainPageSwitch"
        ) { tab ->
            when (tab) {
                AppTab.HOME -> WelcomeView(
                    state = state,
                    vm = vm,
                    topInset = searchTopInset
                )

                AppTab.SEARCH -> SearchResultsPage(
                    state = state,
                    vm = vm,
                    gridState = masonryGridState,
                    topInset = searchTopInset,
                    onOpenSettings = { selectTabClean(AppTab.SETTINGS) },
                    onOpenJump = { showJumpDialog = true },
                    onCardPositioned = { postId, center -> cardCenters[postId] = center },
                    onToggleSelect = { post, wasSelected ->
                        if (!wasSelected) {
                            val start = cardCenters[post.id]
                            if (start != null && cartTargetPos != Offset.Zero) {
                                flySeed += 1
                                flyParticles.add(FlyCartParticle(flySeed, post.thumbUrl, start))
                            }
                        }
                        vm.toggleSelect(post)
                    },
                    onPreview = { idx, post ->
                        updateMorphOriginForPost(post.id)
                        vm.openLightbox(idx)
                    }
                )

                AppTab.SETTINGS -> SettingsPageContent(
                    state = state,
                    vm = vm,
                    onPickCustomFolder = onPickCustomFolder
                )
            }
        }

        // Scrim to dismiss top Filter Popover or Search Autocomplete on outside tap
        val topOverlayActive = state.activeTab != AppTab.SETTINGS && (filterOpen || state.searchAutocomplete.isNotEmpty())
        if (topOverlayActive) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x4806090F))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        filterOpen = false
                        vm.clearSearchAutocomplete()
                        keyboard?.hide()
                        focusManager.clearFocus()
                    }
            )
        }

        // Top Floating Liquid Glass [● 筛选] + [Wide Multi-Tag Search Capsule] (shown on 首页 & 搜索)
        if (state.activeTab != AppTab.SETTINGS) {
            FloatingSearchHub(
                state = state,
                vm = vm,
                filterOpen = filterOpen,
                onToggleFilter = { filterOpen = !filterOpen },
                onCloseFilter = { filterOpen = false },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }

        // Floating Liquid Glass Download Hub (above the bottom 3-tab dock on Search, or on Home when active/selected)
        val showDownloadHub = state.activeTab == AppTab.SEARCH ||
            (state.activeTab == AppTab.HOME && (state.selectedPosts.isNotEmpty() || dlProgress.active))
        if (showDownloadHub) {
            FloatingDownloadHub(
                state = state,
                progress = dlProgress,
                vm = vm,
                showScrollTop = showScrollTop,
                onScrollTop = { scope.launch { masonryGridState.animateScrollToItem(0) } },
                onPickCustomFolder = onPickCustomFolder,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .onGloballyPositioned { coords ->
                        val pos = coords.positionInRoot()
                        cartTargetPos = Offset(
                            x = pos.x + coords.size.width * 0.34f,
                            y = pos.y + coords.size.height * 0.55f
                        )
                    }
            )
        }

        // Floating iOS 26 Liquid Glass 3-Tab Bottom Navigation Bar (首页 · 搜索 · 设置)
        LiquidGlassBottomBar(
            activeTab = state.activeTab,
            onSelectTab = { tab -> selectTabClean(tab) },
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        // Subtle right-edge swipe grip hint on 搜索 page when Bookmarks drawer is closed
        if (state.activeTab == AppTab.SEARCH && rightProgress.value < 0.02f && state.lightboxIndex == null) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 3.dp)
                    .width(3.5.dp)
                    .height(38.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(AppColors.TextMuted.copy(alpha = 0.34f))
            )
        }

        // Right-Side Swipe Liquid Glass Quick Bookmarks Drawer (1:1 finger-tracking on 搜索 page)
        if (rightProgress.value > 0.001f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x6606090F).copy(alpha = 0.42f * rightProgress.value))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { closeBookmarks() }
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .graphicsLayer {
                        translationX = (1f - rightProgress.value) * rightDrawerWidthPx
                    }
            ) {
                RightBookmarkDrawerContent(
                    state = state,
                    vm = vm,
                    onSelectQuery = { q ->
                        closeBookmarks()
                        keyboard?.hide()
                        focusManager.clearFocus()
                        vm.startNewSearch(q)
                    },
                    onCloseDrawer = { closeBookmarks() }
                )
            }
        }

        // Snackbar positioned cleanly above floating controls and drawers
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 144.dp, start = 16.dp, end = 16.dp)
        )

        // Parabolic Fly-to-Cart Ghost Overlay
        flyParticles.forEach { particle ->
            androidx.compose.runtime.key(particle.id) {
                FlyToCartGhost(
                    particle = particle,
                    target = cartTargetPos,
                    onFinished = { flyParticles.removeAll { it.id == particle.id } }
                )
            }
        }

        // Card-Origin Shared Morph Full-Screen Lightbox Overlay
        AnimatedVisibility(
            visible = state.lightboxIndex != null,
            enter = fadeIn(tween(220)) + scaleIn(
                animationSpec = tween(310, easing = FastOutSlowInEasing),
                initialScale = 0.24f,
                transformOrigin = morphOrigin
            ),
            exit = fadeOut(tween(200)) + scaleOut(
                animationSpec = tween(260, easing = FastOutSlowInEasing),
                targetScale = 0.24f,
                transformOrigin = morphOrigin
            )
        ) {
            val idx = state.lightboxIndex ?: lastLightboxIdx
            if (idx in state.posts.indices) {
                LightboxDialog(
                    posts = state.posts,
                    initialIndex = idx,
                    state = state,
                    vm = vm,
                    onCurrentPostChanged = { postId -> updateMorphOriginForPost(postId) },
                    onDismiss = { vm.closeLightbox() }
                )
            }
        }
    }

    // Direct Page Jump Dialog
    if (showJumpDialog) {
        val maxJump = state.knownLastPage ?: 1000
        var pageInput by remember { mutableStateOf(state.currentPage.toString()) }
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            containerColor = AppColors.BgSurface,
            title = { Text("跳转页码", color = AppColors.TextPrimary) },
            text = {
                OutlinedTextField(
                    value = pageInput,
                    onValueChange = { pageInput = it.filter(Char::isDigit) },
                    label = {
                        Text(
                            if (state.knownLastPage != null) "输入目标页码 (1–${state.knownLastPage}，已到末页)"
                            else "输入目标页码 (1–$maxJump)"
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = pageInput.toIntOrNull()
                        if (target != null && target >= 1) {
                            showJumpDialog = false
                            vm.loadPage(target)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = Color.White)
                ) { Text("跳转") }
            },
            dismissButton = {
                TextButton(onClick = { showJumpDialog = false }) { Text("取消") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchResultsPage(
    state: MainUiState,
    vm: MainViewModel,
    gridState: LazyStaggeredGridState,
    topInset: androidx.compose.ui.unit.Dp,
    onOpenSettings: () -> Unit,
    onOpenJump: () -> Unit,
    onCardPositioned: (Long, Offset) -> Unit,
    onToggleSelect: (PostItem, Boolean) -> Unit,
    onPreview: (Int, PostItem) -> Unit
) {
    when {
        !state.hasSearched && !state.loading -> {
            // Welcoming empty state when tapping "搜索" tab before the first search
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 20.dp, end = 20.dp, top = topInset + 16.dp, bottom = 140.dp),
                contentAlignment = Alignment.Center
            ) {
                LiquidGlassSurface(
                    shape = RoundedCornerShape(22.dp),
                    cornerRadiusDp = 22.dp,
                    tone = LiquidGlassTone.PANEL,
                    elevation = if (AppColors.IsDark) 14.dp else 8.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = AppColors.Accent,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = "开始搜索图库",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = AppColors.TextPrimary
                        )
                        Text(
                            text = "支持多 Tag 空格分隔（含 -排除 / ~或查询），点左上角「筛选」切换图源与分级，左滑可呼出右侧快捷书签",
                            fontSize = 12.sp,
                            color = AppColors.TextSecondary,
                            textAlign = TextAlign.Center,
                            lineHeight = 18.sp
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            listOf(
                                "hatsune_miku" to "初音未来",
                                "scenery" to "风景",
                                "blue_archive" to "蔚蓝档案",
                                "genshin_impact" to "原神",
                                "animated" to "动图"
                            ).forEach { (tag, zh) ->
                                LiquidGlassPillButton(
                                    onClick = { vm.startNewSearch(tag) },
                                    elevation = 3.dp
                                ) {
                                    Text(
                                        text = "$tag · $zh",
                                        fontSize = 11.5.sp,
                                        color = AppColors.TextPrimary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        state.loading -> Box(
            Modifier
                .fillMaxSize()
                .padding(top = topInset, bottom = 120.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(color = AppColors.Accent)
                Text("正在加载第 ${state.currentPage} 页...", color = AppColors.TextSecondary, fontSize = 13.sp)
            }
        }

        state.errorMessage != null -> ErrorView(
            message = state.errorMessage.orEmpty(),
            topInset = topInset,
            onRetry = { vm.loadPage(state.currentPage) },
            onOpenSettings = onOpenSettings
        )

        else -> {
            // Selection order map (1, 2, 3...) matching PC Proposal 2 warm amber numbered badges
            val selectionOrder = remember(state.selectedPosts) {
                val map = HashMap<Long, Int>(state.selectedPosts.size)
                var idx = 1
                for (id in state.selectedPosts.keys) {
                    map[id] = idx++
                }
                map
            }

            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(state.gridColumns),
                state = gridState,
                contentPadding = PaddingValues(
                    start = 10.dp,
                    end = 10.dp,
                    top = topInset,
                    bottom = 152.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalItemSpacing = 8.dp,
                modifier = Modifier.fillMaxSize()
            ) {
                // Top compact Liquid Glass status strip
                item(span = StaggeredGridItemSpan.FullLine) {
                    StatusSummaryStrip(
                        state = state,
                        vm = vm,
                        onOpenSettings = onOpenSettings
                    )
                }

                if (state.posts.isEmpty()) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        Text(
                            text = "本页没有符合当前条件（Tag / 分级 / 屏蔽词 / 类型）的图片。",
                            color = AppColors.TextMuted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp, horizontal = 16.dp)
                        )
                    }
                } else {
                    itemsIndexed(state.posts, key = { _, p -> p.id }) { idx, post ->
                        val orderNum = selectionOrder[post.id] ?: 0
                        val isSelected = orderNum > 0
                        MasonryPostItem(
                            post = post,
                            selectionOrder = orderNum,
                            onCardPositioned = { center -> onCardPositioned(post.id, center) },
                            onToggleSelect = { onToggleSelect(post, isSelected) },
                            onPreview = { onPreview(idx, post) }
                        )
                    }
                }

                // Bottom Liquid Glass Pagination Bar
                item(span = StaggeredGridItemSpan.FullLine) {
                    PaginationBar(
                        state = state,
                        vm = vm,
                        onOpenJump = onOpenJump
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatusSummaryStrip(
    state: MainUiState,
    vm: MainViewModel,
    onOpenSettings: () -> Unit
) {
    val meta = state.lastMeta ?: return
    LiquidGlassSurface(
        shape = RoundedCornerShape(16.dp),
        cornerRadiusDp = 16.dp,
        tone = LiquidGlassTone.PANEL,
        elevation = if (AppColors.IsDark) 8.dp else 4.dp,
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.CenterStart
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (!state.hasMore && state.knownLastPage != null) {
                        "第 ${state.currentPage}/${state.knownLastPage} 页（已到末页）· ${state.posts.size} 张"
                    } else {
                        "第 ${state.currentPage} 页 · 本页 ${state.posts.size} 张"
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AppColors.TextPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    val activeSrc = BooruSources.resolve(state.sourceId, state.config)
                    val effRatings = state.ratings.intersect(activeSrc.supportedRatings).ifEmpty { activeSrc.supportedRatings }
                    if (meta.filteredRatingCount > 0 && effRatings.size < activeSrc.supportedRatings.size) {
                        Text(
                            text = "全部分级",
                            fontSize = 11.5.sp,
                            color = AppColors.AccentText,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(AppColors.AccentSoft)
                                .clickable { vm.showAllRatingsAndReload() }
                                .padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                    IconButton(
                        onClick = { vm.loadPage(state.currentPage - 1) },
                        enabled = state.currentPage > 1,
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(Icons.Rounded.ChevronLeft, "上一页", tint = if (state.currentPage > 1) AppColors.TextPrimary else AppColors.TextMuted)
                    }
                    IconButton(
                        onClick = { vm.loadPage(state.currentPage + 1) },
                        enabled = state.hasMore,
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(Icons.Rounded.ChevronRight, "下一页", tint = if (state.hasMore) AppColors.TextPrimary else AppColors.TextMuted)
                    }
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (meta.apiTags.isNotEmpty()) {
                    MetaBadge("API: ${meta.apiTags.joinToString(" ")}", AppColors.GlassPill, AppColors.TextSecondary)
                }
                if (meta.localTags.isNotEmpty()) {
                    MetaBadge("本地筛选: ${meta.localTags.joinToString(" ")}", AppColors.AccentSoft, AppColors.AccentText)
                }
                if (meta.filteredBlockedCount > 0) {
                    MetaBadge(
                        "屏蔽词隐藏 ${meta.filteredBlockedCount} 张",
                        AppColors.RoseSoft,
                        AppColors.RoseText,
                        onClick = onOpenSettings
                    )
                }
                if (meta.filteredRatingCount > 0) {
                    MetaBadge("分级隐藏 ${meta.filteredRatingCount} 张", AppColors.AmberSoft, AppColors.Amber)
                }
                if (meta.note.isNotEmpty()) {
                    MetaBadge(meta.note, AppColors.AmberSoft, AppColors.Amber)
                }
            }
        }
    }
}

@Composable
private fun MetaBadge(text: String, bg: Color, fg: Color, onClick: (() -> Unit)? = null) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    ) {
        Text(
            text = text,
            fontSize = 10.5.sp,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun FlyToCartGhost(
    particle: FlyCartParticle,
    target: Offset,
    onFinished: () -> Unit
) {
    val progress = remember(particle.id) { Animatable(0f) }
    val density = LocalDensity.current
    val ghostW = 48.dp
    val ghostH = 58.dp
    val halfW = with(density) { (ghostW / 2).toPx() }
    val halfH = with(density) { (ghostH / 2).toPx() }

    LaunchedEffect(particle.id) {
        progress.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
        onFinished()
    }

    val t = progress.value
    val omt = 1f - t
    val ctrlX = (particle.start.x + target.x) / 2f + if (target.x >= particle.start.x) 60f else -60f
    val ctrlY = min(particle.start.y, target.y) - 240f
    val curX = omt * omt * particle.start.x + 2f * omt * t * ctrlX + t * t * target.x - halfW
    val curY = omt * omt * particle.start.y + 2f * omt * t * ctrlY + t * t * target.y - halfH
    val scale = 1f - 0.65f * t
    val alpha = if (t > 0.78f) ((1f - t) / 0.22f).coerceIn(0f, 1f) else 1f

    Box(
        modifier = Modifier
            .offset { IntOffset(curX.roundToInt(), curY.roundToInt()) }
            .size(ghostW, ghostH)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                rotationZ = 14f * t
                this.alpha = alpha
            }
            .clip(RoundedCornerShape(10.dp))
            .background(AppColors.BgElevated)
            .border(2.dp, AppColors.Accent, RoundedCornerShape(10.dp))
    ) {
        AsyncImage(
            model = particle.thumbUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

/**
 * Borderless Pure-Image Masonry Tile matching PC Proposal 2:
 * - True natural aspect ratio (no card footer chrome)
 * - Numbered warm amber selection badge (1, 2, 3...) in generous top-left hit zone
 * - Translucent dark glass EXT · RATING pill in top-right
 */
@Composable
private fun MasonryPostItem(
    post: PostItem,
    selectionOrder: Int,
    onCardPositioned: (Offset) -> Unit,
    onToggleSelect: () -> Unit,
    onPreview: () -> Unit
) {
    val context = LocalContext.current
    val selected = selectionOrder > 0
    val isAnim = post.mediaKind != "static"
    val extText = if (post.mediaKind == "ugoira") "UGOIRA" else post.fileExt.uppercase().ifEmpty { "IMG" }
    val aspect = remember(post.width, post.height) {
        if (post.width > 0 && post.height > 0) {
            (post.width.toFloat() / post.height.toFloat()).coerceIn(0.45f, 2.2f)
        } else {
            0.78f
        }
    }

    val cardInteraction = remember { MutableInteractionSource() }
    val isPressed by cardInteraction.collectIsPressedAsState()
    val cardScale by animateFloatAsState(
        targetValue = if (isPressed) 0.968f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "masonryPressScale"
    )
    val checkScale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "masonryCheckScale"
    )
    val imageReq = remember(post.thumbUrl) {
        ImageRequest.Builder(context)
            .data(post.thumbUrl)
            .crossfade(240)
            .build()
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .onGloballyPositioned { coords ->
                val pos = coords.positionInRoot()
                onCardPositioned(Offset(pos.x + coords.size.width / 2f, pos.y + coords.size.height * 0.45f))
            }
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            }
            .clip(RoundedCornerShape(10.dp))
            .background(AppColors.BgElevated)
            .clickable(
                interactionSource = cardInteraction,
                indication = null,
                onClick = onPreview
            )
    ) {
        AsyncImage(
            model = imageReq,
            contentDescription = "#${post.id}",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Crisp inner selection border
        if (selected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(2.5.dp, AppColors.Accent, RoundedCornerShape(10.dp))
            )
        }

        // Top-left generous 44dp hit zone with numbered warm amber selection badge (1, 2, 3...)
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .size(44.dp)
                .clip(RoundedCornerShape(topStart = 10.dp, bottomEnd = 14.dp))
                .clickable(onClick = onToggleSelect)
                .padding(7.dp),
            contentAlignment = Alignment.TopStart
        ) {
            Box(
                modifier = Modifier
                    .size(23.dp)
                    .graphicsLayer {
                        scaleX = checkScale
                        scaleY = checkScale
                    }
                    .clip(CircleShape)
                    .background(if (selected) AppColors.Accent else Color(0x88101218))
                    .border(
                        width = 1.5.dp,
                        color = if (selected) Color(0xCCFFE4B0) else Color(0x99FFFFFF),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Text(
                        text = selectionOrder.toString(),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
            }
        }

        // Top-right translucent glass EXT · RATING pill
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color(0x9912141C),
            border = BorderStroke(0.75.dp, Color(0x40FFFFFF)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = if (isAnim) "▶ $extText" else extText,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isAnim) Color(0xFFFAD070) else Color(0xFFF2F2F5)
                )
                Text(
                    text = "·",
                    fontSize = 9.sp,
                    color = Color(0x88FFFFFF)
                )
                Text(
                    text = post.rating.uppercase(),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = when (post.rating.lowercase()) {
                        "g" -> Color(0xFF6BE08A)
                        "s" -> Color(0xFF7DD3FC)
                        "q" -> Color(0xFFF6BC54)
                        "e" -> Color(0xFFFF8589)
                        else -> Color.White
                    }
                )
            }
        }
    }
}

@Composable
private fun PaginationBar(
    state: MainUiState,
    vm: MainViewModel,
    onOpenJump: () -> Unit
) {
    LiquidGlassSurface(
        shape = RoundedCornerShape(20.dp),
        cornerRadiusDp = 20.dp,
        tone = LiquidGlassTone.PANEL,
        elevation = if (AppColors.IsDark) 10.dp else 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                LiquidGlassPillButton(
                    onClick = { vm.loadPage(state.currentPage - 1) },
                    enabled = state.currentPage > 1,
                    elevation = 2.dp,
                    modifier = Modifier.height(34.dp)
                ) {
                    Text(
                        text = "‹ 上一页",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (state.currentPage > 1) AppColors.TextPrimary else AppColors.TextMuted,
                        modifier = Modifier.padding(horizontal = 13.dp)
                    )
                }

                LiquidGlassPillButton(
                    onClick = onOpenJump,
                    active = true,
                    elevation = 4.dp,
                    modifier = Modifier.height(34.dp)
                ) {
                    Text(
                        text = if (state.knownLastPage != null) "第 ${state.currentPage}/${state.knownLastPage} 页 ▾"
                        else "第 ${state.currentPage} 页 ▾",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = AppColors.AccentText,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                }

                LiquidGlassPillButton(
                    onClick = { vm.loadPage(state.currentPage + 1) },
                    enabled = state.hasMore,
                    elevation = 2.dp,
                    modifier = Modifier.height(34.dp)
                ) {
                    Text(
                        text = "下一页 ›",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (state.hasMore) AppColors.TextPrimary else AppColors.TextMuted,
                        modifier = Modifier.padding(horizontal = 13.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("每页：", fontSize = 11.5.sp, color = AppColors.TextSecondary)
                listOf(20, 40, 60, 100).forEach { count ->
                    val active = state.perPage == count
                    LiquidGlassPillButton(
                        onClick = { vm.setPerPage(count) },
                        active = active,
                        elevation = if (active) 3.dp else 0.dp,
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text(
                            text = "$count",
                            fontSize = 11.5.sp,
                            color = if (active) AppColors.AccentText else AppColors.TextSecondary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 11.dp)
                        )
                    }
                }
            }
        }
    }
}

private data class WaterRipple(
    val x: Float,
    val y: Float,
    val bornMs: Long,
    val durationMs: Long = 1200L,
    val maxRadius: Float = 260f,
    val alpha: Float = 0.42f
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WelcomeView(
    state: MainUiState,
    vm: MainViewModel,
    topInset: androidx.compose.ui.unit.Dp
) {
    val ripples = remember { mutableStateListOf<WaterRipple>() }
    var frameMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showAltPhrase by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(4400)
            showAltPhrase = !showAltPhrase
        }
    }

    LaunchedEffect(Unit) {
        var lastAmbient = System.currentTimeMillis()
        while (true) {
            withFrameNanos {
                val now = System.currentTimeMillis()
                frameMs = now
                ripples.removeAll { now - it.bornMs >= it.durationMs }
                if (now - lastAmbient > 3200L && ripples.size < 2) {
                    lastAmbient = now
                    ripples.add(
                        WaterRipple(
                            x = -1f,
                            y = -1f,
                            bornMs = now,
                            durationMs = 1900L,
                            maxRadius = 280f,
                            alpha = 0.24f
                        )
                    )
                }
            }
        }
    }

    val isDark = AppColors.IsDark
    val ripplePrimary = if (isDark) Color(0xFFF3B14A) else Color(0xFFE79821)
    val rippleSubtle = if (isDark) Color.White else Color(0xFF111111)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                var lastX = -999f
                var lastY = -999f
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: continue
                        val pos = change.position
                        val now = System.currentTimeMillis()
                        if (change.pressed && !change.isConsumed) {
                            val dist = hypot(pos.x - lastX, pos.y - lastY)
                            if (dist >= 34f || !change.previousPressed) {
                                lastX = pos.x
                                lastY = pos.y
                                ripples.add(
                                    WaterRipple(
                                        x = pos.x,
                                        y = pos.y,
                                        bornMs = now,
                                        durationMs = if (!change.previousPressed) 1350L else 1050L,
                                        maxRadius = if (!change.previousPressed) 320f else 220f,
                                        alpha = if (!change.previousPressed) 0.48f else 0.34f
                                    )
                                )
                                if (ripples.size > 28) ripples.removeAt(0)
                            }
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val now = frameMs
            val w = size.width
            val h = size.height

            drawCircle(
                color = rippleSubtle.copy(alpha = 0.06f),
                radius = w * 0.36f,
                center = Offset(w * 0.24f, h * 0.39f),
                style = Stroke(width = 2f)
            )
            val threadPath = Path().apply {
                moveTo(w * 0.12f, h * 0.36f)
                cubicTo(w * 0.30f, h * 0.50f, w * 0.62f, h * 0.49f, w * 0.88f, h * 0.34f)
            }
            drawPath(
                path = threadPath,
                color = Color(0xFFE25822).copy(alpha = 0.72f),
                style = Stroke(width = 4.5f, cap = StrokeCap.Round)
            )
            drawCircle(Color(0xFFE25822), radius = 8f, center = Offset(w * 0.12f, h * 0.36f))
            drawCircle(Color(0xFFE79821), radius = 7f, center = Offset(w * 0.88f, h * 0.34f))

            for (i in ripples.indices) {
                val rp = ripples[i]
                val t = ((now - rp.bornMs).toFloat() / rp.durationMs).coerceIn(0f, 1f)
                if (t >= 1f) continue
                val ease = 1f - (1f - t).pow(3)
                val r = 14f + (rp.maxRadius - 14f) * ease
                val fade = (1f - t).pow(1.5f)
                val cx = if (rp.x >= 0f) rp.x else w * (0.25f + (rp.bornMs % 50) / 100f)
                val cy = if (rp.y >= 0f) rp.y else h * (0.25f + ((rp.bornMs / 7) % 45) / 100f)

                drawCircle(
                    brush = Brush.radialGradient(
                        0f to Color.Transparent,
                        0.72f to ripplePrimary.copy(alpha = rp.alpha * 0.22f * fade),
                        1f to Color.Transparent,
                        center = Offset(cx, cy),
                        radius = r + 10f
                    ),
                    radius = r + 10f,
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = ripplePrimary.copy(alpha = rp.alpha * fade),
                    radius = r,
                    center = Offset(cx, cy),
                    style = Stroke(width = (3.4f * (1f - t * 0.55f)).coerceAtLeast(1f))
                )
                if (r > 36f) {
                    drawCircle(
                        color = rippleSubtle.copy(alpha = rp.alpha * 0.28f * fade),
                        radius = r * 0.66f,
                        center = Offset(cx, cy),
                        style = Stroke(width = (2f * (1f - t * 0.5f)).coerceAtLeast(0.8f))
                    )
                }
            }
        }

        // Centered Kinetic Stage + Liquid Glass Saved & Explore Tag Pills
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 22.dp, end = 22.dp, top = topInset + 10.dp, bottom = 112.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 26.dp),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = showAltPhrase,
                    transitionSpec = {
                        (fadeIn(tween(420)) + slideInVertically(tween(420)) { 26 }) togetherWith
                            (fadeOut(tween(320)) + slideOutVertically(tween(320)) { -24 })
                    },
                    label = "kineticWordmark"
                ) { alt ->
                    Text(
                        text = if (alt) "VISUAL\nARCHIVE" else "DANBOORU\nGRABBER",
                        fontSize = 54.sp,
                        lineHeight = 52.sp,
                        letterSpacing = (-2.2).sp,
                        fontWeight = FontWeight.Black,
                        textAlign = TextAlign.Center,
                        color = AppColors.Accent
                    )
                }
            }

            // Top 5 Saved Bookmark Tags
            val topSaved = state.quickSearches.take(5)
            if (topSaved.isNotEmpty()) {
                Text(
                    text = "SAVED",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp,
                    color = AppColors.AccentText,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.padding(bottom = 14.dp)
                ) {
                    topSaved.forEach { item ->
                        val tokens = item.query.split(Regex("\\s+"))
                        val autoZh = if (state.showTagTranslation && state.dictSize > 0 && item.name.isEmpty() && tokens.size == 1) {
                            vm.lookupZh(tokens[0])
                        } else ""
                        val label = when {
                            item.name.isNotEmpty() -> "${item.name} · ${item.query}"
                            autoZh.isNotEmpty() -> "${item.query} · $autoZh"
                            else -> item.query
                        }
                        LiquidGlassPillButton(
                            onClick = { vm.startNewSearch(item.query) },
                            active = true,
                            elevation = 4.dp
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.5.sp,
                                color = AppColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            Text(
                text = "EXPLORE",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
                color = AppColors.TextMuted,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                listOf(
                    "hatsune_miku" to "初音未来",
                    "scenery" to "风景",
                    "blue_archive" to "蔚蓝档案",
                    "genshin_impact" to "原神",
                    "wlop" to "",
                    "animated" to "动图"
                ).forEach { (tag, zh) ->
                    LiquidGlassPillButton(
                        onClick = { vm.startNewSearch(tag) },
                        elevation = 4.dp
                    ) {
                        Text(
                            text = if (zh.isNotEmpty()) "$tag · $zh" else tag,
                            fontSize = 11.5.sp,
                            color = AppColors.TextPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ErrorView(
    message: String,
    topInset: androidx.compose.ui.unit.Dp,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = 24.dp, top = topInset, bottom = 124.dp),
        contentAlignment = Alignment.Center
    ) {
        LiquidGlassSurface(
            shape = RoundedCornerShape(20.dp),
            cornerRadiusDp = 20.dp,
            tone = LiquidGlassTone.PANEL,
            elevation = if (AppColors.IsDark) 14.dp else 8.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("加载失败", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = AppColors.RoseText)
                Text(message, fontSize = 12.5.sp, color = AppColors.TextSecondary, textAlign = TextAlign.Center)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onRetry,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = Color.White)
                    ) { Text("重试") }
                    OutlinedButton(
                        onClick = onOpenSettings,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, AppColors.BorderStrong)
                    ) { Text("检查代理设置") }
                }
            }
        }
    }
}

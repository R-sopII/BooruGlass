package com.danbooru.grabber.ui.components

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil.compose.SubcomposeAsyncImage
import com.danbooru.grabber.data.PostItem
import com.danbooru.grabber.ui.MainUiState
import com.danbooru.grabber.ui.MainViewModel
import com.danbooru.grabber.ui.theme.AppColors

/**
 * Full-screen in-window Lightbox overlay (replaces Dialog to eliminate OEM ROM window-inset
 * overflows where bottom action buttons could get pushed off-screen).
 */
@kotlin.OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LightboxDialog(
    posts: List<PostItem>,
    initialIndex: Int,
    state: MainUiState,
    vm: MainViewModel,
    onCurrentPostChanged: (Long) -> Unit = {},
    onDismiss: () -> Unit
) {
    if (posts.isEmpty() || initialIndex !in posts.indices) return
    val context = LocalContext.current
    val pagerState = rememberPagerState(initialPage = initialIndex) { posts.size }
    var showTagsSheet by remember { mutableStateOf(false) }
    var showOriginalMap by remember { mutableStateOf<Set<Long>>(emptySet()) }

    val currentPost = posts.getOrNull(pagerState.currentPage) ?: return
    LaunchedEffect(currentPost.id) {
        onCurrentPostChanged(currentPost.id)
    }
    val isSelected = currentPost.id in state.selectedPosts
    val showingOrig = currentPost.id in showOriginalMap

    BackHandler(enabled = !showTagsSheet, onBack = onDismiss)

    // Consume background touches so nothing leaks through to the gallery underneath
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFA07090F))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 1. Top Header Bar (always inside safe area)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0D111B))
                .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "#${currentPost.id}",
                    color = Color(0xFFA5B4FC),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentPost.postUrl)))
                        }
                    }
                )
                Surface(
                    shape = RoundedCornerShape(5.dp),
                    color = AppColors.ratingColor(currentPost.rating)
                ) {
                    Text(
                        text = currentPost.rating.uppercase(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (currentPost.rating == "q") Color.Black else Color.White,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(5.dp),
                    color = if (currentPost.mediaKind != "static") AppColors.Purple else AppColors.BgElevated
                ) {
                    Text(
                        text = currentPost.fileExt.uppercase().ifEmpty { "IMG" },
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                    )
                }
                Text(
                    text = "${pagerState.currentPage + 1}/${posts.size}",
                    color = AppColors.TextSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!showingOrig && currentPost.mediaKind == "static" &&
                    currentPost.originalUrl.isNotEmpty() && currentPost.originalUrl != currentPost.sampleUrl
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = AppColors.BgElevated,
                        border = BorderStroke(1.dp, AppColors.BorderStrong),
                        modifier = Modifier.clickable { showOriginalMap = showOriginalMap + currentPost.id }
                    ) {
                        Text(
                            text = "查看原图",
                            fontSize = 11.sp,
                            color = AppColors.TextPrimary,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.Close, "关闭", tint = Color.White, modifier = Modifier.size(21.dp))
                }
            }
        }
        HorizontalDivider(color = AppColors.Border.copy(alpha = 0.6f))

        // 2. Center Media Stage (occupies exact remaining height between top and bottom bars)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { pageIdx ->
                val post = posts[pageIdx]
                val wantOrig = post.id in showOriginalMap
                val previewUrl = if (wantOrig) post.originalUrl else post.sampleUrl.ifEmpty { post.originalUrl }
                val isVideo = post.mediaKind == "video" ||
                    previewUrl.substringBefore('?').lowercase().let { it.endsWith(".mp4") || it.endsWith(".webm") }

                if (isVideo) {
                    VideoStage(
                        url = previewUrl,
                        vm = vm,
                        isCurrentPage = pageIdx == pagerState.currentPage
                    )
                } else {
                    ZoomableImageStage(url = previewUrl)
                }
            }
        }

        HorizontalDivider(color = AppColors.Border.copy(alpha = 0.6f))

        // 3. Bottom Metadata & Action Bar (guaranteed inside visible viewport above navigation bar)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0D111B))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "${currentPost.width}×${currentPost.height}  ·  ${formatBytesShort(currentPost.fileSize)}  ·  ★ ${currentPost.score}  ·  ♥ ${currentPost.favCount}",
                color = AppColors.TextSecondary,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { vm.toggleSelect(currentPost) },
                    modifier = Modifier.weight(1.25f).height(40.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSelected) AppColors.Emerald else AppColors.Accent
                    )
                ) {
                    Icon(
                        if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (isSelected) "已勾选" else "勾选此图",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = { vm.downloadSingle(currentPost) },
                    modifier = Modifier.weight(0.9f).height(40.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AppColors.BorderStrong)
                ) {
                    Icon(Icons.Rounded.Download, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("下载", fontSize = 12.5.sp, color = Color.White, maxLines = 1)
                }

                OutlinedButton(
                    onClick = { showTagsSheet = true },
                    modifier = Modifier.weight(0.9f).height(40.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AppColors.BorderStrong)
                ) {
                    Icon(Icons.Rounded.Tag, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("标签", fontSize = 12.5.sp, color = Color.White, maxLines = 1)
                }
            }
        }
    }

    // Categorized Bilingual Tags Sheet
    if (showTagsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTagsSheet = false },
            containerColor = AppColors.BgSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("帖子 #${currentPost.id} 标签", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = AppColors.TextPrimary)
                        Text("点击标签追加搜索 · 点 ⊘ 直接加入屏蔽词", fontSize = 11.5.sp, color = AppColors.TextMuted)
                    }
                    IconButton(onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentPost.postUrl)))
                        }
                    }) {
                        Icon(Icons.Rounded.OpenInBrowser, "打开原帖", tint = AppColors.AccentText)
                    }
                }

                val groups = listOf(
                    Triple("画师 (Artist)", 1, currentPost.artists),
                    Triple("角色 (Character)", 4, currentPost.characters),
                    Triple("作品 (Copyright)", 3, currentPost.copyrights),
                    Triple("常规标签 (General)", 0, currentPost.generalTags),
                    Triple("元标签 (Meta)", 5, currentPost.metaTags)
                )
                groups.forEach { (title, cat, tags) ->
                    if (tags.isNotEmpty()) {
                        Text(title, fontSize = 11.5.sp, color = AppColors.TextMuted)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            tags.forEach { tag ->
                                val zh = if (state.showTagTranslation && state.dictSize > 0) vm.lookupZh(tag) else ""
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = AppColors.BgElevated,
                                    border = BorderStroke(1.dp, AppColors.Border)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Row(
                                            modifier = Modifier
                                                .clickable { vm.appendTagToSearch(tag) }
                                                .padding(horizontal = 10.dp, vertical = 5.dp),
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(tag, fontSize = 12.sp, color = AppColors.tagCategoryColor(cat))
                                            if (zh.isNotEmpty()) {
                                                Text(zh, fontSize = 11.sp, color = AppColors.TextSecondary)
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .background(AppColors.RoseSoft)
                                                .clickable {
                                                    showTagsSheet = false
                                                    vm.quickBlockFromLightbox(tag)
                                                }
                                                .padding(horizontal = 8.dp, vertical = 5.dp)
                                        ) {
                                            Text("⊘", fontSize = 12.sp, color = AppColors.RoseText)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomableImageStage(url: String) {
    var scale by remember(url) { mutableFloatStateOf(1f) }
    var offset by remember(url) { mutableStateOf(Offset.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(url) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.05f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    }
                )
            }
            .pointerInput(url) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val nextScale = (scale * zoom).coerceIn(1f, 5f)
                    scale = nextScale
                    offset = if (nextScale > 1.02f) offset + pan else Offset.Zero
                }
            },
        contentAlignment = Alignment.Center
    ) {
        SubcomposeAsyncImage(
            model = url,
            contentDescription = "高清预览",
            contentScale = ContentScale.Fit,
            loading = {
                CircularProgressIndicator(color = AppColors.Accent, modifier = Modifier.size(34.dp))
            },
            error = {
                Text("图片加载失败，请检查代理连接", color = AppColors.TextSecondary, fontSize = 13.sp)
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoStage(
    url: String,
    vm: MainViewModel,
    isCurrentPage: Boolean
) {
    val context = LocalContext.current
    val player = remember(url) {
        val dataSourceFactory = OkHttpDataSource.Factory(vm.httpFactory.client())
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ALL
                setMediaItem(MediaItem.fromUri(url))
                prepare()
            }
    }

    DisposableEffect(player, isCurrentPage) {
        player.playWhenReady = isCurrentPage
        onDispose {
            if (!isCurrentPage) player.pause()
        }
    }

    DisposableEffect(url) {
        onDispose { player.release() }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = true
                }
            },
            update = { it.player = player },
            modifier = Modifier.fillMaxSize()
        )
    }
}

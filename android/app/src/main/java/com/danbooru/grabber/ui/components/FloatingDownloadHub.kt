package com.danbooru.grabber.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.danbooru.grabber.data.BatchProgress
import com.danbooru.grabber.data.TaskState
import com.danbooru.grabber.ui.MainUiState
import com.danbooru.grabber.ui.MainViewModel
import com.danbooru.grabber.ui.theme.AppColors

/**
 * Floating iOS 26 Liquid Glass Download Hub positioned cleanly above the bottom 3-tab dock.
 * Matches PC's luminous glass capsule & refractive lens download button (never solid black in Light mode).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FloatingDownloadHub(
    state: MainUiState,
    progress: BatchProgress,
    vm: MainViewModel,
    showScrollTop: Boolean,
    onScrollTop: () -> Unit,
    onPickCustomFolder: () -> Unit,
    modifier: Modifier = Modifier
) {
    var trayOpen by remember { mutableStateOf(false) }
    var trayTab by remember { mutableIntStateOf(0) } // 0 = cart, 1 = queue

    val selectedCount = state.selectedPosts.size
    val badgeScale = remember { Animatable(1f) }
    LaunchedEffect(selectedCount) {
        if (selectedCount > 0) {
            badgeScale.snapTo(1.26f)
            badgeScale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
        }
    }
    val selectedBytes = remember(state.selectedPosts) {
        state.selectedPosts.values.sumOf { it.fileSize }
    }
    val finishedCount = progress.done + progress.skipped + progress.failed + progress.cancelled
    val progressFrac = if (progress.total > 0) (finishedCount.toFloat() / progress.total).coerceIn(0f, 1f) else 0f

    Column(
        modifier = modifier
            .navigationBarsPadding()
            .padding(end = 14.dp, bottom = 84.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Animated Upward Liquid Glass Tray
        AnimatedVisibility(
            visible = trayOpen,
            enter = fadeIn(tween(200)) + expandVertically(tween(240), expandFrom = Alignment.Bottom),
            exit = fadeOut(tween(150)) + shrinkVertically(tween(180), shrinkTowards = Alignment.Bottom)
        ) {
            LiquidGlassSurface(
                modifier = Modifier
                    .widthIn(min = 290.dp, max = 354.dp)
                    .fillMaxWidth(0.92f),
                shape = RoundedCornerShape(20.dp),
                cornerRadiusDp = 20.dp,
                tone = LiquidGlassTone.PANEL,
                elevation = if (AppColors.IsDark) 18.dp else 12.dp,
                contentAlignment = Alignment.TopStart
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            TrayTabPill("已选清单 ($selectedCount)", trayTab == 0) { trayTab = 0 }
                            val qLabel = if (progress.total > 0) "队列 ($finishedCount/${progress.total})" else "下载队列"
                            TrayTabPill(qLabel, trayTab == 1) { trayTab = 1 }
                        }
                        IconButton(onClick = { trayOpen = false }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Close, "收起", tint = AppColors.TextSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                    HorizontalDivider(color = AppColors.Border.copy(alpha = 0.65f))

                    if (trayTab == 0) {
                        Column(
                            modifier = Modifier.padding(11.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(AppColors.GlassPill)
                                    .padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "保存至: ${vm.resolveSaveDisplayPath()}",
                                    fontSize = 11.sp,
                                    color = AppColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "改目录",
                                    fontSize = 11.5.sp,
                                    color = AppColors.AccentText,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .padding(start = 8.dp)
                                        .clickable(onClick = onPickCustomFolder)
                                )
                            }

                            if (state.selectedPosts.isEmpty()) {
                                Text(
                                    text = "尚未勾选任何图片（点击图片左上角勾选框即可加入队列）",
                                    fontSize = 12.sp,
                                    color = AppColors.TextMuted,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            } else {
                                FlowRow(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 180.dp)
                                        .verticalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    state.selectedPosts.values.forEach { post ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = AppColors.GlassPill,
                                            border = BorderStroke(1.dp, AppColors.Border)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(start = 3.dp, end = 6.dp, top = 3.dp, bottom = 3.dp)
                                            ) {
                                                AsyncImage(
                                                    model = post.thumbUrl,
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(26.dp)
                                                        .clip(RoundedCornerShape(5.dp))
                                                )
                                                Spacer(Modifier.width(5.dp))
                                                Text(
                                                    text = "#${post.id}",
                                                    fontSize = 11.sp,
                                                    color = AppColors.TextPrimary
                                                )
                                                Spacer(Modifier.width(5.dp))
                                                Text(
                                                    text = "×",
                                                    fontSize = 14.sp,
                                                    color = AppColors.TextMuted,
                                                    modifier = Modifier.clickable { vm.removeFromSelection(post.id) }
                                                )
                                            }
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(onClick = { vm.clearSelection() }) {
                                        Text("清空已选", fontSize = 12.sp, color = AppColors.TextSecondary)
                                    }
                                    Text(
                                        text = "共 $selectedCount 张 · ${formatBytesShort(selectedBytes)}",
                                        fontSize = 11.5.sp,
                                        color = AppColors.TextMuted
                                    )
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.padding(11.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val badgeText = when {
                                    progress.active -> "下载中"
                                    progress.total == 0 -> "空闲"
                                    progress.failed > 0 || progress.cancelled > 0 -> "部分未完成"
                                    else -> "全部完成"
                                }
                                val badgeColor = when {
                                    progress.active -> AppColors.Accent
                                    progress.total == 0 -> AppColors.TextMuted
                                    progress.failed > 0 || progress.cancelled > 0 -> AppColors.Amber
                                    else -> AppColors.Emerald
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = badgeColor.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = badgeText,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = badgeColor,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                                    )
                                }
                                if (progress.speedBps > 0 && progress.active) {
                                    Text("${formatBytesShort(progress.speedBps)}/s", fontSize = 11.sp, color = AppColors.TextMuted)
                                } else if (progress.bytesDone > 0) {
                                    Text("已接收 ${formatBytesShort(progress.bytesDone)}", fontSize = 11.sp, color = AppColors.TextMuted)
                                }
                            }

                            if (progress.total > 0) {
                                Text(
                                    text = "进度 $finishedCount/${progress.total}（成功 ${progress.done} · 跳过 ${progress.skipped} · 失败 ${progress.failed}）",
                                    fontSize = 11.5.sp,
                                    color = AppColors.TextSecondary
                                )
                                LinearProgressIndicator(
                                    progress = { progressFrac },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(999.dp)),
                                    color = AppColors.Accent,
                                    trackColor = AppColors.BgElevated
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (progress.active) {
                                        OutlinedButton(
                                            onClick = { vm.cancelDownload() },
                                            modifier = Modifier.height(30.dp),
                                            border = BorderStroke(1.dp, AppColors.Rose.copy(alpha = 0.5f))
                                        ) { Text("取消下载", fontSize = 11.5.sp, color = AppColors.RoseText) }
                                    } else if (progress.failed + progress.cancelled > 0) {
                                        Button(
                                            onClick = { vm.retryFailedDownloads() },
                                            modifier = Modifier.height(30.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent)
                                        ) { Text("重试失败项", fontSize = 11.5.sp) }
                                    }
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 170.dp)
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    progress.tasks.forEach { t ->
                                        val (stText, stColor) = when (t.status) {
                                            TaskState.QUEUED -> "排队中" to AppColors.TextMuted
                                            TaskState.DOWNLOADING -> {
                                                val p = if (t.totalBytes > 0) " (${(t.bytesWritten * 100 / t.totalBytes).coerceIn(0, 100)}%)" else ""
                                                "下载中$p" to AppColors.AccentText
                                            }
                                            TaskState.DONE -> "已完成" to AppColors.EmeraldText
                                            TaskState.SKIPPED -> "已跳过" to AppColors.Sky
                                            TaskState.FAILED -> "失败: ${t.error}" to AppColors.RoseText
                                            TaskState.CANCELLED -> "已取消" to AppColors.Amber
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(AppColors.GlassPill)
                                                .padding(horizontal = 8.dp, vertical = 5.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = t.fileName,
                                                fontSize = 11.sp,
                                                color = AppColors.TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = stText,
                                                fontSize = 10.5.sp,
                                                color = stColor,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            } else {
                                Text("暂无下载记录", fontSize = 12.sp, color = AppColors.TextMuted)
                            }
                        }
                    }
                }
            }
        }

        // Bottom Floating Row: Scroll-to-Top Circle + Liquid Glass Download Capsule
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AnimatedVisibility(
                visible = showScrollTop,
                enter = fadeIn(tween(220)) + scaleIn(tween(220), initialScale = 0.8f),
                exit = fadeOut(tween(160)) + scaleOut(tween(160), targetScale = 0.8f)
            ) {
                LiquidGlassPillButton(
                    onClick = onScrollTop,
                    shape = CircleShape,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "回到顶部",
                        tint = AppColors.TextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            LiquidGlassSurface(
                shape = RoundedCornerShape(999.dp),
                cornerRadiusDp = 999.dp,
                tone = LiquidGlassTone.CAPSULE,
                accentRim = selectedCount > 0 || progress.active,
                elevation = if (AppColors.IsDark) 16.dp else 10.dp
            ) {
                Box {
                    Row(
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        // Cart & Queue Pill
                        Row(
                            modifier = Modifier
                                .height(34.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(AppColors.GlassPill)
                                .clickable {
                                    if (!trayOpen && progress.active) trayTab = 1
                                    trayOpen = !trayOpen
                                }
                                .padding(start = 5.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer {
                                        scaleX = badgeScale.value
                                        scaleY = badgeScale.value
                                    }
                                    .clip(CircleShape)
                                    .background(if (selectedCount > 0) AppColors.Accent else AppColors.BgBase.copy(alpha = 0.72f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = selectedCount.toString(),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selectedCount > 0) Color.White else AppColors.TextPrimary
                                )
                            }
                            Text(
                                text = formatBytesShort(selectedBytes),
                                fontSize = 11.sp,
                                color = if (selectedCount > 0) AppColors.AccentText else AppColors.TextSecondary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Icon(
                                Icons.Rounded.KeyboardArrowUp,
                                contentDescription = "展开",
                                tint = AppColors.TextSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                        }

                        // Folder Circle
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(AppColors.GlassPill)
                                .clickable(onClick = onPickCustomFolder),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.FolderOpen,
                                contentDescription = "选择保存目录",
                                tint = AppColors.TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        // Luminous Liquid Glass Download Button (matches PC --lg-lens-bg material!)
                        val btnEnabled = selectedCount > 0 || progress.active
                        LiquidGlassPillButton(
                            onClick = {
                                if (progress.active) {
                                    trayTab = 1
                                    trayOpen = true
                                } else {
                                    vm.startBatchDownload()
                                }
                            },
                            active = btnEnabled,
                            enabled = btnEnabled,
                            elevation = if (btnEnabled) 6.dp else 0.dp,
                            modifier = Modifier.height(34.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Download,
                                    contentDescription = null,
                                    tint = if (btnEnabled) AppColors.AccentText else AppColors.TextMuted,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = when {
                                        progress.active -> "下载中 $finishedCount/${progress.total}"
                                        selectedCount > 0 -> "下载 ($selectedCount)"
                                        else -> "下载"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (btnEnabled) AppColors.AccentText else AppColors.TextMuted
                                )
                            }
                        }
                    }

                    if (progress.active && progressFrac > 0f) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth(progressFrac)
                                .height(3.dp)
                                .background(AppColors.Accent)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrayTabPill(label: String, active: Boolean, onClick: () -> Unit) {
    LiquidGlassPillButton(
        onClick = onClick,
        active = active,
        elevation = if (active) 4.dp else 0.dp,
        modifier = Modifier.height(28.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (active) AppColors.AccentText else AppColors.TextSecondary,
            modifier = Modifier.padding(horizontal = 11.dp)
        )
    }
}

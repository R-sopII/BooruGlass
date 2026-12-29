package com.danbooru.grabber.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.danbooru.grabber.data.TagFilter
import com.danbooru.grabber.ui.MainUiState
import com.danbooru.grabber.ui.MainViewModel
import com.danbooru.grabber.ui.theme.AppColors

/**
 * Floating iOS 26 Liquid Glass Quick Bookmarks Right Side Drawer (triggered by left-swipe on 搜索 page).
 * Top-right `+` button immediately quick-saves the current search tag(s), or toggles manual add form.
 */
@Composable
fun RightBookmarkDrawerContent(
    state: MainUiState,
    vm: MainViewModel,
    onSelectQuery: (String) -> Unit,
    onCloseDrawer: () -> Unit
) {
    var showAddForm by remember { mutableStateOf(false) }
    var draftName by remember { mutableStateOf("") }
    var draftQuery by remember(state.tagQuery, showAddForm) {
        mutableStateOf(if (showAddForm) state.tagQuery.trim() else "")
    }

    LiquidGlassSurface(
        modifier = Modifier
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(top = 8.dp, bottom = 10.dp, end = 10.dp)
            .fillMaxHeight()
            .width(314.dp),
        shape = RoundedCornerShape(24.dp),
        cornerRadiusDp = 24.dp,
        tone = LiquidGlassTone.PANEL,
        elevation = if (AppColors.IsDark) 20.dp else 14.dp,
        contentAlignment = Alignment.TopStart
    ) {
        Column(modifier = Modifier.fillMaxHeight()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.Bookmark,
                        contentDescription = null,
                        tint = AppColors.Accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "快捷书签",
                        color = AppColors.TextPrimary,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = AppColors.AccentSoft
                    ) {
                        Text(
                            text = state.quickSearches.size.toString(),
                            color = AppColors.AccentText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.5.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    val currentQuery = TagFilter.splitQueryTokens(state.tagQuery).joinToString(" ")
                    val canQuickSave = currentQuery.isNotEmpty() && !vm.isQuerySaved(currentQuery)
                    IconButton(onClick = {
                        if (!showAddForm && canQuickSave) {
                            vm.addQuickSearch(currentQuery)
                        } else {
                            showAddForm = !showAddForm
                        }
                    }) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = if (canQuickSave) "快捷收藏当前搜索 Tag" else "手动添加书签",
                            tint = if (showAddForm || canQuickSave) AppColors.Accent else AppColors.TextPrimary
                        )
                    }
                    IconButton(onClick = onCloseDrawer) {
                        Icon(Icons.Rounded.Close, contentDescription = "收起书签", tint = AppColors.TextSecondary)
                    }
                }
            }
            HorizontalDivider(color = AppColors.Border.copy(alpha = 0.65f))

            // Expandable Quick Add Form
            AnimatedVisibility(
                visible = showAddForm,
                enter = fadeIn(tween(180)) + expandVertically(tween(220)),
                exit = fadeOut(tween(140)) + shrinkVertically(tween(160))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AppColors.GlassPill)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = { draftName = it },
                        placeholder = { Text("备注名（选填，如 初音精选）", fontSize = 12.sp, color = AppColors.TextMuted) },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 12.5.sp, color = AppColors.TextPrimary),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AppColors.Accent,
                            unfocusedBorderColor = AppColors.Border,
                            focusedContainerColor = AppColors.BgElevated,
                            unfocusedContainerColor = AppColors.BgElevated
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = draftQuery,
                            onValueChange = { draftQuery = it },
                            placeholder = { Text("搜索 Tag 组合", fontSize = 12.sp, color = AppColors.TextMuted) },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 12.5.sp, color = AppColors.TextPrimary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = {
                                if (draftQuery.isNotBlank()) {
                                    vm.addQuickSearch(draftQuery, draftName)
                                    draftName = ""
                                    draftQuery = ""
                                    showAddForm = false
                                }
                            }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AppColors.Accent,
                                unfocusedBorderColor = AppColors.Border,
                                focusedContainerColor = AppColors.BgElevated,
                                unfocusedContainerColor = AppColors.BgElevated
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (draftQuery.isNotBlank()) {
                                    vm.addQuickSearch(draftQuery, draftName)
                                    draftName = ""
                                    draftQuery = ""
                                    showAddForm = false
                                } else {
                                    vm.showToast("请输入要收藏的搜索 Tag")
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier.height(48.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AppColors.Accent,
                                contentColor = Color.White
                            )
                        ) { Text("保存", fontSize = 12.5.sp, fontWeight = FontWeight.Bold) }
                    }
                }
                HorizontalDivider(color = AppColors.Border.copy(alpha = 0.65f))
            }

            if (state.quickSearches.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "暂无快捷书签\n点右上角 + 可一键收藏当前搜索 Tag（或手动添加）\n点击任意书签即可直接搜索",
                        color = AppColors.TextMuted,
                        fontSize = 12.5.sp,
                        lineHeight = 20.sp
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    itemsIndexed(state.quickSearches, key = { _, item -> item.query }) { idx, item ->
                        val tokens = item.query.split(Regex("\\s+"))
                        val autoZh = if (state.showTagTranslation && state.dictSize > 0 && item.name.isEmpty() && tokens.size == 1) {
                            vm.lookupZh(tokens[0])
                        } else ""
                        val primaryText = item.name.ifEmpty {
                            if (autoZh.isNotEmpty()) "${item.query} · $autoZh" else item.query
                        }
                        val subText = if (item.name.isNotEmpty()) item.query else ""

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onCloseDrawer()
                                    onSelectQuery(item.query)
                                }
                                .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = primaryText,
                                    color = AppColors.TextPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (subText.isNotEmpty()) {
                                    Text(
                                        text = subText,
                                        color = AppColors.TextSecondary,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (idx > 0) {
                                    IconButton(
                                        onClick = { vm.moveQuickSearchToTop(item.query) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.ArrowUpward,
                                            contentDescription = "置顶",
                                            tint = AppColors.TextMuted,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { vm.removeQuickSearch(item.query) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "删除书签",
                                        tint = AppColors.TextMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = AppColors.Border.copy(alpha = 0.5f))
                    }
                }
            }
        }
    }
}

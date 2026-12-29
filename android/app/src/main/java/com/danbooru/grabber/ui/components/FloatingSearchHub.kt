package com.danbooru.grabber.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.danbooru.grabber.data.AutocompleteItem
import com.danbooru.grabber.data.BooruSources
import com.danbooru.grabber.data.TagFilter
import com.danbooru.grabber.ui.MainUiState
import com.danbooru.grabber.ui.MainViewModel
import com.danbooru.grabber.ui.theme.AppColors

/**
 * Ultra-Clean Top Floating Liquid Glass Search + Filter Bar for Android:
 * - Left: [● 筛选] Liquid Glass pill (contains Multi-Source Switcher + Rating/Sort/Media/Density/Batch inside downward popover)
 * - Right (full remaining width): Wide Liquid Glass Search Capsule using TextFieldValue so cursor dragging
 *   & multi-tag editing at the end work 100% natively (no cramped source/star/bookmark clutter!).
 * - Compact Multi-Tag Chips strip automatically appears underneath when 2+ tags are entered.
 */
@Composable
fun FloatingSearchHub(
    state: MainUiState,
    vm: MainViewModel,
    filterOpen: Boolean,
    onToggleFilter: () -> Unit,
    onCloseFilter: () -> Unit,
    modifier: Modifier = Modifier
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val activeSource = BooruSources.resolve(state.sourceId, state.config)

    // Proper TextFieldValue state: preserves native cursor dragging, horizontal text scrolling & IME
    // composition with zero interference, and only syncs programmatically when tagQueryExternalVersion bumps.
    var tfv by remember {
        mutableStateOf(TextFieldValue(text = state.tagQuery, selection = TextRange(state.tagQuery.length)))
    }
    LaunchedEffect(state.tagQueryExternalVersion) {
        if (state.tagQueryExternalVersion > 0) {
            val targetText = state.tagQuery
            val targetCursor = (state.tagQueryCursorPos ?: targetText.length).coerceIn(0, targetText.length)
            tfv = TextFieldValue(
                text = targetText,
                selection = TextRange(targetCursor)
            )
        }
    }

    val queryTokens = remember(state.tagQuery) { TagFilter.splitQueryTokens(state.tagQuery) }

    fun submitSearch(queryOverride: String? = null) {
        onCloseFilter()
        vm.clearSearchAutocomplete()
        keyboard?.hide()
        focusManager.clearFocus()
        vm.startNewSearch(queryOverride)
    }

    Column(
        modifier = modifier
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .widthIn(max = 680.dp)
            .fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        // Ultra-clean 2-piece Top Row: [● 筛选] + [        Wide Multi-Tag Search Capsule        ×  🔍]
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. Left Top Filter Pill (shows active source color dot; opens downward Filter + Source popover)
            LiquidGlassPillButton(
                onClick = {
                    vm.clearSearchAutocomplete()
                    keyboard?.hide()
                    focusManager.clearFocus()
                    onToggleFilter()
                },
                active = filterOpen,
                modifier = Modifier.height(44.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(Color(activeSource.accentHex))
                    )
                    Icon(
                        imageVector = Icons.Rounded.FilterList,
                        contentDescription = "筛选与图源",
                        tint = if (filterOpen) AppColors.AccentText else AppColors.TextPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = "筛选",
                        color = if (filterOpen) AppColors.AccentText else AppColors.TextPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            // 2. Wide Liquid Glass Search Capsule (generous space for multi-tag input & cursor dragging!)
            LiquidGlassSurface(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp),
                shape = RoundedCornerShape(999.dp),
                cornerRadiusDp = 999.dp,
                tone = LiquidGlassTone.CAPSULE,
                accentRim = state.searchAutocomplete.isNotEmpty(),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BasicTextField(
                        value = tfv,
                        onValueChange = { nextVal ->
                            if (filterOpen) onCloseFilter()
                            val textChanged = nextVal.text != tfv.text
                            tfv = nextVal
                            if (textChanged) {
                                vm.onTagQueryChange(nextVal.text, nextVal.selection.end)
                            }
                        },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = AppColors.TextPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        cursorBrush = SolidColor(AppColors.Accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submitSearch() }),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .focusRequester(focusRequester),
                        decorationBox = { innerTextField ->
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .padding(end = 8.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (tfv.text.isEmpty()) {
                                    Text(
                                        text = "多 Tag 空格分隔（如 初音 长发 -漫画）",
                                        color = AppColors.TextMuted,
                                        fontSize = 12.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                innerTextField()
                            }
                        }
                    )

                    if (tfv.text.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(AppColors.GlassPill)
                                .clickable {
                                    tfv = TextFieldValue("", TextRange(0))
                                    vm.onTagQueryChange("", 0)
                                    vm.clearSearchAutocomplete()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "清空",
                                tint = AppColors.TextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    // Luminous Liquid Glass Search Action Button
                    LiquidGlassPillButton(
                        onClick = { submitSearch() },
                        active = true,
                        elevation = 4.dp,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = "搜索",
                            tint = AppColors.AccentText,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }

        // Compact Multi-Tag Chips Strip (shown cleanly when 2+ tags are entered and dropdowns are closed)
        AnimatedVisibility(
            visible = queryTokens.size >= 2 && !filterOpen && state.searchAutocomplete.isEmpty(),
            enter = fadeIn(tween(160)) + expandVertically(tween(200), expandFrom = Alignment.Top),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(150), shrinkTowards = Alignment.Top)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                queryTokens.forEachIndexed { idx, tok ->
                    val isNeg = tok.startsWith("-")
                    val isOr = tok.startsWith("~") || '|' in tok
                    val zh = if (state.showTagTranslation && state.dictSize > 0) vm.lookupZh(tok) else ""
                    LiquidGlassSurface(
                        shape = RoundedCornerShape(999.dp),
                        cornerRadiusDp = 999.dp,
                        tone = LiquidGlassTone.CAPSULE,
                        elevation = 4.dp,
                        accentRim = isOr
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 5.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = tok,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = when {
                                    isNeg -> AppColors.RoseText
                                    isOr -> AppColors.AccentText
                                    else -> AppColors.TextPrimary
                                },
                                maxLines = 1
                            )
                            if (zh.isNotEmpty()) {
                                Text(
                                    text = zh,
                                    fontSize = 10.5.sp,
                                    color = AppColors.TextSecondary,
                                    maxLines = 1
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(17.dp)
                                    .clip(CircleShape)
                                    .background(AppColors.GlassPill)
                                    .clickable { vm.removeTagTokenAt(idx) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "移除标签",
                                    tint = AppColors.TextSecondary,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }
                    }
                }

                // Quick "+ 追加" pill: appends trailing space and places cursor straight at the end!
                LiquidGlassPillButton(
                    onClick = {
                        val trimmed = tfv.text.trimEnd()
                        val nextText = if (trimmed.isEmpty()) "" else "$trimmed "
                        tfv = TextFieldValue(nextText, TextRange(nextText.length))
                        vm.onTagQueryChange(nextText, nextText.length)
                        runCatching { focusRequester.requestFocus() }
                        keyboard?.show()
                    },
                    active = true,
                    elevation = 3.dp,
                    modifier = Modifier.height(26.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = "追加新标签",
                            tint = AppColors.AccentText,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "加Tag",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = AppColors.AccentText
                        )
                    }
                }
            }
        }

        // Downward-Popping Liquid Glass Filter + Source Switcher Popover
        AnimatedVisibility(
            visible = filterOpen,
            enter = fadeIn(tween(180)) + expandVertically(tween(240), expandFrom = Alignment.Top),
            exit = fadeOut(tween(140)) + shrinkVertically(tween(180), shrinkTowards = Alignment.Top)
        ) {
            FilterDropdownPopover(
                state = state,
                vm = vm,
                onClose = onCloseFilter
            )
        }

        // Animated Liquid Glass Autocomplete Dropdown
        AnimatedVisibility(
            visible = state.searchAutocomplete.isNotEmpty() && !filterOpen,
            enter = fadeIn(tween(180)) + expandVertically(tween(220), expandFrom = Alignment.Top),
            exit = fadeOut(tween(140)) + shrinkVertically(tween(160), shrinkTowards = Alignment.Top)
        ) {
            FloatingAutocompleteCard(
                items = state.searchAutocomplete,
                onSelect = { item ->
                    val nextCursor = vm.applySearchAutocomplete(item.value, tfv.selection.end)
                    val updated = vm.uiState.value.tagQuery
                    tfv = TextFieldValue(
                        text = updated,
                        selection = TextRange(nextCursor.coerceIn(0, updated.length))
                    )
                }
            )
        }
    }
}

@Composable
private fun FilterDropdownPopover(
    state: MainUiState,
    vm: MainViewModel,
    onClose: () -> Unit
) {
    val activeSrc = BooruSources.resolve(state.sourceId, state.config)
    val supportedRatings = activeSrc.supportedRatings
    val effectiveRatings = state.ratings.intersect(supportedRatings).ifEmpty { supportedRatings }
    val ratingHint = if (supportedRatings.size < 4) {
        val order = listOf("g", "s", "q", "e").filter { it in supportedRatings }.map { it.uppercase() }
        if ("e" in supportedRatings) "支持 ${order.joinToString(" / ")}"
        else if (order == listOf("G")) "仅支持全年龄 G"
        else "仅支持 ${order.joinToString(" / ")}（无 R18）"
    } else ""

    LiquidGlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 520.dp),
        shape = RoundedCornerShape(22.dp),
        cornerRadiusDp = 22.dp,
        tone = LiquidGlassTone.PANEL,
        elevation = if (AppColors.IsDark) 18.dp else 12.dp,
        contentAlignment = Alignment.TopStart
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 15.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "筛选、图源与视图",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppColors.TextPrimary
                )
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(AppColors.GlassPill)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "收起筛选",
                        tint = AppColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            HorizontalDivider(color = AppColors.Border.copy(alpha = 0.6f))

            // 0. Multi-Source Site Switcher (moved cleanly from Search Bar into Filter!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("图源站点", fontSize = 11.5.sp, color = AppColors.TextSecondary, fontWeight = FontWeight.Medium)
                Text(
                    text = "${activeSrc.name} · ${activeSrc.badge}",
                    fontSize = 10.5.sp,
                    color = AppColors.AccentText,
                    fontWeight = FontWeight.SemiBold
                )
            }
            BooruSources.all.chunked(2).forEach { rowSources ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rowSources.forEach { src ->
                        val isSelected = src.id == activeSrc.id
                        val accent = Color(src.accentHex)
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { vm.selectSource(src.id) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) accent.copy(alpha = if (AppColors.IsDark) 0.22f else 0.14f) else AppColors.GlassPill,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isSelected) accent.copy(alpha = 0.8f) else AppColors.Border
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(accent)
                                )
                                Text(
                                    text = src.shortName,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                    color = AppColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSelected) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 1. Rating Filter
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("分级筛选", fontSize = 11.5.sp, color = AppColors.TextSecondary, fontWeight = FontWeight.Medium)
                if (ratingHint.isNotEmpty()) {
                    val isSfwBadge = "e" !in supportedRatings
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isSfwBadge) AppColors.EmeraldSoft else AppColors.GlassPill
                    ) {
                        Text(
                            text = ratingHint,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isSfwBadge) AppColors.Emerald else AppColors.TextSecondary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.5.dp)
                        )
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("g" to "G 全年龄", "s" to "S 敏感").forEach { (r, label) ->
                    val isSupported = r in supportedRatings
                    SelectableChip(
                        label = label,
                        selected = isSupported && r in effectiveRatings,
                        activeColor = AppColors.ratingColor(r),
                        enabled = isSupported,
                        modifier = Modifier.weight(1f),
                        onClick = { vm.toggleRating(r) }
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("q" to "Q 可疑", "e" to "E R18").forEach { (r, label) ->
                    val isSupported = r in supportedRatings
                    SelectableChip(
                        label = label,
                        selected = isSupported && r in effectiveRatings,
                        activeColor = AppColors.ratingColor(r),
                        enabled = isSupported,
                        modifier = Modifier.weight(1f),
                        onClick = { vm.toggleRating(r) }
                    )
                }
            }

            // 2. Sort Mode
            Text("排序方式", fontSize = 11.5.sp, color = AppColors.TextSecondary, fontWeight = FontWeight.Medium)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf("newest" to "最新", "score" to "高分", "favcount" to "收藏", "random" to "随机").forEach { (key, label) ->
                    SelectableChip(
                        label = label,
                        selected = state.sortMode == key,
                        activeColor = AppColors.Accent,
                        modifier = Modifier.weight(1f),
                        onClick = { vm.setSortMode(key) }
                    )
                }
            }

            // 3. Media Type
            Text("媒体类型", fontSize = 11.5.sp, color = AppColors.TextSecondary, fontWeight = FontWeight.Medium)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("all" to "全部", "static" to "静态图", "animated" to "动图/视频").forEach { (key, label) ->
                    SelectableChip(
                        label = label,
                        selected = state.mediaType == key,
                        activeColor = AppColors.Accent,
                        modifier = Modifier.weight(1f),
                        onClick = { vm.setMediaType(key) }
                    )
                }
            }

            // 4. Waterfall Density (Masonry columns)
            Text("瀑布流密度", fontSize = 11.5.sp, color = AppColors.TextSecondary, fontWeight = FontWeight.Medium)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(2 to "大图 · 2列", 3 to "适中 · 3列", 4 to "紧凑 · 4列").forEach { (cols, label) ->
                    SelectableChip(
                        label = label,
                        selected = state.gridColumns == cols,
                        activeColor = AppColors.Accent,
                        modifier = Modifier.weight(1f),
                        onClick = { vm.setGridColumns(cols) }
                    )
                }
            }

            // 5. Batch Selection Actions
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { vm.selectAllOnPage() },
                    modifier = Modifier.weight(1f).height(34.dp),
                    contentPadding = PaddingValues(0.dp),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, AppColors.BorderStrong)
                ) { Text("全选本页", fontSize = 11.5.sp, color = AppColors.TextPrimary) }
                OutlinedButton(
                    onClick = { vm.invertSelectionOnPage() },
                    modifier = Modifier.weight(1f).height(34.dp),
                    contentPadding = PaddingValues(0.dp),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, AppColors.BorderStrong)
                ) { Text("反选本页", fontSize = 11.5.sp, color = AppColors.TextPrimary) }
                OutlinedButton(
                    onClick = { vm.clearSelection() },
                    modifier = Modifier.weight(1f).height(34.dp),
                    contentPadding = PaddingValues(0.dp),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, AppColors.BorderStrong)
                ) { Text("清空已选", fontSize = 11.5.sp, color = AppColors.TextSecondary) }
            }
        }
    }
}

@Composable
private fun FloatingAutocompleteCard(
    items: List<AutocompleteItem>,
    onSelect: (AutocompleteItem) -> Unit
) {
    LiquidGlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 250.dp),
        shape = RoundedCornerShape(18.dp),
        cornerRadiusDp = 18.dp,
        tone = LiquidGlassTone.PANEL,
        elevation = if (AppColors.IsDark) 16.dp else 12.dp,
        contentAlignment = Alignment.TopStart
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(6.dp)
        ) {
            items.forEach { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelect(item) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.value,
                            color = AppColors.tagCategoryColor(item.category),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (item.zh.isNotEmpty()) {
                            val syn = if (item.matchedAs.isNotEmpty() && item.matchedAs != item.zh) " (${item.matchedAs})" else ""
                            Text(
                                text = item.zh + syn,
                                color = AppColors.TextSecondary,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (item.postCount > 0) {
                        Text(
                            text = formatCountShort(item.postCount),
                            color = AppColors.TextMuted,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

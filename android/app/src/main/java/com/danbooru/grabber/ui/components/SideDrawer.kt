package com.danbooru.grabber.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.danbooru.grabber.R
import com.danbooru.grabber.data.AppConfig
import com.danbooru.grabber.data.AutocompleteItem
import com.danbooru.grabber.ui.AppTab
import com.danbooru.grabber.ui.MainUiState
import com.danbooru.grabber.ui.MainViewModel
import com.danbooru.grabber.ui.theme.AppColors

/**
 * Dedicated full-screen Settings page for the bottom 3-tab Liquid Glass dock (`设置`).
 * Mirrors PC Settings: Theme & Display, Blocked Tags, Proxy & Network, Account, Download & Save Folder.
 */
@Composable
fun SettingsPageContent(
    state: MainUiState,
    vm: MainViewModel,
    onPickCustomFolder: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AppColors.BgCanvas)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Standalone Brand & Proxy Status Header Card
        LiquidGlassSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            cornerRadiusDp = 20.dp,
            tone = LiquidGlassTone.PANEL,
            elevation = if (AppColors.IsDark) 10.dp else 6.dp,
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_brand_mark),
                    contentDescription = "Danbooru Grabber",
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "设置中心",
                            color = AppColors.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.3).sp
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = AppColors.AccentSoft
                        ) {
                            Text(
                                text = "v0.0.2",
                                color = AppColors.AccentText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (state.config.proxyMode == "direct") AppColors.Amber else AppColors.Emerald)
                        )
                        Text(
                            text = state.proxyLabel,
                            color = AppColors.TextSecondary,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 1. Display & Theme Preferences (matches PC: theme switcher lives inside Settings!)
        PanelCard(title = "显示与主题偏好") {
            Text("界面主题", fontSize = 11.5.sp, color = AppColors.TextMuted)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val isDark = state.themeMode != "light"
                LiquidGlassPillButton(
                    onClick = { vm.setThemeMode("dark") },
                    active = isDark,
                    elevation = if (isDark) 6.dp else 2.dp,
                    modifier = Modifier.weight(1f).height(38.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Rounded.DarkMode,
                            contentDescription = null,
                            tint = if (isDark) AppColors.AccentText else AppColors.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "深色模式",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isDark) AppColors.AccentText else AppColors.TextSecondary
                        )
                    }
                }
                LiquidGlassPillButton(
                    onClick = { vm.setThemeMode("light") },
                    active = !isDark,
                    elevation = if (!isDark) 6.dp else 2.dp,
                    modifier = Modifier.weight(1f).height(38.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Rounded.LightMode,
                            contentDescription = null,
                            tint = if (!isDark) AppColors.AccentText else AppColors.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "浅色模式",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (!isDark) AppColors.AccentText else AppColors.TextSecondary
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("标签显示中文译名", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = AppColors.TextPrimary)
                    Text("搜索联想、大图详情与屏蔽列表同步展示中文对照", fontSize = 11.sp, color = AppColors.TextMuted)
                }
                Switch(
                    checked = state.showTagTranslation,
                    onCheckedChange = { vm.toggleTagTranslation() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = AppColors.Accent
                    )
                )
            }
        }

        // 2. Blocked Tags Management (integrated cleanly in Settings just like PC!)
        BlockedTagsSection(state = state, vm = vm)

        // 3. Network, Account & Download Preferences
        NetworkAndDownloadSection(state = state, vm = vm, onPickCustomFolder = onPickCustomFolder)

        // Generous bottom clearance above the floating iOS Liquid Glass 3-tab dock
        Spacer(Modifier.navigationBarsPadding().height(92.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BlockedTagsSection(
    state: MainUiState,
    vm: MainViewModel
) {
    var input by remember { mutableStateOf("") }

    PanelCard(title = "屏蔽标签管理 (${state.blockedTags.size})") {
        Text(
            text = "命中以下任意标签的图片会自动隐藏，不消耗 API 配额。支持中英文联想、批量粘贴与通配符（如 *boy、*_comic）。",
            fontSize = 11.5.sp,
            color = AppColors.TextMuted
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it
                    vm.scheduleBlockedAutocomplete(it)
                },
                modifier = Modifier.weight(1f),
                placeholder = { Text("输入中文或英文 Tag", fontSize = 12.sp, color = AppColors.TextMuted) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    if (input.isNotBlank()) {
                        vm.addBlockedTags(input, reloadIfSearched = false)
                        input = ""
                    }
                }),
                colors = fieldColors(),
                shape = RoundedCornerShape(10.dp)
            )
            Button(
                onClick = {
                    if (input.isNotBlank()) {
                        vm.addBlockedTags(input, reloadIfSearched = false)
                        input = ""
                    }
                },
                modifier = Modifier.height(48.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = Color.White)
            ) { Text("添加", fontSize = 12.5.sp, fontWeight = FontWeight.Bold) }
        }

        if (state.blockedAutocomplete.isNotEmpty()) {
            AutocompleteListBox(
                items = state.blockedAutocomplete,
                onSelect = {
                    vm.addBlockedTags(it.value, reloadIfSearched = false)
                    input = ""
                    vm.clearBlockedAutocomplete()
                }
            )
        }

        Text("常见快捷屏蔽项", fontSize = 11.5.sp, color = AppColors.TextMuted)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "comic" to "漫画", "4koma" to "四格", "monochrome" to "黑白",
                "sketch" to "草稿", "chibi" to "Q版", "3d" to "3D",
                "ai-generated" to "AI图", "translated" to "汉化"
            ).forEach { (tag, zh) ->
                val added = tag in state.blockedTags
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (added) AppColors.RoseSoft else AppColors.GlassPill,
                    border = BorderStroke(1.dp, if (added) AppColors.Rose.copy(alpha = 0.5f) else AppColors.Border),
                    modifier = Modifier.clickable { vm.toggleBlockedTag(tag, reloadIfSearched = false) }
                ) {
                    Text(
                        text = if (added) "✓ $tag $zh" else "+ $tag $zh",
                        fontSize = 11.5.sp,
                        color = if (added) AppColors.RoseText else AppColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
        }

        if (state.blockedTags.isEmpty()) {
            Text("暂未添加任何屏蔽标签", fontSize = 12.sp, color = AppColors.TextMuted)
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                state.blockedTags.forEach { tag ->
                    val zh = if (state.showTagTranslation && state.dictSize > 0) vm.lookupZh(tag) else ""
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = AppColors.RoseSoft,
                        border = BorderStroke(1.dp, AppColors.Rose.copy(alpha = 0.5f)),
                        modifier = Modifier.clickable { vm.toggleBlockedTag(tag, reloadIfSearched = false) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(tag, fontSize = 12.sp, color = AppColors.RoseText, fontWeight = FontWeight.SemiBold)
                            if (zh.isNotEmpty()) {
                                Spacer(Modifier.width(4.dp))
                                Text(zh, fontSize = 11.sp, color = AppColors.RoseText.copy(alpha = 0.85f))
                            }
                            Spacer(Modifier.width(4.dp))
                            Text("×", fontSize = 13.sp, color = AppColors.RoseText)
                        }
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { vm.clearAllBlockedTags(reloadIfSearched = false) },
                modifier = Modifier.height(38.dp),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, AppColors.BorderStrong)
            ) { Text("清空", fontSize = 12.5.sp, color = AppColors.TextSecondary) }

            Button(
                onClick = {
                    if (input.isNotBlank()) {
                        vm.addBlockedTags(input, reloadIfSearched = true)
                        input = ""
                    } else if (state.hasSearched) {
                        vm.startNewSearch()
                    }
                    vm.showToast("已应用屏蔽规则")
                    if (state.hasSearched) vm.selectTab(AppTab.SEARCH)
                },
                modifier = Modifier.weight(1f).height(38.dp),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = Color.White)
            ) { Text("应用并刷新搜索", fontWeight = FontWeight.Bold, fontSize = 12.5.sp) }
        }
    }
}

@Composable
private fun NetworkAndDownloadSection(
    state: MainUiState,
    vm: MainViewModel,
    onPickCustomFolder: () -> Unit
) {
    var proxyMode by remember(state.config) { mutableStateOf(state.config.proxyMode) }
    var proxyUrl by remember(state.config) { mutableStateOf(state.config.proxyUrl) }
    var baseUrl by remember(state.config) { mutableStateOf(state.config.baseUrl) }
    var username by remember(state.config) { mutableStateOf(state.config.username) }
    var apiKey by remember(state.config) { mutableStateOf(state.config.apiKey) }
    var maxApiTags by remember(state.config) { mutableStateOf(state.config.maxApiTags.toString()) }
    var perPage by remember(state.config) { mutableStateOf(state.config.perPage.toString()) }
    var namingMode by remember(state.config) { mutableStateOf(state.config.namingMode) }
    var quality by remember(state.config) { mutableStateOf(state.config.downloadQuality) }
    var concurrency by remember(state.config) { mutableStateOf(state.config.concurrency.toString()) }
    var skipExisting by remember(state.config) { mutableStateOf(state.config.skipExisting) }
    var subfolderByTag by remember(state.config) { mutableStateOf(state.config.subfolderByTag) }

    fun buildCandidate(): AppConfig = state.config.copy(
        proxyMode = proxyMode,
        proxyUrl = proxyUrl,
        baseUrl = baseUrl,
        username = username,
        apiKey = apiKey,
        maxApiTags = maxApiTags.toIntOrNull() ?: 2,
        perPage = perPage.toIntOrNull() ?: 40,
        namingMode = namingMode,
        downloadQuality = quality,
        concurrency = concurrency.toIntOrNull() ?: 3,
        skipExisting = skipExisting,
        subfolderByTag = subfolderByTag
    )

    PanelCard(title = "网络与代理") {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf("auto" to "自动/VPN", "manual" to "手动代理", "direct" to "直连").forEach { (m, label) ->
                SelectableChip(
                    label = label,
                    selected = proxyMode == m,
                    activeColor = AppColors.Accent,
                    modifier = Modifier.weight(1f),
                    onClick = { proxyMode = m }
                )
            }
        }
        if (proxyMode == "manual") {
            OutlinedTextField(
                value = proxyUrl,
                onValueChange = { proxyUrl = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("HTTP / SOCKS5 代理", fontSize = 12.sp) },
                placeholder = { Text("http://127.0.0.1:7890", fontSize = 12.sp) },
                singleLine = true,
                colors = fieldColors(),
                shape = RoundedCornerShape(10.dp)
            )
        }
        OutlinedButton(
            onClick = { vm.testConnection(buildCandidate()) },
            enabled = !state.testingConnection,
            modifier = Modifier.fillMaxWidth().height(36.dp),
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, AppColors.BorderStrong)
        ) {
            Text(if (state.testingConnection) "正在测试连接..." else "测试 Danbooru 连通性", fontSize = 12.5.sp)
        }
        state.testResult?.let { res ->
            Text(
                text = res.message,
                fontSize = 12.sp,
                color = if (res.ok) AppColors.Emerald else AppColors.Rose
            )
        }
    }

    PanelCard(title = "站点与账号（选填）") {
        OutlinedTextField(
            value = baseUrl,
            onValueChange = { baseUrl = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("站点地址", fontSize = 12.sp) },
            singleLine = true,
            colors = fieldColors(),
            shape = RoundedCornerShape(10.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = { baseUrl = "https://danbooru.donmai.us" },
                modifier = Modifier.weight(1f).height(34.dp),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, AppColors.BorderStrong)
            ) { Text("Danbooru 主站", fontSize = 11.5.sp) }
            OutlinedButton(
                onClick = { baseUrl = "https://safebooru.donmai.us" },
                modifier = Modifier.weight(1f).height(34.dp),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, AppColors.BorderStrong)
            ) { Text("Safebooru 全年龄", fontSize = 11.5.sp) }
        }
        OutlinedTextField(
            value = username,
            onValueChange = { username = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("用户名（选填）", fontSize = 12.sp) },
            singleLine = true,
            colors = fieldColors(),
            shape = RoundedCornerShape(10.dp)
        )
        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("API Key（选填）", fontSize = 12.sp) },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            colors = fieldColors(),
            shape = RoundedCornerShape(10.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = maxApiTags,
                onValueChange = { maxApiTags = it.filter(Char::isDigit) },
                modifier = Modifier.weight(1f),
                label = { Text("API Tag 上限", fontSize = 11.5.sp) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                colors = fieldColors(),
                shape = RoundedCornerShape(10.dp)
            )
            OutlinedTextField(
                value = perPage,
                onValueChange = { perPage = it.filter(Char::isDigit) },
                modifier = Modifier.weight(1f),
                label = { Text("每页数量", fontSize = 11.5.sp) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                colors = fieldColors(),
                shape = RoundedCornerShape(10.dp)
            )
        }
    }

    PanelCard(title = "下载与保存位置") {
        Text(
            text = "实际输出：${vm.resolveSaveDisplayPath()}",
            fontSize = 11.5.sp,
            color = AppColors.TextSecondary
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = onPickCustomFolder,
                modifier = Modifier.weight(1f).height(36.dp),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, AppColors.BorderStrong)
            ) {
                Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    text = if (state.config.customTreeUri.isNotEmpty()) "${state.config.customTreeLabel}（更换）" else "系统相册 Pictures（自定义）",
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (state.config.customTreeUri.isNotEmpty()) {
                TextButton(onClick = { vm.setCustomSaveTree(null, "") }) {
                    Text("恢复相册", fontSize = 12.sp, color = AppColors.TextSecondary)
                }
            }
        }

        Text("命名规则", fontSize = 11.5.sp, color = AppColors.TextMuted)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf("id_artist" to "ID+画师", "id" to "仅ID", "id_tags" to "ID+标签").forEach { (k, label) ->
                SelectableChip(
                    label = label,
                    selected = namingMode == k,
                    activeColor = AppColors.Accent,
                    modifier = Modifier.weight(1f),
                    onClick = { namingMode = k }
                )
            }
        }

        Text("下载画质", fontSize = 11.5.sp, color = AppColors.TextMuted)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SelectableChip("原图 / 原视频", quality == "original", AppColors.Emerald, Modifier.weight(1f)) { quality = "original" }
            SelectableChip("高清预览图", quality == "sample", AppColors.Accent, Modifier.weight(1f)) { quality = "sample" }
        }

        OutlinedTextField(
            value = concurrency,
            onValueChange = { concurrency = it.filter(Char::isDigit) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("同时下载并发数 (1–6)", fontSize = 12.sp) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            colors = fieldColors(),
            shape = RoundedCornerShape(10.dp)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(skipExisting, { skipExisting = it }, colors = CheckboxDefaults.colors(checkedColor = AppColors.Accent))
            Text("自动跳过已存在同名文件（去重）", fontSize = 12.sp, color = AppColors.TextPrimary)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(subfolderByTag, { subfolderByTag = it }, colors = CheckboxDefaults.colors(checkedColor = AppColors.Accent))
            Text("按搜索词自动建立子文件夹", fontSize = 12.sp, color = AppColors.TextPrimary)
        }

        Button(
            onClick = { vm.saveSettings(buildCandidate()) },
            modifier = Modifier.fillMaxWidth().height(42.dp),
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = Color.White)
        ) {
            Text("保存全部设置", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun AutocompleteListBox(
    items: List<AutocompleteItem>,
    onSelect: (AutocompleteItem) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 220.dp),
        shape = RoundedCornerShape(12.dp),
        color = AppColors.BgElevated,
        border = BorderStroke(1.dp, AppColors.BorderStrong)
    ) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(4.dp)) {
            items.forEach { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelect(item) }
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.value,
                            color = AppColors.tagCategoryColor(item.category),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (item.zh.isNotEmpty()) {
                            val syn = if (item.matchedAs.isNotEmpty() && item.matchedAs != item.zh) " (${item.matchedAs})" else ""
                            Text(
                                text = item.zh + syn,
                                color = AppColors.TextSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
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

@Composable
fun PanelCard(
    title: String,
    content: @Composable () -> Unit
) {
    LiquidGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        cornerRadiusDp = 18.dp,
        tone = LiquidGlassTone.PANEL,
        elevation = if (AppColors.IsDark) 8.dp else 4.dp,
        contentAlignment = Alignment.TopStart
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Text(
                text = title,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                color = AppColors.TextSecondary
            )
            content()
        }
    }
}

@Composable
fun SelectableChip(
    label: String,
    selected: Boolean,
    activeColor: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val bgColor = when {
        !enabled -> Color.Transparent
        selected -> activeColor.copy(alpha = if (AppColors.IsDark) 0.24f else 0.16f)
        else -> AppColors.GlassPill
    }
    val borderColor = when {
        !enabled -> AppColors.Border.copy(alpha = 0.45f)
        selected -> activeColor.copy(alpha = 0.78f)
        else -> AppColors.Border
    }
    val textColor = when {
        !enabled -> AppColors.TextMuted.copy(alpha = 0.42f)
        selected -> AppColors.TextPrimary
        else -> AppColors.TextSecondary
    }
    Surface(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = AppColors.Accent,
    unfocusedBorderColor = AppColors.Border,
    focusedContainerColor = AppColors.BgElevated,
    unfocusedContainerColor = AppColors.BgElevated,
    focusedTextColor = AppColors.TextPrimary,
    unfocusedTextColor = AppColors.TextPrimary,
    focusedLabelColor = AppColors.AccentText,
    unfocusedLabelColor = AppColors.TextMuted
)

fun formatCountShort(n: Int): String = when {
    n >= 1_000_000 -> String.format("%.1fM", n / 1_000_000.0)
    n >= 1_000 -> String.format("%.1fk", n / 1_000.0)
    else -> n.toString()
}

fun formatBytesShort(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB")
    var v = bytes.toDouble()
    var idx = 0
    while (v >= 1024 && idx < units.lastIndex) {
        v /= 1024
        idx++
    }
    return if (idx == 0 || v >= 100) "${v.toInt()} ${units[idx]}" else String.format("%.1f %s", v, units[idx])
}

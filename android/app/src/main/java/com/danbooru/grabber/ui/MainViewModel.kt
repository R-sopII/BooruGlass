package com.danbooru.grabber.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.danbooru.grabber.DanbooruApp
import com.danbooru.grabber.data.AppConfig
import com.danbooru.grabber.data.AutocompleteItem
import com.danbooru.grabber.data.BatchProgress
import com.danbooru.grabber.data.BooruSources
import com.danbooru.grabber.data.ConnectionTestResult
import com.danbooru.grabber.data.HttpClientFactory
import com.danbooru.grabber.data.PageCursor
import com.danbooru.grabber.data.PostItem
import com.danbooru.grabber.data.QuickSearchItem
import com.danbooru.grabber.data.SearchRequest
import com.danbooru.grabber.data.SearchResponse
import com.danbooru.grabber.data.TagDict
import com.danbooru.grabber.data.TagFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppTab { HOME, SEARCH, SETTINGS }

data class MainUiState(
    val config: AppConfig = AppConfig(),
    val proxyLabel: String = "跟随系统/VPN",
    val activeTab: AppTab = AppTab.HOME,

    // Search & Filters
    val sourceId: String = "danbooru",
    val tagQuery: String = "",
    val tagQueryExternalVersion: Int = 0,
    val tagQueryCursorPos: Int? = null,
    val sortMode: String = "newest",
    val ratings: Set<String> = setOf("g", "s"),
    val mediaType: String = "all",
    val blockedTags: List<String> = emptyList(),
    val quickSearches: List<QuickSearchItem> = emptyList(),
    val showTagTranslation: Boolean = true,
    val dictSize: Int = 0,
    val perPage: Int = 40,
    val gridColumns: Int = 2,
    val fitCover: Boolean = true,
    val themeMode: String = "dark",

    // Results & Pagination
    val hasSearched: Boolean = false,
    val loading: Boolean = false,
    val errorMessage: String? = null,
    val posts: List<PostItem> = emptyList(),
    val lastMeta: SearchResponse? = null,
    val currentPage: Int = 1,
    val maxKnownPage: Int = 1,
    val knownLastPage: Int? = null,
    val pageDirection: Int = 0, // 1 = next, -1 = prev, 0 = new search
    val hasMore: Boolean = false,

    // Cross-page Selection Cart
    val selectedPosts: Map<Long, PostItem> = emptyMap(),

    // Autocomplete
    val searchAutocomplete: List<AutocompleteItem> = emptyList(),
    val blockedAutocomplete: List<AutocompleteItem> = emptyList(),

    // Lightbox
    val lightboxIndex: Int? = null,

    // Settings Connection Test
    val testingConnection: Boolean = false,
    val testResult: ConnectionTestResult? = null,

    // Snackbar / Toast message
    val toastMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as DanbooruApp
    val configStore = app.configStore
    val httpFactory = app.httpFactory
    val tagDict = app.tagDict
    val apiClient = app.danbooruClient
    val downloadManager = app.downloadManager

    private val _uiState = MutableStateFlow(buildInitialState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()
    val downloadProgress: StateFlow<BatchProgress> = downloadManager.progress

    private val pageCursors = mutableMapOf(1 to PageCursor(1, 0))
    private var searchJob: Job? = null
    private var prefetchJob: Job? = null
    private var acJob: Job? = null
    private var blockedAcJob: Job? = null

    init {
        viewModelScope.launch {
            tagDict.loadedCount.collect { count ->
                _uiState.update { it.copy(dictSize = count) }
            }
        }
    }

    private fun buildInitialState(): MainUiState {
        val cfg = configStore.get()
        return MainUiState(
            config = cfg,
            sourceId = cfg.sourceId,
            proxyLabel = httpFactory.resolveProxyDescription(cfg),
            ratings = cfg.defaultRatings.toSet().ifEmpty { setOf("g", "s") },
            mediaType = cfg.defaultMediaType,
            blockedTags = cfg.blockedTags,
            quickSearches = cfg.quickSearches,
            showTagTranslation = cfg.showTagTranslation,
            dictSize = tagDict.size(),
            perPage = cfg.perPage,
            gridColumns = cfg.gridColumns,
            fitCover = cfg.fitCover,
            themeMode = cfg.themeMode
        )
    }

    fun lookupZh(tag: String): String = tagDict.lookup(tag)

    fun resolveSaveDisplayPath(): String {
        val s = _uiState.value
        return downloadManager.resolveDisplayPath(s.config, s.tagQuery)
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab, searchAutocomplete = emptyList()) }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun showToast(msg: String) {
        _uiState.update { it.copy(toastMessage = msg) }
    }

    fun selectSource(nextId: String) {
        val clean = BooruSources.normalizeId(nextId)
        if (clean == _uiState.value.sourceId) return
        val savedCfg = configStore.update(_uiState.value.config.copy(sourceId = clean))
        _uiState.update { it.copy(config = savedCfg, sourceId = savedCfg.sourceId, searchAutocomplete = emptyList()) }
        val src = BooruSources.resolve(savedCfg.sourceId, savedCfg)
        val hasOverlap = _uiState.value.ratings.any { it in src.supportedRatings }
        if (_uiState.value.hasSearched) {
            showToast(
                if (hasOverlap) "已切换图源：${src.name}，正在刷新..."
                else "已切换至 ${src.name}（不支持原选分级，已自动按可用分级刷新）"
            )
            startNewSearch()
        } else {
            showToast("已切换图源：${src.name}（${src.badge}）")
        }
    }

    private val tokenSepChars = charArrayOf(' ', '\t', '\n', '\r', ',', '，', '、', ';', '；', '|')

    private fun tokenRangeAt(text: String, rawCursor: Int): Triple<Int, Int, String> {
        val pos = rawCursor.coerceIn(0, text.length)
        var start = pos
        while (start > 0 && text[start - 1] !in tokenSepChars) start--
        var end = pos
        while (end < text.length && text[end] !in tokenSepChars) end++
        return Triple(start, end, text.substring(start, end))
    }

    fun onTagQueryChange(next: String, cursorPos: Int = next.length) {
        _uiState.update { it.copy(tagQuery = next) }
        scheduleSearchAutocomplete(next, cursorPos)
    }

    fun clearSearchAutocomplete() {
        acJob?.cancel()
        _uiState.update { it.copy(searchAutocomplete = emptyList()) }
    }

    private fun scheduleSearchAutocomplete(fullText: String, cursorPos: Int = fullText.length) {
        acJob?.cancel()
        val (_, _, rawToken) = tokenRangeAt(fullText, cursorPos)
        val token = rawToken.trim()
        val clean = token.removePrefix("-").removePrefix("~")
        val minLen = if (TagDict.containsCJK(clean)) 1 else 2
        if (clean.length < minLen || ':' in clean) {
            _uiState.update { it.copy(searchAutocomplete = emptyList()) }
            return
        }
        acJob = viewModelScope.launch {
            delay(if (TagDict.containsCJK(clean)) 100 else 180)
            val items = apiClient.autocompleteTags(token, 10, _uiState.value.sourceId)
            _uiState.update { it.copy(searchAutocomplete = items) }
        }
    }

    fun applySearchAutocomplete(tagValue: String, cursorPos: Int = _uiState.value.tagQuery.length): Int {
        val cur = _uiState.value.tagQuery
        val (start, end, _) = tokenRangeAt(cur, cursorPos)
        val before = cur.substring(0, start)
        val after = cur.substring(end).trimStart()
        val inserted = "$before$tagValue "
        val nextText = if (after.isEmpty()) inserted else "$inserted$after"
        _uiState.update {
            it.copy(
                tagQuery = nextText,
                tagQueryExternalVersion = it.tagQueryExternalVersion + 1,
                tagQueryCursorPos = inserted.length,
                searchAutocomplete = emptyList()
            )
        }
        return inserted.length
    }

    fun removeTagTokenAt(index: Int) {
        val tokens = TagFilter.splitQueryTokens(_uiState.value.tagQuery)
        if (index !in tokens.indices) return
        val remaining = tokens.filterIndexed { i, _ -> i != index }.joinToString(" ")
        _uiState.update {
            it.copy(
                tagQuery = remaining,
                tagQueryExternalVersion = it.tagQueryExternalVersion + 1,
                tagQueryCursorPos = remaining.length,
                searchAutocomplete = emptyList()
            )
        }
        if (_uiState.value.hasSearched && _uiState.value.activeTab == AppTab.SEARCH) {
            startNewSearch(remaining)
        }
    }

    fun appendTagToSearch(tag: String) {
        val parts = TagFilter.splitQueryTokens(_uiState.value.tagQuery)
        if (parts.any { it.equals(tag, ignoreCase = true) }) {
            showToast("$tag 已在搜索框中")
            return
        }
        val next = (parts + tag).joinToString(" ") + " "
        _uiState.update {
            it.copy(
                tagQuery = next,
                tagQueryExternalVersion = it.tagQueryExternalVersion + 1,
                tagQueryCursorPos = next.length
            )
        }
        showToast("已将 $tag 添加到搜索框")
    }

    fun setSortMode(sort: String) {
        _uiState.update { it.copy(sortMode = sort) }
        if (_uiState.value.hasSearched) startNewSearch()
    }

    fun toggleRating(r: String) {
        val s = _uiState.value
        val src = BooruSources.resolve(s.sourceId, s.config)
        val supported = src.supportedRatings
        val ratingName = when (r) {
            "g" -> "G 全年龄"
            "s" -> "S 敏感"
            "q" -> "Q 可疑"
            "e" -> "E R18"
            else -> r.uppercase()
        }
        if (r !in supported) {
            showToast("${src.name} 不支持「$ratingName」分级")
            return
        }
        val cur = s.ratings
        val hadOverlap = cur.any { it in supported }
        val effective = cur.intersect(supported).ifEmpty { supported }
        val next = if (r in effective) {
            if (effective.size <= 1) {
                showToast("当前图源至少需要保留一个可用分级")
                return
            }
            val base = if (hadOverlap) cur else cur + supported
            base - r
        } else {
            cur + r
        }
        _uiState.update { it.copy(ratings = next) }
        persistQuickPrefs()
        if (_uiState.value.hasSearched) startNewSearch()
    }

    fun showAllRatingsAndReload() {
        val s = _uiState.value
        val src = BooruSources.resolve(s.sourceId, s.config)
        _uiState.update { it.copy(ratings = it.ratings + src.supportedRatings) }
        persistQuickPrefs()
        startNewSearch()
    }

    fun setMediaType(type: String) {
        _uiState.update { it.copy(mediaType = type) }
        persistQuickPrefs()
        if (_uiState.value.hasSearched) startNewSearch()
    }

    fun toggleTagTranslation() {
        val next = !_uiState.value.showTagTranslation
        _uiState.update { it.copy(showTagTranslation = next) }
        persistQuickPrefs()
        showToast(if (next) "已开启标签中文译名" else "已切换为纯英文标签")
    }

    fun setGridColumns(cols: Int) {
        _uiState.update { it.copy(gridColumns = cols.coerceIn(2, 4)) }
        persistQuickPrefs()
    }

    fun setFitCover(cover: Boolean) {
        _uiState.update { it.copy(fitCover = cover) }
        persistQuickPrefs()
    }

    fun setThemeMode(mode: String) {
        val clean = if (mode == "light") "light" else "dark"
        if (_uiState.value.themeMode == clean) return
        _uiState.update { it.copy(themeMode = clean) }
        persistQuickPrefs()
    }

    fun toggleThemeMode() {
        val next = if (_uiState.value.themeMode == "dark") "light" else "dark"
        _uiState.update { it.copy(themeMode = next) }
        persistQuickPrefs()
    }

    fun setPerPage(count: Int) {
        val valid = count.coerceIn(10, 100)
        _uiState.update { it.copy(perPage = valid) }
        persistQuickPrefs()
        if (_uiState.value.hasSearched) startNewSearch()
    }

    fun setSubfolderByTag(enabled: Boolean) {
        val nextCfg = configStore.update(_uiState.value.config.copy(subfolderByTag = enabled))
        _uiState.update { it.copy(config = nextCfg) }
    }

    fun setCustomSaveTree(uri: Uri?, label: String) {
        val nextCfg = configStore.update(
            _uiState.value.config.copy(
                customTreeUri = uri?.toString().orEmpty(),
                customTreeLabel = label
            )
        )
        _uiState.update { it.copy(config = nextCfg) }
        showToast(if (uri != null) "已设置自定义目录：$label" else "已恢复默认保存到系统相册")
    }

    // Blocked Tags
    fun scheduleBlockedAutocomplete(input: String) {
        blockedAcJob?.cancel()
        val lastToken = input.substringAfterLast(' ', input).trim().removePrefix("-")
        val minLen = if (TagDict.containsCJK(lastToken)) 1 else 2
        if (lastToken.length < minLen || ':' in lastToken || '*' in lastToken) {
            _uiState.update { it.copy(blockedAutocomplete = emptyList()) }
            return
        }
        blockedAcJob = viewModelScope.launch {
            delay(if (TagDict.containsCJK(lastToken)) 100 else 180)
            val items = apiClient.autocompleteTags(lastToken, 8)
            _uiState.update { it.copy(blockedAutocomplete = items) }
        }
    }

    fun clearBlockedAutocomplete() {
        blockedAcJob?.cancel()
        _uiState.update { it.copy(blockedAutocomplete = emptyList()) }
    }

    fun addBlockedTags(rawInput: String, reloadIfSearched: Boolean = false) {
        val tokens = rawInput.split(Regex("[\\s,，\\r\\n]+"))
            .map { it.trim().removePrefix("-") }
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return

        viewModelScope.launch {
            val resolved = withContext(Dispatchers.IO) {
                if (tokens.any { TagDict.containsCJK(it) }) {
                    tagDict.ensureLoaded()
                }
                tokens.map { tok ->
                    if (TagDict.containsCJK(tok)) {
                        tagDict.search(tok, 1).firstOrNull()?.value ?: tok
                    } else tok.lowercase()
                }
            }
            val merged = TagFilter.normalizeBlockedTags(_uiState.value.blockedTags + resolved)
            saveBlockedTags(merged, reloadIfSearched)
        }
    }

    fun toggleBlockedTag(tag: String, reloadIfSearched: Boolean = false) {
        val clean = tag.trim().lowercase()
        val cur = _uiState.value.blockedTags
        val next = if (clean in cur) cur.filterNot { it == clean } else TagFilter.normalizeBlockedTags(cur + clean)
        saveBlockedTags(next, reloadIfSearched)
    }

    fun clearAllBlockedTags(reloadIfSearched: Boolean = false) {
        saveBlockedTags(emptyList(), reloadIfSearched)
    }

    fun quickBlockFromLightbox(tag: String) {
        val clean = tag.trim().lowercase()
        if (clean.isEmpty()) return
        if (clean in _uiState.value.blockedTags) {
            showToast("$clean 已在屏蔽词中")
            return
        }
        val next = TagFilter.normalizeBlockedTags(_uiState.value.blockedTags + clean)
        _uiState.update { it.copy(lightboxIndex = null) }
        saveBlockedTags(next, reloadIfSearched = true)
        showToast("已屏蔽标签「$clean」并刷新结果")
    }

    fun saveBlockedTags(next: List<String>, reloadIfSearched: Boolean) {
        val clean = TagFilter.normalizeBlockedTags(next)
        val nextCfg = configStore.update(_uiState.value.config.copy(blockedTags = clean))
        _uiState.update { it.copy(config = nextCfg, blockedTags = clean, blockedAutocomplete = emptyList()) }
        if (reloadIfSearched && _uiState.value.hasSearched) {
            startNewSearch()
        }
    }

    // Quick Searches (Saved Shortcut Tags)
    fun isQuerySaved(rawQuery: String): Boolean {
        val clean = TagFilter.splitQueryTokens(rawQuery).joinToString(" ").lowercase()
        if (clean.isEmpty()) return false
        return _uiState.value.quickSearches.any {
            TagFilter.splitQueryTokens(it.query).joinToString(" ").equals(clean, ignoreCase = true)
        }
    }

    fun addQuickSearch(rawQuery: String, rawName: String = "") {
        val cleanQuery = TagFilter.splitQueryTokens(rawQuery).joinToString(" ")
        val cleanName = rawName.trim()
        if (cleanQuery.isEmpty()) {
            showToast("请输入要收藏的搜索 Tag")
            return
        }
        val cur = _uiState.value.quickSearches
        val existingIdx = cur.indexOfFirst {
            TagFilter.splitQueryTokens(it.query).joinToString(" ").equals(cleanQuery, ignoreCase = true)
        }
        val nextList = if (existingIdx >= 0) {
            if (cleanName.isNotEmpty() && cur[existingIdx].name != cleanName) {
                cur.toMutableList().apply { set(existingIdx, QuickSearchItem(cleanName, cleanQuery)) }
            } else {
                showToast("该搜索已在快捷搜索中")
                return
            }
        } else {
            listOf(QuickSearchItem(cleanName, cleanQuery)) + cur
        }
        val savedCfg = configStore.update(_uiState.value.config.copy(quickSearches = nextList))
        _uiState.update { it.copy(config = savedCfg, quickSearches = savedCfg.quickSearches) }
        showToast(if (existingIdx >= 0) "已更新快捷搜索备注" else "已保存到快捷搜索")
    }

    fun toggleCurrentQuickSearch() {
        val q = _uiState.value.tagQuery.trim().replace(Regex("\\s+"), " ")
        if (q.isEmpty()) {
            showToast("请先输入要收藏的搜索 Tag")
            return
        }
        if (isQuerySaved(q)) {
            removeQuickSearch(q)
        } else {
            addQuickSearch(q)
        }
    }

    fun removeQuickSearch(query: String) {
        val clean = query.trim().replace(Regex("\\s+"), " ")
        val nextList = _uiState.value.quickSearches.filterNot { it.query.equals(clean, ignoreCase = true) }
        val savedCfg = configStore.update(_uiState.value.config.copy(quickSearches = nextList))
        _uiState.update { it.copy(config = savedCfg, quickSearches = savedCfg.quickSearches) }
        showToast("已移出快捷书签")
    }

    fun moveQuickSearchToTop(query: String) {
        val clean = query.trim().replace(Regex("\\s+"), " ")
        val cur = _uiState.value.quickSearches
        val target = cur.firstOrNull { it.query.equals(clean, ignoreCase = true) } ?: return
        val nextList = listOf(target) + cur.filterNot { it.query.equals(clean, ignoreCase = true) }
        val savedCfg = configStore.update(_uiState.value.config.copy(quickSearches = nextList))
        _uiState.update { it.copy(config = savedCfg, quickSearches = savedCfg.quickSearches) }
        showToast("已置顶到书签首位")
    }

    fun goHome() {
        // Switch back to Home while PRESERVING current search results until next search!
        _uiState.update {
            it.copy(
                activeTab = AppTab.HOME,
                searchAutocomplete = emptyList()
            )
        }
    }

    // Search & Pagination
    fun startNewSearch(customTag: String? = null) {
        if (customTag != null) {
            _uiState.update {
                it.copy(
                    tagQuery = customTag,
                    tagQueryExternalVersion = it.tagQueryExternalVersion + 1,
                    tagQueryCursorPos = customTag.length
                )
            }
        }
        pageCursors.clear()
        pageCursors[1] = PageCursor(1, 0)
        _uiState.update {
            it.copy(
                activeTab = AppTab.SEARCH,
                hasSearched = true,
                currentPage = 1,
                maxKnownPage = 1,
                knownLastPage = null,
                pageDirection = 0,
                searchAutocomplete = emptyList()
            )
        }
        loadPage(1, explicitDirection = 0)
    }

    fun loadPage(rawPage: Int, explicitDirection: Int? = null) {
        val pageNum = rawPage.coerceIn(1, 1000)
        val s = _uiState.value
        val lastCap = s.knownLastPage
        if (lastCap != null && pageNum > lastCap) {
            showToast("当前筛选结果共 $lastCap 页，已到最后一页，无法跳转到第 $pageNum 页")
            return
        }
        if (!pageCursors.containsKey(pageNum) && pageNum > s.maxKnownPage) {
            val maxCur = pageCursors[s.maxKnownPage]
            if (maxCur != null && (maxCur.apiPage > s.maxKnownPage || maxCur.offset > 0)) {
                showToast("本地筛选模式下最远已探索至第 ${s.maxKnownPage} 页，请点击下一页继续扫描")
                return
            }
        }

        searchJob?.cancel()
        prefetchJob?.cancel()

        val activeSrc = BooruSources.resolve(s.sourceId, s.config)
        if (activeSrc.supportedRatings.isEmpty()) {
            showToast("请至少勾选一个可用分级")
            return
        }

        val prevPage = s.currentPage
        val prevPosts = s.posts
        val turnDir = explicitDirection ?: when {
            s.posts.isEmpty() || pageNum == s.currentPage -> 0
            pageNum > s.currentPage -> 1
            else -> -1
        }
        val cursor = pageCursors[pageNum] ?: PageCursor(apiPage = pageNum, offset = 0)
        _uiState.update {
            it.copy(
                loading = true,
                errorMessage = null,
                pageDirection = turnDir,
                searchAutocomplete = emptyList()
            )
        }

        searchJob = viewModelScope.launch {
            try {
                val resp = apiClient.searchPosts(
                    SearchRequest(
                        sourceId = s.sourceId,
                        tags = s.tagQuery,
                        sort = s.sortMode,
                        ratings = s.ratings,
                        mediaType = s.mediaType,
                        blockedTags = s.blockedTags,
                        apiPage = cursor.apiPage,
                        offset = cursor.offset,
                        targetCount = s.perPage
                    )
                )

                // Stay on true last page if stepping to next page yielded 0 posts at end of results
                if (resp.posts.isEmpty() && !resp.hasMore && pageNum > 1 && prevPosts.isNotEmpty() && pageNum == prevPage + 1) {
                    pageCursors.keys.removeAll { it > prevPage }
                    _uiState.update {
                        it.copy(
                            loading = false,
                            hasSearched = true,
                            errorMessage = null,
                            posts = prevPosts,
                            currentPage = prevPage,
                            maxKnownPage = prevPage,
                            knownLastPage = prevPage,
                            hasMore = false
                        )
                    }
                    showToast("已到达最后一页（共 $prevPage 页，后面没有更多图片了）")
                    return@launch
                }

                pageCursors[pageNum] = cursor
                val nextMax: Int
                val nextLast: Int?
                if (resp.hasMore) {
                    pageCursors[pageNum + 1] = PageCursor(resp.nextApiPage, resp.nextOffset)
                    nextMax = maxOf(s.maxKnownPage, pageNum + 1)
                    nextLast = s.knownLastPage
                } else {
                    pageCursors.keys.removeAll { it > pageNum }
                    nextMax = pageNum
                    nextLast = pageNum
                }

                _uiState.update {
                    it.copy(
                        loading = false,
                        hasSearched = true,
                        errorMessage = null,
                        posts = resp.posts,
                        lastMeta = resp,
                        currentPage = pageNum,
                        maxKnownPage = nextMax,
                        knownLastPage = nextLast,
                        hasMore = resp.hasMore
                    )
                }

                if (!resp.hasMore && (pageNum > 1 || resp.posts.isNotEmpty())) {
                    val msg = if (resp.posts.isNotEmpty()) {
                        if (pageNum == 1) "已加载全部结果（共 1 页 · ${resp.posts.size} 张）"
                        else "已到达最后一页（共 $pageNum 页 · 本页 ${resp.posts.size} 张）"
                    } else {
                        "已到达结果末尾（第 $pageNum 页无更多符合条件的图片）"
                    }
                    showToast(msg)
                }

                scheduleNextPagePrefetch(pageNum + 1)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _uiState.update {
                    it.copy(loading = false, errorMessage = e.message ?: "搜索失败")
                }
            }
        }
    }

    private fun scheduleNextPagePrefetch(nextPage: Int) {
        prefetchJob?.cancel()
        val s = _uiState.value
        if (!s.hasMore || s.sortMode == "random") return
        val cursor = pageCursors[nextPage] ?: return
        if (cursor.apiPage > 1000) return

        prefetchJob = viewModelScope.launch {
            delay(450)
            runCatching {
                apiClient.searchPosts(
                    SearchRequest(
                        sourceId = s.sourceId,
                        tags = s.tagQuery,
                        sort = s.sortMode,
                        ratings = s.ratings,
                        mediaType = s.mediaType,
                        blockedTags = s.blockedTags,
                        apiPage = cursor.apiPage,
                        offset = cursor.offset,
                        targetCount = s.perPage
                    )
                )
            }
        }
    }

    // Selection Cart
    fun toggleSelect(post: PostItem) {
        _uiState.update { s ->
            val next = LinkedHashMap(s.selectedPosts)
            if (post.id in next) next.remove(post.id) else next[post.id] = post
            s.copy(selectedPosts = next)
        }
    }

    fun selectAllOnPage() {
        val pagePosts = _uiState.value.posts
        if (pagePosts.isEmpty()) {
            showToast("当前页暂无图片")
            return
        }
        _uiState.update { s ->
            val next = LinkedHashMap(s.selectedPosts)
            for (p in pagePosts) next[p.id] = p
            s.copy(selectedPosts = next)
        }
        showToast("已勾选本页 ${pagePosts.size} 张图片")
    }

    fun invertSelectionOnPage() {
        val pagePosts = _uiState.value.posts
        _uiState.update { s ->
            val next = LinkedHashMap(s.selectedPosts)
            for (p in pagePosts) {
                if (p.id in next) next.remove(p.id) else next[p.id] = p
            }
            s.copy(selectedPosts = next)
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedPosts = emptyMap()) }
    }

    fun removeFromSelection(postId: Long) {
        _uiState.update { s ->
            val next = LinkedHashMap(s.selectedPosts)
            next.remove(postId)
            s.copy(selectedPosts = next)
        }
    }

    // Lightbox
    fun openLightbox(index: Int) {
        if (index in _uiState.value.posts.indices) {
            _uiState.update { it.copy(lightboxIndex = index) }
        }
    }

    fun closeLightbox() {
        _uiState.update { it.copy(lightboxIndex = null) }
    }

    // Downloads
    fun startBatchDownload() {
        val posts = _uiState.value.selectedPosts.values.toList()
        val result = downloadManager.start(posts, _uiState.value.tagQuery)
        result.onSuccess { count -> showToast("已开始下载 $count 个文件") }
            .onFailure { err -> showToast(err.message ?: "无法开始下载") }
    }

    fun downloadSingle(post: PostItem) {
        val result = downloadManager.start(listOf(post), _uiState.value.tagQuery)
        result.onSuccess { showToast("已开始下载 #${post.id}") }
            .onFailure { err -> showToast(err.message ?: "无法开始下载") }
    }

    fun cancelDownload() {
        downloadManager.cancel()
        showToast("已取消剩余下载任务")
    }

    fun retryFailedDownloads() {
        downloadManager.retryFailed()
            .onSuccess { count -> showToast("正在重试 $count 个任务") }
            .onFailure { err -> showToast(err.message ?: "重试失败") }
    }

    // Settings
    fun testConnection(candidate: AppConfig) {
        viewModelScope.launch {
            _uiState.update { it.copy(testingConnection = true, testResult = null) }
            val res = apiClient.testConnection(candidate)
            _uiState.update { it.copy(testingConnection = false, testResult = res) }
        }
    }

    fun saveSettings(next: AppConfig) {
        if (next.proxyMode == "manual") {
            HttpClientFactory.validateProxyUrl(next.proxyUrl)?.let { err ->
                showToast(err)
                return
            }
        }
        val prevPerPage = _uiState.value.perPage
        val merged = next.copy(
            sourceId = _uiState.value.sourceId,
            blockedTags = _uiState.value.blockedTags,
            quickSearches = _uiState.value.quickSearches,
            defaultRatings = _uiState.value.ratings.toList(),
            defaultMediaType = _uiState.value.mediaType,
            showTagTranslation = _uiState.value.showTagTranslation,
            gridColumns = _uiState.value.gridColumns,
            fitCover = _uiState.value.fitCover,
            themeMode = _uiState.value.themeMode
        )
        val saved = configStore.update(merged)
        httpFactory.reset()
        apiClient.clearCache()
        _uiState.update {
            it.copy(
                config = saved,
                perPage = saved.perPage,
                proxyLabel = httpFactory.resolveProxyDescription(saved),
                testResult = null
            )
        }
        showToast("设置已保存并立即生效")
        if (_uiState.value.hasSearched && prevPerPage != saved.perPage) {
            startNewSearch()
        }
    }

    private fun persistQuickPrefs() {
        val s = _uiState.value
        val saved = configStore.update(
            s.config.copy(
                defaultRatings = s.ratings.toList(),
                defaultMediaType = s.mediaType,
                showTagTranslation = s.showTagTranslation,
                perPage = s.perPage,
                gridColumns = s.gridColumns,
                fitCover = s.fitCover,
                themeMode = s.themeMode
            )
        )
        _uiState.update { it.copy(config = saved) }
    }
}

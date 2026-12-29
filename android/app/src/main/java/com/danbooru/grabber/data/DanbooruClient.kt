package com.danbooru.grabber.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

class DanbooruClient(
    private val configStore: ConfigStore,
    private val httpFactory: HttpClientFactory,
    private val tagDict: TagDict
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private data class CacheEntry(val resp: SearchResponse, val expiresAtMs: Long)
    private val cacheLock = Any()
    private val searchCache = LinkedHashMap<String, CacheEntry>(36, 0.75f, true)

    fun clearCache() {
        synchronized(cacheLock) { searchCache.clear() }
    }

    suspend fun searchPosts(req: SearchRequest): SearchResponse = withContext(Dispatchers.IO) {
        val cfg = configStore.get()
        val src = BooruSources.resolve(req.sourceId, cfg)
        val http = httpFactory.client()

        val startPage = req.apiPage.coerceAtLeast(1)
        var skipMatches = req.offset.coerceAtLeast(0)
        val targetCount = req.targetCount.coerceIn(10, 100)
        val maxApiTags = if (src.maxApiTags > 0) src.maxApiTags else cfg.maxApiTags

        val (resolvedQuery, translatedNotes) = resolveChineseTokens(req.tags)
        val sortToken = BooruSources.mapSortTag(src.engine, req.sort)
        tagDict.ensureLoaded()
        val plan = TagFilter.buildSmartTagPlanWithSortToken(resolvedQuery, sortToken, maxApiTags) { tag ->
            tagSelectivityScore(tag)
        }
        val blockedTags = TagFilter.normalizeBlockedTags(req.blockedTags)
        val supportedRatings = src.supportedRatings.ifEmpty { setOf("g") }
        val intersected = req.ratings.map { it.lowercase() }.filter { it in supportedRatings }.toSet()
        val ratingFallbackUsed = intersected.isEmpty() && req.ratings.isNotEmpty()
        val ratingAllowed = intersected.ifEmpty { supportedRatings }
        val mediaType = req.mediaType.ifBlank { "all" }

        val isRandom = req.sort.equals("random", ignoreCase = true) ||
            plan.apiTags.any { it.equals("order:random", ignoreCase = true) || it.equals("sort:random", ignoreCase = true) }

        val cacheKey = buildCacheKey(src, cfg, resolvedQuery, req.sort, ratingAllowed, mediaType, blockedTags, startPage, skipMatches, targetCount)
        if (!isRandom) {
            getCached(cacheKey)?.let { return@withContext it }
        }

        val apiTags = ArrayList(plan.apiTags)
        var ratingPushed = false
        val hasExplicit = hasExplicitRating(plan.apiTags) || hasExplicitRating(plan.localTags)
        if (!hasExplicit) {
            if (src.forceTag.isNotEmpty()) {
                apiTags.add(src.forceTag)
                ratingPushed = true
            } else if (apiTags.size < maxApiTags) {
                val (pushTag, exact) = TagFilter.derivePushdownRatingTagForSource(src, ratingAllowed)
                if (exact) {
                    if (pushTag.isNotEmpty()) apiTags.add(pushTag)
                    ratingPushed = true
                }
            }
        }

        val serverRatingCount = if (src.engine == BooruEngine.MOEBOORU) 3 else supportedRatings.size
        val needLocalRating = !ratingPushed && ratingAllowed.size < serverRatingCount
        val localHeavy = plan.localTags.isNotEmpty() || blockedTags.isNotEmpty() || mediaType != "all" || needLocalRating
        val apiLimit = when {
            localHeavy && src.engine == BooruEngine.DANBOORU -> 200
            localHeavy -> 100
            else -> targetCount.coerceAtMost(100)
        }
        val baseMaxPages = if (localHeavy) 12 else 1
        val emptyExtendMaxPages = if (localHeavy) 20 else 1

        val collected = ArrayList<PostItem>(targetCount)
        val seenIds = HashSet<Long>(targetCount * 2)
        var scannedCount = 0
        var filteredRating = 0
        var filteredMedia = 0
        var filteredTag = 0
        var filteredBlocked = 0
        var unavailable = 0
        var nextApiPage = startPage + 1
        var nextOffset = 0
        var hasMore = false
        var note = ""

        fun consumeRawPage(pageNum: Int, rawPosts: List<RawPost>, currentSkip: Int): Boolean {
            scannedCount += rawPosts.size
            if (rawPosts.isEmpty()) {
                hasMore = false
                nextApiPage = pageNum
                nextOffset = 0
                return true
            }
            var matchedOnPage = 0
            var hasMoreOnPage = false

            for (rp in rawPosts) {
                if (!seenIds.add(rp.id)) continue
                val item = normalizePost(rp, src)
                if (item == null) {
                    unavailable++
                    continue
                }
                if (item.rating.lowercase() !in ratingAllowed) {
                    filteredRating++
                    continue
                }
                if (!TagFilter.matchesMediaType(item.mediaKind, mediaType)) {
                    filteredMedia++
                    continue
                }
                if (!TagFilter.matchAllLocalTags(rp, plan.localTags)) {
                    filteredTag++
                    continue
                }
                if (TagFilter.matchesAnyBlockedTag(rp, blockedTags)) {
                    filteredBlocked++
                    continue
                }
                matchedOnPage++
                if (matchedOnPage <= currentSkip) continue

                if (collected.size < targetCount) {
                    collected.add(item)
                } else {
                    hasMoreOnPage = true
                    break
                }
            }

            if (hasMoreOnPage) {
                nextApiPage = pageNum
                nextOffset = matchedOnPage - 1
                hasMore = true
                return true
            }

            nextApiPage = pageNum + 1
            nextOffset = 0
            hasMore = rawPosts.size >= apiLimit
            return collected.size >= targetCount || !hasMore
        }

        var currentPage = startPage
        var pagesScanned = 0

        val firstRaw = fetchRawPage(http, cfg, src, apiTags, currentPage, apiLimit)
        pagesScanned++
        var finished = consumeRawPage(currentPage, firstRaw, skipMatches)
        currentPage++
        skipMatches = 0

        while (!finished) {
            val scanLimit = if (collected.isEmpty()) emptyExtendMaxPages else baseMaxPages
            if (pagesScanned >= scanLimit) break
            val waveSize = minOf(3, scanLimit - pagesScanned)
            val waveResults = coroutineScope {
                (0 until waveSize).map { idx ->
                    val pg = currentPage + idx
                    async(Dispatchers.IO) {
                        if (idx > 0) delay(idx * 35L)
                        runCatching { fetchRawPage(http, cfg, src, apiTags, pg, apiLimit) }
                            .let { pg to it }
                    }
                }.map { it.await() }
            }

            for ((pg, result) in waveResults) {
                pagesScanned++
                val posts = result.getOrNull()
                if (posts == null) {
                    val err = result.exceptionOrNull() ?: IOException("加载失败")
                    if (collected.isNotEmpty()) {
                        note = "后续分页受限: ${err.message}"
                        hasMore = false
                        finished = true
                        break
                    } else {
                        throw err
                    }
                }
                if (consumeRawPage(pg, posts, 0)) {
                    finished = true
                    break
                }
            }
            currentPage += waveSize
        }

        if (!finished && hasMore && localHeavy && note.isEmpty()) {
            note = if (collected.isEmpty()) {
                "已连续扫描 $scannedCount 条记录仍无符合当前筛选条件的图片，可继续翻页或放宽条件"
            } else if (collected.size < targetCount) {
                "已自动补扫 $scannedCount 条记录仅匹配 ${collected.size} 张（受站点 Tag 上限需本地筛选），可继续翻页向后扫描"
            } else ""
        }

        if (translatedNotes.isNotEmpty() && note.isEmpty()) {
            note = "已自动转换中文标签: ${translatedNotes.joinToString(", ")}"
        }
        if (ratingFallbackUsed && note.isEmpty()) {
            note = "${src.name} 不支持之前勾选的分级，已自动显示该站可用分级"
        }

        val response = SearchResponse(
            posts = collected,
            apiTags = apiTags,
            localTags = plan.localTags,
            blockedTags = blockedTags,
            nextApiPage = nextApiPage,
            nextOffset = nextOffset,
            hasMore = hasMore,
            scannedCount = scannedCount,
            filteredRatingCount = filteredRating,
            filteredMediaCount = filteredMedia,
            filteredTagCount = filteredTag,
            filteredBlockedCount = filteredBlocked,
            unavailableCount = unavailable,
            note = note
        )

        if (!isRandom) putCached(cacheKey, response)
        response
    }

    suspend fun autocompleteTags(query: String, limit: Int = 12, sourceId: String = ""): List<AutocompleteItem> = withContext(Dispatchers.IO) {
        tagDict.ensureLoaded()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()
        val maxLimit = limit.coerceIn(1, 20)

        if (TagDict.containsCJK(trimmed)) {
            return@withContext tagDict.search(trimmed, maxLimit)
        }

        val negated = trimmed.startsWith("-")
        val cleanQ = if (negated) trimmed.removePrefix("-") else trimmed
        if (cleanQ.isEmpty()) return@withContext emptyList()

        val cfg = configStore.get()
        val src = BooruSources.resolve(sourceId, cfg)
        val url = BooruSources.buildAutocompleteUrl(src, cleanQ, maxLimit)
            ?: return@withContext tagDict.search(trimmed, maxLimit)

        try {
            val req = buildRequest(cfg, src, url)
            httpFactory.client().newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext tagDict.search(trimmed, maxLimit)
                }
                val body = resp.body?.string().orEmpty()
                val parsed = BooruSources.parseProviderAutocomplete(src.engine, body, negated, src.id, maxLimit, tagDict, json)
                if (parsed.isNotEmpty()) parsed else tagDict.search(trimmed, maxLimit)
            }
        } catch (_: Exception) {
            tagDict.search(trimmed, maxLimit)
        }
    }

    suspend fun testConnection(overrideCfg: AppConfig): ConnectionTestResult = withContext(Dispatchers.IO) {
        val cfg = overrideCfg.sanitized()
        val src = BooruSources.resolve(cfg.sourceId, cfg)
        if (cfg.proxyMode == "manual") {
            HttpClientFactory.validateProxyUrl(cfg.proxyUrl)?.let {
                return@withContext ConnectionTestResult(ok = false, message = it)
            }
        }
        val http = httpFactory.buildTestClient(cfg)
        val hasAuth = src.id == "danbooru" && cfg.username.isNotEmpty() && cfg.apiKey.isNotEmpty()
        val endpoint = BooruSources.buildTestEndpoint(src, hasAuth)
        val start = System.currentTimeMillis()
        try {
            val req = buildRequest(cfg, src, endpoint)
            http.newCall(req).execute().use { resp ->
                val latency = System.currentTimeMillis() - start
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext ConnectionTestResult(false, latency, parseHttpError(src.name, resp.code, body))
                }
                if (hasAuth) {
                    val profile = runCatching { json.decodeFromString<DanbooruProfile>(body) }.getOrNull()
                    if (profile != null && profile.name.isNotEmpty()) {
                        return@withContext ConnectionTestResult(
                            true,
                            latency,
                            "${src.name} 连接成功！账号 ${profile.name} (${profile.levelString})，耗时 ${latency}ms"
                        )
                    }
                }
                ConnectionTestResult(true, latency, "${src.name} 连接成功（耗时 ${latency}ms）")
            }
        } catch (e: Exception) {
            val latency = System.currentTimeMillis() - start
            ConnectionTestResult(false, latency, formatNetError(src.name, e))
        }
    }

    private fun fetchRawPage(
        http: OkHttpClient,
        cfg: AppConfig,
        src: BooruSource,
        apiTags: List<String>,
        page: Int,
        limit: Int
    ): List<RawPost> {
        val endpoint = BooruSources.buildPageUrl(src, apiTags, page, limit)
            ?: throw IOException("站点地址无效: ${src.baseUrl}")

        val req = buildRequest(cfg, src, endpoint)
        try {
            http.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IOException(parseHttpError(src.name, resp.code, body))
                }
                return try {
                    when (src.engine) {
                        BooruEngine.DANBOORU -> json.decodeFromString<List<RawPost>>(body)
                        BooruEngine.MOEBOORU -> {
                            tagDict.ensureLoaded()
                            BooruSources.parseMoebooruPosts(body, src.baseUrl, tagDict, json)
                        }
                        BooruEngine.GELBOORU -> {
                            tagDict.ensureLoaded()
                            BooruSources.parseGelbooruPosts(body, src.baseUrl, tagDict, json)
                        }
                    }
                } catch (e: Exception) {
                    throw IOException("解析 ${src.name} 返回数据失败（可能被站点防护拦截或代理异常）")
                }
            }
        } catch (e: IOException) {
            throw IOException(formatNetError(src.name, e), e)
        }
    }

    private fun buildRequest(cfg: AppConfig, src: BooruSource, url: String): Request {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
        if (src.engine == BooruEngine.DANBOORU && cfg.username.isNotEmpty() && cfg.apiKey.isNotEmpty()) {
            builder.header("Authorization", Credentials.basic(cfg.username, cfg.apiKey))
        }
        return builder.build()
    }

    private fun tagSelectivityScore(tag: String): Int {
        if ('*' in tag) return 1_500_000
        val stats = tagDict.lookupStats(tag) ?: return 2500
        val (cat, rawCount) = stats
        val count = if (rawCount > 0) rawCount else 5000
        return when (cat) {
            1, 3, 4 -> (count * 7) / 10
            else -> count
        }
    }

    private fun resolveChineseTokens(rawQuery: String): Pair<String, List<String>> {
        val tokens = TagFilter.splitQueryTokens(rawQuery)
        if (tokens.isEmpty()) return rawQuery to emptyList()
        if (tokens.any { TagDict.containsCJK(it) }) {
            tagDict.ensureLoaded()
        }
        val notes = ArrayList<String>()
        var changed = false

        fun resolvePart(part: String): String {
            if (!TagDict.containsCJK(part)) return part
            val hit = tagDict.search(part, 1).firstOrNull()
            return if (hit != null) {
                changed = true
                notes.add("$part→${hit.value}")
                hit.value
            } else part
        }

        val out = tokens.map { tok ->
            if ('|' in tok) {
                tok.split('|')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .joinToString("|") { resolvePart(it) }
            } else {
                resolvePart(tok)
            }
        }
        return if (changed) out.joinToString(" ") to notes else out.joinToString(" ") to emptyList()
    }

    private fun normalizePost(rp: RawPost, src: BooruSource): PostItem? {
        if (rp.isDeleted || rp.isBanned) return null
        val variants = rp.mediaAsset?.variants?.associateBy { it.type }.orEmpty()
        val origUrl = rp.fileUrl.ifEmpty { variants["original"]?.url.orEmpty() }
        if (origUrl.isEmpty()) return null

        val ext = rp.fileExt.ifBlank { rp.mediaAsset?.fileExt.orEmpty() }.trim().lowercase()
        val kind = TagFilter.classifyMediaKind(ext)

        val thumbUrl = listOf("360x360", "180x180", "720x720")
            .firstNotNullOfOrNull { variants[it]?.url?.takeIf(String::isNotEmpty) }
            ?: rp.previewFileUrl.ifEmpty { rp.largeFileUrl.ifEmpty { origUrl } }

        val sampleUrl = when (kind) {
            "video" -> variants["sample"]?.takeIf { it.url.isNotEmpty() && it.fileExt in setOf("mp4", "webm") }?.url ?: origUrl
            "gif" -> origUrl
            "ugoira" -> variants["sample"]?.url?.takeIf(String::isNotEmpty)
                ?: rp.largeFileUrl.ifEmpty { thumbUrl }
            else -> variants["sample"]?.url?.takeIf(String::isNotEmpty)
                ?: rp.largeFileUrl.ifEmpty { origUrl }
        }

        val width = if (rp.imageWidth > 0) rp.imageWidth else (rp.mediaAsset?.imageWidth ?: 0)
        val height = if (rp.imageHeight > 0) rp.imageHeight else (rp.mediaAsset?.imageHeight ?: 0)
        val size = if (rp.fileSize > 0) rp.fileSize else (rp.mediaAsset?.fileSize ?: 0)

        return PostItem(
            id = rp.id,
            sourceId = src.id,
            sourceName = src.name,
            rating = rp.rating.lowercase(),
            score = rp.score,
            favCount = rp.favCount,
            width = width,
            height = height,
            fileSize = size,
            fileExt = ext,
            mediaKind = kind,
            thumbUrl = thumbUrl,
            sampleUrl = sampleUrl,
            originalUrl = origUrl,
            postUrl = BooruSources.postUrl(src, rp.id),
            source = rp.source,
            artists = splitFields(rp.tagStringArtist),
            characters = splitFields(rp.tagStringCharacter),
            copyrights = splitFields(rp.tagStringCopyright),
            generalTags = splitFields(rp.tagStringGeneral),
            metaTags = splitFields(rp.tagStringMeta),
            createdAt = rp.createdAt
        )
    }

    private fun splitFields(s: String): List<String> =
        s.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }

    private fun hasExplicitRating(tags: List<String>): Boolean =
        tags.any { it.lowercase().removePrefix("-").startsWith("rating:") }

    private fun buildCacheKey(
        src: BooruSource,
        cfg: AppConfig,
        query: String,
        sortMode: String,
        ratings: Set<String>,
        mediaType: String,
        blocked: List<String>,
        apiPage: Int,
        offset: Int,
        targetCount: Int
    ): String = listOf(
        src.id, src.baseUrl, cfg.username, cfg.maxApiTags, query, sortMode,
        ratings.sorted().joinToString(","), mediaType, blocked.sorted().joinToString(","),
        apiPage, offset, targetCount
    ).joinToString("|")

    private fun getCached(key: String): SearchResponse? {
        synchronized(cacheLock) {
            val e = searchCache[key] ?: return null
            if (System.currentTimeMillis() > e.expiresAtMs) {
                searchCache.remove(key)
                return null
            }
            return e.resp
        }
    }

    private fun putCached(key: String, resp: SearchResponse) {
        synchronized(cacheLock) {
            searchCache[key] = CacheEntry(resp, System.currentTimeMillis() + 60_000L)
            if (searchCache.size > 36) {
                val eldest = searchCache.entries.iterator().next().key
                searchCache.remove(eldest)
            }
        }
    }

    private fun parseHttpError(siteName: String, code: Int, body: String): String {
        val parsed = runCatching { json.decodeFromString<DanbooruErrorBody>(body) }.getOrNull()
        val detail = parsed?.message?.ifBlank { parsed.error }.orEmpty()
        return when (code) {
            422 -> "$siteName 限制 (422): ${detail.ifBlank { "超出单次查询 Tag 上限" }}（可在设置中调整 API 最大 Tag 数）"
            401 -> "$siteName 认证失败 (401): 请检查用户名和 API Key"
            403 -> "$siteName 访问被拒绝 (403): 可能触发了站点防护，请切换代理节点"
            429 -> "$siteName 请求过于频繁 (429): 请稍等几秒后重试"
            else -> if (detail.isNotEmpty()) "$siteName 错误 ($code): $detail" else "$siteName HTTP 请求失败 ($code)"
        }
    }

    private fun formatNetError(siteName: String, e: Exception): String {
        val msg = e.message.orEmpty()
        return when {
            msg.contains(siteName) || msg.contains("认证") || msg.contains("访问被拒绝") || msg.contains("请求过于频繁") -> msg
            msg.contains("timeout", ignoreCase = true) -> "连接 $siteName 超时，请检查手机 VPN / 代理设置"
            msg.contains("Unable to resolve host", ignoreCase = true) || msg.contains("Failed to connect", ignoreCase = true) ->
                "无法连接 $siteName，请开启代理或在「设置」中填写 HTTP/SOCKS5 代理"
            else -> msg.ifBlank { e.javaClass.simpleName }
        }
    }

    companion object {
        const val USER_AGENT = "DanbooruGrabber-Android/1.0 (+https://danbooru.donmai.us)"
    }
}

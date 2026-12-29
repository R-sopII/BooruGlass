package com.danbooru.grabber.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.URI
import java.net.URLEncoder
import java.time.Instant

enum class BooruEngine { DANBOORU, MOEBOORU, GELBOORU }

data class BooruSource(
    val id: String,
    val name: String,
    val shortName: String,
    val badge: String,
    val description: String,
    val engine: BooruEngine,
    val baseUrl: String,
    val sfwOnly: Boolean,
    val supportedRatings: Set<String> = setOf("g", "s", "q", "e"),
    val maxApiTags: Int = 0, // 0 => use cfg.maxApiTags
    val forceTag: String = "",
    val accentHex: Long = 0xFFE79821L,
    val mediaHosts: List<String> = emptyList()
)

object BooruSources {
    val all: List<BooruSource> = listOf(
        BooruSource(
            id = "danbooru",
            name = "Danbooru",
            shortName = "Danbooru",
            badge = "全分级",
            description = "Danbooru 主站，标签最全，支持 G / S / Q / E 完整 4 级分级",
            engine = BooruEngine.DANBOORU,
            baseUrl = "https://danbooru.donmai.us",
            sfwOnly = false,
            supportedRatings = setOf("g", "s", "q", "e"),
            maxApiTags = 0,
            accentHex = 0xFFE79821L,
            mediaHosts = listOf("donmai.us")
        ),
        BooruSource(
            id = "yandere",
            name = "Yande.re",
            shortName = "Yande.re",
            badge = "全分级画集",
            description = "高清官方画集/扫描图/壁纸站，支持 G / Q / E 完整分级",
            engine = BooruEngine.MOEBOORU,
            baseUrl = "https://yande.re",
            sfwOnly = false,
            supportedRatings = setOf("g", "q", "e"),
            maxApiTags = 6,
            accentHex = 0xFFEC4899L,
            mediaHosts = listOf("yande.re")
        ),
        BooruSource(
            id = "safebooru_dan",
            name = "Safebooru (官)",
            shortName = "Safe官方",
            badge = "官方全年龄",
            description = "Danbooru 官方全年龄镜像，支持 G / S 分级（无 Q / R18）",
            engine = BooruEngine.DANBOORU,
            baseUrl = "https://safebooru.donmai.us",
            sfwOnly = true,
            supportedRatings = setOf("g", "s"),
            maxApiTags = 0,
            accentHex = 0xFF28A745L,
            mediaHosts = listOf("donmai.us")
        ),
        BooruSource(
            id = "sakugabooru",
            name = "Sakugabooru",
            shortName = "Sakuga",
            badge = "作画动图",
            description = "动画原画作画片段库（GIF / MP4 / WebM），支持 G / Q（无 R18）",
            engine = BooruEngine.MOEBOORU,
            baseUrl = "https://www.sakugabooru.com",
            sfwOnly = true,
            supportedRatings = setOf("g", "q"),
            maxApiTags = 6,
            accentHex = 0xFFA855F7L,
            mediaHosts = listOf("sakugabooru.com")
        )
    )

    val validIds: Set<String> = all.map { it.id }.toSet()

    fun normalizeId(raw: String): String {
        val clean = raw.trim().lowercase()
        return when (clean) {
            "yandere_safe" -> "yandere"
            in validIds -> clean
            else -> "danbooru"
        }
    }

    fun resolve(sourceId: String, cfg: AppConfig): BooruSource {
        val raw = sourceId.trim().lowercase().ifEmpty { cfg.sourceId.trim().lowercase() }
        val clean = normalizeId(raw)
        val found = all.firstOrNull { it.id == clean } ?: all.first()
        return if (found.id == "danbooru" && cfg.baseUrl.isNotBlank()) {
            found.copy(baseUrl = cfg.baseUrl.trim().trimEnd('/'))
        } else {
            found
        }
    }

    fun refererForMediaUrl(rawUrl: String, fallbackBaseUrl: String): String {
        val host = runCatching { URI(rawUrl.trim()).host?.lowercase().orEmpty() }.getOrDefault("")
        if (host.isNotEmpty()) {
            for (src in all) {
                if (src.mediaHosts.any { host == it || host.endsWith(".$it") }) {
                    return "${src.baseUrl.trimEnd('/')}/"
                }
            }
        }
        val fb = fallbackBaseUrl.trim().trimEnd('/').ifEmpty { "https://danbooru.donmai.us" }
        return "$fb/"
    }

    fun mapSortTag(engine: BooruEngine, sortMode: String): String {
        val s = sortMode.trim().lowercase()
        return when (engine) {
            BooruEngine.DANBOORU -> when (s) {
                "score" -> "order:score"
                "favcount" -> "order:favcount"
                "random" -> "order:random"
                else -> ""
            }
            BooruEngine.MOEBOORU -> when (s) {
                "score", "favcount" -> "order:score"
                "random" -> "order:random"
                else -> ""
            }
            BooruEngine.GELBOORU -> when (s) {
                "score", "favcount" -> "sort:score:desc"
                "random" -> "sort:random"
                else -> ""
            }
        }
    }

    fun postUrl(src: BooruSource, id: Long): String {
        val base = src.baseUrl.trimEnd('/')
        return when (src.engine) {
            BooruEngine.DANBOORU -> "$base/posts/$id"
            BooruEngine.MOEBOORU -> "$base/post/show/$id"
            BooruEngine.GELBOORU -> "$base/index.php?page=post&s=view&id=$id"
        }
    }

    fun buildPageUrl(src: BooruSource, apiTags: List<String>, page: Int, limit: Int): String? {
        val base = src.baseUrl.trimEnd('/')
        return when (src.engine) {
            BooruEngine.DANBOORU -> "$base/posts.json".toHttpUrlOrNull()?.newBuilder()?.apply {
                if (apiTags.isNotEmpty()) addQueryParameter("tags", apiTags.joinToString(" "))
                addQueryParameter("page", page.toString())
                addQueryParameter("limit", limit.toString())
            }?.build()?.toString()

            BooruEngine.MOEBOORU -> "$base/post.json".toHttpUrlOrNull()?.newBuilder()?.apply {
                if (apiTags.isNotEmpty()) addQueryParameter("tags", apiTags.joinToString(" "))
                addQueryParameter("page", page.toString())
                addQueryParameter("limit", limit.toString())
            }?.build()?.toString()

            BooruEngine.GELBOORU -> "$base/index.php".toHttpUrlOrNull()?.newBuilder()?.apply {
                addQueryParameter("page", "dapi")
                addQueryParameter("s", "post")
                addQueryParameter("q", "index")
                addQueryParameter("json", "1")
                if (apiTags.isNotEmpty()) addQueryParameter("tags", apiTags.joinToString(" "))
                addQueryParameter("pid", (page - 1).coerceAtLeast(0).toString())
                addQueryParameter("limit", limit.toString())
            }?.build()?.toString()
        }
    }

    fun buildAutocompleteUrl(src: BooruSource, cleanQuery: String, limit: Int): String? {
        val base = src.baseUrl.trimEnd('/')
        return when (src.engine) {
            BooruEngine.DANBOORU -> "$base/autocomplete.json".toHttpUrlOrNull()?.newBuilder()
                ?.addQueryParameter("search[query]", cleanQuery)
                ?.addQueryParameter("search[type]", "tag_query")
                ?.addQueryParameter("limit", limit.toString())
                ?.build()?.toString()

            BooruEngine.MOEBOORU -> "$base/tag.json".toHttpUrlOrNull()?.newBuilder()
                ?.addQueryParameter("name", "$cleanQuery*")
                ?.addQueryParameter("order", "count")
                ?.addQueryParameter("limit", limit.toString())
                ?.build()?.toString()

            BooruEngine.GELBOORU -> "$base/autocomplete.php".toHttpUrlOrNull()?.newBuilder()
                ?.addQueryParameter("q", cleanQuery)
                ?.build()?.toString()
        }
    }

    fun buildTestEndpoint(src: BooruSource, hasAuth: Boolean): String {
        val base = src.baseUrl.trimEnd('/')
        return when (src.engine) {
            BooruEngine.DANBOORU -> if (src.id == "danbooru" && hasAuth) "$base/profile.json" else "$base/posts.json?limit=1"
            BooruEngine.MOEBOORU -> "$base/post.json?limit=1"
            BooruEngine.GELBOORU -> "$base/index.php?page=dapi&s=post&q=index&json=1&limit=1"
        }
    }

    fun parseMoebooruPosts(body: String, baseUrl: String, tagDict: TagDict, json: Json): List<RawPost> {
        val trimmed = body.trim()
        if (trimmed.isEmpty() || trimmed == "[]") return emptyList()
        val arr = json.parseToJsonElement(trimmed) as? JsonArray ?: return emptyList()
        val out = ArrayList<RawPost>(arr.size)
        for (el in arr) {
            val obj = el as? JsonObject ?: continue
            val status = obj.str("status")
            if (status.equals("deleted", ignoreCase = true)) continue
            val origUrl = normalizeRemoteUrl(obj.str("file_url"), baseUrl)
                .ifEmpty { normalizeRemoteUrl(obj.str("jpeg_url"), baseUrl) }
            if (origUrl.isEmpty()) continue
            val sampleUrl = normalizeRemoteUrl(obj.str("sample_url"), baseUrl)
                .ifEmpty { normalizeRemoteUrl(obj.str("jpeg_url"), baseUrl) }
                .ifEmpty { origUrl }
            val previewUrl = normalizeRemoteUrl(obj.str("preview_url"), baseUrl).ifEmpty { sampleUrl }
            val ext = obj.str("file_ext").lowercase().ifEmpty { extFromUrl(origUrl) }

            val cat = categorizeFlatTags(obj.str("tags"), tagDict)
            out.add(
                RawPost(
                    id = obj.long("id"),
                    createdAt = parseFlexibleTimestamp(obj["created_at"]),
                    score = obj.int("score"),
                    rating = normalizeRating(obj.str("rating"), isMoebooru = true),
                    imageWidth = obj.int("width"),
                    imageHeight = obj.int("height"),
                    fileSize = obj.long("file_size"),
                    fileExt = ext,
                    source = obj.str("source"),
                    tagString = cat.all,
                    tagStringArtist = cat.artists,
                    tagStringCharacter = cat.characters,
                    tagStringCopyright = cat.copyrights,
                    tagStringGeneral = cat.general,
                    tagStringMeta = cat.meta,
                    fileUrl = origUrl,
                    largeFileUrl = sampleUrl,
                    previewFileUrl = previewUrl
                )
            )
        }
        return out
    }

    fun parseGelbooruPosts(body: String, baseUrl: String, tagDict: TagDict, json: Json): List<RawPost> {
        val trimmed = body.trim()
        if (trimmed.isEmpty() || trimmed == "[]" || trimmed == "{}") return emptyList()
        val root = json.parseToJsonElement(trimmed)
        val arr = when (root) {
            is JsonArray -> root
            is JsonObject -> root["post"] as? JsonArray ?: return emptyList()
            else -> return emptyList()
        }
        val base = baseUrl.trimEnd('/')
        val out = ArrayList<RawPost>(arr.size)
        for (el in arr) {
            val obj = el as? JsonObject ?: continue
            val dir = obj.str("directory").trim('/')
            val imgName = obj.str("image").trim()
            val dotIdx = imgName.lastIndexOf('.')
            val baseName = if (dotIdx > 0) imgName.substring(0, dotIdx) else imgName

            val origUrl = normalizeRemoteUrl(obj.str("file_url"), base).ifEmpty {
                if (dir.isNotEmpty() && imgName.isNotEmpty()) {
                    "$base/images/$dir/${urlPathSegment(imgName)}"
                } else ""
            }
            if (origUrl.isEmpty()) continue

            val sampleUrl = normalizeRemoteUrl(obj.str("sample_url"), base).ifEmpty {
                if (obj.bool("sample") && dir.isNotEmpty() && baseName.isNotEmpty()) {
                    "$base/samples/$dir/sample_${urlPathSegment(baseName)}.jpg"
                } else origUrl
            }
            val previewUrl = normalizeRemoteUrl(obj.str("preview_url"), base).ifEmpty {
                if (dir.isNotEmpty() && baseName.isNotEmpty()) {
                    "$base/thumbnails/$dir/thumbnail_${urlPathSegment(baseName)}.jpg"
                } else sampleUrl
            }
            val ext = extFromUrl(origUrl).ifEmpty { "jpg" }
            val change = obj.long("change")
            val createdAt = if (change > 0L) Instant.ofEpochSecond(change).toString() else ""
            val cat = categorizeFlatTags(obj.str("tags"), tagDict)

            out.add(
                RawPost(
                    id = obj.long("id"),
                    createdAt = createdAt,
                    score = obj.int("score"),
                    rating = normalizeRating(obj.str("rating"), isMoebooru = false),
                    imageWidth = obj.int("width"),
                    imageHeight = obj.int("height"),
                    fileExt = ext,
                    source = obj.str("source"),
                    tagString = cat.all,
                    tagStringArtist = cat.artists,
                    tagStringCharacter = cat.characters,
                    tagStringCopyright = cat.copyrights,
                    tagStringGeneral = cat.general,
                    tagStringMeta = cat.meta,
                    fileUrl = origUrl,
                    largeFileUrl = sampleUrl,
                    previewFileUrl = previewUrl
                )
            )
        }
        return out
    }

    fun parseProviderAutocomplete(
        engine: BooruEngine,
        body: String,
        negated: Boolean,
        sourceId: String,
        limit: Int,
        tagDict: TagDict,
        json: Json
    ): List<AutocompleteItem> {
        val trimmed = body.trim()
        if (trimmed.isEmpty() || trimmed == "[]") return emptyList()
        val arr = json.parseToJsonElement(trimmed) as? JsonArray ?: return emptyList()
        val out = ArrayList<AutocompleteItem>(minOf(arr.size, limit))
        for (el in arr) {
            val obj = el as? JsonObject ?: continue
            val value = when (engine) {
                BooruEngine.MOEBOORU -> obj.str("name")
                else -> obj.str("value")
            }.trim()
            if (value.isEmpty()) continue
            val category = when (engine) {
                BooruEngine.MOEBOORU -> obj.int("type")
                BooruEngine.GELBOORU -> tagDict.lookupCategory(value) ?: 0
                BooruEngine.DANBOORU -> obj.int("category")
            }
            val postCount = when (engine) {
                BooruEngine.MOEBOORU -> obj.int("count")
                BooruEngine.DANBOORU -> obj.int("post_count")
                BooruEngine.GELBOORU -> 0
            }
            out.add(
                AutocompleteItem(
                    value = if (negated) "-$value" else value,
                    zh = tagDict.lookup(value),
                    category = category,
                    postCount = postCount,
                    antecedent = obj.str("antecedent"),
                    source = sourceId
                )
            )
            if (out.size >= limit) break
        }
        return out
    }

    private data class CategorizedTags(
        val all: String,
        val artists: String,
        val characters: String,
        val copyrights: String,
        val general: String,
        val meta: String
    )

    private fun categorizeFlatTags(raw: String, tagDict: TagDict): CategorizedTags {
        val unescaped = unescapeBasicHtml(raw.trim())
        val tokens = unescaped.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return CategorizedTags("", "", "", "", "", "")
        val artists = ArrayList<String>()
        val characters = ArrayList<String>()
        val copyrights = ArrayList<String>()
        val general = ArrayList<String>()
        val meta = ArrayList<String>()
        for (t in tokens) {
            when (tagDict.lookupCategory(t)) {
                1 -> artists.add(t)
                3 -> copyrights.add(t)
                4 -> characters.add(t)
                5 -> meta.add(t)
                else -> general.add(t)
            }
        }
        return CategorizedTags(
            all = tokens.joinToString(" "),
            artists = artists.joinToString(" "),
            characters = characters.joinToString(" "),
            copyrights = copyrights.joinToString(" "),
            general = general.joinToString(" "),
            meta = meta.joinToString(" ")
        )
    }

    private fun unescapeBasicHtml(s: String): String = s
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#039;", "'")
        .replace("&#39;", "'")
        .replace("&apos;", "'")

    private fun normalizeRemoteUrl(raw: String, baseUrl: String): String {
        val s = raw.trim()
        if (s.isEmpty()) return ""
        return when {
            s.startsWith("//") -> "https:$s"
            s.startsWith("http://") || s.startsWith("https://") -> s
            s.startsWith("/") -> "${baseUrl.trimEnd('/')}$s"
            else -> "${baseUrl.trimEnd('/')}/$s"
        }
    }

    private fun extFromUrl(rawUrl: String): String {
        val path = rawUrl.substringBefore('?').substringBefore('#')
        val dot = path.lastIndexOf('.')
        if (dot < 0 || dot >= path.length - 1) return ""
        val ext = path.substring(dot + 1).lowercase()
        return if (ext.length <= 6 && '/' !in ext) ext else ""
    }

    private fun urlPathSegment(seg: String): String =
        URLEncoder.encode(seg, "UTF-8").replace("+", "%20")

    private fun normalizeRating(raw: String, isMoebooru: Boolean): String = when (raw.trim().lowercase()) {
        "g", "general", "safe" -> "g"
        "s" -> if (isMoebooru) "g" else "s"
        "sensitive" -> "s"
        "q", "questionable" -> "q"
        "e", "explicit" -> "e"
        else -> "g"
    }

    private fun parseFlexibleTimestamp(el: JsonElement?): String {
        val prim = el as? JsonPrimitive ?: return ""
        prim.longOrNull?.let { if (it > 0L) return Instant.ofEpochSecond(it).toString() }
        return prim.contentOrNull.orEmpty()
    }

    private fun JsonObject.str(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

    private fun JsonObject.int(key: String): Int {
        val prim = this[key] as? JsonPrimitive ?: return 0
        return prim.intOrNull ?: prim.contentOrNull?.trim()?.toIntOrNull() ?: 0
    }

    private fun JsonObject.long(key: String): Long {
        val prim = this[key] as? JsonPrimitive ?: return 0L
        return prim.longOrNull ?: prim.contentOrNull?.trim()?.toLongOrNull() ?: 0L
    }

    private fun JsonObject.bool(key: String): Boolean {
        val prim = this[key] as? JsonPrimitive ?: return false
        val c = prim.contentOrNull?.trim()?.lowercase().orEmpty()
        return c == "true" || c == "1"
    }
}

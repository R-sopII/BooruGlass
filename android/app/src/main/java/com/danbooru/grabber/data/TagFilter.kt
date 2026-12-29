package com.danbooru.grabber.data

data class TagPlan(
    val apiTags: List<String>,
    val localTags: List<String>
)

object TagFilter {
    private val splitRegex = Regex("[\\s,，、;；\\r\\n]+")
    private val reservedNames = setOf(
        "CON", "PRN", "AUX", "NUL",
        "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
        "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9"
    )

    fun splitQueryTokens(rawQuery: String): List<String> =
        rawQuery.trim().split(splitRegex).map { it.trim() }.filter { it.isNotEmpty() }

    fun normalizeBlockedTags(raw: List<String>): List<String> {
        if (raw.isEmpty()) return emptyList()
        val seen = LinkedHashSet<String>()
        for (entry in raw) {
            for (tok in entry.split(splitRegex)) {
                val t = tok.trim().lowercase().removePrefix("-")
                if (t.isNotEmpty()) seen.add(t)
            }
        }
        return seen.toList()
    }

    fun buildTagPlan(rawQuery: String, sortMode: String, maxApiTags: Int): TagPlan {
        val sortToken = when (sortMode.trim().lowercase()) {
            "score" -> "order:score"
            "favcount" -> "order:favcount"
            "random" -> "order:random"
            else -> ""
        }
        return buildTagPlanWithSortToken(rawQuery, sortToken, maxApiTags)
    }

    fun buildTagPlanWithSortToken(rawQuery: String, rawSortToken: String, maxApiTags: Int): TagPlan =
        buildSmartTagPlanWithSortToken(rawQuery, rawSortToken, maxApiTags, null)

    /**
     * Splits multi-tag queries into API tags (within [maxApiTags]) and local post-filter tags.
     * When [selectivityScorer] is supplied and positive tags exceed API slots, rarest/most-specific tags
     * (smaller score) get API slots while broad tags (1girl / solo / long_hair) filter locally.
     */
    fun buildSmartTagPlanWithSortToken(
        rawQuery: String,
        rawSortToken: String,
        maxApiTags: Int,
        selectivityScorer: ((String) -> Int)?
    ): TagPlan {
        val limit = maxApiTags.coerceAtLeast(1)
        val tokens = splitQueryTokens(rawQuery)
            .map { it.lowercase() }
            .distinct()

        val hasOrder = tokens.any { it.startsWith("order:") || it.startsWith("sort:") }
        val hasLocalOnlySyntax = tokens.any { '|' in it }
        val sortToken = if (!hasOrder) rawSortToken.trim().lowercase() else ""

        val totalNeeded = tokens.size + if (sortToken.isNotEmpty()) 1 else 0
        if (totalNeeded <= limit && !hasLocalOnlySyntax) {
            val api = ArrayList<String>(totalNeeded)
            api.addAll(tokens)
            if (sortToken.isNotEmpty()) api.add(sortToken)
            return TagPlan(api, emptyList())
        }

        val apiTags = ArrayList<String>(limit)
        val localTags = ArrayList<String>(tokens.size)
        val remainingSlots = if (sortToken.isNotEmpty()) (limit - 1).coerceAtLeast(0) else limit

        val priorityApi = ArrayList<String>()
        val deferredLocal = ArrayList<String>()
        val localOnly = ArrayList<String>()

        for (tok in tokens) {
            if (tok.startsWith("order:") || tok.startsWith("sort:")) {
                if (apiTags.size < remainingSlots) apiTags.add(tok) else deferredLocal.add(tok)
                continue
            }
            if ('|' in tok || tok.startsWith("~")) {
                localOnly.add(tok)
                continue
            }
            if (isEasilyLocalMetatag(tok) || tok.startsWith("-")) {
                deferredLocal.add(tok)
            } else {
                priorityApi.add(tok)
            }
        }

        val orderedPriority = if (selectivityScorer != null && priorityApi.size > remainingSlots) {
            priorityApi.sortedBy { selectivityScorer(it) }
        } else {
            priorityApi
        }

        for (tok in orderedPriority) {
            if (apiTags.size < remainingSlots) apiTags.add(tok) else localTags.add(tok)
        }
        for (tok in deferredLocal) {
            if (apiTags.size < remainingSlots && !tok.startsWith("order:") && !tok.startsWith("sort:")) {
                apiTags.add(tok)
            } else {
                localTags.add(tok)
            }
        }
        localTags.addAll(localOnly)
        if (sortToken.isNotEmpty()) apiTags.add(sortToken)

        return TagPlan(apiTags, localTags)
    }

    private fun isEasilyLocalMetatag(tok: String): Boolean {
        val check = tok.removePrefix("-")
        return check.startsWith("rating:") ||
            check.startsWith("filetype:") ||
            check.startsWith("score:") ||
            check.startsWith("favcount:")
    }

    fun derivePushdownRatingTag(allowed: Set<String>): String {
        val all = listOf("g", "s", "q", "e")
        val present = all.filter { it in allowed }
        val missing = all.filter { it !in allowed }
        return when {
            present.size == 1 -> "rating:${present[0]}"
            missing.size == 1 -> "-rating:${missing[0]}"
            else -> ""
        }
    }

    /**
     * Returns (apiTag, exactMatch). When exactMatch is true, the provider API fully enforces
     * [allowed] so no heavy multi-page local rating scan is required.
     */
    fun derivePushdownRatingTagForSource(src: BooruSource, allowed: Set<String>): Pair<String, Boolean> {
        return when (src.engine) {
            BooruEngine.DANBOORU -> {
                val universe = listOf("g", "s", "q", "e").filter { it in src.supportedRatings }.ifEmpty { listOf("g", "s", "q", "e") }
                val present = universe.filter { it in allowed }
                val missing = universe.filter { it !in allowed }
                when {
                    missing.isEmpty() -> "" to true
                    present.size == 1 -> "rating:${present[0]}" to true
                    missing.size == 1 -> "-rating:${missing[0]}" to true
                    else -> "" to false
                }
            }
            BooruEngine.MOEBOORU -> {
                val universe = listOf("g", "q", "e")
                fun toMoe(r: String) = if (r == "g") "s" else r
                val present = universe.filter { it in allowed }
                val missing = universe.filter { it !in allowed }
                when {
                    missing.isEmpty() -> "" to true
                    present.size == 1 -> "rating:${toMoe(present[0])}" to true
                    missing.size == 1 -> "-rating:${toMoe(missing[0])}" to true
                    else -> "" to false
                }
            }
            BooruEngine.GELBOORU -> "" to true
        }
    }

    fun matchAllLocalTags(post: RawPost, localTags: List<String>): Boolean {
        if (localTags.isEmpty()) return true
        val postTags = post.tagString.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val tagSet = postTags.toHashSet()
        val orGroup = ArrayList<String>()
        for (raw in localTags) {
            val clean = raw.trim().lowercase()
            if (clean.isEmpty()) continue
            if (clean.startsWith("~")) {
                val opt = clean.removePrefix("~")
                if (opt.isNotEmpty()) orGroup.add(opt)
                continue
            }
            if ('|' in clean) {
                val branches = clean.split('|').map { it.trim() }.filter { it.isNotEmpty() }
                if (branches.isNotEmpty() && branches.none { matchSingleLocalTag(post, postTags, tagSet, it) }) {
                    return false
                }
                continue
            }
            if (!matchSingleLocalTag(post, postTags, tagSet, clean)) return false
        }
        if (orGroup.isNotEmpty() && orGroup.none { matchSingleLocalTag(post, postTags, tagSet, it) }) {
            return false
        }
        return true
    }

    fun matchesAnyBlockedTag(post: RawPost, blockedTags: List<String>): Boolean {
        if (blockedTags.isEmpty()) return false
        val postTags = post.tagString.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val tagSet = postTags.toHashSet()
        return blockedTags.any { it.isNotEmpty() && matchSingleLocalTag(post, postTags, tagSet, it) }
    }

    private fun matchSingleLocalTag(
        post: RawPost,
        postTags: List<String>,
        tagSet: Set<String>,
        rawFilter: String
    ): Boolean {
        var filter = rawFilter.trim().lowercase()
        if (filter.isEmpty() || filter.startsWith("order:")) return true

        val negated = filter.startsWith("-")
        if (negated) {
            filter = filter.removePrefix("-")
            if (filter.isEmpty()) return true
        }

        val matched = when {
            filter.startsWith("rating:") -> {
                val target = normalizeRatingToken(filter.removePrefix("rating:"))
                target.isNotEmpty() && post.rating.lowercase() == target
            }
            filter.startsWith("filetype:") -> {
                var target = filter.removePrefix("filetype:")
                var ext = post.fileExt.lowercase()
                if (target == "jpeg") target = "jpg"
                if (ext == "jpeg") ext = "jpg"
                ext == target
            }
            filter.startsWith("score:") -> matchNumericExpr(post.score, filter.removePrefix("score:"))
            filter.startsWith("favcount:") -> matchNumericExpr(post.favCount, filter.removePrefix("favcount:"))
            '*' in filter -> postTags.any { wildcardMatch(filter, it) }
            else -> filter in tagSet
        }

        return if (negated) !matched else matched
    }

    private fun normalizeRatingToken(v: String): String = when (v.trim().lowercase()) {
        "g", "general", "safe" -> "g"
        "s", "sensitive" -> "s"
        "q", "questionable" -> "q"
        "e", "explicit" -> "e"
        else -> ""
    }

    private fun matchNumericExpr(actual: Int, rawExpr: String): Boolean {
        val expr = rawExpr.trim()
        return when {
            expr.startsWith(">=") -> expr.removePrefix(">=").toIntOrNull()?.let { actual >= it } ?: false
            expr.startsWith("<=") -> expr.removePrefix("<=").toIntOrNull()?.let { actual <= it } ?: false
            expr.startsWith(">") -> expr.removePrefix(">").toIntOrNull()?.let { actual > it } ?: false
            expr.startsWith("<") -> expr.removePrefix("<").toIntOrNull()?.let { actual < it } ?: false
            ".." in expr -> {
                val parts = expr.split("..", limit = 2)
                val loOk = parts[0].isEmpty() || (parts[0].toIntOrNull()?.let { actual >= it } ?: false)
                val hiOk = parts[1].isEmpty() || (parts[1].toIntOrNull()?.let { actual <= it } ?: false)
                loOk && hiOk
            }
            else -> expr.toIntOrNull()?.let { actual == it } ?: false
        }
    }

    fun wildcardMatch(pattern: String, text: String): Boolean {
        var pi = 0
        var ti = 0
        var starIdx = -1
        var matchIdx = 0
        while (ti < text.length) {
            if (pi < pattern.length && pattern[pi] == text[ti]) {
                pi++; ti++
            } else if (pi < pattern.length && pattern[pi] == '*') {
                starIdx = pi
                matchIdx = ti
                pi++
            } else if (starIdx != -1) {
                pi = starIdx + 1
                matchIdx++
                ti = matchIdx
            } else {
                return false
            }
        }
        while (pi < pattern.length && pattern[pi] == '*') pi++
        return pi == pattern.length
    }

    fun classifyMediaKind(ext: String): String = when (ext.trim().lowercase()) {
        "gif" -> "gif"
        "mp4", "webm", "mov", "m4v" -> "video"
        "zip" -> "ugoira"
        else -> "static"
    }

    fun matchesMediaType(mediaKind: String, filter: String): Boolean = when (filter.trim().lowercase()) {
        "static" -> mediaKind == "static"
        "animated" -> mediaKind in setOf("gif", "video", "ugoira")
        else -> true
    }

    fun sanitizePathSegment(input: String, maxLen: Int = 80): String {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return ""
        val sb = StringBuilder(trimmed.length)
        var prevSpace = false
        for (ch in trimmed) {
            if (ch.code < 32) continue
            when (ch) {
                '<', '>', ':', '"', '/', '\\', '|', '?', '*' -> {
                    sb.append('_')
                    prevSpace = false
                }
                else -> {
                    if (ch.isWhitespace()) {
                        if (!prevSpace) {
                            sb.append(' ')
                            prevSpace = true
                        }
                    } else {
                        sb.append(ch)
                        prevSpace = false
                    }
                }
            }
        }
        var cleaned = sb.toString().trim().trim('.', ' ')
        if (cleaned.length > maxLen) {
            cleaned = cleaned.take(maxLen).trim('.', ' ', '_', '-')
        }
        if (cleaned.isEmpty()) return ""
        if (cleaned.uppercase() in reservedNames) cleaned = "_$cleaned"
        return cleaned
    }

    fun buildFileName(post: PostItem, namingMode: String, downloadUrl: String): String {
        var ext = post.fileExt.trim().lowercase().removePrefix(".")
        if (ext.isEmpty()) {
            val cleanUrl = downloadUrl.substringBefore('?').substringBefore('#')
            val dot = cleanUrl.lastIndexOf('.')
            if (dot in 0 until cleanUrl.length - 1) {
                ext = sanitizePathSegment(cleanUrl.substring(dot + 1), 8).lowercase()
            }
        }
        if (ext.isEmpty()) ext = "jpg"

        val idStr = post.id.toString()
        return when (namingMode) {
            "id" -> "$idStr.$ext"
            "id_tags" -> {
                val parts = ArrayList<String>(5)
                post.artists.firstOrNull()?.let { parts.add(it) }
                post.characters.take(2).forEach { parts.add(it) }
                for (t in post.generalTags) {
                    if (parts.size >= 5) break
                    parts.add(t)
                }
                val suffix = sanitizePathSegment(parts.joinToString("_"), 64)
                if (suffix.isEmpty()) "$idStr.$ext" else "${idStr}_$suffix.$ext"
            }
            else -> {
                val artist = post.artists.firstOrNull()?.let { sanitizePathSegment(it, 48) }.orEmpty()
                if (artist.isNotEmpty()) "${idStr}_$artist.$ext" else "$idStr.$ext"
            }
        }
    }
}

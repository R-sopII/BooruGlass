package com.danbooru.grabber.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.util.zip.GZIPInputStream

data class DictEntry(
    val tag: String,
    val category: Int,
    val postCount: Int,
    val zh: String,
    val syns: List<String>,
    val zhLower: String,
    val synsLower: List<String>
)

class TagDict {
    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var entries: List<DictEntry> = emptyList()

    @Volatile
    private var byTag: Map<String, DictEntry> = emptyMap()

    @Volatile
    private var loaded = false

    private val _loadedCount = MutableStateFlow(0)
    val loadedCount: StateFlow<Int> = _loadedCount.asStateFlow()

    private val loadLock = Any()

    fun warmup(context: Context, scope: CoroutineScope) {
        appContext = context.applicationContext ?: context
        scope.launch(Dispatchers.IO) {
            ensureLoaded(context)
        }
    }

    fun ensureLoaded() {
        if (loaded) return
        val ctx = appContext ?: return
        ensureLoaded(ctx)
    }

    fun ensureLoaded(context: Context) {
        appContext = context.applicationContext ?: context
        if (loaded) return
        synchronized(loadLock) {
            if (loaded) return
            try {
                // Note: Android AAPT2 automatically decompresses `assets/*.gz` and strips the `.gz` suffix,
                // so `assets/dict.tsv.gz` is packaged inside the APK as plain UTF-8 `assets/dict.tsv`.
                // Try both filenames and auto-detect GZIP magic bytes so all build pipelines work reliably.
                val stream = openDictAsset(context)
                if (stream != null) {
                    stream.use { loadFromStream(it) }
                } else {
                    entries = emptyList()
                    byTag = emptyMap()
                }
            } catch (_: Exception) {
                entries = emptyList()
                byTag = emptyMap()
            } finally {
                loaded = true
                _loadedCount.value = entries.size
            }
        }
    }

    private fun openDictAsset(context: Context): InputStream? {
        for (name in arrayOf("dict.tsv", "dict.tsv.gz")) {
            val stream = runCatching { context.assets.open(name) }.getOrNull()
            if (stream != null) return stream
        }
        return null
    }

    internal fun loadFromGzipStream(stream: InputStream) {
        loadFromStream(stream)
    }

    internal fun loadFromStream(stream: InputStream) {
        val buffered = BufferedInputStream(stream, 65536)
        buffered.mark(2)
        val b0 = buffered.read()
        val b1 = buffered.read()
        buffered.reset()
        val isGzip = (b0 == 0x1F && b1 == 0x8B)
        val sourceStream: InputStream = if (isGzip) GZIPInputStream(buffered, 65536) else buffered

        val list = ArrayList<DictEntry>(85000)
        sourceStream.use { input ->
            BufferedReader(InputStreamReader(input, Charsets.UTF_8), 65536).use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) continue
                    val parts = line.split('\t')
                    if (parts.size < 4) continue
                    val tag = parts[0]
                    val cat = parts[1].toIntOrNull() ?: 0
                    val cnt = parts[2].toIntOrNull() ?: 0
                    val zh = parts[3]
                    val syns = if (parts.size >= 5 && parts[4].isNotEmpty()) {
                        parts[4].split('|').filter { it.isNotEmpty() }
                    } else {
                        emptyList()
                    }
                    list.add(
                        DictEntry(
                            tag = tag,
                            category = cat,
                            postCount = cnt,
                            zh = zh,
                            syns = syns,
                            zhLower = zh.lowercase(),
                            synsLower = syns.map { it.lowercase() }
                        )
                    )
                }
            }
        }
        val map = HashMap<String, DictEntry>(list.size * 4 / 3 + 1)
        for (e in list) {
            map[e.tag] = e
        }
        entries = list
        byTag = map
        loaded = true
        _loadedCount.value = list.size
    }

    fun size(): Int = entries.size

    fun lookupCategory(tag: String): Int? = lookupStats(tag)?.first

    /**
     * Returns (category, postCount) from the offline dictionary for smart multi-tag selectivity ranking.
     */
    fun lookupStats(tag: String): Pair<Int, Int>? {
        val key = tag.trim().lowercase().removePrefix("-").removePrefix("~")
        if (key.isEmpty()) return null
        val hit = byTag[key] ?: return null
        return hit.category to hit.postCount
    }

    fun lookup(tag: String): String {
        val raw = tag.trim().lowercase()
        if (raw.isEmpty()) return ""
        val prefix = when {
            raw.startsWith("-") -> "排除:"
            raw.startsWith("~") -> "或:"
            else -> ""
        }
        val key = raw.removePrefix("-").removePrefix("~")
        val hit = byTag[key] ?: if (' ' in key) byTag[key.replace(' ', '_')] else null
        return if (hit != null) prefix + hit.zh else ""
    }

    fun search(query: String, limit: Int = 12): List<AutocompleteItem> {
        var raw = query.trim()
        if (raw.isEmpty()) return emptyList()
        val maxLimit = limit.coerceIn(1, 30)

        var prefix = ""
        if (raw.startsWith("-")) {
            prefix = "-"
            raw = raw.removePrefix("-").trim()
            if (raw.isEmpty()) return emptyList()
        } else if (raw.startsWith("~")) {
            prefix = "~"
            raw = raw.removePrefix("~").trim()
            if (raw.isEmpty()) return emptyList()
        }

        val q = raw.lowercase()
        val isCjk = containsCJK(q)
        val qUnder = q.replace(' ', '_')

        val tier0 = ArrayList<AutocompleteItem>(maxLimit)
        val tier1 = ArrayList<AutocompleteItem>(maxLimit)
        val tier2 = ArrayList<AutocompleteItem>(maxLimit)
        val tier3 = ArrayList<AutocompleteItem>(maxLimit)

        val list = entries
        for (e in list) {
            if (isCjk) {
                if (e.zhLower == q) {
                    if (tier0.size < maxLimit) tier0.add(toItem(e, prefix, ""))
                    continue
                }
                var exactSyn = ""
                var prefixSyn = ""
                var containsSyn = ""
                for (i in e.synsLower.indices) {
                    val sl = e.synsLower[i]
                    if (sl == q) {
                        exactSyn = e.syns[i]
                        break
                    }
                    if (prefixSyn.isEmpty() && sl.startsWith(q)) {
                        prefixSyn = e.syns[i]
                    } else if (containsSyn.isEmpty() && sl.contains(q)) {
                        containsSyn = e.syns[i]
                    }
                }
                if (exactSyn.isNotEmpty()) {
                    if (tier1.size < maxLimit) tier1.add(toItem(e, prefix, exactSyn))
                    continue
                }
                if (e.zhLower.startsWith(q)) {
                    if (tier2.size < maxLimit) tier2.add(toItem(e, prefix, ""))
                    continue
                }
                if (prefixSyn.isNotEmpty()) {
                    if (tier2.size < maxLimit) tier2.add(toItem(e, prefix, prefixSyn))
                    continue
                }
                if (tier3.size < maxLimit) {
                    if (e.zhLower.contains(q)) {
                        tier3.add(toItem(e, prefix, ""))
                    } else if (containsSyn.isNotEmpty()) {
                        tier3.add(toItem(e, prefix, containsSyn))
                    }
                }
            } else {
                when {
                    e.tag == qUnder -> if (tier0.size < maxLimit) tier0.add(toItem(e, prefix, ""))
                    e.tag.startsWith(qUnder) -> if (tier1.size < maxLimit) tier1.add(toItem(e, prefix, ""))
                    tier2.size < maxLimit && e.tag.contains(qUnder) -> tier2.add(toItem(e, prefix, ""))
                }
            }
        }

        val out = ArrayList<AutocompleteItem>(maxLimit)
        for (tier in listOf(tier0, tier1, tier2, tier3)) {
            for (item in tier) {
                out.add(item)
                if (out.size >= maxLimit) return out
            }
        }
        return out
    }

    private fun toItem(e: DictEntry, prefix: String, matchedSyn: String) = AutocompleteItem(
        value = prefix + e.tag,
        zh = e.zh,
        matchedAs = matchedSyn,
        category = e.category,
        postCount = e.postCount,
        source = "local"
    )

    companion object {
        fun containsCJK(s: String): Boolean {
            for (ch in s) {
                val block = Character.UnicodeBlock.of(ch)
                if (block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS ||
                    block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A ||
                    block == Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS ||
                    block == Character.UnicodeBlock.HIRAGANA ||
                    block == Character.UnicodeBlock.KATAKANA ||
                    block == Character.UnicodeBlock.HANGUL_SYLLABLES
                ) {
                    return true
                }
            }
            return false
        }
    }
}

package com.danbooru.grabber.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class QuickSearchItem(
    val name: String = "",
    val query: String = ""
)

@Serializable
data class AppConfig(
    val proxyMode: String = "auto",           // "auto", "manual", "direct"
    val proxyUrl: String = "",                // e.g. "http://127.0.0.1:7890" or "socks5://127.0.0.1:1080"
    val sourceId: String = "danbooru",        // active multi-source booru adapter id
    val baseUrl: String = "https://danbooru.donmai.us",
    val username: String = "",
    val apiKey: String = "",
    val maxApiTags: Int = 2,
    val perPage: Int = 40,
    val defaultRatings: List<String> = listOf("g", "s"),
    val defaultMediaType: String = "all",     // "all", "static", "animated"
    val blockedTags: List<String> = emptyList(),
    val quickSearches: List<QuickSearchItem> = emptyList(),
    val showTagTranslation: Boolean = true,
    val subfolderByTag: Boolean = true,
    val skipExisting: Boolean = true,
    val namingMode: String = "id_artist",     // "id_artist", "id", "id_tags"
    val downloadQuality: String = "original", // "original", "sample"
    val concurrency: Int = 3,
    val gridColumns: Int = 2,                 // 2, 3, 4
    val fitCover: Boolean = true,
    val themeMode: String = "dark",           // "dark" or "light"
    val customTreeUri: String = "",           // SAF DocumentTree URI; empty => System Pictures/DanbooruGrabber
    val customTreeLabel: String = ""
) {
    fun sanitized(): AppConfig {
        val cleanBase = baseUrl.trim().trimEnd('/').let {
            if (it.startsWith("https://") || it.startsWith("http://")) it else "https://danbooru.donmai.us"
        }
        val validRatings = defaultRatings
            .map { it.trim().lowercase() }
            .filter { it in setOf("g", "s", "q", "e") }
            .distinct()
            .ifEmpty { listOf("g", "s") }

        val seenQs = LinkedHashSet<String>()
        val cleanQs = buildList {
            for (item in quickSearches) {
                val q = item.query.trim().replace(Regex("\\s+"), " ")
                if (q.isEmpty()) continue
                if (seenQs.add(q.lowercase())) {
                    add(QuickSearchItem(name = item.name.trim(), query = q))
                }
            }
        }

        return copy(
            proxyMode = if (proxyMode in setOf("auto", "manual", "direct")) proxyMode else "auto",
            proxyUrl = proxyUrl.trim(),
            sourceId = BooruSources.normalizeId(sourceId),
            baseUrl = cleanBase,
            username = username.trim(),
            apiKey = apiKey.trim(),
            maxApiTags = maxApiTags.coerceIn(1, 20),
            perPage = perPage.coerceIn(10, 100),
            defaultRatings = validRatings,
            defaultMediaType = if (defaultMediaType in setOf("all", "static", "animated")) defaultMediaType else "all",
            blockedTags = TagFilter.normalizeBlockedTags(blockedTags),
            quickSearches = cleanQs,
            namingMode = if (namingMode in setOf("id", "id_artist", "id_tags")) namingMode else "id_artist",
            downloadQuality = if (downloadQuality in setOf("original", "sample")) downloadQuality else "original",
            concurrency = concurrency.coerceIn(1, 6),
            gridColumns = gridColumns.coerceIn(2, 4),
            themeMode = if (themeMode.lowercase() == "light") "light" else "dark",
            customTreeUri = customTreeUri.trim(),
            customTreeLabel = customTreeLabel.trim()
        )
    }
}

class ConfigStore(context: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }
    private val file = File(context.filesDir, "config.json")
    private val lock = Any()

    @Volatile
    private var current: AppConfig = loadInitial()

    private fun loadInitial(): AppConfig {
        return try {
            if (file.exists()) {
                json.decodeFromString<AppConfig>(file.readText()).sanitized()
            } else {
                AppConfig().sanitized()
            }
        } catch (_: Exception) {
            AppConfig().sanitized()
        }
    }

    fun get(): AppConfig = current

    fun update(next: AppConfig): AppConfig {
        val clean = next.sanitized()
        synchronized(lock) {
            val tmp = File(file.parentFile, "config.json.tmp")
            tmp.writeText(json.encodeToString(clean))
            if (!tmp.renameTo(file)) {
                file.writeText(json.encodeToString(clean))
                tmp.delete()
            }
            current = clean
        }
        return clean
    }
}

package com.danbooru.grabber.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class MediaVariant(
    val type: String = "",
    val url: String = "",
    val width: Int = 0,
    val height: Int = 0,
    @SerialName("file_ext") val fileExt: String = ""
)

@Serializable
data class MediaAsset(
    val id: Long = 0,
    @SerialName("image_width") val imageWidth: Int = 0,
    @SerialName("image_height") val imageHeight: Int = 0,
    @SerialName("file_ext") val fileExt: String = "",
    @SerialName("file_size") val fileSize: Long = 0,
    val variants: List<MediaVariant> = emptyList()
)

@Serializable
data class RawPost(
    val id: Long = 0,
    @SerialName("created_at") val createdAt: String = "",
    val score: Int = 0,
    @SerialName("fav_count") val favCount: Int = 0,
    val rating: String = "g",
    @SerialName("image_width") val imageWidth: Int = 0,
    @SerialName("image_height") val imageHeight: Int = 0,
    @SerialName("file_size") val fileSize: Long = 0,
    @SerialName("file_ext") val fileExt: String = "",
    val source: String = "",
    @SerialName("tag_string") val tagString: String = "",
    @SerialName("tag_string_general") val tagStringGeneral: String = "",
    @SerialName("tag_string_artist") val tagStringArtist: String = "",
    @SerialName("tag_string_character") val tagStringCharacter: String = "",
    @SerialName("tag_string_copyright") val tagStringCopyright: String = "",
    @SerialName("tag_string_meta") val tagStringMeta: String = "",
    @SerialName("file_url") val fileUrl: String = "",
    @SerialName("large_file_url") val largeFileUrl: String = "",
    @SerialName("preview_file_url") val previewFileUrl: String = "",
    @SerialName("is_deleted") val isDeleted: Boolean = false,
    @SerialName("is_banned") val isBanned: Boolean = false,
    @SerialName("media_asset") val mediaAsset: MediaAsset? = null
)

data class PostItem(
    val id: Long,
    val sourceId: String = "danbooru",
    val sourceName: String = "Danbooru",
    val rating: String,
    val score: Int,
    val favCount: Int,
    val width: Int,
    val height: Int,
    val fileSize: Long,
    val fileExt: String,
    val mediaKind: String, // "static", "gif", "video", "ugoira"
    val thumbUrl: String,
    val sampleUrl: String,
    val originalUrl: String,
    val postUrl: String,
    val source: String,
    val artists: List<String>,
    val characters: List<String>,
    val copyrights: List<String>,
    val generalTags: List<String>,
    val metaTags: List<String>,
    val createdAt: String
)

data class PageCursor(
    val apiPage: Int = 1,
    val offset: Int = 0
)

data class SearchRequest(
    val sourceId: String = "",
    val tags: String = "",
    val sort: String = "newest",
    val ratings: Set<String> = setOf("g", "s"),
    val mediaType: String = "all",
    val blockedTags: List<String> = emptyList(),
    val apiPage: Int = 1,
    val offset: Int = 0,
    val targetCount: Int = 40
)

data class SearchResponse(
    val posts: List<PostItem>,
    val apiTags: List<String>,
    val localTags: List<String>,
    val blockedTags: List<String>,
    val nextApiPage: Int,
    val nextOffset: Int,
    val hasMore: Boolean,
    val scannedCount: Int,
    val filteredRatingCount: Int,
    val filteredMediaCount: Int,
    val filteredTagCount: Int,
    val filteredBlockedCount: Int,
    val unavailableCount: Int,
    val note: String = ""
)

@Serializable
data class RawAutocompleteItem(
    val type: String = "",
    val label: String = "",
    val value: String = "",
    val category: Int = 0,
    @SerialName("post_count") val postCount: Int = 0,
    val antecedent: String? = null
)

data class AutocompleteItem(
    val value: String,
    val zh: String = "",
    val matchedAs: String = "",
    val category: Int = 0,
    val postCount: Int = 0,
    val antecedent: String = "",
    val source: String = "danbooru" // "danbooru" or "local"
)

data class ConnectionTestResult(
    val ok: Boolean,
    val latencyMs: Long = 0,
    val message: String
)

@Serializable
data class DanbooruErrorBody(
    val success: Boolean = false,
    val error: String = "",
    val message: String = ""
)

@Serializable
data class DanbooruProfile(
    val name: String = "",
    @SerialName("level_string") val levelString: String = ""
)

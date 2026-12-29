package com.danbooru.grabber.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class BooruProviderTest {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun sampleDict(): TagDict {
        val tsv = "hatsune_miku\t4\t650000\t初音未来\t初音\nwlop\t1\t90000\tWLOP\t\n"
        return TagDict().apply {
            loadFromStream(ByteArrayInputStream(tsv.toByteArray(Charsets.UTF_8)))
        }
    }

    @Test
    fun parsesMoebooruPostsAndNormalizesUrlsAndRating() {
        val raw = """
            [
              {
                "id": 389120,
                "tags": "hatsune_miku wlop blue_hair",
                "created_at": 1700000000,
                "score": 88,
                "file_size": 2048000,
                "file_url": "//konachan.net/image/abc/wall.png",
                "sample_url": "/sample/abc/sample.jpg",
                "preview_url": "https://konachan.net/data/preview/abc.jpg",
                "width": 1920,
                "height": 1080,
                "rating": "s",
                "status": "active"
              },
              {
                "id": 999,
                "tags": "deleted",
                "file_url": "https://konachan.net/image/del.png",
                "rating": "s",
                "status": "deleted"
              }
            ]
        """.trimIndent()
        val posts = BooruSources.parseMoebooruPosts(raw, "https://konachan.net", sampleDict(), json)
        assertEquals(1, posts.size)
        val p = posts.first()
        assertEquals("g", p.rating)
        assertEquals("https://konachan.net/image/abc/wall.png", p.fileUrl)
        assertEquals("https://konachan.net/sample/abc/sample.jpg", p.largeFileUrl)
        assertEquals("png", p.fileExt)
        assertEquals("hatsune_miku", p.tagStringCharacter)
        assertEquals("wlop", p.tagStringArtist)
    }

    @Test
    fun parsesGelbooruPostsAndHandlesEmptyBody() {
        val dict = sampleDict()
        assertTrue(BooruSources.parseGelbooruPosts("   ", "https://safebooru.org", dict, json).isEmpty())

        val raw = """
            [
              {
                "id": 5123456,
                "directory": 4123,
                "image": "sample_art.png",
                "width": 1200,
                "height": 1600,
                "rating": "safe",
                "sample": true,
                "score": "42",
                "tags": "hatsune_miku &lt;3 solo",
                "change": 1700000100
              }
            ]
        """.trimIndent()
        val posts = BooruSources.parseGelbooruPosts(raw, "https://safebooru.org", dict, json)
        assertEquals(1, posts.size)
        val p = posts.first()
        assertEquals("g", p.rating)
        assertEquals(42, p.score)
        assertEquals("https://safebooru.org/images/4123/sample_art.png", p.fileUrl)
        assertEquals("https://safebooru.org/samples/4123/sample_sample_art.jpg", p.largeFileUrl)
        assertEquals("https://safebooru.org/thumbnails/4123/thumbnail_sample_art.jpg", p.previewFileUrl)
    }

    @Test
    fun resolvesPerHostReferers() {
        assertEquals(
            "https://danbooru.donmai.us/",
            BooruSources.refererForMediaUrl("https://cdn.donmai.us/original/a/b.png", "https://danbooru.donmai.us")
        )
        assertEquals(
            "https://yande.re/",
            BooruSources.refererForMediaUrl("https://files.yande.re/image/abc.png", "https://danbooru.donmai.us")
        )
        assertEquals(
            "https://www.sakugabooru.com/",
            BooruSources.refererForMediaUrl("https://www.sakugabooru.com/data/abc.mp4", "https://danbooru.donmai.us")
        )
    }

    @Test
    fun unlocksFullRatingsAndMapsMoebooruPushdown() {
        val cfg = AppConfig()
        assertEquals("danbooru", BooruSources.resolve("konachan", cfg).id)
        assertEquals("danbooru", BooruSources.resolve("safebooru_org", cfg).id)

        val yandere = BooruSources.resolve("yandere_safe", cfg)
        assertEquals("yandere", yandere.id)
        assertEquals(false, yandere.sfwOnly)
        assertEquals(setOf("g", "q", "e"), yandere.supportedRatings)

        assertEquals("rating:e" to true, TagFilter.derivePushdownRatingTagForSource(yandere, setOf("e")))
        assertEquals("rating:s" to true, TagFilter.derivePushdownRatingTagForSource(yandere, setOf("g")))
        assertEquals("-rating:e" to true, TagFilter.derivePushdownRatingTagForSource(yandere, setOf("g", "q")))
        assertEquals("" to true, TagFilter.derivePushdownRatingTagForSource(yandere, setOf("g", "q", "e")))

        val safeDan = BooruSources.resolve("safebooru_dan", cfg)
        assertEquals(setOf("g", "s"), safeDan.supportedRatings)
        assertEquals("rating:g" to true, TagFilter.derivePushdownRatingTagForSource(safeDan, setOf("g")))
        assertEquals("" to true, TagFilter.derivePushdownRatingTagForSource(safeDan, setOf("g", "s")))
    }
}

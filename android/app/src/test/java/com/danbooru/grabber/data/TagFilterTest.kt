package com.danbooru.grabber.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TagFilterTest {
    @Test
    fun buildTagPlanRespectsApiLimitAndSort() {
        val p1 = TagFilter.buildTagPlan("hatsune_miku solo long_hair -chibi", "newest", 2)
        assertEquals(listOf("hatsune_miku", "solo"), p1.apiTags)
        assertEquals(listOf("long_hair", "-chibi"), p1.localTags)

        val p2 = TagFilter.buildTagPlan("hatsune_miku solo", "score", 2)
        assertEquals(listOf("hatsune_miku", "order:score"), p2.apiTags)
        assertEquals(listOf("solo"), p2.localTags)

        // Multi-separator splitting (CJK comma, comma, pause mark)
        val p3 = TagFilter.buildTagPlan("hatsune_miku，long_hair, blue_eyes、-comic", "newest", 2)
        assertEquals(listOf("hatsune_miku", "long_hair"), p3.apiTags)
        assertEquals(listOf("blue_eyes", "-comic"), p3.localTags)

        // Smart selectivity prioritizes rare specific tags into limited API slots
        val p4 = TagFilter.buildSmartTagPlanWithSortToken(
            "1girl solo hatsune_miku aris_(blue_archive) -comic",
            "",
            2
        ) { tag ->
            when (tag) {
                "1girl" -> 5_000_000
                "solo" -> 4_000_000
                "hatsune_miku" -> 120_000
                "aris_(blue_archive)" -> 3_000
                else -> 500_000
            }
        }
        assertEquals(listOf("aris_(blue_archive)", "hatsune_miku"), p4.apiTags)
        assertEquals(listOf("solo", "1girl", "-comic"), p4.localTags)
    }

    @Test
    fun derivePushdownRatingTagWorks() {
        assertEquals("rating:e", TagFilter.derivePushdownRatingTag(setOf("e")))
        assertEquals("-rating:e", TagFilter.derivePushdownRatingTag(setOf("g", "s", "q")))
        assertEquals("", TagFilter.derivePushdownRatingTag(setOf("g", "s")))
        assertEquals("", TagFilter.derivePushdownRatingTag(setOf("g", "s", "q", "e")))
    }

    @Test
    fun localAndBlockedTagMatchingSupportsWildcardsAndMetatags() {
        val post = RawPost(
            id = 100,
            rating = "e",
            score = 120,
            favCount = 80,
            fileExt = "png",
            tagString = "hatsune_miku solo 1girl 1boy long_hair"
        )
        assertTrue(TagFilter.matchAllLocalTags(post, listOf("long_hair", "score:>100", "rating:e")))
        assertFalse(TagFilter.matchAllLocalTags(post, listOf("-1boy")))
        assertTrue(TagFilter.matchesAnyBlockedTag(post, listOf("*boy*")))
        assertFalse(TagFilter.matchesAnyBlockedTag(post, listOf("comic", "guro")))
        assertTrue(TagFilter.matchAllLocalTags(post, listOf("blue_eyes|long_hair", "solo")))
        assertFalse(TagFilter.matchAllLocalTags(post, listOf("blue_eyes|red_eyes")))
        assertTrue(TagFilter.matchAllLocalTags(post, listOf("~kagamine_rin", "~hatsune_miku", "long_hair")))
        assertFalse(TagFilter.matchAllLocalTags(post, listOf("~kagamine_rin", "~megurine_luka")))
    }

    @Test
    fun sanitizeAndFileNameWork() {
        assertEquals("hatsune_miku_ solo", TagFilter.sanitizePathSegment("hatsune_miku: solo"))
        val post = PostItem(
            id = 54321,
            rating = "g",
            score = 10,
            favCount = 5,
            width = 1000,
            height = 1000,
            fileSize = 1000,
            fileExt = "png",
            mediaKind = "static",
            thumbUrl = "",
            sampleUrl = "",
            originalUrl = "https://cdn.donmai.us/54321.png",
            postUrl = "",
            source = "",
            artists = listOf("wlop"),
            characters = listOf("hatsune_miku"),
            copyrights = emptyList(),
            generalTags = emptyList(),
            metaTags = emptyList(),
            createdAt = ""
        )
        assertEquals("54321_wlop.png", TagFilter.buildFileName(post, "id_artist", post.originalUrl))
        assertEquals("54321.png", TagFilter.buildFileName(post, "id", post.originalUrl))
    }
}

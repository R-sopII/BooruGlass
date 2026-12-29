package com.danbooru.grabber.data

import org.junit.Assert.assertEquals
import org.junit.Test

class AppConfigTest {
    @Test
    fun quickSearchesSanitizeAndDeduplicate() {
        val cfg = AppConfig(
            quickSearches = listOf(
                QuickSearchItem(name = "  初音  ", query = "  hatsune_miku   solo "),
                QuickSearchItem(name = "dup", query = "HATSUNE_MIKU solo"),
                QuickSearchItem(name = "empty", query = "   "),
                QuickSearchItem(name = "", query = "blue_archive")
            )
        ).sanitized()

        assertEquals(2, cfg.quickSearches.size)
        assertEquals(QuickSearchItem(name = "初音", query = "hatsune_miku solo"), cfg.quickSearches[0])
        assertEquals(QuickSearchItem(name = "", query = "blue_archive"), cfg.quickSearches[1])
    }
}

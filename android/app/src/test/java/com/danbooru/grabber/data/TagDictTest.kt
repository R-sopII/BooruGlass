package com.danbooru.grabber.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream

class TagDictTest {
    private val sampleTsv = """
        1girl	0	8489348	一个女孩	单女|一名女孩
        blue_hair	0	1200000	蓝发	蓝色头发|青发
        hatsune_miku	4	650000	初音未来	初音|MIKU|葱娘
        rimuru_tempest	4	18000	利姆鲁·特恩佩斯特	萌王|史莱姆
    """.trimIndent() + "\n"

    @Test
    fun loadsPlainUtf8TsvStream() {
        val dict = TagDict()
        dict.loadFromStream(ByteArrayInputStream(sampleTsv.toByteArray(Charsets.UTF_8)))

        assertEquals(4, dict.size())
        assertEquals(4, dict.loadedCount.value)
        assertEquals("蓝发", dict.lookup("blue_hair"))
        assertEquals("排除:蓝发", dict.lookup("-blue_hair"))
        assertEquals("利姆鲁·特恩佩斯特", dict.lookup("rimuru_tempest"))

        val cnHits = dict.search("初音", 5)
        assertTrue(cnHits.isNotEmpty())
        assertEquals("hatsune_miku", cnHits.first().value)
        assertEquals("初音未来", cnHits.first().zh)

        val enHits = dict.search("blue", 5)
        assertTrue(enHits.any { it.value == "blue_hair" && it.zh == "蓝发" })
    }

    @Test
    fun loadsGzippedTsvStream() {
        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { gz ->
            gz.write(sampleTsv.toByteArray(Charsets.UTF_8))
        }
        val dict = TagDict()
        dict.loadFromStream(ByteArrayInputStream(baos.toByteArray()))

        assertEquals(4, dict.size())
        assertEquals("初音未来", dict.lookup("hatsune_miku"))
        assertEquals("rimuru_tempest", dict.search("萌王", 3).first().value)
    }

    @Test
    fun loadsBundledAssetDictionary() {
        val assetFile = File("src/main/assets/dict.tsv.gz")
        assertTrue("Expected bundled asset at ${assetFile.absolutePath}", assetFile.exists())

        val dict = TagDict()
        assetFile.inputStream().use { dict.loadFromStream(it) }

        assertTrue("Dictionary should contain > 50,000 entries, got ${dict.size()}", dict.size() > 50_000)
        assertTrue(dict.lookup("blue_hair").isNotEmpty())
        assertTrue(dict.lookup("long_hair").isNotEmpty())
        assertTrue(dict.lookup("solo").isNotEmpty())
        assertTrue(dict.search("初音", 5).any { it.value == "hatsune_miku" })
    }
}

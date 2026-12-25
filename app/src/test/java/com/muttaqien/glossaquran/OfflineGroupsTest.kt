package com.muttaqien.glossaquran

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class OfflineGroupsTest {
    private val assets = File("src/main/assets/mushaf")
    private val index = MushafIndex(assets.resolve("manifest.json").readText())
    private val bounds = JSONObject(assets.resolve("original_png_ayah_bounds.json").readText())
    private val verses = (1..604).associateWith { page ->
        val lines = bounds.getJSONArray(page.toString())
        (0 until lines.length()).map { i ->
            val row = lines.getJSONArray(i)
            VerseReference(row.getInt(1), row.getInt(2))
        }.distinct()
    }
    private val groups = offlineGroups(index, { ref -> verses.entries.first { ref in it.value }.key },
        verses::getValue)

    @Test fun everyAyahIsCoveredWithItsPageAndBothTranslations() {
        assertEquals(6, groups.size)
        assertEquals((1..30).toList(), groups.flatMap { it.firstJuz..it.lastJuz })
        assertEquals((1..604).toSet(), groups.flatMap { it.pages }.toSet())
        assertEquals((1..114).toSet(), groups.flatMap { it.surahs }.toSet())
        val refs = mutableSetOf<VerseReference>()
        for ((page, rows) in verses) for (ref in rows) {
            refs += ref
            val group = groups[(studyJuz(ref) - 1) / 5]
            assertTrue("$ref on $page", page in group.pages && ref.surah in group.surahs)
            assertTrue(page <= BundledPages || index.pack(page) in group.packs)
        }
        assertEquals(6236, refs.size)
        for (group in groups) {
            val packs = group.packs.toSet()
            val books = group.surahs.toSet()
            assertTrue(group.ready(packs, books))
            assertFalse(group.ready(packs - packs.first(), books))
            assertFalse(group.ready(packs, books - books.last()))
            assertEquals(listOf(group), groups.forRequest(group.number))
        }
    }

    @Test fun prioritizesTheReaderAndDoesNotRepeatSharedFiles() {
        assertTrue(groups.forRequest(NoRequest).isEmpty())
        val selected = groups.forRequest(AllGroups)
        assertEquals(index.pack(604), selected.nextPack(emptySet(), 604))
        val existing = mutableSetOf<PagePack>()
        while (true) {
            val next = selected.nextPack(existing, 201) ?: break
            assertTrue(existing.add(next))
        }
        assertEquals(index.packs.toSet(), existing)
        val single = groups.forRequest(1)
        assertTrue(single.nextPack(emptySet(), 604) in single.single().packs)
        assertNull(single.nextPack(single.single().packs.toSet(), 604))
    }

    @Test fun allRecitersHaveSevenBundledTracksAndSkipDownloads() = runBlocking {
        val names = File("../tools/fatihah.sha256").readLines().map { "fatihah/" + it.substringAfter("  ") }
        assertEquals(42, names.distinct().size)
        val first = Surah(1, "", "", 7, "")
        val second = Surah(2, "", "", 286, "")
        val root = Files.createTempDirectory("audio").toFile()
        try {
            val store = AudioStore(root, includeFatihah = true) { error("Unexpected network access") }
            for (reciter in Reciter.entries) {
                assertEquals(mapOf(1 to 7), store.counts(reciter, listOf(first, second)))
                for (url in reciter.urls(first).values) {
                    assertEquals("fatihah/" + url.removePrefix("https://everyayah.com/data/"), bundledFatihah(url))
                    assertTrue(bundledFatihah(url) in names)
                }
                assertTrue(reciter.urls(second).values.all { bundledFatihah(it) == null })
                store.transfer(reciter, listOf(first), false, { error("Unexpected download") }, { fail() })
            }
        } finally {
            root.deleteRecursively()
        }
    }
}

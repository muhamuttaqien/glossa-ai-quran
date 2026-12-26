package com.muttaqien.glossaquran

import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class PageJumpTest {
    private val assets = File("src/main/assets")
    private val surahs = JSONArray(assets.resolve("surahs.json").readText()).let { entries ->
        List(entries.length()) { index ->
            val item = entries.getJSONObject(index)
            Surah(item.getInt("number"), item.getString("englishName"), item.getString("name"),
                item.getInt("numberOfAyahs"), item.getString("revelationType"))
        }
    }

    @Test fun allPagesAndAyahsUseTheBundledMadinahLayout() {
        val bounds = JSONObject(assets.resolve("mushaf/original_png_ayah_bounds.json").readText())
        val pages = mutableMapOf<VerseReference, Int>()
        for (page in 1..604) {
            val rows = bounds.getJSONArray(page.toString())
            val verses = List(rows.length()) { index ->
                val row = rows.getJSONArray(index)
                VerseReference(row.getInt(1), row.getInt(2))
            }.distinct()
            verses.forEach { assertNull(pages.put(it, page)) }
            val destination = PageJump.byPage(page.toString(), surahs) { number ->
                assertEquals(page, number)
                verses.first()
            }
            assertEquals(verses.first(), destination.target)
            assertEquals(surahs[verses.first().surah - 1], destination.surah)
            assertEquals(verses.first().ayah.toString(), destination.ayah)
        }
        assertEquals(6236, pages.size)
        for (surah in surahs) for (ayah in 1..surah.ayahCount) {
            val ref = VerseReference(surah.number, ayah)
            val destination = PageJump.byAyah(surah, ayah.toString(), pages::get)
            assertEquals(ref, destination.target)
            assertEquals(pages.getValue(ref).toString(), destination.page)
        }
        assertEquals(42, pages[VerseReference(2, 255)])
        for (number in 112..114) assertEquals(604, pages[VerseReference(number, 1)])
    }

    @Test fun pageAndAyahEditsKeepDistinctTargetsOnTheSamePage() {
        val page = PageJump.byPage("٤٢", surahs) { if (it == 42) VerseReference(2, 253) else null }
        assertEquals("253", page.ayah)
        val ayah = PageJump.byAyah(requireNotNull(page.surah), "٢٥٥") {
            if (it == VerseReference(2, 255)) 42 else null
        }
        assertEquals("42", ayah.page)
        assertEquals(VerseReference(2, 255), ayah.target)
    }

    @Test fun invalidOrMissingDestinationsCannotNavigate() {
        for (input in listOf("", "0", "605", "-1", "99999999999")) {
            assertNull(PageJump.byPage(input, surahs) { error("Invalid page lookup") }.target)
        }
        for (input in listOf("", "0", "8", "-1", "99999999999")) {
            assertNull(PageJump.byAyah(surahs.first(), input) { error("Invalid ayah lookup") }.target)
        }
        assertNull(PageJump.byPage("12", surahs) { null }.target)
        assertNull(PageJump.byAyah(surahs.first(), "1") { null }.target)
    }

    @Test fun surahPickerAcceptsLatinAndArabicNamesAndNumbers() {
        val names = surahs.map(::SurahSearchName)
        for (name in listOf("Al-Baqarah", "البقرة", "2", "٢")) {
            assertEquals(2, names.single(SearchQuery(name)::matches).surah.number)
        }
    }
}

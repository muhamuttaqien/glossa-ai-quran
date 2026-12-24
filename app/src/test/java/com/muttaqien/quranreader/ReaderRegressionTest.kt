package com.muttaqien.quranreader

import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class ReaderRegressionTest {
    @Test fun sharedPageRespectsSelectedSurah() {
        val verses = listOf(112, 113, 114).flatMap { s -> (1..3).map { VerseReference(s, it) } }
        assertEquals(listOf(114, 112, 113), verses.rangeOptions(114).map { it.surah })
        assertEquals(VerseReference(113, 1), verses.rangeOptions(113).first())
        assertEquals(verses.first(), verses.rangeOptions(111).first())
    }

    @Test fun readingPlanAndJuzBoundariesAreSeparate() {
        assertEquals(30, juzStarts.distinct().size)
        assertEquals(VerseReference(5, 82), juzStarts[6])
        assertEquals(122, juzSections[6].first().pages.first)
        assertEquals((1..604).toList(), juzSections.flatten().flatMap { it.pages })
    }

    @Test fun arabicAndLatinSearch() {
        val surah = Surah(2, "Al-Baqara", "سُورَةُ ٱلْبَقَرَةِ", 286, "Medinan")
        for (query in listOf("2", "٢", "۲", "البقرة", "BaQara")) {
            assertTrue(query, surah.matchesSearch(query.searchKey()))
        }
        assertFalse(surah.matchesSearch("٢١".searchKey()))
    }

    @Test fun shortAndMixedResponses() {
        val en = "Patience brings peace."
        val id = "Kesabaran membawa ketenangan."
        assertTrue(LunaLanguage.English.acceptsProse(en))
        assertTrue(LunaLanguage.Indonesian.acceptsProse(id))
        for (language in listOf(LunaLanguage.English, LunaLanguage.Indonesian)) {
            assertFalse(language.acceptsProse("$en $id"))
            assertFalse(language.acceptsProse("$id $en"))
            assertFalse(language.acceptsProse("هذه الآية تتحدث عن الرحمة"))
        }
        assertTrue(LunaLanguage.Auto.acceptsProse("هذه الآية تتحدث عن الرحمة"))
    }

    @Test fun invalidCacheIsNotAvailableOffline() {
        val dir = Files.createTempDirectory("audio-test").toFile()
        try {
            val store = AudioStore(dir) { error("Network access") }
            val surah = Surah(1, "", "", 7, "")
            val reciter = Reciter.Afasy
            for (url in reciter.urls(surah).values) {
                val file = dir.resolve(url.substringAfter("/data/"))
                file.parentFile.mkdirs()
                file.writeBytes(byteArrayOf(1))
                assertNull(store.local(url))
                file.writeBytes("ID3".toByteArray() + ByteArray(1024))
                assertNull(store.local(url))
            }
            assertTrue(store.counts(reciter, listOf(surah)).isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }
}

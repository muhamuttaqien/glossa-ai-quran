package com.muttaqien.glossaquran

import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class TranslationCacheTest {
    @Test fun offlineSearchCombinesOneSavedEditionWithTheOtherLanguagesAvailableChapters() = runBlocking {
        val chapters = listOf(Surah(1, "", "", 2, ""))
        val en = TranslationBook("EN", listOf(SearchText("peace"), SearchText("light")))
        val id = TranslationBook("ID", listOf(SearchText("damai"), SearchText("cahaya")))
        for (englishReady in listOf(true, false)) {
            val partial = SearchIndex(chapters, english = en.copy(texts = listOf(en.texts[0], null), savedEdition = false),
                indonesian = id.copy(texts = listOf(id.texts[0], null), savedEdition = false))
            val index = requireNotNull(localSearchTranslations(chapters, { partial }) { edition ->
                when {
                    englishReady && edition == "en.sahih" -> en
                    !englishReady && edition == "id.indonesian" -> id
                    else -> null
                }
            })
            assertFalse(index.complete)
            fun match(text: String) = index.find(SearchQuery(text), TranslationLanguage.Both).single()
            assertEquals(TranslationLanguage.English, match("peace").language)
            assertEquals(TranslationLanguage.Indonesian, match("damai").language)
            assertEquals(VerseReference(1, 2), match(if (englishReady) "light" else "cahaya").reference)
        }
    }

    private fun edition(id: String, global: Int = 8) = JSONObject()
        .put("edition", JSONObject().put("name", "Credit " + id).put("identifier", id))
        .put("number", 2).put("ayahs", JSONArray().put(JSONObject()
            .put("numberInSurah", 1).put("number", global).put("text", "Text " + id)))

    private fun response(vararg editions: JSONObject) =
        JSONObject().put("code", 200).put("data", JSONArray(editions.toList()))

    private val pair = response(edition("en.sahih"), edition("id.indonesian"))
    private val expected = ChapterTranslations(listOf("Text id.indonesian"), listOf("Text en.sahih"),
        "Credit id.indonesian", "Credit en.sahih")

    @Test fun legacyAndBilingualResponsesBindOnlyToTheCorrectVerse() {
        assertEquals(expected, chapterTranslations(pair, 2, 8..8))
        val legacy = response(edition("quran-uthmani"), edition("id.indonesian"), edition("en.sahih"))
        assertEquals(expected, chapterTranslations(legacy, 2, 8..8))
        for (bad in listOf(response(edition("id.indonesian")), response(edition("en.sahih", 9),
            edition("id.indonesian")), response(edition("id.indonesian"), edition("en.sahih").put("number", 1)))) {
            assertThrows(Exception::class.java) { chapterTranslations(bad, 2, 8..8) }
        }
    }

    private class Stub(private val body: String, val stalled: Boolean = false) :
        HttpURLConnection(URL("https://example.invalid/")) {
        val started = CompletableDeferred<Unit>()
        val closed = CountDownLatch(1)
        override fun connect() = Unit
        override fun usingProxy() = false
        override fun getResponseCode() = 200
        override fun getInputStream(): java.io.InputStream {
            started.complete(Unit)
            if (stalled) closed.await(5, TimeUnit.SECONDS)
            return body.byteInputStream()
        }
        override fun disconnect() { closed.countDown() }
    }

    private fun withCache(test: suspend (java.io.File) -> Unit) = runBlocking {
        val directory = Files.createTempDirectory("translation-test").toFile()
        try { test(directory) } finally { directory.deleteRecursively() }
    }

    private suspend fun TranslationCache.chapter(timeout: Long = 2_000L) =
        fetch("surah/2/editions/id.indonesian,en.sahih", "chapter-bilingual-2.json", timeoutMillis = timeout) {
            chapterTranslations(it, 2, 8..8)
        }

    @Test fun recentChaptersReuseOneLoadWithoutBlockingOtherSurahs() = runBlocking {
        val recent = RecentChapters()
        val ready = CompletableDeferred<Chapter>()
        val chapter = Chapter(emptyList(), "ID", "EN")
        val first = async { recent.get(2) { ready.await() } }
        val second = async { recent.get(2) { error("Duplicate chapter request") } }
        withTimeout(2_000) {
            kotlinx.coroutines.yield()
            assertNull(recent.peek(2))
            assertSame(chapter, recent.get(3) { chapter })
            ready.complete(chapter)
            assertSame(first.await(), second.await())
            for (number in 4..9) recent.get(number) { chapter }
            assertSame(chapter, recent.get(2) { error("Unexpected reload") })
            recent.get(10) { chapter }
            assertNull(recent.peek(3))
            assertSame(chapter, recent.peek(2))
        }
    }

    @Test fun failedOrCancelledChapterLoadsCanRetry() = runBlocking {
        val recent = RecentChapters()
        val pending = CompletableDeferred<Chapter>()
        val started = CompletableDeferred<Unit>()
        val load = launch { recent.get(2) { started.complete(Unit); pending.await() } }
        started.await()
        load.cancelAndJoin()
        try { recent.get(2) { throw IOException() }; fail("Expected failure") } catch (_: IOException) {}
        assertNull(recent.peek(2))
        val chapter = Chapter(emptyList(), "ID", "EN")
        assertSame(chapter, recent.get(2) { chapter })
    }

    @Test fun concurrentOfflineSaveRescuesAFailedReadWithoutAnotherRequest() = runBlocking {
        val recent = RecentChapters()
        val offline = Chapter(emptyList(), "ID", "EN")
        var saved: Chapter? = null
        val recovered = recent.get(2, { saved }) {
            saved = offline
            throw IOException("Lost connection")
        }
        assertSame(offline, recovered)
        assertSame(offline, recent.peek(2))
        assertSame(offline, recent.get(3, { saved }) { error("Unexpected network access") })
    }

    @Test fun cancelledLoadNeverFallsBackToNewCache() = runBlocking {
        val recent = RecentChapters()
        var reads = 0
        try {
            recent.get(2, { reads++; null }) { throw kotlinx.coroutines.CancellationException() }
            fail("Expected cancellation")
        } catch (_: kotlinx.coroutines.CancellationException) {}
        assertEquals(1, reads)
        assertNull(recent.peek(2))
    }

    @Test fun searchShowsSavedChaptersWhileSyncOwnsTheLockAndReusesItsResult() = runBlocking {
        val lock = Mutex(locked = true)
        val chapters = listOf(Surah(1, "", "", 2, ""))
        val partial = SearchIndex(chapters, english = TranslationBook("EN", listOf(SearchText("peace"), null)))
        val full = SearchIndex(chapters,
            english = TranslationBook("EN", listOf(SearchText("peace"), SearchText("one"))),
            indonesian = TranslationBook("ID", listOf(SearchText("damai"), SearchText("satu"))))
        var saved: SearchIndex? = null
        val results = mutableListOf<SearchIndex>()
        withTimeout(2_000) {
            sharedTranslationSearch(lock, { saved }, { partial }) {
                error("Duplicate edition download")
            }.collect {
                results.add(it)
                if (it === partial) {
                    saved = full
                    lock.unlock()
                }
            }
        }
        assertEquals(listOf(partial, full), results)
        assertFalse(lock.isLocked)
    }

    @Test fun cachedHitsAppearBeforeDownloadsAndSurviveAPartialFailure() = runBlocking {
        val chapters = listOf(Surah(1, "", "", 2, ""))
        val saved = SearchIndex(chapters,
            english = TranslationBook("EN", listOf(SearchText("peace"), null), false),
            indonesian = TranslationBook("ID", listOf(SearchText("damai"), null), false))
        val release = CompletableDeferred<Unit>()
        val indexes = mutableListOf<SearchIndex>()
        withTimeout(3_000) {
            translationSearch(chapters, { saved }) { id ->
                release.await()
                if (id == "id.indonesian") throw IOException()
                TranslationBook("EN", listOf(SearchText("peace"), SearchText("peace")))
            }.collect { result ->
                indexes.add(result)
                release.complete(Unit)
            }
        }
        assertSame(saved, indexes.first())
        assertEquals(listOf(1, 2), indexes.map { it.find(SearchQuery("peace"), TranslationLanguage.Both).size })
        assertEquals(1, indexes.last().find(SearchQuery("damai"), TranslationLanguage.Both).size)
        assertFalse(indexes.last().complete)
        val offline = translationSearch(chapters, { null }) { throw IOException() }.toList()
        assertFalse(offline.single().complete)
    }

    @Test fun validCacheWorksAfterRestartWithoutCheckingTheNetwork() = withCache { dir ->
        val online = TranslationCache(dir, { true }) { Stub(pair.toString()) }
        assertEquals(expected, online.chapter())
        val offline = TranslationCache(dir, { error("Cache miss") }) { error("Unexpected request") }
        assertEquals(expected, offline.chapter())
    }

    @Test fun offlineMissReturnsImmediatelyAndBrokenCacheCanBeReplaced() = withCache { dir ->
        val offline = TranslationCache(dir, { false }) { error("Offline request") }
        val file = offline.file("chapter-bilingual-2.json")
        file.writeText("{")
        try { offline.chapter(); fail("Offline miss") } catch (_: IOException) {}
        val broken = TranslationCache(dir, { true }) { Stub(response(edition("en.sahih")).toString()) }
        assertTrue(runCatching { broken.chapter() }.isFailure)
        assertEquals("{", file.readText())
        assertEquals(expected, TranslationCache(dir, { true }) { Stub(pair.toString()) }.chapter())
        assertEquals(expected, offline.chapter())
    }

    @Test fun unwritableStorageStillAllowsReadingButNeverReportsADownload() = withCache { dir ->
        val unavailable = dir.resolve("blocked").apply { writeText("file instead of directory") }
        val cache = TranslationCache(unavailable, { true }) { Stub(pair.toString()) }
        assertEquals(expected, cache.chapter())
        val saved = cache.fetch("edition", "test.json", onUnsaved = { _, _ -> false }) { true }
        assertFalse(saved)
        try {
            cache.fetch("edition", "test.json", onUnsaved = { _, error -> throw error }) { true }
            fail("Download must report failure")
        } catch (_: IOException) {}
        assertFalse(cache.file("test.json").exists())
    }

    @Test fun stalledTransferTimesOutDisconnectsAndAllowsRetry() = withCache { dir ->
        val stuck = Stub(pair.toString(), stalled = true)
        val cache = TranslationCache(dir, { true }) { stuck }
        try { cache.chapter(timeout = 400); fail("Missing deadline") } catch (_: SocketTimeoutException) {}
        assertTrue(stuck.started.isCompleted)
        assertTrue(stuck.closed.await(2, TimeUnit.SECONDS))
        assertTrue(dir.list().isNullOrEmpty())
        assertEquals(expected, TranslationCache(dir, { true }) { Stub(pair.toString()) }.chapter())
    }

    @Test fun leavingTheReaderCancelsAnInFlightReadWithoutWritingIt() = withCache { dir ->
        val stuck = Stub(pair.toString(), stalled = true)
        val cache = TranslationCache(dir, { true }) { stuck }
        withTimeout(3_000) {
            val job = launch { cache.chapter(10_000) }
            stuck.started.await()
            job.cancelAndJoin()
        }
        assertTrue(stuck.closed.await(2, TimeUnit.SECONDS))
        assertTrue(dir.list().isNullOrEmpty())
    }
}

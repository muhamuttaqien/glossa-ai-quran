package com.muttaqien.glossaquran

import android.content.Intent
import android.view.KeyEvent
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ReaderRegressionTest {
    @Test fun startReadingOpensTheFirstAyahUntilAPositionIsSaved() {
        val first = Surah(1, "Al-Faatiha", "الفاتحة", 7, "Meccan")
        val second = Surah(2, "Al-Baqara", "البقرة", 286, "Medinan")
        val chapters = listOf(first, second)
        val start = ReadingTarget(first, 1, R.string.start_reading)
        assertEquals(start, readingTarget(chapters, VerseReference(0, 1)))
        assertEquals(start, readingTarget(chapters, VerseReference(115, 23)))
        assertEquals(ReadingTarget(first, 1, R.string.continue_reading), readingTarget(chapters, VerseReference(1, 1)))
        assertEquals(ReadingTarget(second, 255, R.string.continue_reading), readingTarget(chapters, VerseReference(2, 255)))
        assertEquals(ReadingTarget(second, 286, R.string.continue_reading), readingTarget(chapters, VerseReference(2, 287)))
    }

    @Test fun onlyAnIntentionalPullChangesTheAyahPanelHeight() {
        val drag = AyahHandleDrag(AyahAnchor.Compact, 400, 300, 72f)
        assertEquals(-0.1f, drag.move(-30f), 0.001f)
        assertEquals(AyahAnchor.Compact, drag.target())
        assertEquals(-0.3f, drag.move(-60f), 0.001f)
        assertEquals(AyahAnchor.Expanded, drag.target())
        assertEquals(-1f, drag.move(-900f), 0f)
        assertEquals(AyahAnchor.Expanded, drag.target())
        assertEquals(0f, drag.move(300f), 0f)
        assertEquals(AyahAnchor.Compact, drag.target())
        assertEquals(0.2f, drag.move(80f), 0.001f)
        assertEquals(AyahAnchor.Closed, drag.target())
    }

    @Test fun theExpandedHandleCanCollapseOrCloseInOneContinuousDrag() {
        val drag = AyahHandleDrag(AyahAnchor.Expanded, 700, 300, 72f)
        assertEquals(-1f, drag.move(-80f), 0f)
        drag.move(50f)
        assertEquals(AyahAnchor.Expanded, drag.target())
        drag.move(30f)
        assertEquals(AyahAnchor.Compact, drag.target())
        assertEquals(0.1f, drag.move(260f), 0.001f)
        assertEquals(AyahAnchor.Compact, drag.target())
        assertEquals(1f, drag.move(500f), 0f)
        assertEquals(AyahAnchor.Closed, drag.target())
    }

    @Test fun aShortWindowNeverOverflowsAndStillAllowsHandleDismissal() {
        val small = AyahHandleDrag(AyahAnchor.Compact, 216, 28, 72f)
        small.move(-16f)
        assertEquals(AyahAnchor.Expanded, small.target())
        for (anchor in listOf(AyahAnchor.Compact, AyahAnchor.Expanded)) {
            val full = AyahHandleDrag(anchor, 240, 0, 72f)
            assertEquals(0f, full.move(-70f), 0f)
            assertEquals(anchor, full.target())
            full.move(60f)
            assertEquals(AyahAnchor.Closed, full.target())
        }
    }

    @Test fun selectedStudyTabStaysValidIfMorphologyIsUnavailableAfterLoading() {
        val all = StudyTab.forAyah(true)
        val compact = StudyTab.forAyah(false)
        for (page in all.indices) {
            assertEquals(page, StudyTab.visibleIndex(page, all))
            val tab = compact[StudyTab.visibleIndex(page, compact)]
            assertEquals(if (page == 0) StudyTab.Translation else StudyTab.GlossaAI, tab)
        }
    }

    @Test fun reopeningTheTourOrArabicGuideRestoresAWholePageAfterAnInterruptedSwipe() {
        val scope = SaverScope { it is Int }
        for (count in listOf(5, starterLessons.size)) {
            val saver = settledPageSaver(count)
            for (page in 0 until count) {
                val partial = PagerState(page, if (page == 0) 0.4f else -0.4f) { count }
                val saved = with(saver) { checkNotNull(scope.save(partial)) }
                val restored = checkNotNull(saver.restore(saved))
                assertEquals(page, restored.settledPage)
                assertEquals(0f, restored.currentPageOffsetFraction, 0f)
            }
            assertEquals(count - 1, saver.restore(count)?.settledPage)
        }
    }

    @Test fun pageSurfacesFollowTheThemeAndKeepBothTextLevelsReadable() {
        fun contrast(a: Color, b: Color): Float {
            val high = maxOf(a.luminance(), b.luminance())
            val low = minOf(a.luminance(), b.luminance())
            return (high + 0.05f) / (low + 0.05f)
        }
        for (theme in ReadingTheme.entries) {
            val colors = readerPalette(theme)
            assertTrue(theme.name, contrast(colors.actionFill, colors.onPrimary) >= 4.5f)
            val surfaces = listOf(colors.background, colors.surface, colors.surfaceContainer,
                colors.surfaceVariant, colors.surfaceBright, colors.surfaceContainerLow,
                colors.surfaceContainerHigh, colors.surfaceContainerHighest)
            for (surface in surfaces) {
                assertEquals(theme.name, theme == ReadingTheme.Dark, surface.luminance() < 0.5f)
                assertTrue(theme.name, contrast(surface, colors.onSurface) >= 4.5f)
                assertTrue(theme.name, contrast(surface, colors.onSurfaceVariant) >= 4.5f)
            }
        }
        for (shade in bannerShade) {
            assertTrue(contrast(Color.White, shade.compositeOver(Color.White)) >= 4.5f)
        }
        val light = readerPalette(ReadingTheme.Light).background
        val sepia = readerPalette(ReadingTheme.Sepia).background
        assertTrue(sepia.red - sepia.blue > light.red - light.blue)
    }

    @Test fun translationStartsAtTheRequestedAyahOnMixedPages() {
        val cards = listOf(VerseReference(112, 1), VerseReference(113, 1), VerseReference(114, 1))
        assertEquals(1, cards.translationStart(VerseReference(113, 1), false))
        assertEquals(3, cards.translationStart(VerseReference(114, 1), true))
        assertEquals(0, cards.translationStart(VerseReference(113, 2), true))
    }

    @Test fun openingOnlyPlaysOnFreshLauncherStarts() {
        assertTrue(shouldShowOpening(false, Intent.ACTION_MAIN, Intent.FLAG_ACTIVITY_NEW_TASK))
        assertFalse(shouldShowOpening(true, Intent.ACTION_MAIN, 0))
        assertFalse(shouldShowOpening(false, Intent.ACTION_MAIN, Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY))
        assertFalse(shouldShowOpening(false, OPEN_DAILY, 0))
        assertFalse(shouldShowOpening(false, Intent.ACTION_VIEW, 0))
        assertEquals(6500L, OPENING_DURATION_MS)
    }

    @Test fun openingSettlesBeforeTheDashboardAppears() {
        assertEquals(OpeningFrame(0f, 0f, 0f, 1f, 1f), openingFrame(0))
        assertTrue(openingFrame(850).lift > .5f)
        for (ms in 0L..2400L step 16) {
            val frame = openingFrame(ms)
            if (frame.lift < 1f) assertEquals(0f, frame.title)
            assertTrue(frame.title >= frame.tagline)
        }
        assertTrue(openingFrame(1800).title > openingFrame(1800).tagline)
        assertEquals(OpeningFrame(1f, 1f, 1f, 1f, 1f), openingFrame(2400))
        assertEquals(openingFrame(2400), openingFrame(5300))
        assertTrue(openingFrame(5900).artwork < openingFrame(5900).backdrop)
        assertEquals(OpeningFrame(1f, 1f, 1f, 0f, 0f), openingFrame(OPENING_DURATION_MS))
        assertEquals(openingFrame(OPENING_DURATION_MS), openingFrame(6600))
    }

    @Test fun costExamplesShowSmallUsdAmountsAndRoundedRupiah() {
        assertEquals("USD\u00a00.00013  ·  IDR\u00a02.40", CostExample.Search.amounts(AppLanguage.English))
        assertEquals("USD\u00a00,00050  ·  IDR\u00a09,22", CostExample.Question.amounts(AppLanguage.Indonesian))
        assertEquals("USD\u00a00.00050  ·  IDR\u00a09.22", CostExample.Question.amounts(AppLanguage.Arabic))
    }

    @Test fun searchExampleFillsOnlyThePhraseAndLeavesCursorAtEnd() {
        for (example in listOf("patience during hardship", "sabar saat menghadapi kesulitan", "الصبر عند الشدائد")) {
            var field: TextFieldValue? = null
            val hint = searchExampleHint("“$example”.", example, TextLinkStyles()) { field = it }
            assertNull(field)
            val range = hint.getLinkAnnotations(0, hint.length).single()
            assertEquals(example, hint.text.substring(range.start, range.end))
            val link = range.item as LinkAnnotation.Clickable
            requireNotNull(link.linkInteractionListener).onClick(link)
            assertEquals(example, field?.text)
            assertEquals(TextRange(example.length), field?.selection)
        }
    }

    @Test fun questionPreferenceControlsBothPromptAndResponseShape() {
        assertFalse("follow_ups" in lunaSchema(false))
        assertFalse("follow_ups" in questionInstructions(false))
        assertTrue("follow_ups" in questionInstructions(true))
        assertTrue("follow_ups" in lunaSchema(true))
        for (enabled in listOf(true, false)) {
            assertTrue("\"answer\"" in lunaSchema(enabled))
            assertTrue("\"additionalProperties\": false" in lunaSchema(enabled))
        }
    }

    private class SearchAssets {
        val assets = java.io.File("src/main/assets")
        val chapters = Regex("numberOfAyahs\":\\s*(\\d+)").findAll(assets.resolve("surahs.json").readText())
            .mapIndexed { i, match -> Surah(i + 1, "", "", match.groupValues[1].toInt(), "") }.toList()
        val text = java.util.zip.GZIPInputStream(assets.resolve("qpc_hafs_v22.dat").inputStream())
            .bufferedReader().use { it.readText() }
        val verses = Regex("\"([^\"]+)\"").findAll(text).map { it.groupValues[1] }.toList()
        init { assertEquals(6236, verses.size) }
        val concepts = ConceptIndex.read(assets.resolve("concepts.dat").inputStream(), chapters, verses)
        fun finder(online: () -> Boolean = { true }) = AyahFinder(chapters, { verses.map(::SearchText) }, { concepts }, online)
    }

    @Test fun aiSearchDispatchesBeforeLoadingTheCorpusAndStillVerifiesTheResult() = runBlocking {
        var sent = false
        val finder = AyahFinder(listOf(Surah(1, "", "", 1, "")), {
            assertTrue(sent)
            listOf(SearchText("بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ"))
        }, { error("Unexpected concept scan") }, { true })
        val result = finder.find("opening words", { error("Unexpected translation scan") }) {
            sent = true
            LegacyMatches(listOf(AyahCandidate("1:1", "بسم الله الرحمن")))
        }
        assertEquals(VerseReference(1, 1), result.hits.single().reference)
    }

    @Test fun aiSearchUsesLocalParallelVersesAndReferencesWithoutApi() = runBlocking {
        val finder = SearchAssets().finder { false }
        suspend fun local(text: String) = finder.find(text, { null }) { error("Unexpected API request") }
        val death = listOf(VerseReference(3, 185), VerseReference(21, 35), VerseReference(29, 57))
        for (phrase in listOf("setiap yang bernyawa pasti mati", "every soul shall taste death", "كل نفس ذائقة الموت")) {
            val results = local(phrase)
            assertEquals(phrase, death, results.hits.map { it.reference })
        }
        assertEquals(VerseReference(2, 255), local("٢:٢٥٥").hits.single().reference)
        assertEquals(VerseReference(114, 6), local("114:6").hits.single().reference)
        assertTrue(local("2:287").hits.isEmpty())
        assertEquals(344, local("manusia").hits.size)
        val edition = TranslationBook("sample", listOf(SearchText("a cached translation")))
        val book = SearchIndex(listOf(Surah(1, "", "", 1, "")), english = edition)
        assertEquals(VerseReference(1, 1), finder.find("cached translation", { book }, null).hits.single().reference)
        assertEquals(VerseReference(1, 1), finder.find("cached", { book }, null).hits.single().reference)
    }

    @Test fun offlineAiSearchListsSavedChaptersWithoutAssumingTheOnlyLocalMatchIsUnique() = runBlocking {
        val finder = SearchAssets().finder { false }
        val chapters = listOf(Surah(1, "", "", 2, ""))
        val book = SearchIndex(chapters,
            english = TranslationBook("EN", listOf(null, SearchText("a cached translation")), false),
            indonesian = TranslationBook("ID", listOf(null, SearchText("terjemahan tersimpan")), false))
        for (text in listOf("cached translation", "terjemahan tersimpan")) {
            val result = finder.find(text, { book }) { error("Unexpected API request") }
            assertEquals(VerseReference(1, 2), result.hits.single().reference)
            assertEquals(R.string.ai_search_offline, result.localReason?.id)
        }
    }

    @Test fun semanticResultsUseLocalSpansAndOnlyMaterializeTenAtATime() = runBlocking {
        val data = SearchAssets()
        val finder = data.finder()
        val plan = SearchPlan("importance of seeking knowledge",
            listOf("increase knowledge", "given knowledge degrees", "know equal", "seek knowledge"),
            listOf("teach", "wisdom", "understanding"), listOf("reflect"))
        var calls = 0
        val result = finder.find("knowledge urgency", { error("Unexpected translation scan") }) {
            assertEquals("knowledge urgency", it)
            calls++
            plan
        }
        val ranked = result.hits as RankedVerses
        assertTrue(result.showSemanticOrder)
        assertTrue(ranked.size > 20)
        assertEquals(0, ranked.loadedCount)
        val first = ranked.take(10).map { it.reference }
        assertEquals(10, ranked.loadedCount)
        assertFalse(first.contains(VerseReference(21, 109)))
        assertTrue(first.toString(), first.containsAll(listOf(VerseReference(20, 114),
            VerseReference(58, 11), VerseReference(39, 9))))
        val cached = finder.find(" KNOWLEDGE urgency ", { null }) { error("Second API call") }
        assertSame(ranked, cached.hits)
        assertNotNull(cached.hits[10])
        assertEquals(20, ranked.loadedCount)
        assertEquals(ranked[1], cached.hits[1])
        assertEquals(20, ranked.loadedCount)
        assertEquals(1, calls)
        assertEquals(ranked.size, ranked.map { it.reference }.distinct().size)
        assertEquals(ranked.size, ranked.loadedCount)
        assertTrue(ranked.all { it.text.substring(it.match).isNotBlank() && it.source.isEmpty() })
        assertThrows(IndexOutOfBoundsException::class.java) { ranked[ranked.size] }
        assertEquals(first, ranked.take(10).map { it.reference })
        assertFalse(finder.find("20:114", { null }, null).showSemanticOrder)
    }

    @Test fun semanticSearchFindsRelatedGlossWithoutLiteralMatchAndHandlesEmptyPlans() = runBlocking {
        val data = SearchAssets()
        val finder = data.finder()
        val plan = SearchPlan("teaching", listOf("teach"), emptyList(), emptyList())
        val ranked = finder.find("pengajaran", { null }) { plan }.hits
        val literal = data.concepts.find("teach").map { it.reference }.toSet()
        assertTrue(ranked.any { it.reference !in literal })
        assertTrue(ranked.first().reference in literal)
        val arabic = finder.find("كل نفس ذائقة الموت", { null }) {
            SearchPlan("death", listOf("death"), emptyList(), emptyList())
        }
        assertEquals(listOf(VerseReference(3, 185), VerseReference(21, 35), VerseReference(29, 57)),
            arabic.hits.take(3).map { it.reference })
        assertTrue(arabic.hits.take(3).all { it.text.substring(it.match).searchKey() == "كل نفس ذائقة الموت" })
        val missing = finder.find("unknownxyz", { null }) {
            SearchPlan("", emptyList(), emptyList(), emptyList())
        }
        assertTrue(missing.hits.isEmpty())
        assertFalse(missing.showSemanticOrder)
        val offline = data.finder { false }.find("knowledge", { null }) { error("Offline") }
        assertFalse(offline.showSemanticOrder)
        assertEquals(data.concepts.find("knowledge").size, offline.hits.size)
    }

    @Test fun broadSemanticQueryKeepsAllVerifiedRowsAndHonorsCancellation() = runBlocking {
        val data = SearchAssets()
        val plan = SearchPlan("human", listOf("human"), emptyList(), emptyList())
        val cancelled = kotlinx.coroutines.Job().apply { cancel() }
        assertThrows(CancellationException::class.java) { data.concepts.semantic.search(plan, cancelled) }
        val hits = data.finder().find("humankind", { null }) { plan }.hits
        val expected = data.concepts.find("human")
        assertEquals(344, expected.size)
        assertEquals(expected.map { it.reference }, hits.take(expected.size).map { it.reference })
        assertTrue(hits.all { it.text.substring(it.match).isNotBlank() })
    }

    @Test fun submittedDescriptionsUseAiBeforeLocalMatchesExceptForReferencesAndCache() = runBlocking {
        var online = true
        val finder = SearchAssets().finder { online }
        var requests = 0
        suspend fun search(text: String) = finder.find(text, { error("Unexpected translation scan") }) {
            requests++
            LegacyMatches(listOf(AyahCandidate("2:153", "استعينوا بالصبر والصلاة")))
        }
        assertEquals(VerseReference(2, 255), search("٢:٢٥٥").hits.single().reference)
        assertEquals(VerseReference(2, 255), search("“\u200f٢\u00a0:\u202f٢٥٥”").hits.single().reference)
        assertEquals(VerseReference(2, 255), search("\u2066٢\u200F：٢٥٥\u2069").hits.single().reference)
        assertTrue(search("2:287").hits.isEmpty())
        assertEquals(0, requests)
        val first = search("patience during hardship")
        assertEquals(VerseReference(2, 153), first.hits.single().reference)
        assertTrue(first.hits.single().let { "وٰة" in it.text.substring(it.match) })
        assertNull(first.localReason)
        assertEquals(first, search("  Patience   during hardship "))
        assertEquals(first, search("«patience\u00a0during \u200Fhardship»"))
        assertEquals("Qur'an", cleanSearchInput("“Qur'an”"))
        online = false
        assertEquals(first, search("patience during hardship"))
        assertEquals(1, requests)
        online = true
        search("manusia")
        search("كل نفس ذائقة الموت")
        assertEquals(3, requests)
    }

    @Test fun offlineExamplesInAllLanguagesAndInterruptedSearchesDoNotShadowAi() = runBlocking {
        var online = false
        val finder = SearchAssets().finder { online }
        val example = "patience during hardship"
        for (text in listOf(example, "sabar saat menghadapi kesulitan", "الصبر عند الشدائد")) {
            val local = finder.find(text, { null }) { error("Unexpected request") }
            assertEquals(text, listOf(VerseReference(2, 177)), local.hits.map { it.reference })
            assertEquals(R.string.related_verse_matches, local.label)
            assertEquals(R.string.ai_search_offline, local.localReason?.id)
        }
        val miss = assertThrows(LunaFailure::class.java) {
            runBlocking { finder.find("patience without hardship", { null }) { error("Unexpected request") } }
        }
        assertEquals(R.string.ai_search_offline, miss.notice.id)
        online = true
        var calls = 0
        val fallback = finder.find(example, { null }) {
            calls++
            throw LunaFailure(UiMessage(R.string.ai_search_limit))
        }
        assertEquals(R.string.ai_search_limit, fallback.localReason?.id)
        assertEquals(VerseReference(2, 177), fallback.hits.single().reference)
        assertEquals(1, calls)
        val interrupted = finder.find(example, { null }) { calls++; throw IOException() }
        assertEquals(R.string.api_interrupted, interrupted.localReason?.id)
        val fresh = finder.find(example, { null }) { calls++; LegacyMatches(emptyList()) }
        assertEquals(VerseReference(2, 177), fresh.hits.single().reference)
        assertEquals(R.string.related_verse_matches, fresh.label)
        assertNull(fresh.localReason)
        assertEquals(3, calls)
    }

    @Test fun rememberedPhrasesRecoverFromEmptyAndUnverifiedSuggestionsWithoutAnotherRequest() = runBlocking {
        val data = SearchAssets()
        val phrase = "dunia tempat senda gurau belaka"
        val expected = setOf(VerseReference(6, 32), VerseReference(29, 64), VerseReference(47, 36), VerseReference(57, 20))
        fun check(matches: AyahMatches) {
            assertEquals(R.string.related_verse_matches, matches.label)
            assertEquals(expected, matches.hits.map { it.reference }.toSet())
            for (hit in matches.hits) {
                val excerpt = hit.text.substring(hit.match).searchKey()
                assertTrue(excerpt, "الدنيا" in excerpt && "لهو" in excerpt)
            }
        }
        val finder = data.finder()
        var requests = 0
        check(finder.find(phrase, { null }) { requests++; LegacyMatches(emptyList()) })
        check(finder.find(" DUNIA   tempat senda gurau belaka ", { null }) { error("Cache miss") })
        check(data.finder().find(phrase, { null }) {
            requests++
            LegacyMatches(listOf(AyahCandidate("1:1", "لعب ولهو"), AyahCandidate("6:32", "كلام مختلف")))
        })
        assertEquals(2, requests)
        val offline = data.finder { false }
        for (text in listOf(phrase, "Kehidupan dunia ini hanyalah permainan dan senda gurau!",
                "worldly life is only play and amusement")) {
            check(offline.find(text, { null }) { error("Unexpected request") })
        }
        val verified = data.finder().find(phrase, { error("Unexpected translation scan") }) {
            LegacyMatches(listOf(AyahCandidate("6:32", "الحياة الدنيا إلا لعب ولهو")))
        }
        assertEquals(R.string.verse_matches, verified.label)
        assertEquals(VerseReference(6, 32), verified.hits.single().reference)
    }

    @Test fun malformedSearchCanUseLocalEvidenceButAnAccessFailureIsStillReported() = runBlocking {
        val finder = SearchAssets().finder()
        val query = "dunia tempat senda gurau belaka"
        for (response in listOf("bad json", """{"matches":[{},null]}""")) {
            val local = finder.find(query, { null }) { parseLegacyMatches(JSONObject(response)) }
            assertEquals(R.string.ai_search_failed, local.localReason?.id)
            assertTrue(local.hits.any { it.reference == VerseReference(29, 64) })
        }
        val denied = runCatching {
            finder.find(query, { null }) { throw LunaFailure(UiMessage(R.string.glossa_invited)) }
        }.exceptionOrNull() as LunaFailure
        assertEquals(R.string.glossa_invited, denied.notice.id)
        val mixed = finder.find(query, { error("Unexpected local search") }) {
            parseLegacyMatches(JSONObject("""{"matches":[null,{"ref":"6:32"},{"ref":"29:64","cue":"إلا لهو ولعب"}]}"""))
        }
        assertEquals(VerseReference(29, 64), mixed.hits.single().reference)
    }

    @Test fun quotaErrorsKeepTheirReasonAndCanUseLocalResultsWithoutRetrying() = runBlocking {
        val finder = SearchAssets().finder()
        var requests = 0
        for (reason in listOf(R.string.api_limit, R.string.glossa_quota, R.string.glossa_service_limit)) {
            val result = finder.find("“dunia tempat senda gurau belaka”", { null }) {
                requests++
                throw LunaFailure(UiMessage(reason))
            }
            assertEquals(reason, result.localReason?.id)
            assertEquals(R.string.related_verse_matches, result.label)
            assertEquals(4, result.hits.size)
            val miss = runCatching {
                finder.find("unrecognized phrase", { null }) { throw LunaFailure(UiMessage(reason)) }
            }.exceptionOrNull() as LunaFailure
            assertEquals(reason, miss.notice.id)
        }
        assertEquals(3, requests)
    }

    @Test fun cachedMissRechecksNewLocalTranslationsButDoesNotGuessOrResubmit() = runBlocking {
        val finder = SearchAssets().finder()
        val text = "previously unavailable wording"
        assertTrue(finder.find(text, { null }) { LegacyMatches(emptyList()) }.hits.isEmpty())
        val edition = TranslationBook("sample", listOf(SearchText(text)))
        val book = SearchIndex(listOf(Surah(1, "", "", 1, "")), english = edition)
        val local = finder.find(text, { book }) { error("Unexpected request") }
        assertEquals(R.string.local_verse_matches, local.label)
        assertEquals(VerseReference(1, 1), local.hits.single().reference)
        assertEquals(TranslationLanguage.English, local.hits.single().language)
    }

    @Test fun searchErrorsUseSearchCopyAndPreserveApiFailures() {
        checkAyahSearchStatus("completed", null)
        fun notice(status: String, reason: String?) = ayahSearchNotice(assertThrows(LunaFailure::class.java) {
            checkAyahSearchStatus(status, reason)
        }).id
        assertEquals(R.string.ai_search_limit, notice("incomplete", "max_output_tokens"))
        assertEquals(R.string.ai_search_incomplete, notice("incomplete", null))
        assertEquals(R.string.ai_search_failed, notice("failed", null))
        assertEquals(R.string.ai_search_failed, ayahSearchNotice(IllegalArgumentException()).id)
        assertEquals(R.string.api_key_rejected, ayahSearchNotice(LunaFailure(UiMessage(R.string.api_key_rejected))).id)
        assertEquals(R.string.api_reply_failure, lunaNotice(IllegalArgumentException()).id)
    }

    @Test fun aiSearchChecksEvidenceDeduplicatesAndCachesOnlyCompletedResults() = runBlocking {
        val data = SearchAssets()
        val finder = data.finder()
        val first = AyahCandidate("2:255", "وسع كرسيه السماوات والأرض")
        var calls = 0
        suspend fun lookup(query: String) = finder.find(query, { null }) { calls++; LegacyMatches(listOf(first)) }
        val result = lookup("Where is the verse of the throne?")
        assertEquals(VerseReference(2, 255), result.hits.single().reference)
        assertEquals(data.verses[261], result.hits.single().text)
        assertEquals(result, lookup(" WHERE   is the verse of the throne? "))
        assertEquals(1, calls)
        val shared = finder.find("wording repeated in different chapters", { null }) {
            LegacyMatches(listOf(AyahCandidate("3:185", "كل نفس ذائقة الموت")))
        }
        assertEquals(VerseReference(3, 185), shared.hits.single().reference)
        val bad = listOf(AyahCandidate("115:1", first.cue), first.copy(ref = "1:1"), first.copy(ref = "2:287"),
            AyahCandidate("1:1", "بسمabc الله"), AyahCandidate("1:1", "بسم الله١"))
        val other = "unverified query"
        assertThrows(LunaFailure::class.java) { runBlocking { finder.find(other, { null }) { LegacyMatches(bad) } } }
        val mixed = finder.find(other, { null }) { LegacyMatches(bad.take(3) + first + first) }
        assertEquals(1, mixed.hits.size)
        assertEquals(VerseReference(2, 255), mixed.hits.single().reference)
        assertThrows(LunaFailure::class.java) { runBlocking { finder.find("an uncached idea", { null }, null) } }
        for (unsafe in listOf("", "sk-" + "a".repeat(20), "a".repeat(MAX_AYAH_QUERY + 1))) {
            assertThrows(IllegalArgumentException::class.java) { runBlocking { lookup(unsafe) } }
        }
        assertEquals(1, calls)
    }

    @Test fun concurrentSearchesShareOneRequestAndCancellationAllowsRetry() = runBlocking {
        val finder = SearchAssets().finder()
        var requests = 0
        suspend fun lookup() = finder.find("a remembered verse with unfamiliar wording", { null }) {
            requests++
            yield()
            if (requests == 1) throw CancellationException()
            LegacyMatches(emptyList())
        }
        try {
            lookup()
            fail("Cancellation must propagate")
        } catch (_: CancellationException) {
            assertEquals(1, requests)
        }
        val first = async { lookup() }
        val second = async { lookup() }
        assertEquals(first.await(), second.await())
        assertEquals(2, requests)
    }

    @Test fun bundledConceptsAgreeAcrossLanguagesAndHighlightTheArabicWord() {
        val data = SearchAssets()
        val chapters = data.chapters
        val concepts = data.concepts
        val index = SearchIndex(chapters, concepts = concepts)
        assertTrue(index.complete)
        fun find(query: String) = index.find(SearchQuery(query), TranslationLanguage.Indonesian)
        for ((id, en) in listOf("manusia" to "human", "ilmu" to "knowledge", "kesabaran" to "patience",
            "bumi" to "earth", "langit" to "sky", "air" to "water", "surga" to "paradise",
            "bulan" to "moon", "cahaya" to "light", "salat" to "prayer", "Al-Qur’an" to "quran")) {
            val hits = find(id)
            assertTrue(id, hits.isNotEmpty())
            assertTrue(id, hits == index.find(SearchQuery(en), TranslationLanguage.English))
            val refs = hits.map { it.reference }
            assertEquals(refs.distinct().sortedWith(compareBy({ it.surah }, { it.ayah })), refs)
            assertTrue(hits.all { it.language == null && it.text.substring(it.match).isNotBlank() })
        }
        val humans = find(" HUMAN   beings ")
        assertEquals(344, humans.size)
        assertTrue(humans == find("mankind") && humans == find("manusia"))
        val hit = humans.single { it.reference == VerseReference(2, 21) }
        assertEquals("الناس", hit.text.substring(hit.match).searchKey())
        assertEquals(VerseReference(114, 6), humans.last().reference)
        assertFalse(humans.any { it.reference == VerseReference(4, 138) })
        assertFalse(find("paradise").any { it.reference == VerseReference(2, 265) })
        assertFalse(find("month") == find("moon"))
        assertTrue(find("hum").isEmpty())
        assertTrue(find("nonexistentconcept").isEmpty())
    }

    @Test fun bookmarkListUsesUniqueValidReferencesInMushafOrder() {
        val chapters = listOf(Surah(1, "", "", 7, ""), Surah(2, "", "", 286, ""), Surah(114, "", "", 6, ""))
        val keys = setOf("114:6", "2:255", "2:10", "2:2", "1:7", "02:2", "2:287", "1:0", "3:1", "1", "2:1:3")
        val rows = bookmarkEntries(keys, chapters)
        assertEquals(listOf("1:7", "2:2", "2:10", "2:255", "114:6"),
            rows.map { (surah, ayah) -> "${surah.number}:$ayah" })
        assertTrue(bookmarkEntries(emptySet(), chapters).isEmpty())
    }

    @Test fun dateOrderKeepsLegacyBookmarksInMushafOrderAndMovesOnlyNewEntries() {
        val chapters = listOf(Surah(1, "", "", 7, ""), Surah(2, "", "", 286, ""))
        val legacy = setOf("2:10", "2:2", "1:7")
        var keys = legacy
        var order = emptyList<String>()
        fun save(updated: Set<String>) {
            order = updatedBookmarkOrder(order, keys, updated)
            keys = updated
        }
        fun displayed(recent: List<String>) = bookmarkEntries(keys, chapters, recent)
            .map { (surah, verse) -> "${surah.number}:$verse" }
        save(legacy + "2:255")
        save(keys + "1:2")
        assertEquals(listOf("1:2", "2:255", "1:7", "2:2", "2:10"), displayed(order))
        assertEquals(listOf("1:2", "1:7", "2:2", "2:10", "2:255"), displayed(emptyList()))
        save(keys - "2:255")
        assertEquals(listOf("1:2"), order)
        save(keys + "2:255")
        assertEquals(listOf("2:255", "1:2"), order)
        assertEquals(displayed(order), displayed(order + listOf("1:2", "2:8", "bad")))
        val file = BookmarkBackup.encode(keys, order)
        val restored = BookmarkBackup.read(file.inputStream(), chapters)
        assertEquals(displayed(order), restored.toList())
        save(keys + restored)
        assertEquals(listOf("2:255", "1:2"), order)
        save(keys + setOf("1:3", "1:2", "2:1"))
        assertEquals(listOf("1:3", "2:1", "2:255", "1:2"), order)
    }

    @Test fun clearingBookmarksResetsDateOrderAndTheBackupCanStillBeRestored() {
        val chapters = listOf(Surah(1, "", "", 7, ""))
        val saved = linkedSetOf("1:1", "1:3", "1:2")
        val order = listOf("1:3", "1:2", "1:1")
        val backup = BookmarkBackup.encode(saved, order)
        val cleared = updatedBookmarkOrder(order, saved, emptySet())
        assertTrue(cleared.isEmpty())
        val restored = BookmarkBackup.read(backup.inputStream(), chapters)
        assertEquals(saved, restored)
        assertEquals(order, updatedBookmarkOrder(cleared, emptySet(), restored))
    }

    @Test fun bookmarkBackupsRoundTripAndMergeWithoutDuplicates() {
        val chapters = listOf(Surah(1, "", "", 7, ""), Surah(2, "", "", 286, ""))
        val original = setOf("2:255", "1:1", "1:7")
        val data = BookmarkBackup.encode(original)
        val restored = BookmarkBackup.read(data.inputStream(), chapters)
        assertEquals(listOf("1:1", "1:7", "2:255"), restored.toList())
        assertEquals(original + "2:1", setOf("1:1", "2:1") + restored)
        assertEquals(restored, BookmarkBackup.read(data.decodeToString().replace("\n", "\r\n").byteInputStream(), chapters))
    }

    @Test fun invalidBookmarkFilesAreRejectedBeforeMerge() {
        val chapters = listOf(Surah(1, "", "", 7, ""))
        val file = BookmarkBackup.encode(setOf("1:1", "1:7")).decodeToString()
        for (bad in listOf("", "1:2", file.replace("v1", "v2"), file.substringBefore("End"),
            file.replace("1:7", "1:8"), file.replace("1:1", "0:1"), file.replace("1:7", "2:1"),
            file.replace("1:7", "1:1"), file.replace("1:7", "1:0"), file.replace("End 2", "End 1"), "x".repeat(65537))) {
            assertThrows(IllegalArgumentException::class.java) { BookmarkBackup.read(bad.byteInputStream(), chapters) }
        }
    }

    @Test fun repeatHoldSelectsInfinityFromAnyCountAndTapReturnsToOne() {
        for (count in ListenOptions.counts) {
            val loop = ListenOptions(count, pass = count ?: 1, speed = 1.5f).repeatForever()
            assertEquals(ListenOptions(null, 1, 1.5f), loop)
            assertEquals(loop, loop.nextPass())
            assertEquals(loop, loop.repeatForever())
            assertEquals(ListenOptions(1, 1, 1.5f), loop.cycleRepeat())
        }
    }

    @Test fun listenControlsCycleWithoutChangingTheOtherSetting() {
        var options = ListenOptions(totalPlays = 3, pass = 2)
        for (speed in listOf(1.25f, 1.5f, 0.5f, 0.75f, 1f, 1.25f)) {
            options = options.cycleSpeed()
            assertEquals(ListenOptions(3, 2, speed), options)
        }
        for (count in listOf(5, 10, null, 1, 2, 3)) {
            options = options.cycleRepeat()
            assertEquals(ListenOptions(count, 1, 1.25f), options)
        }
    }

    @Test fun listenProgressStaysInBoundsWithMissingOrLateTimestamps() {
        assertEquals(0f, ListenOptions.progress(100, -1))
        assertEquals(0f, ListenOptions.progress(0, 0))
        assertEquals(0f, ListenOptions.progress(-1, 100))
        assertEquals(0.25f, ListenOptions.progress(3000, 12000))
        assertEquals(1f, ListenOptions.progress(12001, 12000))
    }

    @Test fun listenSkipsThreeSecondsOnlyWithinTheSelectedRecording() {
        assertEquals(2000, ListenOptions.seekTarget(5000, 12000, false))
        assertEquals(8000, ListenOptions.seekTarget(5000, 12000, true))
        assertEquals(0, ListenOptions.seekTarget(100, 250, false))
        assertEquals(249, ListenOptions.seekTarget(100, 250, true))
        assertNull(ListenOptions.seekTarget(0, -1, true))
        assertNull(ListenOptions.seekTarget(0, 0, false))
        assertNull(ListenOptions.seekTarget(-1, 100, true))
    }

    @Test fun listenRepeatIncludesCurrentPassAndRetainsSpeed() {
        assertEquals(1f, ListenOptions().speed)
        assertNull(ListenOptions().nextPass())
        assertEquals(listOf(1, 2, 3, 5, 10, null), ListenOptions.counts)
        assertEquals(listOf(1f, 1.25f, 1.5f, 0.5f, 0.75f), ListenOptions.speeds)
        for (count in ListenOptions.counts) {
            val passes = generateSequence(ListenOptions(totalPlays = count, speed = 0.75f)) {
                it.nextPass()
            }.take(20).toList()
            assertEquals(count ?: 20, passes.size)
            assertTrue(passes.all { it.speed == 0.75f })
        }
    }

    @Test fun sharedPageRespectsSelectedSurah() {
        val verses = listOf(112, 113, 114).flatMap { s -> (1..3).map { VerseReference(s, it) } }
        assertEquals(listOf(114, 112, 113), verses.rangeOptions(114).map { it.surah })
        assertEquals(VerseReference(113, 1), verses.rangeOptions(113).first())
        assertEquals(verses.first(), verses.rangeOptions(111).first())
        val active = PlaybackRange(3, 4, null)
        assertEquals(VerseReference(111, 4), verses.rangeOptions(111, active).first())
        assertEquals(listOf(VerseReference(114, 4), VerseReference(112, 1), VerseReference(113, 1)),
            verses.rangeOptions(114, active))
    }

    @Test fun sharedPageKeepsAvailableChaptersAndRetriesOnlyOnRequest() = runBlocking {
        val refs = listOf(112, 113, 114).flatMap { s -> (1..3).map { VerseReference(s, it) } }
        val calls = mutableListOf<Int>()
        val saved = Chapter(emptyList(), "id", "en")
        val result = availablePageChapters(refs) { n ->
            calls += n
            if (n == 113) throw IOException("Offline")
            saved
        }
        assertEquals(listOf(112, 113, 114), calls.sorted())
        assertEquals(listOf(112, 114), result.keys.toList())
        assertEquals(3, availablePageChapters(refs) { saved }.size)
        assertTrue(availablePageChapters(refs) { null }.isEmpty())
    }

    @Test(expected = CancellationException::class)
    fun sharedPagePropagatesCancellation() {
        runBlocking {
            availablePageChapters(listOf(VerseReference(1, 1))) { throw CancellationException() }
        }
    }

    @Test fun playbackRespectsSurahEndAndRangePasses() {
        fun steps(start: PlaybackStep, last: Int, limit: Int) =
            generateSequence(start) { it.next(last) }.take(limit).map { it.index }.toList()
        assertEquals(listOf(4, 5, 6), steps(PlaybackStep(4, null), 6, 10))
        assertEquals(listOf(1, 2, 1, 2, 1, 2), steps(PlaybackStep(1, PlaybackRange(1, 2, 3)), 6, 10))
        assertEquals(listOf(5, 5), steps(PlaybackStep(5, PlaybackRange(5, 5, 2)), 6, 10))
        assertEquals(List(10) { 6 }, steps(PlaybackStep(6, PlaybackRange(6, 6, null)), 6, 10))
    }

    @Test fun everyReciterUsesLocalAyahNumbersForOfflineAndQueuedPlayback() {
        val last = Surah(114, "", "", 6, "")
        val tracks = Reciter.entries.map { it.urls(last) }
        assertEquals(6, tracks.map { it.getValue(1) }.distinct().size)
        tracks.forEach { urls ->
            assertEquals((1..6).toList(), urls.keys.toList())
            assertTrue(urls.getValue(1).endsWith("/114001.mp3"))
            assertTrue(urls.getValue(6).endsWith("/114006.mp3"))
        }
    }

    @Test fun volumeNavigationOnlyConsumesHandledPressesAndNeverAutoRepeats() {
        val nav = VolumeNavigation()
        val down = KeyEvent.KEYCODE_VOLUME_DOWN
        val up = KeyEvent.KEYCODE_VOLUME_UP
        assertFalse(nav.handle(down, KeyEvent.ACTION_DOWN, 0))
        val directions = mutableListOf<Int>()
        nav.turn = { directions.add(it) }
        assertFalse(nav.handle(down, KeyEvent.ACTION_DOWN, 1))
        assertFalse(nav.handle(down, KeyEvent.ACTION_UP, 0))
        assertFalse(nav.handle(KeyEvent.KEYCODE_BACK, KeyEvent.ACTION_DOWN, 0))
        assertTrue(nav.handle(down, KeyEvent.ACTION_DOWN, 0))
        assertTrue(nav.handle(down, KeyEvent.ACTION_DOWN, 1))
        assertTrue(nav.handle(down, KeyEvent.ACTION_UP, 0))
        assertTrue(nav.handle(up, KeyEvent.ACTION_DOWN, 0))
        nav.turn = null
        assertTrue(nav.handle(up, KeyEvent.ACTION_UP, 0))
        assertFalse(nav.handle(up, KeyEvent.ACTION_DOWN, 0))
        assertFalse(nav.handle(up, KeyEvent.ACTION_UP, 0))
        assertEquals(listOf(1, -1), directions)
    }

    @Test fun volumePressKeepsItsOwnerAcrossAudioAndPanelChanges() {
        val nav = VolumeNavigation()
        val steps = mutableListOf<Int>()
        val down = KeyEvent.KEYCODE_VOLUME_DOWN
        val up = KeyEvent.KEYCODE_VOLUME_UP
        // A hold started while audio was active must not turn a page when the audio ends.
        assertFalse(nav.handle(down, KeyEvent.ACTION_DOWN, 0))
        nav.turn = { steps.add(it) }
        assertFalse(nav.handle(down, KeyEvent.ACTION_DOWN, 1))
        assertFalse(nav.handle(down, KeyEvent.ACTION_UP, 0))
        // A reader hold must not adjust volume when a panel opens mid-press.
        assertTrue(nav.handle(up, KeyEvent.ACTION_DOWN, 0))
        nav.turn = null
        assertTrue(nav.handle(up, KeyEvent.ACTION_DOWN, 1))
        assertTrue(nav.handle(up, KeyEvent.ACTION_UP, 0))
        assertFalse(nav.handle(up, KeyEvent.ACTION_DOWN, 0))
        assertFalse(nav.handle(up, KeyEvent.ACTION_UP, 0))
        nav.turn = { steps.add(it) }
        for (key in listOf(down, down, up, down)) {
            assertTrue(nav.handle(key, KeyEvent.ACTION_DOWN, 0))
            assertTrue(nav.handle(key, KeyEvent.ACTION_UP, 0))
        }
        assertEquals(listOf(-1, 1, 1, -1, 1), steps)
    }

    @Test fun volumeSwipesRespectReadingOrderAndStopAtTheMushafEdges() {
        assertEquals(200, PageSwipeMillis)
        assertNull(volumeDestination(1, -1))
        assertNull(volumeDestination(604, 1))
        for (page in 1 until 604) {
            assertEquals(page + 1, volumeDestination(page, 1))
            assertEquals(page, volumeDestination(page + 1, -1))
        }
    }

    @Test fun librarySwitchPreservesPartialScrollWithoutForcingSpaceAtTheTop() {
        val viewport = 620
        val header = 250
        assertEquals(0, libraryBodyMinimumPx(viewport, 0, header))
        assertEquals(0, libraryBodyMinimumPx(150, -50, header))
        for (scroll in listOf(1, 75, 190, 230)) {
            val minimum = libraryBodyMinimumPx(viewport, -scroll, header)
            for (height in listOf(0, 68, 204, 1400)) {
                val maxScroll = header + maxOf(minimum, height) - viewport
                assertEquals(scroll, minOf(scroll, maxScroll))
                if (height < minimum) assertEquals(scroll, maxScroll)
            }
        }
    }

    @Test fun libraryJuzFollowsTheVerseWithinTheSameSurah() {
        val baqara = Surah(2, "Al-Baqara", "", 286, "")
        val rows = bookmarkEntries(setOf("2:253", "2:142", "2:10", "2:141"), listOf(baqara))
        assertEquals(listOf(1, 1, 2, 3), rows.map { (chapter, ayah) ->
            studyJuz(VerseReference(chapter.number, ayah))
        })
    }

    @Test fun readingPlanAndJuzBoundariesAreSeparate() {
        assertEquals(30, juzStarts.distinct().size)
        assertEquals(VerseReference(5, 82), juzStarts[6])
        assertEquals(122, juzSections[6].first().pages.first)
        assertEquals((1..604).toList(), juzSections.flatten().flatMap { it.pages })
        assertEquals(1..6, juzSectionForPage(1)?.pages)
        assertEquals(597..604, juzSectionForPage(604)?.pages)
        juzSections.forEachIndexed { index, sections ->
            assertEquals(listOf(1, 2, 3, 4), sections.map { it.quarter })
            sections.forEach { section ->
                assertEquals(index + 1, section.juz)
                section.pages.forEach { page -> assertEquals(section, juzSectionForPage(page)) }
            }
        }
    }

    @Test fun juzNoticesFollowTheReaderAcrossAll604Pages() {
        val tracker = JuzSectionTracker()
        val notices = (1..604).mapNotNull { page ->
            val section = requireNotNull(juzSectionForPage(page))
            val notice = tracker.enter(section)
            assertNull(tracker.enter(section))
            notice?.let { page to it }
        }
        assertEquals(juzSections.flatten().drop(1).map { it.pages.first }, notices.map { it.first })
        assertEquals((1..30).flatMap { juz -> (1..4).map { juz to it } }.drop(1),
            notices.map { (_, section) -> section.juz to section.quarter })
        assertEquals((22..582 step 20).toList(), notices.filter { it.second.quarter == 1 }.map { it.first })
    }

    @Test fun juzNoticesStartQuietlyAndFollowReverseTurnsAndJumps() {
        val tracker = JuzSectionTracker()
        fun read(page: Int) = tracker.enter(requireNotNull(juzSectionForPage(page)))?.let { it.juz to it.quarter }
        assertNull(read(22))
        assertEquals(1 to 4, read(21))
        assertEquals(2 to 1, read(22))
        assertNull(read(26))
        assertEquals(2 to 2, read(27))
        assertEquals(2 to 1, read(26))
        assertEquals(2 to 3, read(32))
        assertEquals(2 to 4, read(37))
        assertEquals(30 to 4, read(604))
        assertNull(JuzSectionTracker().enter(requireNotNull(juzSectionForPage(604))))
    }

    @Test fun studyDataCoversAllJuzAndReloadsOlderEntries() {
        val opened = mutableListOf<String>()
        val data = Morphology { path ->
            opened += path
            val juz = path.substringAfterLast("juz").substringBefore('.').toIntOrNull()
            if (juz == null) {
                "".byteInputStream()
            } else {
                val first = juzStarts[juz - 1]
                "${first.surah}:${first.ayah}\tكلمة\tword $juz".byteInputStream()
            }
        }
        juzStarts.forEachIndexed { index, ref ->
            val number = index + 1
            assertEquals(number, studyJuz(ref))
            if (ref.ayah > 1) assertEquals(index, studyJuz(ref.copy(ayah = ref.ayah - 1)))
            repeat(2) {
                assertEquals("word $number", data.words(number, ref).single().gloss)
            }
        }
        assertEquals(30, studyJuz(VerseReference(114, 6)))
        assertEquals(1, opened.count { it == "morphology/juz30.tsv" })
        assertEquals("word 1", data.words(1, juzStarts.first()).single().gloss)
        assertEquals(2, opened.count { it == "morphology/juz1.tsv" })
        assertTrue(data.words(31, VerseReference(114, 6)).isEmpty())
    }

    @Test fun arabicAndLatinSearch() {
        val surah = Surah(2, "Al-Baqara", "سُورَةُ ٱلْبَقَرَةِ", 286, "Medinan")
        val entry = SurahSearchName(surah)
        for (query in listOf("2", "٢", "۲", "البقرة", "BaQara", "al baqarah", "البَقَرَةِ")) {
            assertTrue(query, SearchQuery(query).matches(entry))
        }
        assertFalse(SearchQuery("٢١").matches(entry))
    }

    @Test fun searchSurahSpellingsAndDirectReferences() {
        val first = Surah(1, "Al-Faatiha", "الفاتحة", 7, "Meccan")
        val second = Surah(2, "Al-Baqara", "البقرة", 286, "Medinan")
        val surahs = listOf(first, second)
        listOf("Al Fātiḥah", "fatihah", "al-fatiha", "الفَاتِحَة").forEach {
            assertTrue(it, SearchQuery(it).matches(SurahSearchName(first)))
        }
        assertTrue(SearchQuery("Baqarah").matches(SurahSearchName(second)))
        assertTrue(SearchQuery("۲").matches(SurahSearchName(second)))
        assertEquals(VerseReference(2, 255), SearchQuery(" ٢ : ٢٥٥ ").reference(surahs))
        listOf("0:1", "1:8", "2:0", "2:287", "115:1", "2:9999999999").forEach {
            assertNull(it, SearchQuery(it).reference(surahs))
        }
    }

    @Test fun switchingSearchTabsReusesOnlyCompletedResultsForTheCurrentQuery() {
        val saved = SearchResults()
        val chapters = listOf(Surah(1, "First", "", 1, ""))
        val edition = TranslationBook("EN", listOf(SearchText("a human")))
        val partial = SearchIndex(chapters, english = edition)
        val complete = SearchIndex(chapters, english = edition, indonesian = TranslationBook("ID", listOf(SearchText("manusia"))))
        val hits = complete.find(SearchQuery("human"), TranslationLanguage.English)
        saved.retain(SearchKind.Translation, partial, hits)
        assertNull(saved[SearchKind.Translation])
        saved.retain(SearchKind.Translation, complete, hits)
        assertNull(saved[SearchKind.Concept])
        assertSame(hits, saved[SearchKind.Translation])
        assertNull(SearchResults()[SearchKind.Translation])
    }

    @Test fun translationSearchFindsPhrasesAndDeduplicatesBilingualMatches() {
        val chapters = listOf(Surah(1, "First", "", 2, ""), Surah(2, "Second", "", 1, ""))
        val index = SearchIndex(chapters,
            english = TranslationBook("EN", listOf(SearchText("A kind word"), null, SearchText("name"))),
            indonesian = TranslationBook("ID", listOf(SearchText("Kata baik"), SearchText("sabar"), SearchText("name")))
        )
        assertFalse(index.complete)
        val phrase = index.find(SearchQuery("KIND  word"), TranslationLanguage.Indonesian).single()
        assertEquals("kind word", phrase.text.substring(phrase.match))
        assertEquals("EN", phrase.source)
        assertEquals(VerseReference(1, 2), index.find(SearchQuery("Sabar"), TranslationLanguage.English).single().reference)
        val both = index.find(SearchQuery("name"), TranslationLanguage.Indonesian).single()
        assertEquals(VerseReference(2, 1), both.reference)
        assertEquals("ID", both.source)
        assertTrue(index.find(SearchQuery(" "), TranslationLanguage.Both).isEmpty())
        assertTrue(index.find(SearchQuery("missing"), TranslationLanguage.Both).isEmpty())
    }

    @Test fun abandonedScansStopAndPreparedSearchKeepsTheSameHighlight() {
        val text = SearchText("A  KIND\tword")
        val index = SearchIndex(listOf(Surah(1, "", "", 1, "")),
            english = TranslationBook("EN", listOf(text)))
        val cancelled = kotlinx.coroutines.Job().apply { cancel() }
        val query = SearchQuery("kind word")
        assertThrows(CancellationException::class.java) {
            index.find(query, TranslationLanguage.Both, cancelled)
        }
        text.prepare()
        val result = index.find(query, TranslationLanguage.Both).single()
        assertEquals("KIND\tword", result.text.substring(result.match))
    }

    @Test fun searchHighlightPreservesMarksAndWhitespace() {
        val text = SearchText("مِثَالٌ   ثَانٍ")
        assertEquals("مِثَالٌ", text.text.substring(text.match("مثال")!!))
        assertEquals("ثَانٍ", text.text.substring(text.match("ثان")!!))
        assertEquals(text.text, text.text.substring(text.match("مثال ثان")!!))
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

    @Test fun credentialsStayOutOfOtherInputs() {
        val suffix = "x".repeat(32)
        assertTrue(validOpenAiKey("sk-proj-$suffix"))
        assertFalse(validOpenAiKey("sk-ant-api03-$suffix"))
        assertTrue(looksLikeApiKey("query: AIza$suffix"))
        assertTrue(looksLikeApiKey("token_sk-ant-api03-$suffix"))
        assertFalse(looksLikeApiKey("patience during hardship"))
    }

    @Test fun legacyBookmarksProduceRestorableCanonicalReferences() {
        val chapters = listOf(Surah(1, "", "", 7, ""))
        val clean = canonicalBookmarks(setOf("01:1", "1:1", "1:07", "1:9", "bad"), chapters)
        assertEquals(setOf("1:1", "1:7"), clean)
        assertEquals(clean, BookmarkBackup.read(BookmarkBackup.encode(clean).inputStream(), chapters))
    }

    @Test fun commonArabicSpellingHighlightsUnmodifiedHafs() {
        val data = SearchAssets()
        val text = SearchText(data.verses[7 + 152])
        val span = requireNotNull(text.match("بالصبر والصلاة"))
        assertEquals(text.match("بالصبر والصلوة"), span)
        assertTrue("وٰة" in text.text.substring(span))
        assertNull(SearchText("قوة").match("قاة"))
        for ((index, phrase) in listOf(1 to "رب العالمين", 5 to "الصراط المستقيم", 261 to "له ما في السماوات")) {
            val original = data.verses[index]
            val range = requireNotNull(SearchText(original).match(phrase)) { phrase }
            val excerpt = original.substring(range)
            assertTrue('ٰ' in excerpt)
            assertEquals(phrase, excerpt.replace('ٰ', 'ا').searchKey())
        }
    }

    @Test fun translationOutageDoesNotBlockAudioAndCancellationPropagates() = runBlocking {
        val dir = Files.createTempDirectory("audio-queue").toFile()
        try {
            var attempts = 0
            val store = AudioStore(dir) { attempts++; throw IOException("Audio endpoint") }
            val chapter = Surah(1, "", "", 7, "")
            try {
                store.transfer(Reciter.Afasy, listOf(chapter), false, { throw IOException("Translation") }) {}
                fail("The recording is unavailable")
            } catch (e: IOException) {
                assertEquals("Audio endpoint", e.message)
            }
            try {
                store.transfer(Reciter.Afasy, listOf(chapter), false, { throw CancellationException() }) {}
                fail("Cancellation must propagate")
            } catch (_: CancellationException) {
                assertEquals(1, attempts)
            }
        } finally { dir.deleteRecursively() }
    }

    @Test fun audioDownloadsRequireValidatedWifiWithoutCellularTransport() {
        assertTrue(allowsAudioDownload(wifi = true, cellular = false, internet = true, validated = true))
        assertFalse(allowsAudioDownload(wifi = false, cellular = true, internet = true, validated = true))
        assertFalse(allowsAudioDownload(wifi = true, cellular = true, internet = true, validated = true))
        assertFalse(allowsAudioDownload(wifi = false, cellular = false, internet = true, validated = true))
        assertFalse(allowsAudioDownload(wifi = true, cellular = false, internet = false, validated = true))
        assertFalse(allowsAudioDownload(wifi = true, cellular = false, internet = true, validated = false))
    }

    @Test fun wifiLossStopsBulkWithoutRetryAndResumeSkipsSavedAyahs() = runBlocking {
        val dir = Files.createTempDirectory("wifi-queue").toFile()
        try {
            val reciter = Reciter.Afasy
            val chapters = listOf(Surah(1, "", "", 2, ""), Surah(2, "", "", 1, ""))
            val urls = chapters.flatMap { reciter.urls(it).values }
            val requests = mutableListOf<String>()
            var wifi = true
            // Two header fixtures satisfy the offline cache validator. No live HTTP.
            val bytes = ByteArray(834)
            for (offset in listOf(0, 417)) {
                byteArrayOf(-1, -5, -112, 0).copyInto(bytes, offset)
            }
            val store = AudioStore(dir) { address ->
                requests += address
                if (!wifi) throw DownloadWifiRequired()
                object : HttpURLConnection(URL(address)) {
                    override fun connect() = Unit
                    override fun disconnect() = Unit
                    override fun usingProxy() = false
                    override fun getResponseCode() = 200
                    override fun getContentLengthLong() = bytes.size.toLong()
                    override fun getInputStream() = bytes.inputStream()
                }
            }
            try {
                store.transfer(reciter, chapters, false, {}) {
                    if (it.done == 1) wifi = false
                }
                fail("Wi-Fi loss must stop the queue")
            } catch (_: DownloadWifiRequired) {
                assertEquals(urls.take(2), requests)
                assertEquals(mapOf(1 to 1), store.counts(reciter, chapters))
            }
            wifi = true
            requests.clear()
            store.transfer(reciter, chapters, false, {}) {}
            assertEquals(urls.drop(1), requests)
            assertEquals(mapOf(1 to 2, 2 to 1), store.counts(reciter, chapters))
            wifi = false
            requests.clear()
            store.transfer(reciter, chapters.take(1), true, { fail("Deletion must be local") }) {}
            assertTrue(requests.isEmpty())
            assertEquals(mapOf(2 to 1), store.counts(reciter, chapters))
        } finally { dir.deleteRecursively() }
    }

    @Test fun missingWifiDuringChapterPreparationStopsBeforeAnyAudioRequest() = runBlocking {
        val dir = Files.createTempDirectory("wifi-prep").toFile()
        try {
            val store = AudioStore(dir) { error("Unexpected recording request") }
            val chapter = Surah(1, "", "", 7, "")
            try {
                store.transfer(Reciter.Afasy, listOf(chapter), false, { throw DownloadWifiRequired() }) {}
                fail("Network policy must propagate")
            } catch (_: DownloadWifiRequired) {
                assertTrue(dir.listFiles().orEmpty().isEmpty())
            }
        } finally { dir.deleteRecursively() }
    }

    @Test fun invalidCacheIsNotAvailableOffline() {
        val dir = Files.createTempDirectory("audio-test").toFile()
        try {
            val store = AudioStore(dir) { error("Network access") }
            val surah = Surah(1, "", "", 7, "")
            val reciter = Reciter.Afasy
            for (url in reciter.urls(surah).values) {
                val file = dir.resolve(url.substringAfter("/data/"))
                checkNotNull(file.parentFile).mkdirs()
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

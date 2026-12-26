package com.muttaqien.glossaquran

import androidx.annotation.StringRes
import java.io.IOException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONException

internal const val MAX_AYAH_QUERY = 240
internal data class AyahCandidate(val ref: String, val cue: String)
internal data class AyahMatches(
    val hits: List<VerseHit>,
    val localReason: UiMessage? = null,
    @StringRes val label: Int = R.string.verse_matches
) {
    val showSemanticOrder get() = hits is RankedVerses && hits.size > 1
}

// Providers describe the query. Only local data supplies the text and highlight.
internal class AyahFinder(
    private val chapters: List<Surah>,
    loadArabic: () -> List<SearchText>,
    private val concepts: () -> ConceptIndex,
    private val online: () -> Boolean
) {
    private val offsets = chapters.runningFold(0) { n, chapter -> n + chapter.ayahCount }
    // An online search can start before the local corpus is needed for verification.
    private val arabic by lazy(loadArabic)
    private val index by lazy { SearchIndex(chapters, arabic = arabic) }
    private val cache = LinkedHashMap<String, List<VerseHit>>(32, 0.75f, true)
    private val lock = Mutex()

    suspend fun find(
        input: String, translations: suspend () -> SearchIndex?,
        ask: (suspend (String) -> AyahSearch)?
    ): AyahMatches = lock.withLock {
        val text = cleanSearchInput(input)
        require(text.length in 1..MAX_AYAH_QUERY && !looksLikeApiKey(text))
        val key = text.lowercase()
        val query = SearchQuery(text)
        if (query.kind == SearchKind.Names) return AyahMatches(emptyList())
        if (query.kind == SearchKind.Reference) {
            val ref = query.reference(chapters) ?: return AyahMatches(emptyList())
            return AyahMatches(listOf(VerseHit(ref, verse(ref).text, IntRange.EMPTY)))
        }

        // A cached miss can still match a newly downloaded translation.
        cache[key]?.let { return if (it.isEmpty()) local(query, translations) else AyahMatches(it) }
        if (ask == null) return local(query, translations, UiMessage(R.string.setup_prompt))
        if (!online()) return local(query, translations, UiMessage(R.string.ai_search_offline))
        currentCoroutineContext().ensureActive()
        val response = try {
            ask(text)
        } catch (_: JSONException) {
            currentCoroutineContext().ensureActive()
            return local(query, translations, UiMessage(R.string.ai_search_failed))
        } catch (failure: IOException) {
            currentCoroutineContext().ensureActive()
            if (failure is LunaFailure && failure.notice.id !in recoverable) throw failure
            return local(query, translations, ayahSearchNotice(failure))
        }
        currentCoroutineContext().ensureActive()
        val hits = when (response) {
            is SearchPlan -> {
                val literal: ((Int) -> IntRange?)? = if (query.kind == SearchKind.Arabic) {
                    { row -> arabic[row].match(query.key) }
                } else null
                concepts().semantic.search(response, currentCoroutineContext().job, literal)
            }
            is LegacyMatches -> verify(response.candidates)
        }
        val result = if (hits.isEmpty()) local(query, translations) else AyahMatches(hits)
        if (response is LegacyMatches && response.candidates.isNotEmpty() && result.hits.isEmpty()) {
            throw LunaFailure(UiMessage(R.string.unverified_ayah))
        }
        currentCoroutineContext().ensureActive()
        cache[key] = hits
        if (cache.size > 32) cache.remove(cache.keys.first())
        result
    }

    private fun verify(candidates: List<AyahCandidate>) =
        candidates.mapNotNull { candidate ->
            val ref = SearchQuery(candidate.ref).reference(chapters) ?: return@mapNotNull null
            val original = verse(ref).text
            val span = verifiedSpan(original, candidate.cue) ?: return@mapNotNull null
            VerseHit(ref, original, span)
        }.distinctBy { it.reference }

    private suspend fun local(
        query: SearchQuery, translations: suspend () -> SearchIndex?, reason: UiMessage? = null
    ): AyahMatches {
        val job = currentCoroutineContext().job
        job.ensureActive()
        val exact = if (query.kind == SearchKind.Arabic) {
            index.find(query, TranslationLanguage.Both, job)
        } else {
            val terms = concepts().find(query.key)
            if (terms.isNotEmpty()) terms.map { it.copy(source = "") }
            else if (query.key.length >= 2) translations()?.find(query, TranslationLanguage.Both, job).orEmpty()
            else emptyList()
        }
        job.ensureActive()
        val hits = exact.ifEmpty { nearbyWords(query.key) }
        if (hits.isEmpty() && reason != null) throw LunaFailure(reason)
        val label = if (exact.isEmpty()) R.string.related_verse_matches else R.string.local_verse_matches
        return AyahMatches(hits, reason, label)
    }

    private fun verse(ref: VerseReference) = arabic[offsets[ref.surah - 1] + ref.ayah - 1]

    // Word glosses can share a single Arabic span (e.g. "senda gurau"). Require
    // every content word in the same ayah, even when the translation reorders them.
    private fun nearbyWords(key: String): List<VerseHit> {
        val tokens = key.split(nonWord).filter(String::isNotBlank)
        val words = tokens.filterIndexed { i, word ->
            word !in fillers && !(i > 0 && i < tokens.lastIndex && word in connectors)
        }.map { aliases[it] ?: it }.distinct()
        if (words.size !in 2..8) return emptyList()
        val groups = words.map { word ->
            val hits = concepts().find(word)
            if (hits.isEmpty()) return emptyList()
            hits.associateBy { it.reference }
        }
        return groups.minBy { it.size }.values.mapNotNull { hit ->
            val spans = groups.map { it[hit.reference]?.match ?: return@mapNotNull null }.distinct()
            // Allow adjacent words to swap (e.g. "worldly life"), but never
            // step back across a clause to find an unrelated occurrence.
            val ordered = spans.sortedBy { it.first }
            fun between(a: IntRange, b: IntRange) =
                hit.text.substring(a.last + 1, b.first).count(Char::isWhitespace) - 1
            if (ordered.zipWithNext().any { (a, b) -> a.last >= b.first || between(a, b) > 2 }) return@mapNotNull null
            if (spans.zipWithNext().any { (a, b) -> b.first < a.first && between(b, a) > 0 }) return@mapNotNull null
            val range = ordered.first().first..ordered.last().last
            val gaps = hit.text.substring(range).count(Char::isWhitespace) + 1 - spans.size
            gaps to hit.copy(match = range, source = "")
        }.sortedBy { it.first }.take(5).map { it.second }
    }

    private fun verifiedSpan(original: String, cue: String): IntRange? {
        if (cue.any { it.isDigit() || (it.isLetter() && it !in '\u0600'..'\u06FF') }) return null
        fun normalized(s: String) = s.searchKey().filter { it in 'ء'..'ي' }
        val expected = cue.trim().split(spaces).map(::normalized)
        if (expected.size !in 1..5 || expected.any { it.isEmpty() }) return null
        val words = token.findAll(original).filter { normalized(it.value).isNotEmpty() }.toList()
        // Compare common alif spellings, including الصلوٰة / الصلاة. Keep the
        // original Hafs word and its exact bounds for display and highlighting.
        fun matches(word: String, wanted: String) = normalized(word) == wanted ||
            ('ٰ' in word && normalized(word.replace("وٰة", "اة").replace('ٰ', 'ا')) == wanted)
        if (expected.size == 1 && words.size > 1) return null
        val start = (0..words.size - expected.size).firstOrNull { i ->
            expected.indices.all { j -> matches(words[i + j].value, expected[j]) }
        } ?: return null
        return words[start].range.first..words[start + expected.lastIndex].range.last
    }

    private companion object {
        val spaces = Regex("\\s+")
        val token = Regex("\\S+")
        val recoverable = setOf(
            R.string.ai_search_limit, R.string.ai_search_incomplete, R.string.ai_search_failed, R.string.api_unavailable,
            R.string.api_limit, R.string.glossa_quota, R.string.glossa_service_limit
        )
        val nonWord = Regex("[^a-z0-9ء-ي]+")
        val connectors = setOf("during", "saat", "ketika", "menghadapi", "tempat", "عند")
        val fillers = setOf(
            "yang", "pasti", "akan", "ini", "itu", "dan", "adalah", "hanyalah", "hanya", "belaka", "saja",
            "shall", "will", "the", "of", "this", "is", "and", "only", "just"
        )
        val aliases = mapOf(
            "setiap" to "every", "bernyawa" to "soul", "merasakan" to "taste",
            "permainan" to "play", "bersenda" to "senda", "diversion" to "amusement",
            "الصبر" to "patience", "الشدائد" to "hardship"
        )
    }
}

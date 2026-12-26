package com.muttaqien.glossaquran

import java.io.IOException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal const val MAX_AYAH_QUERY = 240
internal data class AyahCandidate(val ref: String, val cue: String)
internal data class AyahMatches(
    val hits: List<VerseHit>,
    val openSingle: Boolean = false,
    val localReason: UiMessage? = null
) {
    val destination get() = if (openSingle) hits.singleOrNull()?.reference else null
}

// Show only bundled Arabic or local translation excerpts. The service supplies
// references and evidence spans, never navigation actions or display strings.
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
    private val cache = LinkedHashMap<String, AyahMatches>(32, 0.75f, true)
    private val lock = Mutex()

    suspend fun find(
        input: String, translations: suspend () -> SearchIndex?,
        ask: (suspend (String) -> List<AyahCandidate>)?
    ): AyahMatches = lock.withLock {
        val text = input.trim().replace(spaces, " ")
        require(text.length in 1..MAX_AYAH_QUERY && !looksLikeApiKey(text))
        val key = text.lowercase()
        cache[key]?.let { return it }
        val query = SearchQuery(text)
        if (query.kind == SearchKind.Names) return AyahMatches(emptyList())
        if (query.kind == SearchKind.Reference) {
            val ref = query.reference(chapters) ?: return AyahMatches(emptyList())
            return AyahMatches(listOf(VerseHit(ref, verse(ref).text, IntRange.EMPTY)), true)
        }

        // A submitted description goes to AI first. Only completed, verified searches
        // enter the cache so an offline result never shadows a later online search.
        if (ask == null) return local(query, translations, UiMessage(R.string.setup_prompt))
        if (!online()) return local(query, translations, UiMessage(R.string.ai_search_offline))
        currentCoroutineContext().ensureActive()
        val candidates = try {
            ask(text)
        } catch (failure: IOException) {
            currentCoroutineContext().ensureActive()
            if (failure is LunaFailure && failure.notice.id !in recoverable) throw failure
            return local(query, translations, ayahSearchNotice(failure))
        }
        currentCoroutineContext().ensureActive()
        val hits = candidates.take(5).mapNotNull { candidate ->
            val ref = SearchQuery(candidate.ref).reference(chapters) ?: return@mapNotNull null
            val original = verse(ref).text
            val span = verifiedSpan(original, candidate.cue) ?: return@mapNotNull null
            VerseHit(ref, original, span)
        }.distinctBy { it.reference }
        if (candidates.isNotEmpty() && hits.isEmpty()) throw LunaFailure(UiMessage(R.string.unverified_ayah))
        val unique = candidates.size == 1 && hits.singleOrNull()?.let { hit ->
            val phrase = hit.text.substring(hit.match)
            phrase.count { it.isWhitespace() } >= 2 &&
                index.find(SearchQuery(phrase), TranslationLanguage.Both).singleOrNull()?.reference == hit.reference
        } == true
        val result = AyahMatches(hits, unique)
        cache[key] = result
        if (cache.size > 32) cache.remove(cache.keys.first())
        result
    }

    private suspend fun local(
        query: SearchQuery, translations: suspend () -> SearchIndex?, reason: UiMessage
    ): AyahMatches {
        var canOpenSingle = true
        val exact = if (query.kind == SearchKind.Arabic) {
            index.find(query, TranslationLanguage.Both)
        } else {
            val terms = concepts().find(query.key)
            if (terms.isNotEmpty()) return AyahMatches(terms.map { it.copy(source = "") }, localReason = reason)
            val saved = if (query.key.length >= 2) translations() else null
            // A single hit in a partial download does not establish uniqueness.
            canOpenSingle = saved?.english?.complete != false && saved?.indonesian?.complete != false
            saved?.find(query, TranslationLanguage.Both).orEmpty()
        }
        if (exact.isNotEmpty()) return AyahMatches(exact, openSingle = canOpenSingle, localReason = reason)
        val nearby = nearbyWords(query.key)
        if (nearby.isEmpty()) throw LunaFailure(reason)
        return AyahMatches(nearby, localReason = reason)
    }

    private fun verse(ref: VerseReference) = arabic[offsets[ref.surah - 1] + ref.ayah - 1]

    // Require all significant words in order and close together. Never jump
    // automatically on a concept match alone.
    private fun nearbyWords(key: String): List<VerseHit> {
        val tokens = key.split(nonWord).filter(String::isNotBlank)
        val words = tokens.filterIndexed { i, word ->
            word !in fillers && !(i > 0 && i < tokens.lastIndex && word in connectors)
        }.map { aliases[it] ?: it }
        if (words.size !in 2..8 || words.distinct().size != words.size) return emptyList()
        val groups = words.map { word ->
            val hits = concepts().find(word)
            if (hits.isEmpty()) return emptyList()
            hits.associateBy { it.reference }
        }
        return groups.first().values.mapNotNull { first ->
            var end = first.match.last
            for (group in groups.drop(1)) {
                val next = group[first.reference] ?: return@mapNotNull null
                if (next.match.first <= end) return@mapNotNull null
                // Arabic vowel marks vary in length. Allow up to two intervening words.
                val gap = first.text.substring(end + 1, next.match.first)
                if (gap.count(Char::isWhitespace) > 3) return@mapNotNull null
                end = next.match.last
            }
            first.copy(match = first.match.first..end, source = "")
        }
    }

    private fun verifiedSpan(original: String, cue: String): IntRange? {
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
        val recoverable = setOf(R.string.ai_search_limit, R.string.ai_search_incomplete, R.string.api_unavailable)
        val nonWord = Regex("[^a-z0-9ء-ي]+")
        val connectors = setOf("during", "saat", "ketika", "menghadapi", "عند")
        val fillers = setOf("yang", "pasti", "akan", "shall", "will", "the", "of")
        val aliases = mapOf(
            "setiap" to "every", "bernyawa" to "soul", "merasakan" to "taste",
            "الصبر" to "patience", "الشدائد" to "hardship"
        )
    }
}

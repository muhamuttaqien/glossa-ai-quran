package com.muttaqien.quranreader

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal const val MAX_AYAH_QUERY = 240
internal data class AyahCandidate(val ref: String, val cue: String)
internal data class AyahMatches(val hits: List<VerseHit>, val openSingle: Boolean = false) {
    val destination get() = if (openSingle) hits.singleOrNull()?.reference else null
}

// Show only bundled Arabic or local translation excerpts. The service supplies
// references and evidence spans, never navigation actions or display strings.
internal class AyahFinder(
    private val chapters: List<Surah>,
    private val arabic: List<SearchText>,
    private val concepts: ConceptIndex
) {
    private val offsets = chapters.runningFold(0) { n, chapter -> n + chapter.ayahCount }
    private val index = SearchIndex(chapters, arabic = arabic)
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
        when (query.kind) {
            SearchKind.Names -> return AyahMatches(emptyList())
            SearchKind.Reference -> {
                val ref = query.reference(chapters) ?: return AyahMatches(emptyList())
                return AyahMatches(listOf(VerseHit(ref, verse(ref).text, IntRange.EMPTY)), true)
            }
            SearchKind.Arabic -> {
                val hits = index.find(query, TranslationLanguage.Both)
                if (hits.isNotEmpty()) return AyahMatches(hits, true)
            }
            else -> {
                val hits = concepts.find(query.key)
                if (hits.isNotEmpty()) return AyahMatches(hits.map { it.copy(source = "") })
                if (' ' in query.key) {
                    val literal = translations()?.find(query, TranslationLanguage.Both).orEmpty()
                    if (literal.isNotEmpty()) return AyahMatches(literal, true)
                    val nearby = nearbyWords(query.key)
                    if (nearby.isNotEmpty()) return AyahMatches(nearby)
                }
            }
        }
        if (ask == null) throw LunaFailure(UiMessage(R.string.setup_prompt))
        currentCoroutineContext().ensureActive()
        val candidates = ask(text)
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

    private fun verse(ref: VerseReference) = arabic[offsets[ref.surah - 1] + ref.ayah - 1]

    // Require all significant words in order and close together. Never jump
    // automatically on a concept match alone.
    private fun nearbyWords(key: String): List<VerseHit> {
        val words = key.split(nonWord).filter { it.isNotBlank() && it !in fillers }
            .map { aliases[it] ?: it }
        if (words.size !in 3..8 || words.distinct().size != words.size) return emptyList()
        val groups = words.map { word ->
            val hits = concepts.find(word)
            if (hits.isEmpty()) return emptyList()
            hits.associateBy { it.reference }
        }
        return groups.first().values.mapNotNull { first ->
            var end = first.match.last
            for (group in groups.drop(1)) {
                val next = group[first.reference] ?: return@mapNotNull null
                if (next.match.first <= end || next.match.first - end > 22) return@mapNotNull null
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
        // Match an explicit alif at positions marked with a superscript alif in Hafs.
        // Both forms are for comparison only. Keep the original word boundaries.
        fun matches(word: String, wanted: String) = normalized(word) == wanted ||
            ('ٰ' in word && normalized(word.replace('ٰ', 'ا')) == wanted)
        if (expected.size == 1 && words.size > 1) return null
        val start = (0..words.size - expected.size).firstOrNull { i ->
            expected.indices.all { j -> matches(words[i + j].value, expected[j]) }
        } ?: return null
        return words[start].range.first..words[start + expected.lastIndex].range.last
    }

    private companion object {
        val spaces = Regex("\\s+")
        val token = Regex("\\S+")
        val nonWord = Regex("[^a-z0-9]+")
        val fillers = setOf("yang", "pasti", "akan", "shall", "will", "the", "of")
        val aliases = mapOf("setiap" to "every", "bernyawa" to "soul", "merasakan" to "taste")
    }
}

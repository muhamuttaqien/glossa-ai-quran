package com.muttaqien.glossaquran

import java.text.Normalizer
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive

internal enum class SearchKind { Names, Reference, Arabic, Concept, Translation }

internal data class SearchQuery(val raw: String) {
    val key = cleanSearchInput(raw).searchKey()
    private val address = ADDRESS.matchEntire(key)
    val kind = when {
        address != null -> SearchKind.Reference
        key.any { it in 'ء'..'ي' } -> SearchKind.Arabic
        key.any { it.isLetter() } -> SearchKind.Translation
        else -> SearchKind.Names
    }

    fun reference(surahs: List<Surah>): VerseReference? {
        val parts = address?.groupValues ?: return null
        val surah = surahs.getOrNull(parts[1].toInt() - 1) ?: return null
        val ayah = parts[2].toInt()
        return if (ayah in 1..surah.ayahCount) VerseReference(surah.number, ayah) else null
    }

    private val latinName = key.latinNameKey()
    fun matches(entry: SurahSearchName): Boolean {
        if (key.isBlank()) return true
        if (entry.number == key || key in entry.name || key in entry.arabic) return true
        if (latinName.isEmpty() || key.any(Char::isDigit)) return false
        val name = entry.latin
        return name.contains(latinName) || (latinName.endsWith('h') && name == latinName.dropLast(1)) ||
            (latinName.endsWith('h') && name.removePrefix("al") == latinName.dropLast(1))
    }
}

internal class SurahSearchName(val surah: Surah) {
    val number = surah.number.toString()
    val name = surah.name.searchKey()
    val arabic = surah.arabicName.searchKey()
    val latin = surah.name.latinNameKey()
}

private val BIDI_MARKS = Regex("[\u061C\u200E\u200F\u202A-\u202E\u2066-\u2069]")
private val ADDRESS = Regex("""(\d{1,3})\s*[:：]\s*(\d{1,3})""")
private val LONG_VOWEL = Regex("([aiu])\\1+")
private val WHITESPACE = Regex("[\\s\\p{Z}]+")

// Pasted references and excerpts often include directional controls or quotation marks.
internal fun cleanSearchInput(input: String): String {
    val text = input.replace(BIDI_MARKS, "").replace(WHITESPACE, " ").trim()
    if (text.length < 2) return text
    val closing = when (text.first()) {
        '"', '\'' -> text.first()
        '“' -> '”'
        '‘' -> '’'
        '«' -> '»'
        '﴿' -> '﴾'
        else -> return text
    }
    return if (text.last() == closing) text.substring(1, text.lastIndex).trim() else text
}

// Accept common spellings such as Al-Fatihah, Al Fatiha and Baqarah without
// applying transliteration rules to the words in translations.
private fun String.latinNameKey(): String =
    Normalizer.normalize(lowercase(), Normalizer.Form.NFD)
        .filter { it in 'a'..'z' }.replace(LONG_VOWEL, "$1")

internal data class VerseHit(
    val reference: VerseReference,
    val text: String,
    val match: IntRange,
    val language: TranslationLanguage? = null,
    val source: String = ""
)

// Owned by one query and translation preference. Incomplete downloads stay retryable.
internal class SearchResults {
    var ayahMatches: AyahMatches? = null
    private val finished = mutableMapOf<SearchKind, List<VerseHit>>()

    operator fun get(kind: SearchKind) = finished[kind]
    fun retain(kind: SearchKind, index: SearchIndex, hits: List<VerseHit>) {
        if (index.complete) finished[kind] = hits
    }
}

private fun String.normalizedKey(): String {
    val key = searchKey()
    // Most verses contain only single ASCII spaces. Skip the regex in that case.
    return if ("  " in key || key.any { it != ' ' && it.isWhitespace() }) key.replace(WHITESPACE, " ") else key
}

internal class SearchText(val text: String) {
    // Reading a saved edition or verifying an AI reference only needs the original text.
    // Build the search form once, when actually indexing or matching.
    private val normalized by lazy { text.normalizedKey() }

    fun prepare() { normalized }

    // Hafs uses a superscript alif on waw in words such as الصلاة and الزكاة.
    // Keep the normalized length identical so highlights use original offsets.
    private val alternate = if ("وٰة" in text) text.replace("وٰة", "اة").normalizedKey() else null
    // Expand dagger alif in the search form only. Replacing waw + dagger with
    // alif + fatha keeps every UTF-16 offset aligned with the original verse.
    private val expanded by lazy {
        if ('ٰ' in text) SearchText(text.replace("وٰة", "اَة").replace('ٰ', 'ا')) else null
    }

    fun match(key: String): IntRange? {
        val normalized = this.normalized
        val literal = normalized.indexOf(key)
        val at = if (literal >= 0) literal else alternate?.indexOf(key) ?: -1
        if (at < 0) return if ('ا' in key) expanded?.match(key) else null
        if (text.length == normalized.length) return at until (at + key.length)
        // Map normalized Arabic text back to the original glyphs, including their marks.
        var offset = 0
        var first = 0
        for (i in text.indices) {
            val c = text[i]
            if (c.isSearchMark()) continue
            if (c.isWhitespace() && (offset == 0 || normalized.getOrNull(offset - 1) == ' ')) continue
            if (offset == at) first = i
            if (offset == at + key.length) return first until i
            offset++
        }
        return first..text.lastIndex
    }
}

internal data class TranslationBook(
    val source: String, val texts: List<SearchText?>, val savedEdition: Boolean = true
) {
    val complete = texts.none { it == null }
}

internal class SearchIndex(
    private val surahs: List<Surah>,
    private val arabic: List<SearchText>? = null,
    val english: TranslationBook? = null,
    val indonesian: TranslationBook? = null,
    private val concepts: ConceptIndex? = null
) {
    val complete = concepts != null || arabic != null || (english?.complete == true && indonesian?.complete == true)

    fun find(query: SearchQuery, preferred: TranslationLanguage, job: Job? = null): List<VerseHit> {
        val key = query.key
        if (key.isBlank()) return emptyList()
        if (concepts != null) return concepts.find(key)
        val idFirst = preferred == TranslationLanguage.Indonesian
        val first = if (idFirst) indonesian else english
        val second = if (idFirst) english else indonesian
        return buildList {
            var index = 0
            for (surah in surahs) for (ayah in 1..surah.ayahCount) {
                val i = index++
                if (i % 64 == 0) job?.ensureActive()
                if (arabic != null) {
                    val text = arabic[i]
                    val range = text.match(key) ?: continue
                    add(VerseHit(VerseReference(surah.number, ayah), text.text, range))
                } else {
                    for (pass in 0..1) {
                        val book = (if (pass == 0) first else second) ?: continue
                        val text = book.texts[i] ?: continue
                        val range = text.match(key) ?: continue
                        val language = if ((pass == 0) == idFirst) TranslationLanguage.Indonesian else TranslationLanguage.English
                        add(VerseHit(VerseReference(surah.number, ayah), text.text, range, language, book.source))
                        break
                    }
                }
            }
        }
    }
}

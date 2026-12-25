package com.muttaqien.glossaquran

import java.text.Normalizer

internal enum class SearchKind { Names, Reference, Arabic, Concept, Translation }

internal data class SearchQuery(val raw: String) {
    val key = raw.searchKey().replace(WHITESPACE, " ")
    private val address = ADDRESS.matchEntire(key.replace(BIDI_MARKS, "").trim())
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

// Accept common spellings such as Al-Fatihah, Al Fatiha and Baqarah without
// applying transliteration rules to the words in translations.
private val BIDI_MARKS = Regex("[\u061C\u200E\u200F\u202A-\u202E\u2066-\u2069]")
private val ADDRESS = Regex("""(\d{1,3})\s*[:：]\s*(\d{1,3})""")
private val LONG_VOWEL = Regex("([aiu])\\1+")
private val WHITESPACE = Regex("\\s+")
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

internal class SearchText(val text: String) {
    private val normalized = text.searchKey().replace(WHITESPACE, " ")

    // Hafs uses a superscript alif on waw in words such as الصلاة and الزكاة.
    // Keep the normalized length identical so highlights use original offsets.
    private val alternate = if ("وٰة" in text) text.replace("وٰة", "اة").searchKey().replace(WHITESPACE, " ") else null

    fun match(key: String): IntRange? {
        val literal = normalized.indexOf(key)
        val at = if (literal >= 0) literal else alternate?.indexOf(key) ?: return null
        if (at < 0) return null
        if (text.length == normalized.length) return at until (at + key.length)
        // Map normalized Arabic text back to the original glyphs, including their marks.
        var offset = 0
        var first = 0
        for (i in text.indices) {
            val c = text[i]
            if (c == 'ـ' || c.category == CharCategory.NON_SPACING_MARK) continue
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

    fun find(query: SearchQuery, preferred: TranslationLanguage): List<VerseHit> {
        val key = query.key
        if (key.isBlank()) return emptyList()
        if (concepts != null) return concepts.find(key)
        val languages = if (preferred == TranslationLanguage.Indonesian)
            listOf(TranslationLanguage.Indonesian, TranslationLanguage.English)
        else listOf(TranslationLanguage.English, TranslationLanguage.Indonesian)
        return buildList {
            var index = 0
            for (surah in surahs) for (ayah in 1..surah.ayahCount) {
                val i = index++
                if (arabic != null) {
                    val text = arabic[i]
                    val range = text.match(key) ?: continue
                    add(VerseHit(VerseReference(surah.number, ayah), text.text, range))
                } else {
                    for (language in languages) {
                        val book = (if (language == TranslationLanguage.English) english else indonesian) ?: continue
                        val text = book.texts[i] ?: continue
                        val range = text.match(key) ?: continue
                        add(VerseHit(VerseReference(surah.number, ayah), text.text, range, language, book.source))
                        break
                    }
                }
            }
        }
    }
}

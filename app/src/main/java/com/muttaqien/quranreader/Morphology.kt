package com.muttaqien.quranreader

import java.io.IOException
import java.io.InputStream
import java.io.Serializable

data class MorphologyWord(
    val arabic: String, val gloss: String, val grammar: String?,
    val terms: List<GrammarTerm> = emptyList(),
    val indonesian: String = gloss, val arabicNote: String = gloss
) : Serializable

// Tanzil and QPC Hafs v2.2 encode sukun and the small rounded zero differently.
// Only adapt the display string. Map sukun first because QPC uses its old slot for the zero.
internal fun MorphologyWord.forQpcFont(): String =
    arabic.replace('\u0652', '\u06E1').replace('\u06DF', '\u0652')

data class GrammarTerm(
    val name: String, val arabic: String, val definition: String, val explanation: String,
    val examples: List<String>, val sentence: String, val analysis: String,
    val localized: CardNotes? = null
) : Serializable

data class CardNotes(
    val definitionId: String, val definitionAr: String, val examplesId: List<String>,
    val sentenceId: String, val analysisId: String, val analysisAr: String
) : Serializable

internal fun MorphologyWord.meaning(language: AppLanguage) = when (language) {
    AppLanguage.English -> gloss
    AppLanguage.Indonesian -> indonesian
    AppLanguage.Arabic -> arabicNote
}

internal fun MorphologyWord.labels(language: AppLanguage): String? =
    if (language == AppLanguage.Arabic && terms.isNotEmpty()) terms.joinToString("؛ ") { it.arabic }
    else grammar

// Read on the chapter IO dispatcher. Keep recent juz without retaining the entire corpus.
internal class Morphology(private val open: (String) -> InputStream) {
    // Stable keys avoid shifting the remaining glosses if an optional row is missing.
    private fun notes(path: String, count: Int): Map<String, List<String>> = try {
        open("morphology/$path.tsv").bufferedReader().useLines { rows ->
            rows.filterNot { it.isBlank() || it.startsWith('#') }
                .map { it.split('\t') }.filter { it.size == count && it.none(String::isBlank) }
                .associateBy { it.first() }
        }
    } catch (_: IOException) {
        emptyMap()
    }

    private val glossary by lazy {
        val cards = notes("cards", 7)
        try {
            open("morphology/grammar.tsv").bufferedReader().useLines { lines ->
                lines.filterNot { it.startsWith('#') || it.isBlank() }.map { line ->
                    val fields = line.split('\t')
                    if (fields.size != 9) throw IOException("Invalid grammar entry")
                    GrammarTerm(
                        fields[0], fields[1], fields[2], fields[3],
                        fields.subList(4, 7).toList(), fields[7], fields[8],
                        cards[fields[0]]?.let { c ->
                            CardNotes(c[1], c[2], c[3].split("/"), c[4], c[5], c[6])
                                .takeIf { it.examplesId.size == 3 }
                        }
                    )
                }.associateBy { it.name }
            }
        } catch (_: IOException) {
            emptyMap()
        }
    }

    fun allTerms(): List<GrammarTerm> = glossary.values.toList()

    private fun termsFor(grammar: String?): List<GrammarTerm> =
        grammar?.split("; ")?.mapNotNull { name ->
            glossary[if (name == "Majrur") "Majrur / Isim Majrur" else name]
        }.orEmpty()

    private fun loadJuz(juz: Int): Map<VerseReference, List<MorphologyWord>> =
        try {
            val glosses = notes("gloss$juz", 3)
            open("morphology/juz$juz.tsv").bufferedReader().useLines { lines ->
                val verses = mutableMapOf<VerseReference, MutableList<MorphologyWord>>()
                for (line in lines) {
                    if (line.startsWith('#') || line.isBlank()) continue
                    val fields = line.split('\t', limit = 4)
                    if (fields.size < 3) throw IOException("Incomplete morphology row")
                    val key = fields[0]
                    val surah = key.substringBefore(':').toIntOrNull()
                    val ayah = key.substringAfter(':', "").toIntOrNull()
                    if (surah == null || ayah == null) throw IOException("Invalid verse reference")
                    val ref = VerseReference(surah, ayah)
                    val grammar = fields.getOrNull(3)
                    val words = verses.getOrPut(ref) { mutableListOf() }
                    val gloss = glosses["$key:${words.size + 1}"]
                    words.add(MorphologyWord(
                        fields[1], fields[2], grammar, termsFor(grammar),
                        gloss?.get(1) ?: fields[2], gloss?.get(2) ?: fields[2]
                    ))
                }
                verses
            }
        } catch (_: IOException) {
            // If the optional study data cannot be read, keep translation and actions available.
            emptyMap()
        }

    // A chapter can span three juz. Leave room for another across a page boundary.
    private val recent = LinkedHashMap<Int, Map<VerseReference, List<MorphologyWord>>>(4, 0.75f, true)

    @Synchronized
    fun words(juz: Int, reference: VerseReference): List<MorphologyWord> {
        if (juz !in 1..juzStarts.size) return emptyList()
        val verses = recent.getOrPut(juz) { loadJuz(juz) }
        if (recent.size > 4) recent.remove(recent.keys.first())
        return verses[reference].orEmpty()
    }
}

package com.muttaqien.quranreader

import java.io.IOException
import java.io.InputStream
import java.io.Serializable

data class MorphologyWord(
    val arabic: String, val gloss: String, val grammar: String?,
    val terms: List<GrammarTerm> = emptyList()
) : Serializable

// Tanzil and QPC Hafs v2.2 encode sukun and the small rounded zero differently.
// Only adapt the display string. Map sukun first because QPC uses its old slot for the zero.
internal fun MorphologyWord.forQpcFont(): String =
    arabic.replace('\u0652', '\u06E1').replace('\u06DF', '\u0652')

data class GrammarTerm(
    val name: String, val arabic: String, val definition: String, val explanation: String,
    val examples: List<String>, val sentence: String, val analysis: String
) : Serializable

// Read each study file once, on the same IO dispatcher as the chapter that needs it.
internal class Morphology(open: (String) -> InputStream) {
    private val glossary by lazy {
        try {
            open("morphology/grammar.tsv").bufferedReader().useLines { lines ->
                lines.filterNot { it.startsWith('#') || it.isBlank() }.map { line ->
                    val fields = line.split('\t')
                    if (fields.size != 9) throw IOException("Invalid grammar entry")
                    GrammarTerm(
                        fields[0], fields[1], fields[2], fields[3],
                        fields.subList(4, 7).toList(), fields[7], fields[8]
                    )
                }.associateBy { it.name }
            }
        } catch (_: IOException) {
            emptyMap()
        }
    }

    private fun termsFor(grammar: String?): List<GrammarTerm> =
        grammar?.split("; ")?.mapNotNull { name ->
            glossary[if (name == "Majrur") "Majrur / Isim Majrur" else name]
        }.orEmpty()

    private val byJuz = (1..5).associateWith { juz ->
        lazy {
            try {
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
                        verses.getOrPut(ref) { mutableListOf() }
                            .add(MorphologyWord(fields[1], fields[2], grammar, termsFor(grammar)))
                    }
                    verses
                }
            } catch (_: IOException) {
                // If the optional study data cannot be read, keep translation and actions available.
                emptyMap()
            }
        }
    }

    fun words(juz: Int, reference: VerseReference): List<MorphologyWord> =
        byJuz[juz]?.value?.get(reference).orEmpty()
}

package com.muttaqien.quranreader

import java.io.IOException
import java.io.InputStream

data class MorphologyWord(val arabic: String, val gloss: String, val grammar: String?)

// Read each study file once, on the same IO dispatcher as the chapter that needs it.
internal class Morphology(open: (String) -> InputStream) {
    private val byJuz = (1..2).associateWith { juz ->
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
                        verses.getOrPut(ref) { mutableListOf() }
                            .add(MorphologyWord(fields[1], fields[2], fields.getOrNull(3)))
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

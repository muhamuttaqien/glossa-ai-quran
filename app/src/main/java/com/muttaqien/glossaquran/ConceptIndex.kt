package com.muttaqien.glossaquran

import java.io.DataInputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream

/** One posting per verse, shared by all aliases. Built by tools/build_concept_search.py. */
internal class ConceptIndex private constructor(
    private val terms: Map<String, Entry>,
    private val references: List<VerseReference>,
    private val verses: List<String>
) {
    private class Entry(val label: String, val locations: IntArray)

    val semantic by lazy { SemanticIndex(terms.mapValues { it.value.locations }, references, verses) }

    fun find(key: String): List<VerseHit> {
        val term = key.replace(separators, " ").trim()
        val entry = terms[term] ?: return emptyList()
        return entry.locations.map { location ->
            val verse = location ushr 19
            val start = (location ushr 7) and 4095
            val length = location and 127
            VerseHit(references[verse], verses[verse], start until start + length, source = entry.label)
        }
    }

    companion object {
        private val separators = Regex("[^a-z0-9]+")
        fun read(source: InputStream, chapters: List<Surah>, verses: List<String>): ConceptIndex {
            val refs = chapters.flatMap { surah ->
                (1..surah.ayahCount).map { VerseReference(surah.number, it) }
            }
            require(refs.size == verses.size)
            val terms = HashMap<String, Entry>(16384)
            DataInputStream(GZIPInputStream(source.buffered()).buffered()).use { input ->
                require(input.readInt() == 1)
                val count = input.readInt()
                require(count in 1..100000)
                repeat(count) {
                    val names = input.readUTF().split('|')
                    val size = input.readUnsignedShort()
                    require(size in 1..refs.size)
                    var previous = -1
                    val locations = IntArray(size) {
                        val packed = input.readInt()
                        val verse = packed ushr 19
                        val start = (packed ushr 7) and 4095
                        val length = packed and 127
                        require(verse > previous && length > 0 && start + length <= verses[verse].length)
                        previous = verse
                        packed
                    }
                    val label = if (names.size > 1) "${names[0]} · ${names[1]}" else ""
                    val entry = Entry(label, locations)
                    for (name in names) require(terms.put(name, entry) == null)
                }
                require(input.read() == -1)
            }
            return ConceptIndex(terms, refs, verses)
        }
    }
}

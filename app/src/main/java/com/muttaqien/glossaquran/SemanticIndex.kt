package com.muttaqien.glossaquran

import java.util.PriorityQueue
import kotlin.math.sqrt
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive

/**
 * Corpus-trained sparse embeddings. Each gloss is a unit vector over the ayahs where
 * it occurs. An ayah is a set of those vectors, with offsets into the original Hafs
 * text. Query terms use the same vocabulary, including shared English/Indonesian aliases.
 * Keep the matrix sparse in both directions instead of allocating a dense model.
 */
internal class SemanticIndex(
    private val vocabulary: Map<String, IntArray>,
    private val refs: List<VerseReference>,
    private val texts: List<String>
) {
    // Aliases in ConceptIndex share the exact same postings array.
    private val vectors = vocabulary.values.distinct()
    private val rows: Array<IntArray>

    init {
        val counts = IntArray(refs.size)
        for (vector in vectors) for (location in vector) counts[location ushr 19]++
        rows = Array(refs.size) { IntArray(counts[it]) }
        vectors.forEachIndexed { term, vector ->
            for (location in vector) {
                val row = location ushr 19
                rows[row][--counts[row]] = term
            }
        }
    }

    private class Evidence(size: Int) {
        val scores = FloatArray(size)
        val spans = IntArray(size)
    }

    // Dot products between a query vector and the words in the corpus.
    // Discount chance overlap and ignore coincidences in just one or two verses.
    private fun project(vector: IntArray, job: Job): Evidence {
        val overlap = IntArray(vectors.size)
        for (location in vector) {
            for (term in rows[location ushr 19]) overlap[term]++
        }
        val evidence = Evidence(refs.size)
        for (term in vectors.indices) {
            if (term % 512 == 0) job.ensureActive()
            val other = vectors[term]
            val similarity = if (vector === other) 1f else {
                if (overlap[term] < 3) continue
                val product = vector.size.toFloat() * other.size
                val cosine = (overlap[term] - product / refs.size) / sqrt(product)
                if (cosine < 0.20f) continue
                cosine
            }
            for (location in other) {
                val row = location ushr 19
                if (similarity > evidence.scores[row]) {
                    evidence.scores[row] = similarity
                    evidence.spans[row] = location
                }
            }
        }
        return evidence
    }

    private fun embedding(word: String): IntArray? {
        vocabulary[word]?.let { return it }
        for (suffix in suffixes) {
            if (!word.endsWith(suffix)) continue
            val stem = word.dropLast(suffix.length)
            if (stem.length < 3) continue
            vocabulary[stem]?.let { return it }
            vocabulary[stem + "e"]?.let { return it }
        }
        return null
    }

    fun search(plan: SearchPlan, job: Job, literalSpan: ((Int) -> IntRange?)? = null): RankedVerses {
        job.ensureActive()
        val projections = mutableMapOf<IntArray, Evidence>()
        val best = Evidence(refs.size)
        val support = FloatArray(refs.size)
        val seen = mutableSetOf<Set<IntArray>>()
        fun add(phrase: String, weight: Float) {
            val text = phrase.lowercase().replace(nonWord, " ").trim()
            val terms = vocabulary[text]?.let { setOf(it) } ?: text.split(' ').asSequence()
                .filter { it.length > 1 && it !in stopWords }.take(6).mapNotNull(::embedding).toSet()
            if (terms.isEmpty() || !seen.add(terms)) return
            val words = terms.map { projections.getOrPut(it) { project(it, job) } }
            for (row in refs.indices) {
                if (row % 512 == 0) job.ensureActive()
                var sum = 0f
                var strongest = 0f
                var location = 0
                var matched = 0
                var first = Int.MAX_VALUE
                var end = 0
                for (word in words) {
                    val score = word.scores[row]
                    if (score <= 0f) continue
                    val span = word.spans[row]
                    val start = (span ushr 7) and 4095
                    first = minOf(first, start)
                    end = maxOf(end, start + (span and 127))
                    sum += score
                    matched++
                    if (score > strongest) {
                        location = word.spans[row]
                        strongest = score
                    }
                }
                // A modifier alone cannot satisfy a phrase. Prefer whole relationships.
                if (matched == 0 || (words.size > 1 && matched < 2)) continue
                var score = weight * sum / words.size
                if (matched > 1) {
                    // Concepts in the same short passage are stronger evidence than
                    // disconnected mentions in a long ayah. Preserve original offsets.
                    var spaces = 0
                    // A pause mark at the end of the last word is not an intervening pause.
                    var acrossPause = false
                    for (pos in first until end) {
                        val c = texts[row][pos]
                        if (c.isWhitespace()) spaces++
                        if (c in '\u06d6'..'\u06dc' && pos + 1 < end) acrossPause = true
                    }
                    if (acrossPause) score *= 0.25f
                    val gaps = (spaces + 1 - matched).coerceAtLeast(0)
                    score *= (1f + 0.30f * (matched - 1)) / (1f + gaps * 0.18f)
                    if (!acrossPause && gaps <= 2 && end - first < 128) {
                        location = (row shl 19) or (first shl 7) or (end - first)
                    }
                }
                if (score > best.scores[row]) {
                    support[row] = best.scores[row]
                    best.scores[row] = score
                    best.spans[row] = location
                } else if (score > support[row]) support[row] = score
            }
        }

        if (plan.primary.isNotEmpty()) {
            plan.primary.forEach { add(it, 1f) }
            add(plan.intent, 0.95f)
            plan.secondary.forEach { add(it, 0.74f) }
            plan.related.forEach { add(it, 0.50f) }
        }
        val matches = ArrayList<RankedVerse>()
        for (row in refs.indices) {
            if (row % 128 == 0) job.ensureActive()
            val literal = literalSpan?.invoke(row)
            // A second, independent concept can strengthen a near match.
            val score = best.scores[row] + support[row] * 0.2f
            if (literal != null) matches.add(RankedVerse(row, Float.MAX_VALUE, literal))
            else if (score >= MIN_RELEVANCE) {
                val location = best.spans[row]
                val start = (location ushr 7) and 4095
                matches.add(RankedVerse(row, score, start until start + (location and 127)))
            }
        }
        return RankedVerses(matches, refs, texts)
    }

    private companion object {
        const val MIN_RELEVANCE = 0.40f
        val nonWord = Regex("[^a-z]+")
        val suffixes = listOf("ing", "ed", "s")
        val stopWords = setOf("the", "and", "for", "from", "what", "how", "when", "those", "through",
            "during", "all", "about", "people", "ones", "with", "their", "who", "are", "one", "that",
            "why", "not", "only", "may", "his", "will", "without", "importance", "value")
    }
}

internal class RankedVerse(val row: Int, val score: Float, val span: IntRange) : Comparable<RankedVerse> {
    override fun compareTo(other: RankedVerse): Int {
        val byScore = other.score.compareTo(score)
        return if (byScore == 0) row.compareTo(other.row) else byScore
    }
}

// Linear heap construction gives an exact total. Only remove and materialize the
// next ten when LazyColumn needs them. Retain loaded rows for back navigation.
internal class RankedVerses(
    matches: List<RankedVerse>, private val refs: List<VerseReference>, private val texts: List<String>
) : AbstractList<VerseHit>() {
    private val pending = PriorityQueue(matches)
    private val loaded = mutableListOf<VerseHit>()
    private companion object { const val BATCH_SIZE = 10 }
    override val size = matches.size
    internal val loadedCount get() = loaded.size

    @Synchronized
    override fun get(index: Int): VerseHit {
        if (index !in indices) throw IndexOutOfBoundsException()
        if (index >= loaded.size) {
            val end = minOf(size, (index / BATCH_SIZE + 1) * BATCH_SIZE)
            while (loaded.size < end) {
                val next = pending.remove()
                loaded.add(VerseHit(refs[next.row], texts[next.row], next.span))
            }
        }
        return loaded[index]
    }
}

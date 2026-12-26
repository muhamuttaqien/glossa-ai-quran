package com.muttaqien.glossaquran

internal data class JuzSection(val juz: Int, val quarter: Int, val pages: IntRange)

// Reading plan for the 604-page Madinah layout. The 20-page blocks start on
// pages 2, 22, 42, …, 582. Attach the opening and closing pages to the ends.
internal val juzSections = List(30) { juzIndex ->
    List(4) { part ->
        val start = 2 + juzIndex * 20 + part * 5
        val first = if (start == 2) 1 else start
        val last = if (start == 597) 604 else start + 4
        JuzSection(juzIndex + 1, part + 1, first..last)
    }
}

private val sectionsInReadingOrder = juzSections.flatten()

internal fun juzSectionForPage(page: Int): JuzSection? =
    sectionsInReadingOrder.firstOrNull { page in it.pages }

internal enum class JuzNotice { Section, NewJuz }

/** A fresh reader starts silently. Each boundary announces only the section reached. */
internal class JuzSectionTracker {
    private var previous: JuzSection? = null

    fun enter(section: JuzSection): JuzNotice? {
        val from = previous
        previous = section
        return when {
            from == null || from == section -> null
            from.juz != section.juz && section.quarter == 1 -> JuzNotice.NewJuz
            else -> JuzNotice.Section
        }
    }
}

// Verse boundaries are distinct from the five-page reading plan above.
internal val juzStarts = listOf(
    1 to 1, 2 to 142, 2 to 253, 3 to 93, 4 to 24, 4 to 148,
    5 to 82, 6 to 111, 7 to 88, 8 to 41, 9 to 93, 11 to 6,
    12 to 53, 15 to 1, 17 to 1, 18 to 75, 21 to 1, 23 to 1,
    25 to 21, 27 to 56, 29 to 46, 33 to 31, 36 to 28, 39 to 32,
    41 to 47, 46 to 1, 51 to 31, 58 to 1, 67 to 1, 78 to 1
).map { (s, a) -> VerseReference(s, a) }

// Bundled word files use verse boundaries, independent of the translation provider.
internal fun studyJuz(reference: VerseReference): Int =
    juzStarts.indexOfLast { start ->
        start.surah < reference.surah ||
            (start.surah == reference.surah && start.ayah <= reference.ayah)
    } + 1

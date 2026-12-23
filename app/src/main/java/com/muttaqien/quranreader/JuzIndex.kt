package com.muttaqien.quranreader

internal data class JuzSection(val label: String, val pages: IntRange)

// Reading plan for the 604-page Madinah layout. The 20-page blocks start on
// pages 2, 22, 42, …, 582. Attach the opening and closing pages to the ends.
internal val juzSections = List(30) { juzIndex ->
    List(4) { part ->
        val start = 2 + juzIndex * 20 + part * 5
        val first = if (start == 2) 1 else start
        val last = if (start == 597) 604 else start + 4
        JuzSection("Juz ${juzIndex + 1}${'A' + part}", first..last)
    }
}

private val sectionsInReadingOrder = juzSections.flatten()

internal fun juzSectionForPage(page: Int): JuzSection? =
    sectionsInReadingOrder.firstOrNull { page in it.pages }

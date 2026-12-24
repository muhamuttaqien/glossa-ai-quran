package com.muttaqien.quranreader

internal fun String.searchKey(): String = buildString {
    for (c in this@searchKey.trim()) when {
        c.isDigit() -> append(c.digitToInt())
        c == 'ـ' || c.category == CharCategory.NON_SPACING_MARK -> Unit
        c in "ٱأإآ" -> append('ا')
        else -> append(c.lowercaseChar())
    }
}

internal fun Surah.matchesSearch(key: String) =
    number.toString() == key || name.searchKey().contains(key) || arabicName.searchKey().contains(key)

// Preserve printed order, but prefer a surah explicitly opened from the index or a bookmark.
internal fun List<VerseReference>.rangeOptions(selected: Int): List<VerseReference> =
    distinctBy { it.surah }.sortedBy { if (it.surah == selected) 0 else 1 }

// The index retains the last page number even while a daily preview is open.
// A shared Mushaf page can contain ayahs from more than one surah.
internal inline fun VerseReference.canUpdateProgress(
    readerOpen: Boolean, currentPage: Int, pageFor: (VerseReference) -> Int?
): Boolean = readerOpen && pageFor(this) == currentPage

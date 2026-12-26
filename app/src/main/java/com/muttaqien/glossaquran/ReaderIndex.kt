package com.muttaqien.glossaquran

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

internal data class ReadingTarget(val surah: Surah, val ayah: Int, val titleRes: Int)

// The index has loaded all 114 surahs. A saved 1:1 is already a reading position.
internal fun readingTarget(surahs: List<Surah>, lastRead: VerseReference): ReadingTarget {
    val saved = surahs.getOrNull(lastRead.surah - 1)
        ?: return ReadingTarget(surahs.first(), 1, R.string.start_reading)
    return ReadingTarget(saved, lastRead.ayah.coerceIn(1, saved.ayahCount), R.string.continue_reading)
}

internal fun String.searchKey(): String = buildString(length) {
    for (c in this@searchKey.trim()) when {
        c < '\u0080' -> append(c.lowercaseChar())
        c.isDigit() -> append(c.digitToInt())
        c == 'ـ' || c.category == CharCategory.NON_SPACING_MARK -> Unit
        c in "ٱأإآ" -> append('ا')
        else -> append(c.lowercaseChar())
    }
}

// Preserve printed order, but prefer a surah explicitly opened from the index or a bookmark.
internal fun List<VerseReference>.rangeOptions(selected: Int): List<VerseReference> =
    distinctBy { it.surah }.sortedBy { if (it.surah == selected) 0 else 1 }

// The index retains the last page number even while a daily preview is open.
// A shared Mushaf page can contain ayahs from more than one surah.
internal inline fun VerseReference.canUpdateProgress(
    readerOpen: Boolean, currentPage: Int, pageFor: (VerseReference) -> Int?
): Boolean = readerOpen && pageFor(this) == currentPage

// A partial page has a retry row before its cards. Keep it visible when the target is missing.
internal fun List<VerseReference>.translationStart(target: VerseReference, hasRetryRow: Boolean): Int {
    val index = indexOf(target)
    return if (index < 0) 0 else if (hasRetryRow) index + 1 else index
}

// A missing translation must not hide the other surahs on the same printed page.
internal suspend fun availablePageChapters(
    references: List<VerseReference>, load: suspend (Int) -> Chapter?
): Map<Int, Chapter> = coroutineScope {
    val requests = references.map { it.surah }.distinct().associateWith { number ->
        async {
            try {
                load(number)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
    }
    buildMap {
        for ((number, request) in requests) request.await()?.let { put(number, it) }
    }
}

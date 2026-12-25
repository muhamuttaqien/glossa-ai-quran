package com.muttaqien.glossaquran

internal const val AllGroups = 0
internal const val NoRequest = -1

internal data class OfflineGroup(
    val number: Int, val pages: IntRange, val surahs: IntRange, val packs: List<PagePack>
) {
    val lastJuz get() = number * 5
    val firstJuz get() = lastJuz - 4
    fun ready(saved: Set<PagePack>, translated: Set<Int>) =
        saved.containsAll(packs) && surahs.all { it in translated }
}

// A boundary may fall mid-page or mid-surah. Include the entire physical page
// and both translations for every chapter on it, sharing files between groups.
internal fun offlineGroups(
    index: MushafIndex, pageFor: (VerseReference) -> Int?, versesOn: (Int) -> List<VerseReference>
): List<OfflineGroup> {
    val starts = juzStarts.chunked(5).map { it.first() }
    return starts.mapIndexed { i, ref ->
        val first = checkNotNull(pageFor(ref))
        val last = starts.getOrNull(i + 1)?.let { next ->
            val boundary = checkNotNull(pageFor(next))
            if (versesOn(boundary).first() == next) boundary - 1 else boundary
        } ?: 604
        val chapters = versesOn(first).first().surah..versesOn(last).last().surah
        OfflineGroup(i + 1, first..last, chapters,
            index.packs.filter { it.pages.first <= last && it.pages.last >= first })
    }
}

internal fun List<OfflineGroup>.forRequest(target: Int) =
    filter { target == AllGroups || it.number == target }

internal fun List<OfflineGroup>.nextPack(
    saved: Set<PagePack>, priority: Int?
): PagePack? {
    val pending = flatMap { it.packs }.filterNot { it in saved }
    if (priority != null) {
        pending.firstOrNull { priority in it.pages }?.let { return it }
        firstOrNull { priority in it.pages }?.packs?.firstOrNull { it !in saved }?.let { return it }
    }
    return pending.firstOrNull()
}

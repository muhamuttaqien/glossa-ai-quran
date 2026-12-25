package com.muttaqien.glossaquran

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// A SharedPreferences StringSet cannot represent addition order. Track just
// the references, newest first, and leave untracked legacy entries in Mushaf order.
internal fun updatedBookmarkOrder(order: List<String>, previous: Set<String>, updated: Set<String>): List<String> =
    (updated - previous).toList() + order.filter { it in previous && it in updated }

internal fun bookmarkEntries(
    keys: Set<String>, surahs: List<Surah>, newestFirst: List<String> = emptyList()
): List<Pair<Surah, Int>> {
    val chapters = surahs.associateBy { it.number }
    val rows = keys.mapNotNull { key ->
        val number = key.substringBefore(':').toIntOrNull() ?: return@mapNotNull null
        val ayah = key.substringAfter(':', "").toIntOrNull() ?: return@mapNotNull null
        val surah = chapters[number] ?: return@mapNotNull null
        if (ayah in 1..surah.ayahCount) surah to ayah else null
    }.distinct().sortedWith(compareBy({ it.first.number }, { it.second }))
    if (newestFirst.isEmpty()) return rows
    val remaining = rows.associateByTo(linkedMapOf()) { (surah, ayah) -> "${surah.number}:$ayah" }
    return newestFirst.mapNotNull { remaining.remove(it) } + remaining.values
}

internal fun canonicalBookmarks(keys: Set<String>, surahs: List<Surah>): Set<String> =
    bookmarkEntries(keys, surahs).mapTo(linkedSetOf()) { (surah, ayah) -> "${surah.number}:$ayah" }

internal val LibraryRowMinHeight = 68.dp

@Composable
internal fun LibraryVerseRow(
    surah: Surah, ayah: Int, onClick: () -> Unit, trailing: @Composable () -> Unit
) {
    val ui = LocalUi.current
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = LibraryRowMinHeight).padding(horizontal = 22.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(surah.displayName(ui.language), fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp, lineHeight = 23.sp, color = colors.onSurface)
            val juz = studyJuz(VerseReference(surah.number, ayah))
            Text(ui(R.string.library_verse, ayah, juz), fontSize = 13.sp, lineHeight = 18.sp,
                color = colors.onSurfaceVariant)
        }
        trailing()
    }
    HorizontalDivider(Modifier.padding(horizontal = 22.dp), color = colors.outlineVariant)
}

@Composable
internal fun BookmarkRibbon() {
    val colors = MaterialTheme.colorScheme
    val tint = if (colors.background == Color.Black) Color.White else colors.onSurface
    Spacer(Modifier.size(20.dp).padding(1.dp).drawWithCache {
        val unit = size.minDimension / 20f
        val ribbon = Path().apply {
            moveTo(3f * unit, 19f * unit)
            lineTo(3f * unit, 3f * unit)
            quadraticTo(3f * unit, unit, 5f * unit, unit)
            lineTo(15f * unit, unit)
            quadraticTo(17f * unit, unit, 17f * unit, 3f * unit)
            lineTo(17f * unit, 19f * unit)
            lineTo(10f * unit, 15f * unit)
            close()
        }
        onDrawBehind { drawPath(ribbon, tint) }
    })
}

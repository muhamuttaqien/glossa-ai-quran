package com.muttaqien.glossaquran

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal fun bookmarkEntries(keys: Set<String>, surahs: List<Surah>): List<Pair<Surah, Int>> {
    val chapters = surahs.associateBy { it.number }
    return keys.mapNotNull { key ->
        val number = key.substringBefore(':').toIntOrNull() ?: return@mapNotNull null
        val ayah = key.substringAfter(':', "").toIntOrNull() ?: return@mapNotNull null
        val surah = chapters[number] ?: return@mapNotNull null
        if (ayah in 1..surah.ayahCount) surah to ayah else null
    }.distinct().sortedWith(compareBy({ it.first.number }, { it.second }))
}

internal fun canonicalBookmarks(keys: Set<String>, surahs: List<Surah>): Set<String> =
    bookmarkEntries(keys, surahs).mapTo(linkedSetOf()) { (surah, ayah) -> "${surah.number}:$ayah" }

@Composable
internal fun BookmarkList(
    bookmarks: Set<String>, surahs: List<Surah>, modifier: Modifier,
    readingHeader: @Composable () -> Unit, open: (Surah, Int) -> Unit
) {
    val ui = LocalUi.current
    val colors = MaterialTheme.colorScheme
    val entries = remember(bookmarks, surahs) { bookmarkEntries(bookmarks, surahs) }
    LazyColumn(modifier, contentPadding = PaddingValues(bottom = 12.dp)) {
        item("readingHeader") { readingHeader() }
        if (entries.isEmpty()) item {
            Text(ui(R.string.no_bookmarks), Modifier.padding(horizontal = 22.dp, vertical = 16.dp),
                color = colors.onSurfaceVariant)
        }
        items(entries, key = { "${it.first.number}:${it.second}" }) { (surah, ayah) ->
            LibraryVerseRow(surah, ayah, onClick = { open(surah, ayah) }) { BookmarkRibbon() }
        }
    }
}

@Composable
internal fun LibraryVerseRow(
    surah: Surah, ayah: Int, onClick: () -> Unit, trailing: @Composable () -> Unit
) {
    val ui = LocalUi.current
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 68.dp).padding(horizontal = 22.dp, vertical = 14.dp),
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
private fun BookmarkRibbon() {
    val colors = MaterialTheme.colorScheme
    val tint = if (colors.background == Color.Black) Color.White else colors.onSurface
    Spacer(Modifier.size(20.dp).drawWithCache {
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

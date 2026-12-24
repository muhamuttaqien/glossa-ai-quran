package com.muttaqien.quranreader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
internal fun ColumnScope.SurahSearch(
    repository: QuranRepository, surahs: List<Surah>, night: Boolean, language: TranslationLanguage,
    input: String, change: (String) -> Unit, open: (Surah, Int) -> Unit,
    openVerse: (VerseReference, TranslationLanguage?) -> Unit
) {
    val ui = LocalUi.current
    val focus = LocalFocusManager.current
    val query = remember(input) { SearchQuery(input) }
    val names = remember(query, surahs) { surahs.filter(query::matches) }
    val direct = query.reference(surahs)
    val lookup = query.kind == SearchKind.Translation || query.kind == SearchKind.Arabic
    val list = rememberLazyListState()
    // Loading rows can temporarily shrink the list after returning from the reader.
    var restore by remember {
        mutableStateOf((list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset)
            .takeIf { lookup && it.first > 0 })
    }
    var retry by remember { mutableIntStateOf(0) }
    var book by remember(query.kind, retry) { mutableStateOf<SearchIndex?>(null) }
    var failed by remember(query.kind, retry) { mutableStateOf(false) }
    var hits by remember(query, book, language) { mutableStateOf<List<VerseHit>?>(null) }

    // Reuse the edition load while typing, and cancel the previous scan on each edit.
    LaunchedEffect(query.kind, retry) {
        if (!lookup) return@LaunchedEffect
        if (query.kind == SearchKind.Translation) delay(350)
        try {
            book = repository.searchIndex(query.kind)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }
    LaunchedEffect(query, book, language) {
        val current = book ?: return@LaunchedEffect
        delay(100)
        val matches = withContext(Dispatchers.Default) { current.find(query, language) }
        hits = matches
        restore?.let { (index, offset) ->
            if (matches.isNotEmpty()) list.requestScrollToItem(index, offset)
            restore = null
        }
    }
    fun edit(value: String) {
        restore = null
        list.requestScrollToItem(0)
        change(value)
    }
    OutlinedTextField(
        input, onValueChange = ::edit, singleLine = true,
        placeholder = { Text(ui(R.string.search_quran), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingIcon = if (input.isEmpty()) null else ({
            IconButton(onClick = { edit("") }) {
                Icon(Icons.Filled.Close, ui(R.string.clear_search), Modifier.size(19.dp))
            }
        }),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp)
    )
    val results = hits.orEmpty()
    val loading = lookup && !failed && hits == null
    val partial = failed || book?.complete == false
    LazyColumn(Modifier.weight(1f), state = list) {
        items(names, key = { it.number }) { surah ->
            SurahRow(surah, night) { focus.clearFocus(); open(surah, 1) }
        }
        if (direct != null) item {
            SearchResult(surahs[direct.surah - 1], direct, null) { focus.clearFocus(); openVerse(direct, null) }
        }
        if (loading) item {
            Row(Modifier.padding(horizontal = 22.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(ui(if (query.kind == SearchKind.Translation && book == null) R.string.loading_translations else R.string.searching_verses), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodySmall)
            }
        }
        if (partial) item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(ui(if (failed) R.string.translation_error else R.string.search_incomplete), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { retry++ }) { Text(ui(R.string.retry)) }
            }
        }
        if (results.isNotEmpty()) {
            item {
                Text(ui(R.string.verse_matches, results.size), Modifier.padding(horizontal = 22.dp, vertical = 10.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            }
            items(results, key = { "${it.reference.surah}:${it.reference.ayah}" }) { result ->
                val ref = result.reference
                SearchResult(surahs[ref.surah - 1], ref, result) {
                    focus.clearFocus()
                    openVerse(ref, result.language)
                }
            }
        } else if (!loading && !partial && names.isEmpty() && direct == null) {
            item { Text(ui(R.string.no_search_results), Modifier.padding(22.dp)) }
        }
    }
}

@Composable
private fun SearchResult(surah: Surah, ref: VerseReference, hit: VerseHit?, onClick: () -> Unit) {
    val ui = LocalUi.current
    val palette = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 22.dp, vertical = 14.dp)) {
        Text("${surah.displayName(ui.language)}  ·  \u2066${ref.surah}:${ref.ayah}\u2069", fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold)
        if (hit != null) {
            val arabic = hit.language == null
            val sample = buildAnnotatedString {
                val start = hit.text.lastIndexOf(' ', (hit.match.first - 28).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
                val end = hit.text.indexOf(' ', hit.match.last + 85).let { if (it < 0) hit.text.length else it }
                if (start > 0) append("… ")
                val shift = length - start
                append(hit.text.substring(start, end))
                addStyle(SpanStyle(background = palette.primary.copy(alpha = 0.17f)),
                    shift + hit.match.first, shift + hit.match.last + 1)
                if (end < hit.text.length) append(" …")
            }
            Text(sample, Modifier.fillMaxWidth().padding(top = 5.dp),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = if (arabic) QuranArabicFont else null,
                    fontSize = if (arabic) 20.sp else 15.sp, lineHeight = if (arabic) 34.sp else 23.sp,
                    textDirection = if (arabic) TextDirection.Rtl else TextDirection.Ltr
                ))
            if (hit.source.isNotBlank()) Text(hit.source, Modifier.padding(top = 5.dp),
                style = MaterialTheme.typography.labelSmall, color = palette.onSurfaceVariant)
        }
    }
    HorizontalDivider(Modifier.padding(horizontal = 22.dp), color = palette.outlineVariant)
}

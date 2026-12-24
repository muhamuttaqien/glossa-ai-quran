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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import kotlinx.coroutines.withContext

@Composable
internal fun ColumnScope.SurahSearch(
    repository: QuranRepository, surahs: List<Surah>, night: Boolean, language: TranslationLanguage,
    input: String, saved: SearchResults, change: (String) -> Unit, close: () -> Unit, open: (Surah, Int) -> Unit,
    openVerse: (VerseReference, TranslationLanguage?) -> Unit
) {
    val ui = LocalUi.current
    val focus = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    var focusOnOpen by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        if (focusOnOpen) {
            requester.requestFocus()
            focusOnOpen = false
        }
    }
    val query = remember(input) { SearchQuery(input) }
    val searchNames = remember(surahs) { surahs.map(::SurahSearchName) }
    val names = remember(query, searchNames) { searchNames.filter(query::matches).map { it.surah } }
    val direct = query.reference(surahs)
    var literal by rememberSaveable { mutableStateOf(false) }
    val kind = if (query.kind == SearchKind.Translation && !literal) SearchKind.Concept else query.kind
    val lookup = kind == SearchKind.Concept || kind == SearchKind.Translation || kind == SearchKind.Arabic
    val retained = remember(saved, kind) { saved[kind] }
    val list = rememberLazyListState()
    // Loading rows can temporarily shrink the list after returning from the reader.
    var restore by remember {
        mutableStateOf((list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset)
            .takeIf { retained == null && lookup && it.first > 0 })
    }
    var retry by remember { mutableIntStateOf(0) }
    var book by remember(kind, retry) { mutableStateOf<SearchIndex?>(null) }
    var failed by remember(kind, retry) { mutableStateOf(false) }
    var fetching by remember(kind, retry) { mutableStateOf(lookup) }
    var hits by remember(saved, kind) { mutableStateOf(retained) }

    // Reuse the edition load while typing, and cancel the previous scan on each edit.
    LaunchedEffect(kind, retry) {
        if (!lookup) return@LaunchedEffect
        try {
            repository.searchIndexes(kind).collect { book = it }
            fetching = false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
            fetching = false
        }
    }
    LaunchedEffect(query, kind, book, language) {
        if (retained != null) return@LaunchedEffect
        val current = book ?: return@LaunchedEffect
        val matches = withContext(Dispatchers.Default) { current.find(query, language) }
        saved.retain(kind, current, matches)
        hits = matches
        if (current.complete || !fetching) restore?.let { (index, offset) ->
            if (matches.isNotEmpty()) list.requestScrollToItem(index, offset)
            restore = null
        }
    }
    fun edit(value: String) {
        restore = null
        list.requestScrollToItem(0)
        change(value)
    }
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { focus.clearFocus(); close() }) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, ui(R.string.back))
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
            modifier = Modifier.weight(1f).focusRequester(requester)
        )
    }
    if (query.kind == SearchKind.Translation) {
        ReaderTabs(listOf(R.string.arabic, R.string.translation), if (literal) 1 else 0) { tab ->
            if (literal != (tab == 1)) {
                restore = null
                list.requestScrollToItem(0)
                literal = tab == 1
            }
        }
    }
    val results = hits.orEmpty()
    val loading = lookup && !failed && (hits == null || (fetching && book?.complete == false))
    val partial = failed || (!fetching && book?.complete == false)
    LazyColumn(Modifier.weight(1f), state = list) {
        items(names, key = { it.number }) { surah ->
            SurahRow(surah, night) { focus.clearFocus(); open(surah, 1) }
        }
        if (direct != null) item {
            SearchResult(surahs[direct.surah - 1], direct, null) { focus.clearFocus(); openVerse(direct, null) }
        }
        if (loading && results.isEmpty()) item {
            Row(Modifier.padding(horizontal = 22.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(ui(if (kind == SearchKind.Translation && book == null) R.string.loading_translations else R.string.searching_verses), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodySmall)
            }
        }
        if (partial) item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(ui(when {
                    kind == SearchKind.Concept || kind == SearchKind.Arabic -> R.string.arabic_search_error
                    failed -> R.string.translation_error
                    else -> R.string.search_incomplete
                }), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { retry++ }) { Text(ui(R.string.retry)) }
            }
        }
        if (results.isNotEmpty()) {
            item {
                Row(Modifier.padding(horizontal = 22.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(ui(R.string.verse_matches, results.size), color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium)
                    if (loading) CircularProgressIndicator(Modifier.padding(start = 10.dp).size(14.dp), strokeWidth = 2.dp)
                }
            }
            items(results, key = { "${it.reference.surah}:${it.reference.ayah}" }) { result ->
                val ref = result.reference
                SearchResult(surahs[ref.surah - 1], ref, result) {
                    focus.clearFocus()
                    openVerse(ref, result.language)
                }
            }
        } else if (!loading && !partial && names.isEmpty() && direct == null) {
            item {
                val message = if (kind == SearchKind.Concept) R.string.no_arabic_match else R.string.no_search_results
                Text(ui(message), Modifier.padding(22.dp))
            }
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

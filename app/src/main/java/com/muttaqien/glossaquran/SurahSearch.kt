package com.muttaqien.glossaquran

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext

@Composable
internal fun ColumnScope.SurahSearch(
    repository: QuranRepository, luna: LunaAccess, surahs: List<Surah>, language: TranslationLanguage,
    input: String, saved: SearchResults, change: (String) -> Unit, close: () -> Unit, open: (Surah, Int) -> Unit,
    openVerse: (VerseReference, TranslationLanguage?) -> Unit
) {
    val ui = LocalUi.current
    val focus = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var field by remember { mutableStateOf(TextFieldValue(input, TextRange(input.length))) }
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
    var ai by rememberSaveable { mutableStateOf(false) }
    // Only an explicit submission starts work. Restoring results cannot bill or navigate again.
    var pending by remember(saved) { mutableStateOf<String?>(null) }
    var answer by remember(saved) { mutableStateOf(saved.ayahMatches) }
    var notice by remember(saved, ai) { mutableStateOf<UiMessage?>(null) }
    val kind = when {
        ai -> SearchKind.Names // No live scans or translation downloads in AI mode.
        query.kind == SearchKind.Translation && !literal -> SearchKind.Concept
        else -> query.kind
    }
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

    LaunchedEffect(repository, ai) {
        if (!ai) repository.prepareLocalSearch()
    }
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
    LaunchedEffect(saved, query, kind, book, language) {
        if (retained != null) return@LaunchedEffect
        val current = book ?: return@LaunchedEffect
        val matches = withContext(Dispatchers.Default) { current.find(query, language, coroutineContext.job) }
        saved.retain(kind, current, matches)
        hits = matches
        if (current.complete || !fetching) restore?.let { (index, offset) ->
            if (matches.isNotEmpty()) list.requestScrollToItem(index, offset)
            restore = null
        }
    }
    LaunchedEffect(pending, saved) {
        val text = pending ?: return@LaunchedEffect
        try {
            val matches = repository.findAyahs(text, luna.client)
            if (pending != text) return@LaunchedEffect
            saved.ayahMatches = matches
            answer = matches
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (pending == text) notice = ayahSearchNotice(e)
        } finally {
            if (pending == text) pending = null
        }
    }
    fun edit(value: TextFieldValue) {
        // Keep accidental credential pastes out of the saved search field.
        if (value.text.length >= 19 && looksLikeApiKey(cleanSearchInput(value.text))) {
            pending = null
            notice = UiMessage(R.string.enter_key_settings)
            return
        }
        val changed = value.text != field.text
        field = value
        if (!changed) return
        pending = null
        restore = null
        list.requestScrollToItem(0)
        change(value.text)
    }
    fun submit() {
        focus.clearFocus()
        if (!ai || pending != null || input.isBlank()) return
        val text = cleanSearchInput(input)
        notice = when {
            text.isBlank() -> UiMessage(R.string.no_search_results)
            looksLikeApiKey(text) -> UiMessage(R.string.enter_key_settings)
            text.length > MAX_AYAH_QUERY -> UiMessage(R.string.ayah_query_limit, MAX_AYAH_QUERY)
            else -> null
        }
        if (notice == null) {
            list.requestScrollToItem(0)
            pending = text
        }
    }
    DarkHeader {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            BackButton(ui(R.string.back)) { pending = null; focus.clearFocus(); close() }
            OutlinedTextField(
                field, onValueChange = ::edit, singleLine = true,
                placeholder = {
                    Text(ui(if (ai) R.string.ask_ayah else R.string.search_quran),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                leadingIcon = {
                    IconToggleButton(checked = ai, onCheckedChange = {
                        pending = null
                        restore = null
                        list.requestScrollToItem(0)
                        ai = it
                    }, modifier = Modifier.semantics { contentDescription = ui(R.string.ai_search) }) {
                        GlossaGlyph(if (ai) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                trailingIcon = if (input.isEmpty()) null else ({
                    Row {
                        IconButton(onClick = { edit(TextFieldValue()) }) {
                            Icon(Icons.Filled.Close, ui(R.string.clear_search), Modifier.size(19.dp))
                        }
                        if (ai) IconButton(onClick = ::submit, enabled = pending == null && input.isNotBlank()) {
                            Icon(Icons.Filled.Search, ui(R.string.ai_search), Modifier.size(21.dp))
                        }
                    }
                }),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit() }),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).focusRequester(requester)
            )
        }
    }
    if (ai) {
        val localOnly = if (luna.selection == AiSelection.Glossa && !luna.configured) {
            if (luna.hasEndpoint) R.string.glossa_login else R.string.glossa_local
        } else R.string.ai_search_off
        val error = notice
        val matches = answer
        val results = matches?.hits
        val localReason = matches?.localReason
        val padding = Modifier.padding(horizontal = 22.dp, vertical = 8.dp)
        val message = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).then(padding)
        when {
            pending != null -> Row(padding, verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(ui(R.string.searching_verses), Modifier.padding(start = 12.dp).weight(1f))
                TextButton(onClick = { pending = null }) { Text(ui(R.string.cancel)) }
            }
            error?.id == R.string.setup_prompt -> Column(message, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(ui(R.string.no_search_results))
                Text(ui(localOnly), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            error != null -> Text(ui(error), message, color = MaterialTheme.colorScheme.error)
            results == null && luna.enabled -> {
                val example = ui(R.string.ai_search_example)
                val hint = ui(R.string.ai_search_hint, example)
                val linkStyle = TextLinkStyles(style = SpanStyle(
                    color = MaterialTheme.colorScheme.onSurface, textDecoration = TextDecoration.Underline
                ))
                Text(searchExampleHint(hint, example, linkStyle) {
                    edit(it)
                    requester.requestFocus()
                    keyboard?.show()
                }, message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            results == null -> Text(ui(localOnly), message,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            results.isEmpty() -> Text(ui(R.string.no_search_results), message)
            else -> LazyColumn(Modifier.weight(1f), state = list) {
                item {
                    if (localReason != null) {
                        val reason = when (localReason.id) {
                            R.string.setup_prompt -> ui(localOnly)
                            R.string.ai_search_failed, R.string.ai_search_incomplete,
                            R.string.ai_search_limit -> ui(R.string.ai_search_local_fallback)
                            else -> ui(localReason)
                        }
                        Text(reason, padding, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(padding) {
                        Text(ui(matches.label, results.size), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (matches.showSemanticOrder) {
                            Text(ui(R.string.semantic_order), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                // Index keys avoid reading future batches during Compose key lookup.
                items(results.size) { index ->
                    val result = results[index]
                    val ref = result.reference
                    SearchResult(surahs[ref.surah - 1], ref, result) {
                        focus.clearFocus()
                        openVerse(ref, result.language)
                    }
                }
            }
        }
        return
    }
    if (query.kind == SearchKind.Translation) {
        DarkHeader {
            ReaderTabs(listOf(R.string.arabic, R.string.translation), if (literal) 1 else 0) { tab ->
                if (literal != (tab == 1)) {
                    restore = null
                    list.requestScrollToItem(0)
                    literal = tab == 1
                }
            }
        }
    }
    val results = hits.orEmpty()
    val loading = lookup && !failed && (hits == null || (fetching && book?.complete == false))
    val partial = failed || (!fetching && book?.complete == false)
    LazyColumn(Modifier.weight(1f), state = list) {
        items(names, key = { it.number }) { surah ->
            SurahRow(surah) { focus.clearFocus(); open(surah, 1) }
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

internal fun searchExampleHint(
    hint: String, example: String, style: TextLinkStyles, fill: (TextFieldValue) -> Unit
) = buildAnnotatedString {
    append(hint)
    val start = hint.indexOf(example)
    if (start >= 0 && example.isNotEmpty()) {
        addLink(LinkAnnotation.Clickable("search_example", style) {
            fill(TextFieldValue(example, TextRange(example.length)))
        }, start, start + example.length)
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
                if (!hit.match.isEmpty()) addStyle(SpanStyle(background = palette.primary.copy(alpha = 0.17f)),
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

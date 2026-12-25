package com.muttaqien.glossaquran

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.animateColorAsState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class LibrarySection(val label: Int) {
    Notes(R.string.notes), Bookmarks(R.string.bookmark_settings)
}

// Only reserve space when a partially scrolled header would otherwise jump
// as a longer section gives way to a shorter one.
internal fun libraryBodyMinimumPx(availableHeight: Int, headerOffset: Int, headerHeight: Int): Int =
    if (headerOffset >= 0) 0 else (availableHeight - (headerHeight + headerOffset)).coerceAtLeast(0)

private val selectedVerseSaver = listSaver<VerseReference?, Int>(
    save = { if (it == null) emptyList() else listOf(it.surah, it.ayah) },
    restore = { VerseReference(it[0], it[1]) }
)

private data class NoteDraft(val id: String, val title: String, val body: String)

private val draftSaver = listSaver<NoteDraft?, String>(
    save = { if (it == null) emptyList() else listOf(it.id, it.title, it.body) },
    restore = { NoteDraft(it[0], it[1], it[2]) }
)

@Composable
internal fun LibraryPage(
    notes: StudyNotes, bookmarks: Set<String>, surahs: List<Surah>, settings: AppPreferences, modifier: Modifier,
    readingHeader: @Composable () -> Unit, open: (Surah, Int) -> Unit
) {
    var section by rememberSaveable { mutableStateOf(LibrarySection.Notes) }
    val listState = rememberLazyListState()
    var minimumBody by remember { mutableStateOf(0.dp) }
    val revision by notes.revision.collectAsState()
    var selected by rememberSaveable(stateSaver = selectedVerseSaver) { mutableStateOf<VerseReference?>(null) }
    val ref = selected
    var retry by remember { mutableIntStateOf(0) }
    var groups by remember { mutableStateOf<List<NoteGroup>?>(null) }
    var entries by remember(ref) { mutableStateOf<List<StudyNote>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(section, ref, revision, retry) {
        if (section != LibrarySection.Notes) return@LaunchedEffect
        failed = false
        try {
            if (ref == null) groups = notes.groups()
            else {
                entries = notes.forVerse(ref)
                if (entries.isNullOrEmpty()) {
                    groups = null
                    selected = null
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    if (ref != null) {
        // Keep the draft and pending write alive when a card scrolls out of composition.
        val state = rememberLazyListState()
        val scope = rememberCoroutineScope()
        var draft by rememberSaveable(ref, stateSaver = draftSaver) { mutableStateOf<NoteDraft?>(null) }
        var saving by remember { mutableStateOf(false) }
        var saveFailed by remember { mutableStateOf(false) }
        fun changeDraft(value: NoteDraft?) {
            draft = value
            saveFailed = false
        }
        fun save(note: StudyNote, heading: String) {
            val edit = draft ?: return
            if (saving || edit.id != note.id) return
            saving = true
            scope.launch {
                try {
                    notes.update(note.edited(heading, edit.title, edit.body))
                    changeDraft(null)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    saveFailed = true
                } finally {
                    saving = false
                }
            }
        }
        BackHandler {
            if (!saving) {
                if (draft != null) changeDraft(null) else selected = null
            }
        }
        Column(modifier.fillMaxWidth()) {
            if (failed) NotesRetry { retry++ }
            else if (entries == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else LazyColumn(state = state, contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(entries.orEmpty(), key = { it.id }) { note ->
                    val chapter = surahs[note.ref.surah - 1]
                    NoteCard(note, notes, chapter, draft, saving, saveFailed,
                        change = ::changeDraft, save = { save(note, it) }) { open(chapter, note.ref.ayah) }
                }
            }
        }
        return
    }
    // Measuring just a header and a loading row would discard a restored list position.
    val restoringScroll by remember(listState) {
        derivedStateOf {
            listState.layoutInfo.totalItemsCount == 0 &&
                (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)
        }
    }
    if (section == LibrarySection.Notes && groups == null && !failed && restoringScroll) {
        Box(modifier.fillMaxWidth()) { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        return
    }
    val ui = LocalUi.current
    val density = LocalDensity.current
    val sort = settings.librarySort
    val newestFirst = if (sort == LibrarySort.DateAdded) settings.bookmarkOrder else emptyList()
    val saved = remember(bookmarks, surahs, newestFirst) { bookmarkEntries(bookmarks, surahs, newestFirst) }
    val noteGroups = remember(groups, sort) { groups?.orderedBy(sort) }
    // Both sections share the same scrolling header, just like Surah and Juz.
    LazyColumn(modifier.fillMaxWidth(), state = listState, contentPadding = PaddingValues(bottom = 12.dp)) {
        item("readingHeader") {
            Column {
                readingHeader()
                LibraryFilter(section, sort, settings::chooseLibrarySort) { next ->
                    if (next != section) {
                        val layout = listState.layoutInfo
                        val header = layout.visibleItemsInfo.firstOrNull { it.key == "readingHeader" }
                        minimumBody = if (header == null) 0.dp else with(density) {
                            libraryBodyMinimumPx(
                                layout.viewportEndOffset - layout.afterContentPadding, header.offset, header.size
                            ).toDp()
                        }
                        section = next
                    }
                }
            }
        }
        when (section) {
            LibrarySection.Notes -> libraryRows(
                if (failed) emptyList() else noteGroups.orEmpty(), minimumBody,
                key = { it.ref.surah * 1000 + it.ref.ayah },
                empty = {
                    when {
                        failed -> NotesRetry { retry++ }
                        noteGroups == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        else -> EmptyLibrary(ui(R.string.no_notes))
                    }
                }
            ) { group ->
                val verse = group.ref
                LibraryVerseRow(surahs[verse.surah - 1], verse.ayah, onClick = { selected = verse }) {
                    Text(
                        String.format(Locale.forLanguageTag(ui.language.tag), "%d", group.count),
                        Modifier.clearAndSetSemantics { text = AnnotatedString(ui(R.string.notes_count, group.count)) },
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    NextChevron()
                }
            }
            LibrarySection.Bookmarks -> libraryRows(
                saved, minimumBody, key = { "${it.first.number}:${it.second}" },
                empty = { EmptyLibrary(ui(R.string.no_bookmarks)) }
            ) { (surah, ayah) ->
                LibraryVerseRow(surah, ayah, onClick = { open(surah, ayah) }) { BookmarkRibbon() }
            }
        }
    }
}

// Only group rows that fit within one viewport. Long lists stay lazy.
private fun <T> LazyListScope.libraryRows(
    rows: List<T>, minimumBody: Dp, key: (T) -> Any,
    empty: @Composable () -> Unit, row: @Composable (T) -> Unit
) {
    if (rows.isEmpty() || LibraryRowMinHeight * rows.size < minimumBody) {
        item {
            Column(Modifier.fillMaxWidth().heightIn(min = minimumBody)) {
                if (rows.isEmpty()) empty() else rows.forEach { row(it) }
            }
        }
    } else {
        items(rows, key = key) { row(it) }
    }
}

@Composable
private fun EmptyLibrary(message: String) {
    Text(message, Modifier.padding(horizontal = 22.dp, vertical = 16.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun LibraryFilter(
    selected: LibrarySection, sort: LibrarySort, onSort: (LibrarySort) -> Unit, onSelect: (LibrarySection) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 18.dp, end = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        LibrarySections(selected, onSelect, Modifier.weight(1f))
        LibrarySortMenu(sort, onSort)
    }
}

@Composable
private fun LibrarySortMenu(sort: LibrarySort, onSort: (LibrarySort) -> Unit) {
    val ui = LocalUi.current
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.semantics {
                contentDescription = ui(R.string.library_sort)
                stateDescription = ui(sort.label)
            }
        ) {
            Canvas(Modifier.size(20.dp)) {
                val stroke = 1.8.dp.toPx()
                for (i in 0..2) {
                    val y = size.height * (0.24f + i * 0.26f)
                    drawLine(tint, Offset(stroke, y), Offset(size.width * (0.91f - i * 0.22f), y),
                        strokeWidth = stroke, cap = StrokeCap.Round)
                }
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            LibrarySort.entries.forEach { option ->
                val active = option == sort
                ChoiceMenuItem(active,
                    text = { Text(ui(option.label)) },
                    onClick = {
                        expanded = false
                        if (!active) onSort(option)
                    }
                )
            }
        }
    }
}

@Composable
private fun LibrarySections(selected: LibrarySection, onSelect: (LibrarySection) -> Unit, modifier: Modifier) {
    val ui = LocalUi.current
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium)
    val sections = LibrarySection.entries
    BoxWithConstraints(modifier) {
        // Keep each label whole, including when the system text size is enlarged.
        val inline = labelsFit(sections.map { ui(it.label) }, style, (maxWidth - 6.dp) / 2 - 16.dp)
        val shape = RoundedCornerShape(24.dp)
        val group = Modifier.fillMaxWidth().background(colors.surfaceVariant, RoundedCornerShape(27.dp))
            .padding(3.dp).selectableGroup()
        val option: @Composable (LibrarySection, Modifier) -> Unit = { section, slot ->
            val active = selected == section
            val fill by animateColorAsState(
                if (active) colors.surfaceBright else colors.surfaceBright.copy(alpha = 0f),
                label = "Library selection"
            )
            Text(
                ui(section.label),
                slot.clip(shape)
                    .background(fill)
                    .selectable(active, role = Role.RadioButton) { onSelect(section) }
                    .heightIn(min = 48.dp).wrapContentHeight().padding(horizontal = 8.dp, vertical = 6.dp),
                color = if (active) colors.onSurface else colors.onSurfaceVariant,
                style = style,
                textAlign = TextAlign.Center
            )
        }
        if (inline) {
            // Row mirrors in Arabic. Keep Notes physically on the left in every locale.
            val order = if (LocalLayoutDirection.current == LayoutDirection.Rtl) sections.asReversed() else sections
            Row(group.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                order.forEach { option(it, Modifier.weight(1f).fillMaxHeight()) }
            }
        } else {
            Column(group) { sections.forEach { option(it, Modifier.fillMaxWidth()) } }
        }
    }
}

@Composable
internal fun NotesRetry(retry: () -> Unit) {
    val ui = LocalUi.current
    Text(ui(R.string.note_error), Modifier.padding(16.dp))
    TextButton(onClick = retry) { Text(ui(R.string.retry)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteCard(
    note: StudyNote, notes: StudyNotes, surah: Surah, draft: NoteDraft?, saving: Boolean, saveFailed: Boolean,
    change: (NoteDraft?) -> Unit, save: (String) -> Unit, read: () -> Unit
) {
    val ui = LocalUi.current
    val topic = remember(note.title, surah) { note.topic(surah) }
    val heading = topic.ifBlank { ui(R.string.note_fallback) }
    val body = remember(note.body, note.sources) { note.body.withoutSourceLabels(note.sources) }
    val scope = rememberCoroutineScope()
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    val edit = draft?.takeIf { it.id == note.id }
    var remove by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(16.dp), color = colors.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 16.dp)) {
            if (edit != null) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(edit.title, { if (it.length <= 100) change(edit.copy(title = it)) },
                        modifier = Modifier.fillMaxWidth(), label = { Text(ui(R.string.note_title)) },
                        textStyle = type.titleMedium.copy(textDirection = TextDirection.Content),
                        singleLine = true, enabled = !saving)
                    OutlinedTextField(edit.body, { if (it.length <= 16000) change(edit.copy(body = it)) },
                        modifier = Modifier.fillMaxWidth(), label = { Text(ui(R.string.notes)) },
                        textStyle = type.bodyLarge.copy(textDirection = TextDirection.Content),
                        minLines = 4, maxLines = 10, enabled = !saving)
                    if (saveFailed) Text(ui(R.string.note_error), color = colors.error)
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(enabled = !saving, onClick = { change(null) }) {
                            Text(ui(R.string.cancel), color = colors.onSurfaceVariant)
                        }
                        TextButton(enabled = !saving && validNoteText(edit.title, edit.body),
                            onClick = { save(heading) }) { Text(ui(R.string.save)) }
                    }
                }
                return@Column
            }
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(heading, Modifier.weight(1f), style = type.titleMedium.copy(textDirection = TextDirection.Content),
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (draft == null) Box {
                    MenuButton(ui(R.string.note_actions)) { menu = true }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(ui(R.string.note_edit)) }, onClick = {
                            menu = false
                            change(NoteDraft(note.id, heading, body))
                        })
                        DropdownMenuItem(text = { Text(ui(R.string.note_delete)) }, onClick = {
                            menu = false
                            remove = true
                        })
                        DropdownMenuItem(text = { Text(ui(R.string.note_read), color = colors.primary) }, onClick = {
                            menu = false
                            read()
                        })
                    }
                }
            }
            Column(Modifier.padding(horizontal = 18.dp)) {
                HorizontalDivider(Modifier.padding(top = 4.dp, bottom = 12.dp), color = colors.outlineVariant)
                LunaAnswer(body)
                TafsirSources(note.sources, original = true)
            }
        }
    }
    if (remove) {
        var busy by remember { mutableStateOf(false) }
        var failed by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!busy) remove = false },
            title = { Text(ui(R.string.note_confirm)) },
            text = {
                Column {
                    Text(heading)
                    if (failed) Text(ui(R.string.note_error), color = colors.error)
                }
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    busy = true
                    scope.launch {
                        try {
                            notes.remove(note)
                            remove = false
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            failed = true
                        } finally { busy = false }
                    }
                }) { Text(ui(R.string.note_delete), color = colors.onSurface) }
            },
            dismissButton = {
                TextButton(enabled = !busy, onClick = { remove = false }) { Text(ui(R.string.cancel)) }
            }
        )
    }
}

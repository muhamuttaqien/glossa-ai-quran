package com.muttaqien.glossaquran

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun LibraryPage(
    notes: StudyNotes, bookmarks: Set<String>, surahs: List<Surah>, modifier: Modifier,
    readingHeader: @Composable () -> Unit, open: (Surah, Int) -> Unit
) {
    val ui = LocalUi.current
    val colors = MaterialTheme.colorScheme
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val lists = rememberSaveableStateHolder()
    val header: @Composable () -> Unit = {
        Column {
            readingHeader()
            LibraryFilter(tab) { tab = it }
        }
    }
    val revision by notes.revision.collectAsState()
    var selected by remember { mutableStateOf<VerseReference?>(null) }
    val ref = selected
    var retry by remember { mutableIntStateOf(0) }
    var groups by remember { mutableStateOf<List<NoteGroup>?>(null) }
    var entries by remember(ref) { mutableStateOf<List<StudyNote>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(tab, ref, revision, retry) {
        if (tab != 1) return@LaunchedEffect
        failed = false
        try {
            if (ref == null) groups = notes.groups()
            else {
                entries = notes.forVerse(ref)
                if (entries.isNullOrEmpty()) selected = null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    BackHandler(ref != null) { selected = null }
    if (ref != null) {
        Column(modifier.fillMaxWidth()) {
            if (failed) NotesRetry { retry++ }
            else if (entries == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(entries.orEmpty(), key = { it.id }) { note ->
                    val chapter = surahs[note.ref.surah - 1]
                    NoteCard(note, notes, chapter) { open(chapter, note.ref.ayah) }
                }
            }
        }
        return
    }
    lists.SaveableStateProvider(tab) {
        if (tab == 0) BookmarkList(bookmarks, surahs, modifier, header, open)
        else LazyColumn(modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 12.dp)) {
            item("readingHeader") { header() }
            if (failed) item { NotesRetry { retry++ } }
            else if (groups == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            else if (groups.isNullOrEmpty()) item {
                Text(ui(R.string.no_notes), Modifier.padding(horizontal = 22.dp, vertical = 16.dp),
                    color = colors.onSurfaceVariant)
            }
            items(groups.orEmpty(), key = { it.ref.surah * 1000 + it.ref.ayah }) { group ->
                val verse = group.ref
                LibraryVerseRow(surahs[verse.surah - 1], verse.ayah, onClick = { selected = verse }) {
                    Text(
                        String.format(Locale.forLanguageTag(ui.language.tag), "%d", group.count),
                        Modifier.clearAndSetSemantics { text = AnnotatedString(ui(R.string.notes_count, group.count)) },
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant
                    )
                    NextChevron()
                }
            }
        }
    }
}

@Composable
private fun LibraryFilter(selected: Int, onSelect: (Int) -> Unit) {
    val ui = LocalUi.current
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 6.dp)
            .background(colors.surfaceVariant, shape).padding(3.dp).selectableGroup(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf(R.string.bookmark_settings, R.string.notes).forEachIndexed { index, label ->
            val active = selected == index
            Text(
                ui(label),
                Modifier.weight(1f).clip(shape)
                    .background(if (active) colors.surfaceBright else Color.Transparent)
                    .selectable(active, role = Role.RadioButton) { onSelect(index) }
                    .heightIn(min = 48.dp).wrapContentHeight().padding(horizontal = 8.dp, vertical = 6.dp),
                color = if (active) colors.onSurface else colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun NotesRetry(retry: () -> Unit) {
    val ui = LocalUi.current
    Text(ui(R.string.note_error), Modifier.padding(16.dp))
    TextButton(onClick = retry) { Text(ui(R.string.retry)) }
}

@Composable
private fun NoteCard(note: StudyNote, notes: StudyNotes, surah: Surah, read: () -> Unit) {
    val ui = LocalUi.current
    val topic = remember(note.title, surah) { note.topic(surah) }
    val heading = topic.ifBlank { ui(R.string.note_fallback) }
    val scope = rememberCoroutineScope()
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf(false) }
    var remove by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(16.dp), color = colors.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(heading, Modifier.weight(1f), style = type.titleMedium.copy(textDirection = TextDirection.Content),
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box {
                    MenuButton(ui(R.string.note_actions)) { menu = true }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(ui(R.string.note_edit)) }, onClick = {
                            menu = false
                            edit = true
                        })
                        DropdownMenuItem(text = { Text(ui(R.string.note_delete), color = colors.error) }, onClick = {
                            menu = false
                            remove = true
                        })
                        DropdownMenuItem(text = { Text(ui(R.string.note_read)) }, onClick = {
                            menu = false
                            read()
                        })
                    }
                }
            }
            Column(Modifier.padding(horizontal = 18.dp)) {
                HorizontalDivider(Modifier.padding(top = 4.dp, bottom = 12.dp), color = colors.outlineVariant)
                LunaAnswer(note.body)
            }
        }
    }
    if (edit || remove) {
        var title by remember { mutableStateOf(heading) }
        var body by remember { mutableStateOf(note.body) }
        var busy by remember { mutableStateOf(false) }
        var failed by remember { mutableStateOf(false) }
        fun close() { edit = false; remove = false }
        AlertDialog(
            onDismissRequest = { if (!busy) close() },
            title = { Text(ui(if (remove) R.string.note_confirm else R.string.note_edit)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (remove) Text(heading) else {
                        OutlinedTextField(title, { if (it.length <= 100) title = it },
                            label = { Text(ui(R.string.note_title)) }, singleLine = true, enabled = !busy)
                        OutlinedTextField(body, { if (it.length <= 16000) body = it },
                            label = { Text(ui(R.string.notes)) }, minLines = 4, maxLines = 10, enabled = !busy)
                    }
                    if (failed) Text(ui(R.string.note_error), color = colors.error)
                }
            },
            confirmButton = {
                TextButton(enabled = !busy && (remove || validNoteText(title, body)), onClick = {
                    busy = true
                    scope.launch {
                        try {
                            if (remove) notes.remove(note)
                            else {
                                val savedTitle = if (title == heading) note.title else title.trim()
                                notes.update(note.copy(title = savedTitle, body = body.trim()))
                            }
                            close()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            failed = true
                        } finally { busy = false }
                    }
                }) { Text(ui(if (remove) R.string.note_delete else R.string.save)) }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = ::close) { Text(ui(R.string.cancel)) } }
        )
    }
}

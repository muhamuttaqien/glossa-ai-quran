package com.muttaqien.glossaquran

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream

internal object BookmarkBackup {
    private const val HEADER = "Glossa AI Quran bookmarks v1"
    private val reference = Regex("([1-9][0-9]{0,2}):([1-9][0-9]{0,2})")

    // v1 readers already accept references in any order. Keep the newest entries
    // first so restoring a new backup also restores their relative order.
    fun encode(keys: Set<String>, newestFirst: List<String> = emptyList()): ByteArray = buildString {
        appendLine(HEADER)
        val remaining = keys.toMutableSet()
        newestFirst.forEach { if (remaining.remove(it)) appendLine(it) }
        remaining.sortedWith(compareBy({ it.substringBefore(':').toInt() }, { it.substringAfter(':').toInt() }))
            .forEach { appendLine(it) }
        appendLine("End ${keys.size}")
    }.toByteArray()

    fun read(input: InputStream, chapters: List<Surah>): Set<String> {
        // Even 6,236 references with CRLF line endings fit in 64 KiB.
        val buffer = ByteArray(65537)
        var size = 0
        while (size < buffer.size) {
            val count = input.read(buffer, size, buffer.size - size)
            if (count < 0) break
            require(count > 0)
            size += count
        }
        require(size < buffer.size)
        val lines = buffer.decodeToString(0, size, throwOnInvalidSequence = true)
            .removeSuffix("\n").removeSuffix("\r").lines()
        require(lines.size in 2..6238 && lines.first() == HEADER && lines.last() == "End ${lines.size - 2}")
        return lines.subList(1, lines.lastIndex).mapTo(linkedSetOf()) { key ->
            val match = requireNotNull(reference.matchEntire(key))
            val surah = requireNotNull(chapters.getOrNull(match.groupValues[1].toInt() - 1))
            require(match.groupValues[2].toInt() in 1..surah.ayahCount)
            key
        }.also { require(it.size == lines.size - 2) }
    }
}

@Composable
internal fun BookmarkActions(
    repository: QuranRepository, bookmarks: Set<String>, newestFirst: List<String>,
    clear: (Set<String>) -> Unit, merge: (Set<String>) -> Int
) {
    BackupActions(R.string.bookmark_backup, R.string.bookmark_restore, "Glossa-bookmarks.txt",
        uiHint = LocalUi.current(R.string.bookmark_hint, bookmarks.size),
        clearLabel = R.string.bookmark_clear, count = bookmarks.size, clear = { clear(bookmarks) },
        export = { output ->
            output.write(BookmarkBackup.encode(bookmarks, newestFirst))
            UiMessage(R.string.bookmark_saved, bookmarks.size)
        },
        restore = { input ->
            val imported = BookmarkBackup.read(input, repository.surahs())
            UiMessage(R.string.bookmark_added, withContext(Dispatchers.Main) { merge(imported) })
        })
}

@Composable
internal fun NoteBackupActions(repository: QuranRepository, notes: StudyNotes) {
    val revision by notes.revision.collectAsState()
    var retry by remember { mutableIntStateOf(0) }
    var inventory by remember(notes, revision, retry) { mutableStateOf<NoteInventory?>(null) }
    var failed by remember(notes, revision, retry) { mutableStateOf(false) }
    LaunchedEffect(notes, revision, retry) {
        try {
            inventory = notes.inventory()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    if (failed) NotesRetry { retry++ }
    val current = inventory
    BackupActions(R.string.notes_backup, R.string.notes_restore, "Glossa-notes.txt",
        uiHint = LocalUi.current(R.string.notes_backup_hint),
        clearLabel = R.string.notes_clear, count = current?.count, clear = { notes.clear(checkNotNull(current)) },
        export = { UiMessage(R.string.notes_saved, notes.export(it)) },
        restore = { UiMessage(R.string.notes_added, notes.restore(it, repository.surahs())) })
}

@Composable
private fun BackupActions(
    exportLabel: Int, restoreLabel: Int, fileName: String,
    uiHint: String, clearLabel: Int, count: Int?, clear: suspend () -> Unit,
    export: suspend (java.io.OutputStream) -> UiMessage, restore: suspend (InputStream) -> UiMessage
) {
    val context = LocalContext.current
    val ui = LocalUi.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    fun notify(message: String) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    var confirming by remember(count) { mutableStateOf(false) }
    fun perform(error: Int = R.string.bookmark_file_error, block: suspend () -> String) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                notify(block())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                notify(ui(error))
            } finally {
                busy = false
            }
        }
    }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) perform {
            val message = withContext(Dispatchers.IO) {
                requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { export(it) }
            }
            ui(message)
        }
    }
    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) perform {
            val message = withContext(Dispatchers.IO) {
                requireNotNull(context.contentResolver.openInputStream(uri)).use { restore(it) }
            }
            ui(message)
        }
    }
    fun pick(action: () -> Unit) {
        try {
            action()
        } catch (_: ActivityNotFoundException) {
            notify(ui(R.string.bookmark_file_error))
        } catch (_: SecurityException) {
            notify(ui(R.string.bookmark_file_error))
        }
    }
    val colors = MaterialTheme.colorScheme
    Text(uiHint, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant)
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
    @Composable fun action(label: Int, enabled: Boolean, launch: () -> Unit) {
        Row(Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = launch)
            .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(ui(label), style = MaterialTheme.typography.titleSmall,
                color = if (enabled) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.55f))
        }
    }
    val hasItems = count != null && count > 0
    action(exportLabel, !busy && hasItems) { pick { create.launch(fileName) } }
    HorizontalDivider(color = colors.outlineVariant)
    action(restoreLabel, !busy) { pick { importFile.launch(arrayOf("text/plain", "application/octet-stream")) } }
    HorizontalDivider(color = colors.outlineVariant)
    action(clearLabel, !busy && hasItems) { confirming = true }

    if (confirming && hasItems) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(ui(R.string.library_clear_title, ui(clearLabel), count)) },
            text = { Text(ui(R.string.library_clear_warning)) },
            confirmButton = {
                TextButton(onClick = {
                    if (!confirming || busy) return@TextButton
                    confirming = false
                    perform(R.string.library_clear_failed) {
                        clear()
                        ui(R.string.library_cleared, count)
                    }
                }) { Text(ui(R.string.library_delete_all), color = colors.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(ui(R.string.cancel)) }
            }
        )
    }
}

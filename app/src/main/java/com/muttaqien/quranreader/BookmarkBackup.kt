package com.muttaqien.quranreader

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

    fun encode(keys: Set<String>): ByteArray = buildString {
        appendLine(HEADER)
        keys.sortedWith(compareBy({ it.substringBefore(':').toInt() }, { it.substringAfter(':').toInt() }))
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
    repository: QuranRepository, bookmarks: Set<String>, merge: (Set<String>) -> Int
) {
    val context = LocalContext.current
    val ui = LocalUi.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    fun notify(message: String) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    fun transfer(block: suspend () -> String) {
        busy = true
        scope.launch {
            try {
                notify(block())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                notify(ui(R.string.bookmark_file_error))
            } finally {
                busy = false
            }
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) transfer {
            withContext(Dispatchers.IO) {
                val bytes = BookmarkBackup.encode(bookmarks)
                requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
            }
            ui(R.string.bookmark_saved, bookmarks.size)
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) transfer {
            val imported = withContext(Dispatchers.IO) {
                val chapters = repository.surahs()
                requireNotNull(context.contentResolver.openInputStream(uri)).use { BookmarkBackup.read(it, chapters) }
            }
            ui(R.string.bookmark_added, merge(imported))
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
    Text(ui(R.string.bookmark_hint, bookmarks.size), style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant)
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
    @Composable fun action(label: Int, enabled: Boolean, launch: () -> Unit) {
        Row(Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button) { pick(launch) }
            .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(ui(label), style = MaterialTheme.typography.titleSmall,
                color = if (enabled) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.55f))
        }
    }
    action(R.string.bookmark_backup, !busy && bookmarks.isNotEmpty()) { export.launch("Glossa-bookmarks.txt") }
    HorizontalDivider(color = colors.outlineVariant)
    action(R.string.bookmark_restore, !busy) { restore.launch(arrayOf("text/plain", "application/octet-stream")) }
}

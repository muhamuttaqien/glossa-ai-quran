package com.muttaqien.glossaquran

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private fun megabytes(bytes: Long) = ((bytes + 999_999) / 1_000_000).coerceAtLeast(1)

@Composable
private fun PackProgress(downloads: MushafDownloads, pack: PagePack) {
    val ui = LocalUi.current
    val bytes = downloads.partial[pack] ?: 0L
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(ui(R.string.mushaf_progress, pack.pages.first, pack.pages.last, bytes * 100 / pack.size),
                style = MaterialTheme.typography.bodySmall)
            LinearProgressIndicator(progress = { bytes.toFloat() / pack.size },
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        }
        TextButton(onClick = downloads::pause) { Text(ui(R.string.pause)) }
    }
}

@Composable
private fun DownloadNotice(downloads: MushafDownloads) {
    val ui = LocalUi.current
    val problem = downloads.problem
    val message = if (!downloads.wifi() && (problem == null || problem == R.string.mushaf_interrupted)) {
        R.string.mushaf_wifi
    } else problem ?: return
    Text(ui(message), style = MaterialTheme.typography.bodySmall,
        color = if (message == R.string.mushaf_wifi) MaterialTheme.colorScheme.onSurfaceVariant
        else MaterialTheme.colorScheme.error)
}

@Composable
internal fun OfflineMushaf(downloads: MushafDownloads) {
    val ui = LocalUi.current
    val packs = downloads.store?.index?.packs
    val active = downloads.active
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(ui(R.string.offline_mushaf), style = MaterialTheme.typography.titleSmall)
        if (packs == null) {
            if (downloads.problem != null) DownloadNotice(downloads) else LinearProgressIndicator()
            return@Column
        }
        val missing = packs.filter { it !in downloads.saved }
        val count = 604 - missing.sumOf { it.pages.count() }
        val started = downloads.saved.isNotEmpty() || downloads.partial.values.any { it > 0 }
        Text(ui(R.string.mushaf_count, count), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        when {
            downloads.removing -> LinearProgressIndicator()
            active != null -> PackProgress(downloads, active)
            else -> {
                if (missing.isNotEmpty() || downloads.problem != null) DownloadNotice(downloads)
                if (missing.isNotEmpty()) {
                    val remaining = missing.sumOf { it.size - (downloads.partial[it] ?: 0L) }
                    TextButton(onClick = { downloads.download() }, enabled = downloads.wifi()) {
                        Text(ui(if (started) R.string.mushaf_resume_all else R.string.mushaf_all,
                            megabytes(remaining)))
                    }
                }
                if (started) TextButton(onClick = { confirmClear = true }) {
                    Text(ui(R.string.mushaf_remove), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text(ui(R.string.mushaf_remove)) },
        text = { Text(ui(R.string.mushaf_remove_hint)) },
        confirmButton = { TextButton(onClick = { confirmClear = false; downloads.clear() }) {
            Text(ui(R.string.mushaf_remove))
        } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(ui(R.string.cancel)) } }
    )
}

@Composable
internal fun MissingMushafPage(downloads: MushafDownloads, page: Int) {
    val ui = LocalUi.current
    val pack = downloads.store?.index?.pack(page)
    val active = downloads.active
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 360.dp).padding(horizontal = 24.dp)
            .verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(ui(R.string.mushaf_page, page), style = MaterialTheme.typography.titleMedium)
            when {
                active != null -> PackProgress(downloads, active)
                downloads.removing -> LinearProgressIndicator()
                pack == null -> if (downloads.problem != null) DownloadNotice(downloads) else LinearProgressIndicator()
                else -> {
                    val done = downloads.partial[pack] ?: 0L
                    Text(ui(R.string.mushaf_pack, pack.pages.first, pack.pages.last, megabytes(pack.size - done)),
                        style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                    DownloadNotice(downloads)
                    Button(onClick = { downloads.download(pack) }, enabled = downloads.wifi()) {
                        Text(ui(if (done > 0) R.string.resume_download else R.string.download))
                    }
                }
            }
        }
    }
}

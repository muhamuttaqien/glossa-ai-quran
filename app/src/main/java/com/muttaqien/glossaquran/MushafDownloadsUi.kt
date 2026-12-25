package com.muttaqien.glossaquran

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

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
    val message = if (!downloads.wifi && (problem == null || problem == R.string.mushaf_interrupted)) {
        R.string.mushaf_wifi
    } else problem ?: return
    Text(ui(message), style = MaterialTheme.typography.bodySmall,
        color = if (message == R.string.mushaf_wifi) MaterialTheme.colorScheme.onSurfaceVariant
        else MaterialTheme.colorScheme.error)
}

@Composable
private fun OfflineStatus(downloads: MushafDownloads) {
    val ui = LocalUi.current
    val active = downloads.active
    if (active != null) {
        PackProgress(downloads, active)
    } else if (downloads.requested) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(ui(when {
                !downloads.wifi -> R.string.mushaf_wifi
                downloads.translating -> R.string.mushaf_translating
                else -> R.string.mushaf_queued
            }), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = downloads::pause) { Text(ui(R.string.pause)) }
        }
    }
    if ((downloads.problem != null && downloads.wifi) || (!downloads.requested && !downloads.wifi)) {
        DownloadNotice(downloads)
        if (downloads.requested && downloads.wifi && !downloads.busy) {
            TextButton(onClick = downloads::retry) { Text(ui(R.string.retry)) }
        }
    }
}

@Composable
internal fun OfflineMushaf(downloads: MushafDownloads) {
    val ui = LocalUi.current
    val groups = downloads.groups
    var expanded by rememberSaveable { mutableStateOf(false) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(ui(R.string.offline_mushaf), style = MaterialTheme.typography.titleSmall)
        if (groups.isEmpty()) {
            if (downloads.problem != null) DownloadNotice(downloads) else LinearProgressIndicator()
            return@Column
        }
        val ready = groups.count { it.ready(downloads.saved, downloads.translated) }
        val started = downloads.saved.isNotEmpty() || downloads.partial.values.any { it > 0 }
        Row(Modifier.fillMaxWidth().toggleable(
            value = downloads.automatic, enabled = !downloads.removing, role = Role.Switch,
            onValueChange = { if (it) downloads.enableAuto() else downloads.pause() }
        ), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(ui(R.string.mushaf_auto), style = MaterialTheme.typography.bodyMedium)
                Text(ui(R.string.mushaf_hint), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SettingSwitch(downloads.automatic, !downloads.removing)
        }
        if (downloads.removing) {
            LinearProgressIndicator()
            return@Column
        }
        if (ready < groups.size || downloads.problem != null) OfflineStatus(downloads)
        TextButton(onClick = { expanded = !expanded }) {
            Text(ui(R.string.mushaf_count, ready, groups.size) + if (expanded) "  ▴" else "  ▾")
        }
        if (expanded) {
            groups.forEach { group ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(ui(R.string.juz_label, "${group.firstJuz}–${group.lastJuz}"),
                        Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    when {
                        group.ready(downloads.saved, downloads.translated) ->
                            Text(ui(R.string.audio_saved), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        downloads.prioritized(group) ->
                            Text(ui(R.string.mushaf_queued), style = MaterialTheme.typography.bodySmall)
                        downloads.includes(group) -> TextButton(onClick = {
                            downloads.prioritize(group)
                        }) { Text(ui(R.string.mushaf_priority)) }
                        else -> TextButton(onClick = { downloads.download(group) },
                            enabled = downloads.wifi && !downloads.requested && !downloads.busy) {
                            Text(ui(R.string.download))
                        }
                    }
                }
            }
        }
        if (!downloads.requested && !downloads.busy) {
            if (ready < groups.size) TextButton(onClick = { downloads.download() }, enabled = downloads.wifi) {
                Text(ui(if (started) R.string.mushaf_resume_all else R.string.mushaf_all))
            }
            if (started) TextButton(onClick = { confirmClear = true }) {
                Text(ui(R.string.mushaf_remove), color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    val group = downloads.groups.firstOrNull { page in it.pages }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 360.dp).padding(horizontal = 24.dp)
            .verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(ui(R.string.mushaf_page, page), style = MaterialTheme.typography.titleMedium)
            when {
                downloads.removing -> LinearProgressIndicator()
                group == null -> if (downloads.problem != null) DownloadNotice(downloads) else LinearProgressIndicator()
                else -> {
                    Text(ui(R.string.mushaf_pack, group.firstJuz, group.lastJuz),
                        style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                    OfflineStatus(downloads)
                    if (!downloads.requested) {
                        Button(onClick = { downloads.download(group, page) },
                            enabled = downloads.wifi && !downloads.busy) { Text(ui(R.string.download)) }
                    }
                }
            }
        }
    }
}

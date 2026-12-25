package com.muttaqien.glossaquran

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun AudioDownloadsPage(
    downloads: AudioDownloads, repository: QuranRepository, surahs: List<Surah>,
    reciter: Reciter, choose: (Reciter) -> Unit, back: () -> Unit,
    listError: UiMessage?, retry: () -> Unit
) {
    val ui = LocalUi.current
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val focus = LocalFocusManager.current
    val task = downloads.task
    val wifi = downloads.wifiAvailable
    val names = remember(surahs) { surahs.map(::SurahSearchName) }
    var menu by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val matches = remember(query, names) {
        val search = SearchQuery(query)
        names.filter(search::matches).map { it.surah }
    }
    var confirmAll by remember(reciter) { mutableStateOf(false) }
    var removing by remember(reciter) { mutableStateOf<Surah?>(null) }
    var counts by remember(reciter, surahs) { mutableStateOf<Map<Int, Int>?>(null) }
    LaunchedEffect(reciter, surahs, downloads.revision) {
        counts = withContext(Dispatchers.IO) { downloads.store.counts(reciter, surahs) }
    }
    fun title(s: Surah) = if (ui.language == AppLanguage.Arabic) s.arabicName else s.name
    LaunchedEffect(wifi) { if (!wifi) confirmAll = false }
    if (confirmAll && wifi) {
        AlertDialog(
            onDismissRequest = { confirmAll = false },
            title = { Text(ui(R.string.download_all)) },
            text = { Text(ui(R.string.download_all_hint, reciter.label)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmAll = false
                    downloads.downloadAll(reciter, surahs, repository)
                }) { Text(ui(R.string.download)) }
            },
            dismissButton = { TextButton(onClick = { confirmAll = false }) { Text(ui(R.string.cancel)) } }
        )
    }
    removing?.let { surah ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(ui(R.string.remove_audio)) },
            text = { Text(ui(R.string.remove_recording, title(surah), reciter.label)) },
            confirmButton = {
                TextButton(onClick = {
                    removing = null
                    downloads.run(reciter, surah, repository, deleting = true)
                }) { Text(ui(R.string.remove_audio), color = colors.error) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(ui(R.string.cancel)) } }
        )
    }
    ThemedPage {
        val minimum = with(LocalDensity.current) { 160.dp + 22.sp.toDp() * 6 }
        AdaptiveListColumn(Modifier.fillMaxSize(), minimum) {
            DarkHeader {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    BackButton(ui(R.string.back), back)
                    Text(ui(R.string.download_audio), Modifier.weight(1f).semantics { heading() },
                        style = type.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    Spacer(Modifier.width(48.dp))
                }
            }
            val inset = Modifier.fillMaxWidth().padding(horizontal = 18.dp)
            Box(inset.padding(vertical = 8.dp)) {
                Surface(shape = MaterialTheme.shapes.medium) {
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) {
                        focus.clearFocus()
                        menu = true
                    }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(ui(R.string.reciter), style = type.labelMedium, color = colors.onSurfaceVariant)
                            Text(reciter.label, style = type.titleSmall)
                        }
                        DisclosureArrow()
                    }
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    Reciter.entries.forEach { option ->
                        ChoiceMenuItem(option == reciter,
                            text = { Text(option.label) },
                            onClick = { menu = false; choose(option) }
                        )
                    }
                }
            }
            val notice = when {
                !wifi -> R.string.download_wifi_required
                downloads.interrupted == reciter -> R.string.download_interrupted
                else -> null
            }
            // Keep the reason visible even when scrolled down to the last surah.
            if (notice != null) {
                Text(ui(notice), inset.padding(vertical = 6.dp),
                    style = type.bodySmall, color = colors.onSurfaceVariant)
            }
            if (task != null) {
                Row(inset, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(task.reciter.label, style = type.labelMedium, color = colors.onSurfaceVariant)
                        val label = if (task.bulk) "${task.surah.number}/114  ·  ${title(task.surah)}"
                            else title(task.surah)
                        Text(label, style = type.titleSmall)
                        Text(ui(R.string.verse_progress, task.done, task.total),
                            style = type.bodySmall, color = colors.onSurfaceVariant)
                    }
                    if (!task.deleting) TextButton(onClick = downloads::cancel) { Text(ui(R.string.cancel)) }
                }
                LinearProgressIndicator(progress = { task.done.toFloat() / task.total },
                    modifier = inset.padding(vertical = 8.dp))
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
                item {
                    if (notice == null) {
                        Text(ui(R.string.download_hint), inset.padding(vertical = 6.dp),
                            style = type.bodySmall, color = colors.onSurfaceVariant)
                    }
                    downloads.failure?.takeIf { it.reciter == reciter }?.let {
                        Text(ui(if (it.deleting) R.string.remove_failed else R.string.download_failed, title(it.surah)),
                            inset.padding(vertical = 6.dp), style = type.bodySmall, color = colors.error)
                    }
                    if (task == null && surahs.size == 114 && listError == null) {
                        counts?.let { files ->
                            val complete = surahs.all { files[it.number] == it.ayahCount }
                            FilledTonalButton(
                                onClick = { focus.clearFocus(); confirmAll = true },
                                enabled = wifi && !complete, modifier = inset.padding(vertical = 4.dp)
                            ) {
                                Text(ui(when {
                                    complete -> R.string.all_audio_saved
                                    files.keys.any { it != 1 } -> R.string.resume_all
                                    else -> R.string.download_all
                                }))
                            }
                        }
                    }
                    OutlinedTextField(query, { query = it }, singleLine = true, modifier = inset.padding(vertical = 8.dp),
                        shape = MaterialTheme.shapes.medium, placeholder = { Text(ui(R.string.search_surahs)) })
                }
                val saved = counts
                when {
                    listError != null -> item {
                        Text(ui(listError), inset, color = colors.error)
                        TextButton(onClick = retry, modifier = inset) { Text(ui(R.string.retry)) }
                    }
                    surahs.isEmpty() || saved == null -> item {
                        LinearProgressIndicator(inset.padding(vertical = 12.dp))
                    }
                    matches.isEmpty() -> item { Text(ui(R.string.no_surahs), inset.padding(vertical = 12.dp)) }
                    else -> items(matches, key = { it.number }) { surah ->
                        val count = task?.takeIf { it.reciter == reciter }?.saved?.get(surah.number)
                            ?: saved[surah.number] ?: 0
                        val complete = count == surah.ayahCount
                        Row(inset.heightIn(min = 68.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).padding(end = 8.dp, top = 8.dp, bottom = 8.dp)) {
                                Text("${surah.number}.  ${title(surah)}", style = type.titleSmall)
                                Text(if (complete) ui(R.string.audio_saved) else "$count / ${surah.ayahCount}",
                                    style = type.bodySmall, color = colors.onSurfaceVariant)
                            }
                            if (!complete) TextButton(enabled = wifi && task == null, onClick = {
                                focus.clearFocus()
                                downloads.run(reciter, surah, repository)
                            }) { Text(ui(if (count > 0) R.string.resume_download else R.string.download)) }
                            if (surah.number != 1 && count > 0) IconButton(enabled = task == null, onClick = { removing = surah }) {
                                Icon(Icons.Filled.Delete, ui(R.string.remove_audio), modifier = Modifier.size(19.dp),
                                    tint = if (task == null) colors.onSurfaceVariant else LocalContentColor.current)
                            }
                        }
                        HorizontalDivider(inset, color = colors.outlineVariant)
                    }
                }
            }
        }
    }
}

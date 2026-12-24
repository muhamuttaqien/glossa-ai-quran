package com.muttaqien.quranreader

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import java.time.LocalDate

@Composable
internal fun DailyAyahBanner(
    repository: QuranRepository, settings: AppPreferences, surahs: List<Surah>,
    openInMushaf: (Surah, Int) -> Unit
) {
    val ui = LocalUi.current
    val topic = settings.dailyTopic
    var choosing by rememberSaveable { mutableStateOf(false) }
    var openedDay by rememberSaveable { mutableStateOf<Long?>(null) }
    val rtl = ui.language == AppLanguage.Arabic
    val shade = listOf(Color.Black.copy(alpha = .69f), Color.Black.copy(alpha = .47f), Color.Black.copy(alpha = .19f))
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button) { openedDay = LocalDate.now().toEpochDay() }
    ) {
        Image(
            painterResource(topic.background), contentDescription = null,
            modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop
        )
        Row(
            Modifier.fillMaxWidth().background(Brush.horizontalGradient(if (rtl) shade.reversed() else shade))
                .padding(start = 17.dp, end = 12.dp, top = 14.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    ui(R.string.daily_ayah), color = Color.White, fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Medium, fontSize = 22.sp, lineHeight = 28.sp
                )
                Row(
                    Modifier.clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClickLabel = ui(R.string.daily_choose)) { choosing = true }
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(ui(topic.label), Modifier.weight(1f, fill = false), color = Color.White, fontSize = 14.sp)
                    Icon(Icons.Filled.KeyboardArrowDown, null, Modifier.padding(start = 4.dp).size(18.dp), tint = Color.White)
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.padding(bottom = 10.dp), tint = Color.White)
        }
    }
    if (choosing) {
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text(ui(R.string.daily_choose)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                    DailyTopic.entries.forEach { option ->
                        val selected = option == topic
                        Row(
                            Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton) {
                                settings.chooseDailyTopic(option)
                                choosing = false
                            }.heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected, onClick = null)
                            Text(ui(option.label), Modifier.padding(start = 14.dp), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { choosing = false }) { Text(ui(R.string.cancel)) } }
        )
    }
    openedDay?.let { day ->
        key(day, topic) {
            DailyAyahDialog(repository, settings, surahs, day, close = { openedDay = null }) { surah, ayah ->
                openedDay = null
                openInMushaf(surah, ayah)
            }
        }
    }
}

@Composable
private fun DailyAyahDialog(
    repository: QuranRepository, settings: AppPreferences, surahs: List<Surah>, day: Long,
    close: () -> Unit, openInMushaf: (Surah, Int) -> Unit
) {
    val ui = LocalUi.current
    var verse by remember { mutableStateOf<Pair<VerseReference, String>?>(null) }
    var chapter by remember { mutableStateOf<Chapter?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(retry) {
        failed = false
        try {
            val result = verse ?: repository.dailyAyah(settings.dailyTopic, settings.dailySeed, day)
            verse = result
            chapter = repository.chapter(result.first.surah)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    val daily = verse
    val ref = daily?.first
    val surah = ref?.let { surahs[it.surah - 1] }
    val language = settings.translation
    AlertDialog(
        onDismissRequest = close,
        title = { Text(ui(R.string.daily_ayah), fontSize = 21.sp, fontFamily = FontFamily.Serif) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                if (surah != null) {
                    Text("${surah.displayName(ui.language)} · ${ref.surah}:${ref.ayah}", fontWeight = FontWeight.SemiBold)
                    ArabicPassage(daily.second, settings.theme == ReadingTheme.Dark)
                }
                val loaded = chapter
                when {
                    loaded != null && ref != null -> {
                        TranslationContent(loaded.verses[ref.ayah - 1], language)
                        Text(
                            translationCredits(loaded, language), Modifier.padding(top = 12.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp
                        )
                    }
                    failed -> {
                        Text(ui(if (ref == null) R.string.chapter_error else R.string.translation_error))
                        TextButton(onClick = { retry++ }) { Text(ui(R.string.retry)) }
                    }
                    else -> Text(ui(R.string.loading))
                }
            }
        },
        dismissButton = { TextButton(onClick = close) { Text(ui(R.string.daily_close)) } },
        confirmButton = {
            if (surah != null) {
                TextButton(onClick = { openInMushaf(surah, ref.ayah) }) { Text(ui(R.string.daily_open)) }
            }
        }
    )
}

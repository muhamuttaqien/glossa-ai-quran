package com.muttaqien.quranreader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.ZonedDateTime

internal fun UiStrings.verseLabel(surah: Surah, ayah: Int): String =
    "${surah.displayName(language)} • ${this(R.string.verse, ayah)}"

@Composable
internal fun ReadingBanner(
    title: String, subtitle: String, containerColor: Color,
    image: Painter? = null, onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val foreground = if (image == null) colors.onSurface else Color.White
    Surface(
        onClick = onClick, modifier = Modifier.fillMaxWidth(), color = containerColor,
        shape = RoundedCornerShape(14.dp),
        border = if (image == null) BorderStroke(1.dp, colors.outlineVariant) else null
    ) {
        Box {
            if (image != null) {
                val shade = listOf(Color(0xB8000000), Color(0x88000000), Color(0x44000000))
                val rtl = LocalUi.current.language == AppLanguage.Arabic
                Image(
                    image, contentDescription = null,
                    modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop
                )
                Box(Modifier.matchParentSize().background(Brush.horizontalGradient(if (rtl) shade.reversed() else shade)))
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 76.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        title, fontSize = 13.sp, lineHeight = 18.sp,
                        color = if (image == null) colors.onSurfaceVariant else Color.White.copy(alpha = .92f)
                    )
                    Text(subtitle, fontSize = 16.sp, lineHeight = 22.sp,
                        fontWeight = FontWeight.SemiBold, color = foreground)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(22.dp), tint = foreground)
            }
        }
    }
}

@Composable
private fun localDay(): Long {
    var day by remember { mutableLongStateOf(ZonedDateTime.now().toLocalDate().toEpochDay()) }
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(focused) {
        if (!focused) return@LaunchedEffect
        while (true) {
            val now = ZonedDateTime.now()
            day = now.toLocalDate().toEpochDay()
            val midnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
            delay(Duration.between(now, midnight).toMillis().coerceAtLeast(1L))
        }
    }
    return day
}

private data class DailySelection(val topic: DailyTopic, val seed: Long, val day: Long)

@Composable
internal fun rememberDailyAyahBanner(
    repository: QuranRepository, settings: AppPreferences, surahs: List<Surah>,
    downloads: AudioDownloads, reciter: Reciter, luna: LunaAccess
): @Composable () -> Unit {
    // Own this state above the three lazy lists. Changing tabs or recycling the
    // first row must never restart the daily lookup or show a temporary label.
    val ui = LocalUi.current
    val topic = settings.dailyTopic
    val seed = settings.dailySeed
    var openedDay by rememberSaveable(topic.key) { mutableStateOf<Long?>(null) }
    val today = localDay()
    val day = openedDay ?: today
    val selection = remember(topic, seed, day) { DailySelection(topic, seed, day) }
    var verse by remember(selection) { mutableStateOf<Pair<DailyPick, String>?>(null) }
    var failed by remember(selection) { mutableStateOf(false) }
    var retry by remember(selection) { mutableIntStateOf(0) }
    LaunchedEffect(selection, retry) {
        failed = false
        try {
            verse = repository.dailyAyah(topic, seed, day)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
            openedDay = null
        }
    }
    val image = painterResource(remember(selection) { topic.background(seed, day) })
    val daily = verse
    val ref = daily?.first?.ref
    val surah = ref?.let { surahs[it.surah - 1] }
    val label = ui(R.string.daily_ayah)
    val title = if (daily != null) "$label (${ui(daily.first.topic.label)})" else label
    val subtitle = if (surah != null) ui.verseLabel(surah, ref.ayah)
        else ui(if (failed) R.string.retry else R.string.loading)
    if (openedDay != null && surah != null) {
        val previewPlayer = remember(downloads) { downloads.newPlayer() }
        DailyAyahDialog(repository, settings, surah, daily.first, daily.second, previewPlayer, reciter, luna) {
            openedDay = null
        }
    }
    return {
        ReadingBanner(title, subtitle, Color.Black, image) {
            if (failed) retry++ else openedDay = day
        }
    }
}

@Composable
private fun DailyAyahDialog(
    repository: QuranRepository, settings: AppPreferences, surah: Surah, pick: DailyPick,
    arabic: String, player: VersePlayer, reciter: Reciter, luna: LunaAccess, close: () -> Unit
) {
    val ui = LocalUi.current
    val ayah = pick.ref.ayah
    val url = remember(surah, ayah, reciter) { reciter.urls(surah).getValue(ayah) }
    var started by rememberSaveable { mutableStateOf(false) }
    var chat by rememberSaveable { mutableStateOf(false) }
    // A restored dialog must never resubmit an API request.
    var question by remember { mutableStateOf<String?>(null) }
    DisposableEffect(player, url) {
        if (!started && !chat) {
            started = true
            player.play(url) {}
        }
        onDispose { player.stop() }
    }
    var chapter by remember { mutableStateOf<Chapter?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(retry) {
        failed = false
        try {
            chapter = repository.chapter(surah.number)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    val language = settings.translation
    val loaded = chapter
    val label = ui.verseLabel(surah, ayah)
    val loadingOrRetry: @Composable () -> Unit = {
        if (failed) {
            Text(ui(R.string.translation_error))
            TextButton(onClick = { retry++ }) { Text(ui(R.string.retry)) }
        } else {
            Text(ui(R.string.loading))
        }
    }
    if (chat) {
        var local by remember { mutableStateOf<Ayah?>(null) }
        LaunchedEffect(loaded, retry) {
            if (loaded == null && local == null) {
                try {
                    local = repository.localStudyAyah(pick.ref)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // The ongoing chapter request can still supply the study context.
                }
            }
        }
        val studyAyah = loaded?.verses?.get(ayah - 1) ?: local
        Dialog(
            onDismissRequest = { chat = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                Modifier.padding(12.dp).widthIn(max = 560.dp).fillMaxWidth().fillMaxHeight(.85f).imePadding(),
                shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface
            ) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(label, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = close) { Text(ui(R.string.daily_close)) }
                    }
                    HorizontalDivider()
                    if (studyAyah != null) {
                        key(luna.keyVersion) {
                            LunaChat(
                                luna, surah, studyAyah, true, Modifier.weight(1f),
                                initialQuestion = question, onQuestionStarted = { question = null }
                            )
                        }
                    } else {
                        Column(Modifier.padding(20.dp)) { loadingOrRetry() }
                    }
                }
            }
        }
        return
    }
    // Limit the whole preview, but reserve space inside its scrollable body so
    // short ayahs and the loading state keep the actions at the bottom.
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val maxPanelHeight = (screenHeight * .62f).coerceIn(360.dp, 600.dp)
    val minBodyHeight = (screenHeight * .25f).coerceIn(156.dp, 240.dp)
    AlertDialog(
        onDismissRequest = close,
        modifier = Modifier.heightIn(max = maxPanelHeight),
        title = {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(ui(R.string.daily_ayah), Modifier.weight(1f), fontSize = 21.sp, fontFamily = FontFamily.Serif)
                if (started && !player.active) {
                    TextButton(onClick = { player.play(url) {} }) { Text(ui(R.string.listen)) }
                }
            }
        },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(min = minBodyHeight)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(label, fontWeight = FontWeight.SemiBold)
                player.error?.let { Text(ui(it, ayah), color = MaterialTheme.colorScheme.error) }
                ArabicPassage(arabic, settings.theme == ReadingTheme.Dark)
                if (loaded != null) {
                    TranslationContent(loaded.verses[ayah - 1], language)
                    Text(
                        translationCredits(loaded, language), Modifier.padding(top = 12.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp
                    )
                } else loadingOrRetry()
            }
        },
        dismissButton = { TextButton(onClick = close) { Text(ui(R.string.daily_close)) } },
        confirmButton = {
            TextButton(onClick = {
                player.stop()
                question = pick.question
                chat = true
            }) { Text(ui(R.string.ai_name)) }
        }
    )
}

package com.muttaqien.glossaquran

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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

// Even the weakest end of the gradient must keep white labels readable over bright photos.
internal val bannerShade = listOf(Color(0xB8000000), Color(0x99000000), Color(0x8C000000))

@Composable
internal fun BoxScope.BannerShade() {
    val rtl = LocalUi.current.language == AppLanguage.Arabic
    val gradient = remember(rtl) { Brush.horizontalGradient(if (rtl) bannerShade.reversed() else bannerShade) }
    Spacer(Modifier.matchParentSize().background(gradient))
}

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
                Image(
                    image, contentDescription = null,
                    modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop
                )
                BannerShade()
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 76.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        title, fontSize = 13.sp, lineHeight = 18.sp,
                        color = if (image == null) colors.onSurfaceVariant else Color.White
                    )
                    Text(subtitle, fontSize = 16.sp, lineHeight = 22.sp,
                        fontWeight = FontWeight.SemiBold, color = foreground)
                }
                NextChevron(foreground)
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
    downloads: AudioDownloads, reciter: Reciter, luna: LunaAccess,
    openDaily: Boolean, dailyOpened: () -> Unit
): @Composable () -> Unit {
    // Own this state above the three lazy lists. Changing tabs or recycling the
    // first row must never restart the daily lookup or show a temporary label.
    val ui = LocalUi.current
    val topic = settings.dailyTopic
    val seed = settings.dailySeed
    var openedDay by rememberSaveable(topic.key) { mutableStateOf<Long?>(null) }
    val today = localDay()
    LaunchedEffect(openDaily) {
        if (openDaily) {
            openedDay = ZonedDateTime.now().toLocalDate().toEpochDay()
            dailyOpened()
        }
    }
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
        DailyAyahDialog(repository, settings, surah, daily.first, daily.second, title, previewPlayer, reciter, luna,
            translationReady = surah.number in downloads.mushaf.translated) {
            openedDay = null
        }
    }
    return {
        ReadingBanner(title, subtitle, Color.Black, image) {
            if (failed) retry++ else openedDay = day
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DailyAyahDialog(
    repository: QuranRepository, settings: AppPreferences, surah: Surah, pick: DailyPick,
    arabic: String, title: String, player: VersePlayer, reciter: Reciter, luna: LunaAccess,
    translationReady: Boolean, close: () -> Unit
) {
    val ui = LocalUi.current
    val ayah = pick.ref.ayah
    val url = remember(surah, ayah, reciter) { reciter.urls(surah).getValue(ayah) }
    var started by rememberSaveable { mutableStateOf(false) }
    var chat by rememberSaveable { mutableStateOf(false) }
    // A restored dialog must never resubmit an API request.
    var askAboutTopic by remember { mutableStateOf(false) }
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
    LaunchedEffect(translationReady) {
        if (translationReady && failed) retry++
    }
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
            Text(ui(R.string.translation_missing))
            TextButton(onClick = { retry++ }) { Text(ui(R.string.retry)) }
        } else {
            Text(ui(R.string.loading))
        }
    }
    if (chat) {
        val context = LocalContext.current
        val promptLanguage = luna.language.promptLanguage(ui.language)
        val question = if (askAboutTopic) remember(ui, context, promptLanguage, pick.topic) {
            val strings = if (promptLanguage == ui.language) ui else localizedUi(context, promptLanguage)
            strings(R.string.daily_question, strings(pick.topic.label))
        } else null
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
        DailyPanel({ chat = false }, Modifier.fillMaxHeight(.85f)) {
            // Let the header scroll away if a landscape keyboard would hide the composer.
            val minimum = with(LocalDensity.current) { 120.dp + 24.sp.toDp() * 3 }
            AdaptiveListColumn(Modifier.padding(vertical = 8.dp), minimum) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(label, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    IconButton(onClick = close) {
                        Icon(Icons.Filled.Close, ui(R.string.daily_close), Modifier.size(20.dp))
                    }
                }
                HorizontalDivider()
                if (studyAyah != null) {
                    key(luna.keyVersion) {
                        LunaChat(
                            luna, surah, studyAyah, true, Modifier.weight(1f),
                            dailyTopic = pick.topic, initialQuestion = question, onQuestionStarted = { askAboutTopic = false }
                        )
                    }
                } else {
                    Column(Modifier.padding(20.dp)) { loadingOrRetry() }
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
    val contentLimit = with(LocalDensity.current) { maxOf(maxPanelHeight, 120.dp + 27.sp.toDp() * 7) }
    DailyPanel(close, Modifier.heightIn(max = maxPanelHeight)) {
        // In short windows the title and the actions must remain reachable too.
        Column(Modifier.verticalScroll(rememberScrollState()).heightIn(max = contentLimit)
            .padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text(
                title, Modifier.padding(top = 8.dp, bottom = 14.dp).semantics { heading() },
                fontSize = 21.sp, lineHeight = 27.sp, fontFamily = FontFamily.Serif
            )
            Column(
                Modifier.weight(1f, fill = false).fillMaxWidth().heightIn(min = minBodyHeight)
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
            FlowRow(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                DailyCloseButton(close)
                TextButton(onClick = {
                    player.stop()
                    askAboutTopic = true
                    chat = true
                }) { Text(ui(R.string.ai_name)) }
            }
        }
    }
}

@Composable
private fun DailyCloseButton(close: () -> Unit) {
    TextButton(
        onClick = close,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
    ) {
        Text(LocalUi.current(R.string.daily_close))
    }
}

@Composable
private fun DailyPanel(onDismiss: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(
            modifier = Modifier.safeDrawingPadding().padding(12.dp)
                .widthIn(max = 560.dp).fillMaxWidth().then(modifier),
            shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface,
            content = content
        )
    }
}

package com.muttaqien.quranreader

import androidx.annotation.DrawableRes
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.ZonedDateTime

internal fun UiStrings.verseLabel(surah: Surah, ayah: Int): String =
    "${surah.displayName(language)} • ${this(R.string.verse, ayah)}"

@Composable
internal fun ReadingBanner(
    title: String, subtitle: String, containerColor: Color,
    @DrawableRes image: Int? = null, onClick: () -> Unit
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
                    painterResource(image), contentDescription = null,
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

@Composable
internal fun DailyAyahBanner(
    repository: QuranRepository, settings: AppPreferences, surahs: List<Surah>,
    openInMushaf: (Surah, Int) -> Unit
) {
    val ui = LocalUi.current
    val topic = settings.dailyTopic
    // Keep an open preview on the displayed verse, even across local midnight.
    var openedDay by rememberSaveable(topic.key) { mutableStateOf<Long?>(null) }
    val today = localDay()
    val day = openedDay ?: today
    key(topic, day) {
        var verse by remember { mutableStateOf<Pair<VerseReference, String>?>(null) }
        var failed by remember { mutableStateOf(false) }
        var retry by remember { mutableIntStateOf(0) }
        LaunchedEffect(retry) {
            failed = false
            try {
                verse = repository.dailyAyah(topic, settings.dailySeed, day)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
                openedDay = null
            }
        }
        val daily = verse
        val ref = daily?.first
        val surah = ref?.let { surahs[it.surah - 1] }
        ReadingBanner(
            title = ui(R.string.daily_ayah),
            subtitle = if (surah != null) ui.verseLabel(surah, ref.ayah)
                else ui(if (failed) R.string.retry else R.string.loading),
            containerColor = Color.Black, image = topic.background
        ) {
            if (failed) retry++ else openedDay = day
        }
        if (openedDay != null && surah != null) {
            DailyAyahDialog(repository, settings, surah, ref.ayah, daily.second, close = { openedDay = null }) {
                openedDay = null
                openInMushaf(surah, ref.ayah)
            }
        }
    }
}

@Composable
private fun DailyAyahDialog(
    repository: QuranRepository, settings: AppPreferences, surah: Surah, ayah: Int, arabic: String,
    close: () -> Unit, openInMushaf: () -> Unit
) {
    val ui = LocalUi.current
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
    AlertDialog(
        onDismissRequest = close,
        title = { Text(ui(R.string.daily_ayah), fontSize = 21.sp, fontFamily = FontFamily.Serif) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                Text(ui.verseLabel(surah, ayah), fontWeight = FontWeight.SemiBold)
                ArabicPassage(arabic, settings.theme == ReadingTheme.Dark)
                val loaded = chapter
                when {
                    loaded != null -> {
                        TranslationContent(loaded.verses[ayah - 1], language)
                        Text(
                            translationCredits(loaded, language), Modifier.padding(top = 12.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp
                        )
                    }
                    failed -> {
                        Text(ui(R.string.translation_error))
                        TextButton(onClick = { retry++ }) { Text(ui(R.string.retry)) }
                    }
                    else -> Text(ui(R.string.loading))
                }
            }
        },
        dismissButton = { TextButton(onClick = close) { Text(ui(R.string.daily_close)) } },
        confirmButton = { TextButton(onClick = openInMushaf) { Text(ui(R.string.daily_open)) } }
    )
}

package com.muttaqien.quranreader

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.WindowCompat
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import android.graphics.BitmapFactory

private val Brand = Color(0xFFEF4D4D)
private val Background = Color.Black
private val SurfaceBlack = Color(0xFF101010)
private val CardsBlack = Color(0xFF171717)
private val RaisedBlack = Color(0xFF202020)
private val DarkLine = Color(0xFF303030)
private val TextWhite = Color(0xFFF8F8F8)
private val Paper = Color(0xFFFFFEFA)
private val Ink = Color(0xFF222423)
private val Gold = Color(0xFFB89A65)
private val ArabicBlack = Color(0xFF080808)
internal val QuranArabicFont = FontFamily(Font(R.font.qpc_hafs_v22))
private val LightLine = Color(0xFFE6E4DC)
private const val ReaderChromeAnimationDurationMs = 380
private val ReaderChromeScheme = darkColorScheme(
    primary = Brand, onPrimary = TextWhite,
    primaryContainer = CardsBlack, onPrimaryContainer = TextWhite,
    inversePrimary = Brand,
    secondary = Brand, onSecondary = TextWhite,
    secondaryContainer = CardsBlack, onSecondaryContainer = TextWhite,
    tertiary = Brand, onTertiary = TextWhite,
    tertiaryContainer = CardsBlack, onTertiaryContainer = TextWhite,
    background = Background, onBackground = TextWhite,
    surface = SurfaceBlack, onSurface = TextWhite,
    surfaceVariant = CardsBlack, onSurfaceVariant = Color(0xFFC8C8C8),
    surfaceTint = Color.Transparent,
    inverseSurface = TextWhite, inverseOnSurface = Background,
    outline = Color(0xFF777777), outlineVariant = DarkLine,
    scrim = Background,
    surfaceBright = DarkLine, surfaceDim = Background,
    surfaceContainerLowest = Background,
    surfaceContainerLow = SurfaceBlack,
    surfaceContainer = CardsBlack,
    surfaceContainerHigh = RaisedBlack,
    surfaceContainerHighest = Color(0xFF282828),
    error = Brand, onError = TextWhite,
    errorContainer = CardsBlack, onErrorContainer = TextWhite,
)

private data class PendingPlayback(val reference: VerseReference, val range: PlaybackRange?)

private data class PageTranslation(
    val reference: VerseReference, val surah: Surah, val ayah: Ayah, val chapter: Chapter
)

@Composable
private fun ReaderChrome(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = ReaderChromeScheme) {
        Surface(color = CardsBlack) { content() }
    }
}

internal fun readerPalette(night: Boolean) = if (night) ReaderChromeScheme else lightColorScheme(
    primary = Brand, onPrimary = TextWhite,
    background = Color(0xFFF7F6F2), surface = Paper,
    onSurface = Ink, secondary = Gold,
)

class MainActivity : ComponentActivity() {
    private val player = VersePlayer()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = QuranRepository(applicationContext)
        setContent {
            val preferences = remember { getSharedPreferences("reader", MODE_PRIVATE) }
            var night by remember { mutableStateOf(preferences.getBoolean("night", false)) }
            MaterialTheme(colorScheme = readerPalette(night)) {
                QuranApp(repository, player, night, window) {
                    night = !night
                    preferences.edit { putBoolean("night", night) }
                }
            }
        }
    }

    override fun onDestroy() {
        player.stop()
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuranApp(
    repository: QuranRepository, player: VersePlayer,
    night: Boolean, window: Window, onToggleNight: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val preferences = remember { context.getSharedPreferences("reader", Context.MODE_PRIVATE) }
    val luna = remember { LunaAccess(context.applicationContext) }
    var showLunaSettings by remember { mutableStateOf(false) }
    if (showLunaSettings) LunaSettings(luna) { showLunaSettings = false }
    val hitMap = remember { MushafHitMap(context.applicationContext) }
    var reciter by remember {
        val savedEdition = preferences.getString("reciter", "ar.alafasy")
        val savedReciter = Reciter.choices.firstOrNull { (_, edition) -> edition == savedEdition }
        mutableStateOf(savedReciter ?: Reciter.choices.first())
    }
    var bookmarks by remember { mutableStateOf(preferences.getStringSet("bookmarks", emptySet()).orEmpty().toSet()) }
    var lastRead by remember {
        mutableStateOf(VerseReference(
            preferences.getInt("last_surah", 0), preferences.getInt("last_ayah", 1)
        ))
    }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var mode by remember { mutableIntStateOf(preferences.getInt("mode", 0).coerceIn(0, 1)) } // 0: Arabic page, 1: translation
    var chromeVisible by rememberSaveable { mutableStateOf(false) }
    var language by remember { mutableIntStateOf(preferences.getInt("translation_language", 1).coerceIn(0, 2)) }
    var surahs by remember { mutableStateOf<List<Surah>>(emptyList()) }
    var listError by remember { mutableStateOf<String?>(null) }
    var listRetry by remember { mutableIntStateOf(0) }
    val juzTabState = rememberSaveableStateHolder()
    var pendingJuz by remember { mutableStateOf<Int?>(null) }
    var juzError by remember { mutableStateOf<String?>(null) }
    var selected by rememberSaveable { mutableStateOf<Surah?>(null) }
    var openRevision by remember { mutableIntStateOf(0) }
    var chapter by remember { mutableStateOf<Chapter?>(null) }
    var chapterError by remember { mutableStateOf<String?>(null) }
    var chapterRetry by remember { mutableIntStateOf(0) }
    var audioUrls by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var audioError by remember { mutableStateOf<String?>(null) }
    var audioRetry by remember { mutableIntStateOf(0) }
    var currentVerse by remember { mutableIntStateOf(-1) }
    var listening by remember { mutableStateOf(false) }
    var activeRange by remember { mutableStateOf<PlaybackRange?>(null) }
    var rangeSurah by remember { mutableStateOf<Surah?>(null) }
    var rangeStartInput by remember { mutableStateOf("") }
    var rangeEndInput by remember { mutableStateOf("") }
    var rangePlays by remember { mutableStateOf<Int?>(1) }
    var focusedAyah by remember { mutableStateOf<Ayah?>(null) }
    var bookmarkedTarget by remember { mutableStateOf<VerseReference?>(null) }
    var pendingFocusedAyah by remember { mutableStateOf<VerseReference?>(null) }
    var pendingListen by remember { mutableStateOf<VerseReference?>(null) }
    var pendingPlay by remember { mutableStateOf<PendingPlayback?>(null) }
    var currentPage by rememberSaveable { mutableIntStateOf(1) }
    var pageTranslations by remember(mode, currentPage, selected?.number) { mutableStateOf<List<PageTranslation>>(emptyList()) }
    var pageTranslationError by remember(mode, currentPage, selected?.number) { mutableStateOf<String?>(null) }
    var pageTranslationRetry by remember { mutableIntStateOf(0) }
    val verseListState = rememberLazyListState()

    fun markRead(surah: Int, ayah: Int) {
        lastRead = VerseReference(surah, ayah)
        preferences.edit {
            putInt("last_surah", surah)
            putInt("last_ayah", ayah)
        }
    }

    fun openSurah(surah: Surah, ayah: Int = 1) {
        pendingJuz = null
        juzError = null
        player.stop()
        currentVerse = -1
        listening = false
        activeRange = null
        rangeSurah = null
        focusedAyah = null
        bookmarkedTarget = null
        pendingFocusedAyah = null
        pendingListen = null
        pendingPlay = null
        chapter = null
        chapterError = null
        audioError = null
        audioUrls = emptyMap()
        hitMap.pageFor(VerseReference(surah.number, ayah))?.let { currentPage = it }
        selected = surah
        chromeVisible = false
        openRevision++
    }

    fun openReadArabic(surah: Surah, ayah: Int) {
        openSurah(surah, ayah)
        markRead(surah.number, ayah)
        mode = 0
        preferences.edit { putInt("mode", 0) }
    }

    fun openBookmarked(surah: Surah, ayah: Int) {
        openReadArabic(surah, ayah)
        bookmarkedTarget = VerseReference(surah.number, ayah)
    }

    fun openSectionPage(page: Int) {
        val first = hitMap.firstVerseOn(page) ?: return
        val surah = surahs.firstOrNull { it.number == first.surah } ?: return
        openReadArabic(surah, first.ayah)
    }

    fun openPageAyah(reference: VerseReference) {
        val surah = surahs.firstOrNull { it.number == reference.surah } ?: return
        if (selected?.number != reference.surah) {
            openReadArabic(surah, reference.ayah)
            pendingFocusedAyah = reference
        } else {
            bookmarkedTarget = null
            val ayah = chapter?.verses?.firstOrNull { it.number == reference.ayah }
            focusedAyah = ayah
            pendingFocusedAyah = if (ayah == null) reference else null
            markRead(reference.surah, reference.ayah)
        }
    }

    fun toggleBookmark(surah: Int, ayah: Int) {
        val key = "$surah:$ayah"
        bookmarks = if (key in bookmarks) bookmarks - key else bookmarks + key
        preferences.edit { putStringSet("bookmarks", bookmarks) }
    }

    fun shareAyah(surah: Surah, ayah: Ayah, sourceChapter: Chapter) {
        val translations = when (language) {
            1 -> "${ayah.translationEn}\n${sourceChapter.translatorEn}"
            2 -> "${ayah.translationEn}\n${sourceChapter.translatorEn}\n\n${ayah.translationId}\n${sourceChapter.translatorId}"
            else -> "${ayah.translationId}\n${sourceChapter.translatorId}"
        }
        val text = "${surah.name} ${surah.number}:${ayah.number}\n${ayah.arabic}\n\n$translations"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Share"))
    }

    LaunchedEffect(listRetry) {
        listError = null
        try { surahs = repository.surahs() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) {
            selected = null
            listError = "Couldn't load surahs. Check your internet connection."
        }
    }
    LaunchedEffect(pendingJuz) {
        val number = pendingJuz ?: return@LaunchedEffect
        juzError = null
        try {
            val reference = repository.juzStart(number)
            if (pendingJuz != number || tab != 1 || selected != null) return@LaunchedEffect
            val surah = surahs.firstOrNull { it.number == reference.surah && reference.ayah in 1..it.ayahCount }
                ?: error("Unknown Juz start")
            openReadArabic(surah, reference.ayah)
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { juzError = "Couldn't open Juz $number. Try again." }
        finally { if (pendingJuz == number) pendingJuz = null }
    }
    LaunchedEffect(selected?.number, openRevision, chapterRetry, surahs) {
        val surah = selected ?: return@LaunchedEffect
        if (surahs.isEmpty()) return@LaunchedEffect
        chapter = null
        chapterError = null
        try { chapter = repository.chapter(surah.number) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { chapterError = "Couldn't load verses. Try again." }
    }
    LaunchedEffect(selected?.number, openRevision, reciter.edition, audioRetry, surahs) {
        val surah = selected ?: return@LaunchedEffect
        if (surahs.isEmpty()) return@LaunchedEffect
        audioUrls = emptyMap()
        audioError = null
        try { audioUrls = repository.audio(surah.number, reciter.edition) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { audioError = "Couldn't load recitation. Try again." }
    }
    LaunchedEffect(chapterError, audioError, player.error, pendingFocusedAyah, pendingPlay, pendingListen) {
        if (player.error != null) {
            listening = false
            chromeVisible = true
        }
        if ((chapterError != null && pendingFocusedAyah != null) ||
            ((audioError != null || chapterError != null) && (pendingPlay != null || pendingListen != null))
        ) chromeVisible = true
    }
    LaunchedEffect(mode, currentPage, selected?.number, chapter, pageTranslationRetry, surahs) {
        pageTranslations = emptyList()
        pageTranslationError = null
        if (mode != 1 || surahs.isEmpty()) return@LaunchedEffect
        val selectedChapter = chapter ?: return@LaunchedEffect
        val selectedSurah = selected ?: return@LaunchedEffect
        try {
            val references = hitMap.versesOn(currentPage)
            val chapters = references.map { it.surah }.distinct().associateWith { number ->
                if (number == selectedSurah.number) selectedChapter else repository.chapter(number)
            }
            pageTranslations = references.map { reference ->
                val surah = surahs.first { it.number == reference.surah }
                val sourceChapter = chapters.getValue(reference.surah)
                val ayah = sourceChapter.verses.first { it.number == reference.ayah }
                PageTranslation(reference, surah, ayah, sourceChapter)
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { pageTranslationError = "Couldn't load this page's translation. Try again." }
    }
    LaunchedEffect(mode, currentPage, pageTranslations) {
        if (mode == 1 && pageTranslations.isNotEmpty()) verseListState.scrollToItem(0)
    }
    LaunchedEffect(chapter, selected?.number, pendingFocusedAyah, currentPage) {
        val reference = pendingFocusedAyah ?: return@LaunchedEffect
        if (selected?.number != reference.surah) return@LaunchedEffect
        if (reference !in hitMap.versesOn(currentPage)) {
            pendingFocusedAyah = null
            return@LaunchedEffect
        }
        val ayah = chapter?.verses?.firstOrNull { it.number == reference.ayah }
            ?: return@LaunchedEffect
        focusedAyah = ayah
        markRead(reference.surah, reference.ayah)
        pendingFocusedAyah = null
    }

    fun prepareVerse(index: Int): String? {
        val verses = chapter?.verses ?: return null
        val surah = selected ?: return null
        if (index !in verses.indices) return null
        val url = audioUrls[verses[index].number]
        if (url == null) {
            audioError = "Audio for verse ${verses[index].number} is unavailable."
            return null
        }
        currentVerse = index
        val reference = VerseReference(surah.number, verses[index].number)
        if (reference !in hitMap.versesOn(currentPage)) {
            currentPage = hitMap.pageFor(reference) ?: verses[index].page
        }
        markRead(surah.number, verses[index].number)
        return url
    }

    fun queueFollowing(step: PlaybackStep) {
        val verses = chapter?.verses ?: return
        val next = step.next(verses.lastIndex) ?: return
        val number = verses[next.index].number
        val url = audioUrls[number] ?: return
        player.enqueue(url) {
            // Move the page and highlight only when the previous audio has finished.
            prepareVerse(next.index)
            activeRange = next.range
            queueFollowing(next)
        }
    }

    fun playVerses(index: Int, range: PlaybackRange? = null) {
        val verses = chapter?.verses ?: return
        if (index !in verses.indices || (range != null && index !in range.first..range.last)) return
        val url = prepareVerse(index) ?: return
        listening = false
        activeRange = range
        val step = PlaybackStep(index, range)
        player.play(url) {
            val next = PlaybackStep(currentVerse, activeRange).next(verses.lastIndex)
            if (next != null) audioError = "Audio for verse ${verses[next.index].number} is unavailable."
            activeRange = null
        }
        queueFollowing(step)
    }

    fun listenVerse(index: Int) {
        val url = prepareVerse(index) ?: return
        listening = true
        activeRange = null
        player.play(url) { listening = false }
    }

    fun playReference(reference: VerseReference, range: PlaybackRange? = null) {
        if (selected?.number == reference.surah) {
            playVerses(reference.ayah - 1, range)
        } else {
            val surah = surahs.firstOrNull { it.number == reference.surah } ?: return
            val page = currentPage
            openSurah(surah, reference.ayah)
            if (reference in hitMap.versesOn(page)) currentPage = page
            pendingPlay = PendingPlayback(reference, range)
        }
    }

    fun listenReference(reference: VerseReference) {
        if (selected?.number == reference.surah) {
            listenVerse(reference.ayah - 1)
        } else {
            val surah = surahs.firstOrNull { it.number == reference.surah } ?: return
            val page = currentPage
            openSurah(surah, reference.ayah)
            if (reference in hitMap.versesOn(page)) currentPage = page
            pendingListen = reference
        }
    }
    LaunchedEffect(pendingPlay, selected?.number, chapter, audioUrls) {
        val request = pendingPlay ?: return@LaunchedEffect
        val reference = request.reference
        if (selected?.number != reference.surah || chapter == null ||
            audioUrls[reference.ayah] == null
        ) return@LaunchedEffect
        pendingPlay = null
        playVerses(reference.ayah - 1, request.range)
    }
    LaunchedEffect(pendingListen, selected?.number, chapter, audioUrls) {
        val reference = pendingListen ?: return@LaunchedEffect
        if (selected?.number != reference.surah || chapter == null ||
            audioUrls[reference.ayah] == null
        ) return@LaunchedEffect
        pendingListen = null
        listenVerse(reference.ayah - 1)
    }

    fun turnPage(page: Int) {
        if (page !in 1..604) return
        val first = hitMap.firstVerseOn(page) ?: return
        pendingFocusedAyah = null
        pendingPlay = null
        pendingListen = null
        bookmarkedTarget = null
        if (!player.active && first.surah != selected?.number) {
            val keepControls = chromeVisible
            surahs.firstOrNull { it.number == first.surah }?.let { openSurah(it, first.ayah) }
            chromeVisible = keepControls
        }
        currentPage = page
        markRead(first.surah, first.ayah)
    }

    fun backToIndex() {
        player.stop()
        currentVerse = -1
        listening = false
        activeRange = null
        rangeSurah = null
        selected = null
        focusedAyah = null
        bookmarkedTarget = null
        pendingFocusedAyah = null
        pendingListen = null
        pendingPlay = null
    }
    BackHandler(selected != null) { backToIndex() }

    val darkSystemBars = selected != null || night
    val systemBarColor = if (darkSystemBars) Background else MaterialTheme.colorScheme.background
    SideEffect {
        window.navigationBarColor = systemBarColor.toArgb()
        window.statusBarColor = systemBarColor.toArgb()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightNavigationBars = !darkSystemBars
            isAppearanceLightStatusBars = !darkSystemBars
        }
    }

    Scaffold(containerColor = if (selected != null) Background else MaterialTheme.colorScheme.background) { padding ->
        val readerSurah = selected
        if (readerSurah == null) {
            IndexScreen(
                surahs, tab, onTab = {
                    tab = it
                    pendingJuz = null
                }, bookmarks, lastRead,
                error = listError, juzError = juzError,
                retry = { listRetry++ },
                open = ::openReadArabic,
                openBookmarked = ::openBookmarked,
                openJuz = { pendingJuz = it },
                juzTabState = juzTabState, openSectionPage = ::openSectionPage,
                night = night,
                modifier = Modifier.padding(padding)
            )
        } else {
            val verses = chapter?.verses.orEmpty()
            // Lazy items outlive the composition that supplied them while a new page loads.
            val translations = pageTranslations
            val translationFailure = pageTranslationError
            val chapterFailure = chapterError
            val firstOnPage = hitMap.firstVerseOn(currentPage)
            val pageSurah = surahs.firstOrNull { it.number == firstOnPage?.surah }
            val pageSurahName = pageSurah?.name ?: readerSurah.name
            val topControls: @Composable () -> Unit = {
                ReaderChrome {
                    Column {
                        ReaderHeader(
                            title = pageSurahName,
                            night = night,
                            toggleNight = onToggleNight,
                            openLunaSettings = { showLunaSettings = true },
                            back = ::backToIndex,
                            reciter = reciter,
                            onReciterSelect = { next ->
                                if (reciter == next) return@ReaderHeader
                                pendingPlay = null
                                pendingListen = null
                                audioUrls = emptyMap()
                                player.stop()
                                currentVerse = -1
                                listening = false
                                activeRange = null
                                reciter = next
                                preferences.edit { putString("reciter", next.edition) }
                            },
                            language = language,
                            onLanguageSelect = { next ->
                                language = next
                                preferences.edit { putInt("translation_language", next) }
                            },
                            rangeAvailable = pageSurah != null,
                            rangeActive = activeRange != null,
                            onSetRange = {
                                if (firstOnPage != null && pageSurah != null) {
                                    // Snapshot the visible page so playback cannot change an open form.
                                    val first = firstOnPage.ayah.toString()
                                    rangeStartInput = first
                                    rangeEndInput = first
                                    val range = activeRange
                                    rangePlays = if (range == null) 1 else range.totalPlays
                                    rangeSurah = pageSurah
                                }
                            },
                            onEndRange = {
                                player.stop()
                                currentVerse = -1
                                listening = false
                                activeRange = null
                            }
                        )
                        Row(Modifier.fillMaxWidth()) {
                            listOf("Read Arabic", "Translation").forEachIndexed { index, label ->
                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                    TextButton(onClick = {
                                        pendingFocusedAyah = null
                                        mode = index
                                        chromeVisible = false
                                        preferences.edit { putInt("mode", index) }
                                    }, modifier = Modifier.fillMaxWidth()) {
                                        Text(label, color = if (mode == index) MaterialTheme.colorScheme.onSurface else Color.Gray)
                                    }
                                    HorizontalDivider(
                                        Modifier.padding(horizontal = 22.dp),
                                        thickness = 2.dp,
                                        color = if (mode == index) Brand else Color.Transparent
                                    )
                                }
                            }
                        }
                        if (mode == 0) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    pageSurahName, Modifier.weight(1f).padding(end = 12.dp),
                                    fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                Text(juzSectionForPage(currentPage)?.label.orEmpty(), fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
            var topControlsHeightPx by remember { mutableIntStateOf(0) }
            var bottomControlsHeightPx by remember { mutableIntStateOf(0) }
            val bottomControls: @Composable () -> Unit = {
                ReaderChrome {
                    Column {
                        Text(
                            "$currentPage / 604 — ${reciter.label}",
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                            textAlign = TextAlign.Center, fontSize = 13.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        audioError?.let { message ->
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(message, Modifier.weight(1f), color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                                TextButton(onClick = { audioRetry++ }) { Text("Retry") }
                            }
                        }
                        chapterError?.takeIf { mode == 0 }?.let { message ->
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(message, Modifier.weight(1f), color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                                TextButton(onClick = { chapterRetry++ }) { Text("Retry") }
                            }
                        }
                        PlayerBar(
                            player, currentVerse, verses.size, activeRange, listening,
                            verses.isEmpty() || audioUrls.isEmpty(),
                            onPrevious = { playVerses((currentVerse - 1).coerceAtLeast(activeRange?.first ?: 0), activeRange) },
                            onNext = { playVerses((currentVerse + 1).coerceAtMost(activeRange?.last ?: verses.lastIndex), activeRange) },
                            onToggle = {
                                val playingOnPage = verses.getOrNull(currentVerse)?.let {
                                    VerseReference(readerSurah.number, it.number) in hitMap.versesOn(currentPage)
                                } == true
                                if (player.active && !listening) {
                                    player.toggle()
                                } else if (listening && playingOnPage) {
                                    playVerses(currentVerse)
                                } else if (currentVerse < 0 || !playingOnPage) {
                                    hitMap.firstVerseOn(currentPage)?.let { playReference(it) }
                                } else {
                                    playVerses(currentVerse, activeRange)
                                }
                            }
                        )
                    }
                }
            }

            if (mode == 0 || (chapter != null && chapterError == null)) {
                Box(Modifier.fillMaxSize().padding(padding)) {
                    if (mode == 0) {
                        MushafPage(
                            currentPage, night, hitMap,
                            selectedAyah = focusedAyah?.let { VerseReference(readerSurah.number, it.number) }
                                ?: pendingFocusedAyah
                                ?: (if (player.active) verses.getOrNull(currentVerse)?.let {
                                    VerseReference(readerSurah.number, it.number)
                                } else null)
                                ?: bookmarkedTarget,
                            chromeVisible = chromeVisible,
                            onToggleControls = { chromeVisible = !chromeVisible },
                            onPrevious = { turnPage(currentPage - 1) },
                            onNext = { turnPage(currentPage + 1) },
                            onLongPressAt = { x, y, width, height ->
                                hitMap.verseAt(currentPage, x, y, width, height)
                                    ?.let(::openPageAyah)
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        if (translationFailure != null) {
                            Failure(translationFailure) { pageTranslationRetry++ }
                        } else if (translations.isEmpty()) {
                            Loading()
                        } else LazyColumn(
                            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                                .semantics {
                                    customActions = listOf(
                                        CustomAccessibilityAction(
                                            if (chromeVisible) "Hide reading controls" else "Show reading controls"
                                        ) { chromeVisible = !chromeVisible; true }
                                    )
                                }
                                .pointerInput(chromeVisible) {
                                    detectTapGestures(onTap = { chromeVisible = !chromeVisible })
                                },
                            state = verseListState,
                            // The player overlays the list and can grow for playback status or errors.
                            contentPadding = PaddingValues(
                                top = if (chromeVisible) with(LocalDensity.current) { topControlsHeightPx.toDp() } else 0.dp,
                                bottom = if (chromeVisible) with(LocalDensity.current) {
                                    bottomControlsHeightPx.toDp()
                                } else 0.dp
                            )
                        ) {
                            items(translations, key = { "${it.reference.surah}:${it.reference.ayah}" }) { item ->
                                AyahCard(
                                    item.ayah, night, language, item.chapter,
                                    label = if (translations.any { it.surah.number != item.surah.number })
                                        "${item.surah.name} • Ayah ${item.ayah.number}" else "Ayah ${item.ayah.number}",
                                    isBookmarked = "${item.surah.number}:${item.ayah.number}" in bookmarks,
                                    audioReady = if (item.surah.number == readerSurah.number)
                                        audioUrls.containsKey(item.ayah.number) else true,
                                    play = { listenReference(item.reference) },
                                    bookmark = { toggleBookmark(item.surah.number, item.ayah.number) },
                                    share = { shareAyah(item.surah, item.ayah, item.chapter) },
                                ) {
                                    markRead(item.surah.number, item.ayah.number)
                                    chromeVisible = !chromeVisible
                                }
                            }
                            item {
                                Text(
                                    "Arabic: King Fahd Qur'an Printing Complex (Hafs v22) • Translation: ${translationCredits(translations.first().chapter, language)}",
                                    Modifier.fillMaxWidth().padding(20.dp),
                                    color = Color.Gray, fontSize = 12.sp, textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                    AnimatedVisibility(
                        visible = chromeVisible,
                        modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth()
                            .onSizeChanged { topControlsHeightPx = it.height },
                        enter = slideInVertically(animationSpec = tween(ReaderChromeAnimationDurationMs)) { -it } + fadeIn(tween(ReaderChromeAnimationDurationMs)),
                        exit = slideOutVertically(animationSpec = tween(ReaderChromeAnimationDurationMs)) { -it } + fadeOut(tween(ReaderChromeAnimationDurationMs))
                    ) { topControls() }
                    AnimatedVisibility(
                        visible = chromeVisible,
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                            .onSizeChanged { bottomControlsHeightPx = it.height },
                        enter = slideInVertically(animationSpec = tween(ReaderChromeAnimationDurationMs)) { it } + fadeIn(tween(ReaderChromeAnimationDurationMs)),
                        exit = slideOutVertically(animationSpec = tween(ReaderChromeAnimationDurationMs)) { it } + fadeOut(tween(ReaderChromeAnimationDurationMs))
                    ) { bottomControls() }
                }
            } else {
                Column(Modifier.fillMaxSize().padding(padding).background(MaterialTheme.colorScheme.background)) {
                    topControls()
                    if (chapterFailure != null) Failure(chapterFailure) { chapterRetry++ }
                    else if (chapter == null) Loading()
                }
            }
        }
    }

    val targetSurah = rangeSurah
    if (targetSurah != null) {
        val count = targetSurah.ayahCount
        val canStart = targetSurah.number != selected?.number || (chapter != null && audioUrls.isNotEmpty())
        val from = rangeStartInput.toIntOrNull()
        val to = rangeEndInput.toIntOrNull()
        val validRange = from != null && to != null && from in 1..count && to in from..count
        ModalBottomSheet(
            onDismissRequest = { rangeSurah = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp)) {
                Text("Play a range", fontWeight = FontWeight.Bold)
                Text("${targetSurah.name} • Choose ayahs from 1 to $count", color = Color.Gray, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = rangeStartInput,
                        onValueChange = { rangeStartInput = it.filter { digit -> digit in '0'..'9' }.take(3) },
                        label = { Text("From ayah") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = rangeEndInput,
                        onValueChange = { rangeEndInput = it.filter { digit -> digit in '0'..'9' }.take(3) },
                        label = { Text("To ayah") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (!validRange) {
                    Text("Choose a start and end between 1 and $count, in order.", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
                Spacer(Modifier.height(8.dp))
                RangeRepeatSelector(rangePlays, onSelect = { rangePlays = it })
                Spacer(Modifier.height(8.dp))
                Button(onClick = {
                    if (!validRange) return@Button
                    val range = PlaybackRange(from - 1, to - 1, rangePlays)
                    rangeSurah = null
                    playReference(VerseReference(targetSurah.number, range.first + 1), range)
                }, enabled = validRange && canStart) {
                    Text("Play range")
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    val ayah = focusedAyah
    val surah = selected
    if (ayah != null && surah != null) {
        ModalBottomSheet(
            onDismissRequest = { focusedAyah = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)
        ) {
            // The Material drag handle sits above this column and retains native dismissal.
            Column(
                Modifier.fillMaxWidth()
                    .nestedScroll(AyahSheetScrollBoundary)
                    .pointerInput(Unit) {
                        // Catch vertical drags that start on non-scrolling content (tabs, gaps, actions).
                        detectVerticalDragGestures { change, _ -> change.consume() }
                    }
                    .padding(bottom = 8.dp)
            ) {
                key(surah.number, ayah.number) {
                    val label = "${surah.name} • ${surah.number}:${ayah.number}"
                    Text(
                        label,
                        Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                        fontWeight = FontWeight.Bold
                    )
                    AyahStudyPanel(
                        ayah.morphology,
                        Modifier.weight(1f, fill = false),
                        onOpenWord = { index ->
                            val title = "${surah.name} · ${surah.number}:${ayah.number} · Word ${index + 1}"
                            context.startActivity(GrammarActivity.intent(context, title, ayah.morphology[index], night))
                        },
                        lunaPage = { active, viewport ->
                            key(luna.keyVersion) { LunaChat(luna, surah, ayah, active, viewport) }
                        },
                        translationActions = {
                            HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = if (night) DarkLine else LightLine)
                            AyahActions(
                                isBookmarked = "${surah.number}:${ayah.number}" in bookmarks,
                                audioReady = audioUrls.containsKey(ayah.number),
                                bookmark = { toggleBookmark(surah.number, ayah.number) },
                                share = { chapter?.let { shareAyah(surah, ayah, it) } },
                                listen = { listenVerse(ayah.number - 1) }
                            )
                        }
                    ) {
                        TranslationContent(ayah, language, night)
                        Text(
                            "Translation: ${chapter?.let { translationCredits(it, language) }.orEmpty()}",
                            Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

// Let children scroll first, then absorb only the leftover vertical distance and velocity
// at either end. Horizontal motion remains available for switching study tabs.
internal object AyahSheetScrollBoundary : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
        Offset(0f, available.y)

    override suspend fun onPostFling(consumed: Velocity, available: Velocity) =
        Velocity(0f, available.y)
}

@Composable
private fun AyahActions(
    isBookmarked: Boolean, audioReady: Boolean,
    bookmark: () -> Unit, share: () -> Unit, listen: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val action = Modifier.weight(1f)
        AyahActionText(
            label = if (isBookmarked) "Bookmarked" else "Bookmark",
            modifier = action.semantics {
                stateDescription = if (isBookmarked) "Bookmarked" else "Not bookmarked"
            },
            onClick = bookmark
        )
        AyahActionText("Share", action, onClick = share)
        AyahActionText("Listen", action, color = Brand, enabled = audioReady, onClick = listen)
    }
}

@Composable
private fun AyahActionText(
    label: String,
    modifier: Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Text(
        label,
        modifier.clip(RoundedCornerShape(12.dp)).clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(bounded = true, color = color),
            role = Role.Button,
            enabled = enabled,
            onClick = onClick
        ).heightIn(min = 56.dp).wrapContentHeight(),
        color = if (enabled) color else Color.Gray,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyMedium
    )
}

@Composable
private fun RangeRepeatSelector(totalPlays: Int?, onSelect: (Int?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    fun label(count: Int?) = when (count) {
        null -> "Until stopped"
        1 -> "Play once"
        else -> "$count plays"
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Repeat range", Modifier.weight(1f), fontWeight = FontWeight.Medium)
        Box {
            TextButton(onClick = { expanded = true }) { Text("${label(totalPlays)}  ▾") }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                listOf(1, 2, 3, 5, 10, null).forEach { count ->
                    DropdownMenuItem(
                        text = { Text(if (count == totalPlays) "✓  ${label(count)}" else label(count)) },
                        onClick = {
                            onSelect(count)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun IndexScreen(
    surahs: List<Surah>, tab: Int, onTab: (Int) -> Unit,
    bookmarks: Set<String>, lastRead: VerseReference,
    error: String?, juzError: String?, retry: () -> Unit,
    open: (Surah, Int) -> Unit, openBookmarked: (Surah, Int) -> Unit,
    openJuz: (Int) -> Unit,
    juzTabState: SaveableStateHolder, openSectionPage: (Int) -> Unit,
    night: Boolean,
    modifier: Modifier = Modifier
) {
    var query by rememberSaveable { mutableStateOf("") }
    Column(modifier.fillMaxSize()) {
        Surface(color = SurfaceBlack) {
            Column {
                Column(Modifier.padding(start = 22.dp, top = 19.dp, bottom = 10.dp)) {
                    Text("Glossa AI", color = TextWhite, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                    Text("QUR'AN VERSION", color = TextWhite.copy(alpha = 0.62f), fontSize = 11.sp)
                }
                TabRow(selectedTabIndex = tab, containerColor = SurfaceBlack, contentColor = Brand) {
                    listOf("SURAH", "JUZ", "BOOKMARKS").forEachIndexed { index, title ->
                        Tab(selected = tab == index, onClick = { onTab(index) }, text = {
                            Text(title, fontSize = 12.sp, color = if (tab == index) TextWhite else TextWhite.copy(alpha = 0.6f))
                        })
                    }
                }
            }
        }
        if (lastRead.surah in 1..114 && surahs.isNotEmpty()) {
            val lastSurah = surahs.firstOrNull { it.number == lastRead.surah }
            if (lastSurah != null) {
                Card(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp).clickable {
                        open(lastSurah, lastRead.ayah.coerceIn(1, lastSurah.ayahCount))
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, if (night) DarkLine else LightLine),
                    colors = CardDefaults.cardColors(containerColor = if (night) CardsBlack else Paper)
                ) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 17.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Continue reading", fontSize = 12.sp, color = Color.Gray)
                            Text("${lastSurah.name}  •  Verse ${lastRead.ayah.coerceIn(1, lastSurah.ayahCount)}", fontWeight = FontWeight.SemiBold)
                        }
                        Text("›", fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
        if (error != null) { Failure(error, retry); return@Column }
        if (surahs.isEmpty()) { Loading(); return@Column }
        when (tab) {
            0 -> {
                OutlinedTextField(
                    query, onValueChange = { query = it },
                    placeholder = { Text("Search surahs") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp)
                )
                val filtered = surahs.filter {
                    it.number.toString() == query.trim() ||
                        it.name.contains(query.trim(), ignoreCase = true) ||
                        it.arabicName.contains(query.trim())
                }
                if (filtered.isEmpty()) Text("No surahs found.", Modifier.padding(24.dp))
                LazyColumn(Modifier.weight(1f)) { items(filtered, key = { it.number }) { SurahRow(it, night) { open(it, 1) } } }
            }
            1 -> {
                juzError?.let { Text(it, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) }
                juzTabState.SaveableStateProvider("juz") {
                    JuzList(night, openJuz, openSectionPage, Modifier.weight(1f))
                }
            }
            else -> {
                val entries = bookmarks.asSequence().mapNotNull { key ->
                    val parts = key.split(':')
                    val surah = surahs.firstOrNull { it.number == parts.getOrNull(0)?.toIntOrNull() }
                    val ayah = parts.getOrNull(1)?.toIntOrNull()
                    if (surah != null && ayah != null && ayah in 1..surah.ayahCount) surah to ayah else null
                }.sortedWith(compareBy({ it.first.number }, { it.second })).toList()
                if (entries.isEmpty()) Text("No bookmarked verses yet.", Modifier.padding(24.dp))
                LazyColumn(Modifier.weight(1f)) {
                    items(entries, key = { "${it.first.number}:${it.second}" }) { (surah, ayah) ->
                        Row(
                            Modifier.fillMaxWidth().clickable { openBookmarked(surah, ayah) }.padding(22.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${surah.name} • Verse $ayah", Modifier.weight(1f))
                            Text("★", color = if (night) TextWhite else Gold)
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun JuzList(
    night: Boolean, openJuz: (Int) -> Unit, openPage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var expandedJuz by rememberSaveable { mutableIntStateOf(0) }
    val listState = rememberLazyListState()

    LazyColumn(modifier, state = listState) {
        items(juzSections.size, key = { it + 1 }) { index ->
            val number = index + 1
            val parts = juzSections[index]
            val expanded = expandedJuz == number
            val transition = updateTransition(expanded, label = "Juz disclosure")
            val angle by transition.animateFloat(
                transitionSpec = { tween(240) }, label = "Juz arrow"
            ) { if (it) 180f else 0f }
            val requester = remember { BringIntoViewRequester() }
            // Let the rows settle before revealing only the portion below the viewport.
            LaunchedEffect(expanded) {
                if (expanded && !transition.currentState) {
                    snapshotFlow { transition.currentState && !transition.isRunning }.first { it }
                    if (!listState.isScrollInProgress) requester.bringIntoView()
                }
            }
            Column(Modifier.fillMaxWidth().bringIntoViewRequester(requester)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Juz $number",
                        Modifier.weight(1f).clickable { openJuz(number) }
                            .padding(horizontal = 22.dp, vertical = 18.dp),
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(
                        onClick = { expandedJuz = if (expanded) 0 else number },
                        modifier = Modifier.padding(end = 10.dp).semantics {
                            contentDescription = "Juz $number sections A to D"
                            stateDescription = if (expanded) "Expanded" else "Collapsed"
                        }
                    ) {
                        val tint = if (expanded) Brand else MaterialTheme.colorScheme.onSurface
                        Text("A–D", fontSize = 14.sp, color = tint)
                        Spacer(Modifier.size(6.dp))
                        Text("▾", Modifier.graphicsLayer { rotationZ = angle }, fontSize = 14.sp, color = tint)
                    }
                }
                transition.AnimatedVisibility(
                    visible = { it },
                    enter = expandVertically(tween(280), expandFrom = Alignment.Top) + fadeIn(tween(200)),
                    exit = shrinkVertically(tween(220), shrinkTowards = Alignment.Top) + fadeOut(tween(150))
                ) {
                    Column(Modifier.fillMaxWidth().background(if (night) CardsBlack else Paper)) {
                        parts.forEach { part ->
                            Row(
                                Modifier.fillMaxWidth().clickable(enabled = expanded) { openPage(part.pages.first) }
                                    .padding(start = 36.dp, end = 22.dp, top = 14.dp, bottom = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(part.label, fontWeight = FontWeight.Medium)
                                Text(
                                    "Pages ${part.pages.first}–${part.pages.last}",
                                    Modifier.weight(1f).padding(horizontal = 12.dp),
                                    textAlign = TextAlign.End,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                                )
                                Text("›", fontSize = 18.sp)
                            }
                        }
                    }
                }
            }
            HorizontalDivider(Modifier.padding(horizontal = 22.dp), color = if (night) DarkLine else LightLine)
        }
    }
}

@Composable
private fun SurahRow(surah: Surah, night: Boolean, open: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = open).padding(horizontal = 22.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(surah.number.toString(), Modifier.padding(end = 22.dp), color = Color.Gray, fontSize = 15.sp)
        Column(Modifier.weight(1f)) {
            Text(surah.name, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${surah.ayahCount} verses • ${if (surah.revelationType == "Meccan") "Meccan" else "Medinan"}", fontSize = 12.sp, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(surah.arabicName, Modifier.widthIn(max = 110.dp), color = if (night) TextWhite else ArabicBlack, fontSize = 20.sp, textAlign = TextAlign.Right, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    HorizontalDivider(Modifier.padding(horizontal = 22.dp), color = if (night) DarkLine else LightLine)
}

@Composable
private fun ReaderHeader(
    title: String, night: Boolean, toggleNight: () -> Unit, back: () -> Unit,
    openLunaSettings: () -> Unit,
    reciter: Reciter, onReciterSelect: (Reciter) -> Unit,
    language: Int, onLanguageSelect: (Int) -> Unit,
    rangeAvailable: Boolean, rangeActive: Boolean,
    onSetRange: () -> Unit, onEndRange: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var menuPage by remember { mutableIntStateOf(0) }
    fun closeMenu() { expanded = false; menuPage = 0 }
    Surface(color = SurfaceBlack) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = back, modifier = Modifier.semantics { contentDescription = "Back to index" }) {
                Text("‹", color = TextWhite, fontSize = 26.sp)
            }
            Text(title, Modifier.weight(1f), color = TextWhite, textAlign = TextAlign.Center,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box {
                IconButton(onClick = { menuPage = 0; expanded = true },
                    modifier = Modifier.semantics { contentDescription = "Reader settings" }) {
                    Text("⋮", color = TextWhite, fontSize = 26.sp)
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { closeMenu() }) {
                    when (menuPage) {
                        1 -> {
                            DropdownMenuItem(text = { Text("‹ Settings") }, onClick = { menuPage = 0 })
                            Reciter.choices.forEach { item ->
                                DropdownMenuItem(
                                    text = { Text("${if (item == reciter) "✓  " else ""}${item.label}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    onClick = { closeMenu(); onReciterSelect(item) }
                                )
                            }
                        }
                        2 -> {
                            DropdownMenuItem(text = { Text("‹ Settings") }, onClick = { menuPage = 0 })
                            listOf(1 to "English", 0 to "Indonesian", 2 to "English + Indonesian").forEach { (value, label) ->
                                DropdownMenuItem(text = { Text("${if (value == language) "✓  " else ""}$label") },
                                    onClick = { closeMenu(); onLanguageSelect(value) })
                            }
                        }
                        else -> {
                            DropdownMenuItem(text = { Text("Play ayah range") }, enabled = rangeAvailable,
                                onClick = { closeMenu(); onSetRange() })
                            if (rangeActive) {
                                DropdownMenuItem(text = { Text("End range") }, onClick = { closeMenu(); onEndRange() })
                            }
                            DropdownMenuItem(text = {
                                Column {
                                    Text("Reciter")
                                    Text(reciter.label, color = Color.Gray, fontSize = 12.sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }, onClick = { menuPage = 1 })
                            val languageName = listOf("Indonesian", "English", "English + Indonesian")[language]
                            DropdownMenuItem(text = {
                                Column {
                                    Text("Translation language")
                                    Text(languageName, color = Color.Gray, fontSize = 12.sp)
                                }
                            }, onClick = { menuPage = 2 })
                            DropdownMenuItem(text = { Text("Glossa AI") },
                                onClick = { closeMenu(); openLunaSettings() })
                            HorizontalDivider()
                            DropdownMenuItem(text = { Text(if (night) "Switch to light mode" else "Switch to dark mode") },
                                onClick = { closeMenu(); toggleNight() })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MushafPage(
    page: Int, night: Boolean,
    hitMap: MushafHitMap, selectedAyah: VerseReference?,
    chromeVisible: Boolean, onToggleControls: () -> Unit,
    onPrevious: () -> Unit, onNext: () -> Unit,
    onLongPressAt: (Float, Float, Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    // Keep decoded neighbors when they move into view. All three pages
    // fit the same canvas, independent of margins, titles or line lengths.
    val bitmaps = (maxOf(1, page - 1)..minOf(604, page + 1)).associateWith { number ->
        androidx.compose.runtime.key(number) {
            remember(context) {
                context.assets.open("mushaf/$number.png").use { BitmapFactory.decodeStream(it) }
            }
        }
    }
    val bitmap = bitmaps.getValue(page)
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    val previousImage = bitmaps[page - 1]?.asImageBitmap()
    val nextImage = bitmaps[page + 1]?.asImageBitmap()
    val inkFilter = if (night) mushafNightFilter else null
    val pageColor = if (night) Color.Black else Paper
    val swipeThreshold = with(LocalDensity.current) { 64.dp.toPx() }
    var pageWidth by remember { mutableIntStateOf(0) }
    var dragOffset by remember(page) { mutableFloatStateOf(0f) }
    var settling by remember(page) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val visiblePage by rememberUpdatedState(page)
    fun settle(target: Float) {
        if (settling) return
        settling = true
        scope.launch {
            val animation = Animatable(dragOffset)
            animation.animateTo(target, tween(220)) { dragOffset = value }
            if (visiblePage != page) return@launch
            when {
                target > 0f -> onNext()
                target < 0f -> onPrevious()
            }
            dragOffset = 0f
            settling = false
        }
    }
    val latestLongPressAt by rememberUpdatedState(onLongPressAt)
    val latestToggleControls by rememberUpdatedState(onToggleControls)
    val highlightAreas = remember(page, selectedAyah, bitmap) {
        selectedAyah?.let { hitMap.areasFor(page, it, bitmap.width, bitmap.height) }
            ?.let { MushafHighlight.tighten(bitmap, it) }
            ?: emptyList()
    }
    Surface(modifier.fillMaxWidth().padding(vertical = 4.dp), color = pageColor) {
        Box(
            Modifier.fillMaxSize().clipToBounds().onSizeChanged {
                pageWidth = it.width
            }
                .pointerInput(page, swipeThreshold, pageWidth) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val target = when {
                                dragOffset >= swipeThreshold && page < 604 -> pageWidth.toFloat()
                                dragOffset <= -swipeThreshold && page > 1 -> -pageWidth.toFloat()
                                else -> 0f
                            }
                            settle(target)
                        },
                        onDragCancel = { settle(0f) },
                        onHorizontalDrag = { change, dragAmount ->
                            if (!settling) {
                                dragOffset = (dragOffset + dragAmount).coerceIn(
                                    if (page > 1) -pageWidth.toFloat() else 0f,
                                    if (page < 604) pageWidth.toFloat() else 0f
                                )
                            }
                            change.consume()
                        }
                    )
            }
        ) {
            if (dragOffset > 0f && nextImage != null) {
                Image(
                    bitmap = nextImage, contentDescription = null,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        translationX = dragOffset - pageWidth
                    },
                    colorFilter = inkFilter,
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.High
                )
            }
            if (dragOffset < 0f && previousImage != null) {
                Image(
                    bitmap = previousImage, contentDescription = null,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        translationX = dragOffset + pageWidth
                    },
                    colorFilter = inkFilter,
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.High
                )
            }
            Column(
                Modifier.fillMaxSize().graphicsLayer { translationX = dragOffset }
            ) {
                Box(
                    Modifier.fillMaxWidth().weight(1f)
                        .semantics {
                            contentDescription = "Mushaf Madinah Hafs page $page. Tap to show or hide reading controls. Long press an ayah to select it. Swipe right for the next page or left for the previous page."
                            customActions = listOf(
                                CustomAccessibilityAction(if (chromeVisible) "Hide reading controls" else "Show reading controls") {
                                    onToggleControls()
                                    true
                                },
                                CustomAccessibilityAction("Next page") {
                                    if (page < 604) { onNext(); true } else false
                                },
                                CustomAccessibilityAction("Previous page") {
                                    if (page > 1) { onPrevious(); true } else false
                                }
                            )
                        }
                        .pointerInput(page, image.width, image.height) {
                            detectTapGestures(
                                onTap = { latestToggleControls() },
                                onLongPress = { tap ->
                                    val fit = MushafPageFit(size.width, size.height, image.width, image.height)
                                    val x = (tap.x - fit.left) / fit.scale
                                    val y = (tap.y - fit.top) / fit.scale
                                    if (x in 0f..image.width.toFloat() &&
                                        y in 0f..image.height.toFloat()
                                    ) latestLongPressAt(x, y, image.width, image.height)
                                }
                            )
                        }
                ) {
                    Image(
                        bitmap = image,
                        contentDescription = null,
                        modifier = Modifier.matchParentSize(),
                        colorFilter = inkFilter,
                        contentScale = ContentScale.Fit,
                        filterQuality = FilterQuality.High
                    )
                    if (highlightAreas.isNotEmpty()) {
                        Canvas(Modifier.matchParentSize()) {
                            val fit = MushafPageFit(size.width.toInt(), size.height.toInt(), image.width, image.height)
                            highlightAreas.forEach { area ->
                                drawRoundRect(
                                    color = if (night) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.10f),
                                    topLeft = Offset(fit.left + area.left * fit.scale, fit.top + area.top * fit.scale),
                                    size = Size(area.width() * fit.scale, area.height() * fit.scale),
                                    cornerRadius = CornerRadius(3.dp.toPx())
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun translationCredits(chapter: Chapter, language: Int): String = when (language) {
    1 -> chapter.translatorEn
    2 -> "${chapter.translatorEn} • ${chapter.translatorId}"
    else -> chapter.translatorId
}

@Composable
private fun TranslationContent(ayah: Ayah, language: Int, night: Boolean) {
    Column {
        Text(
            ayah.arabic, Modifier.fillMaxWidth().padding(vertical = 10.dp),
            color = if (night) TextWhite else ArabicBlack,
            textAlign = TextAlign.Right, fontSize = 29.sp, lineHeight = 53.sp,
            style = TextStyle(textDirection = TextDirection.Rtl, fontFamily = QuranArabicFont)
        )
        HorizontalDivider()
        Spacer(Modifier.height(12.dp))
        if (language != 0) {
            if (language == 2) Text("ENGLISH", color = Color.Gray, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(ayah.translationEn, lineHeight = 25.sp)
        }
        if (language == 2) Spacer(Modifier.height(14.dp))
        if (language != 1) {
            if (language == 2) Text("INDONESIAN", color = Color.Gray, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(ayah.translationId, lineHeight = 25.sp)
        }
    }
}

@Composable
internal fun ReaderCard(night: Boolean, content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (night) DarkLine else LightLine),
        colors = CardDefaults.cardColors(containerColor = if (night) CardsBlack else Paper)
    ) {
        content()
    }
}

@Composable
private fun AyahCard(
    ayah: Ayah, night: Boolean, language: Int, chapter: Chapter,
    label: String, isBookmarked: Boolean, audioReady: Boolean,
    play: () -> Unit, bookmark: () -> Unit, share: () -> Unit, read: () -> Unit
) {
    var actionsExpanded by remember { mutableStateOf(value = false) }
    ReaderCard(night) {
        Column(
            Modifier.fillMaxWidth().clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = read
            ).padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
                Box {
                    IconButton(onClick = { actionsExpanded = true }, modifier = Modifier.semantics { contentDescription = "Ayah actions" }) {
                        Text("⋮", color = MaterialTheme.colorScheme.onSurface, fontSize = 24.sp)
                    }
                    DropdownMenu(expanded = actionsExpanded, onDismissRequest = { actionsExpanded = false }) {
                        DropdownMenuItem(text = { Text("Listen") }, enabled = audioReady, onClick = {
                            actionsExpanded = false
                            play()
                        })
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (isBookmarked) "Bookmarked" else "Bookmark",
                                    color = Brand
                                )
                            },
                            modifier = Modifier.semantics {
                                stateDescription = if (isBookmarked) "Bookmarked" else "Not bookmarked"
                            },
                            onClick = {
                                actionsExpanded = false
                                bookmark()
                            }
                        )
                        DropdownMenuItem(text = { Text("Share") }, onClick = {
                            actionsExpanded = false
                            share()
                        })
                    }
                }
            }
            TranslationContent(ayah, language, night)
            Text(translationCredits(chapter, language), Modifier.padding(top = 12.dp), color = Color.Gray, fontSize = 11.sp)
        }
    }
}

@Composable
private fun PlayerBar(
    player: VersePlayer, verse: Int, count: Int, range: PlaybackRange?, listening: Boolean, audioLoading: Boolean,
    onPrevious: () -> Unit, onNext: () -> Unit, onToggle: () -> Unit
) {
    Surface(color = SurfaceBlack, shadowElevation = 2.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            if (verse >= 0) {
                Text(
                    "Verse ${verse + 1} of $count${range?.let { " • Range ${it.first + 1}–${it.last + 1}${it.progress}" } ?: ""}${if (player.loading) " • Loading…" else ""}",
                    Modifier.fillMaxWidth(), color = Color.Gray, fontSize = 12.sp, textAlign = TextAlign.Center,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            player.error?.let { Text(it, color = Color(0xFFFFA598), fontSize = 12.sp) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                val canGoPrevious = verse > (range?.first ?: 0) && !audioLoading
                val canGoNext = verse in 0 until (range?.last ?: count - 1) && !audioLoading
                TextButton(onClick = onPrevious, modifier = Modifier.semantics { contentDescription = "Previous verse" }, enabled = canGoPrevious) {
                    Text("‹", color = if (canGoPrevious) TextWhite else Color.Gray, fontSize = 26.sp)
                }
                Button(onClick = onToggle, enabled = !audioLoading && (!player.loading || listening)) {
                    Text(if (player.playing && !listening) "Pause" else "Play")
                }
                TextButton(onClick = onNext, modifier = Modifier.semantics { contentDescription = "Next verse" }, enabled = canGoNext) {
                    Text("›", color = if (canGoNext) TextWhite else Color.Gray, fontSize = 26.sp)
                }
            }
        }
    }
}

@Composable
private fun Loading() {
    Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
private fun Failure(message: String, retry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        TextButton(onClick = retry) { Text("Retry") }
    }
}

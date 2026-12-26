package com.muttaqien.glossaquran

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.Window
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val Brand = Color(0xFFEF4D4D)
private val Background = Color.Black
private val SurfaceBlack = Color(0xFF101010)
private val CardsBlack = Color(0xFF171717)
private val RaisedBlack = Color(0xFF202020)
private val DarkLine = Color(0xFF303030)
private val TextWhite = Color(0xFFF8F8F8)
private val Paper = Color(0xFFFFFEFA)
private val Ink = Color(0xFF222423)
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

// Keep the departing page's cards and scroll position until it slides off screen.
private data class TranslationFrame(
    val page: Int, val cards: List<PageTranslation>, val error: UiMessage?,
    val scroll: LazyListState, val showSurah: Boolean
)

@Composable
private fun TranslationPages(
    frame: TranslationFrame, keys: VolumeNavigation?, turnPage: (Int) -> Unit,
    content: @Composable (TranslationFrame) -> Unit
) {
    var keyDestination by remember(keys) { mutableIntStateOf(0) }
    val transition = updateTransition(frame, label = "Translation page")
    VolumePageTurns(keys, frame.page, busy = transition.currentState.page != frame.page) { target ->
        keyDestination = target
        turnPage(target)
    }
    transition.AnimatedContent(
        contentKey = { it.page },
        transitionSpec = {
            val direction = targetState.page.compareTo(initialState.page)
            if (targetState.page == keyDestination && direction != 0) {
                slideInHorizontally(tween(PageSwipeMillis)) { -direction * it } togetherWith
                    slideOutHorizontally(tween(PageSwipeMillis)) { direction * it }
            } else EnterTransition.None togetherWith ExitTransition.None
        }
    ) { content(it) }
}

@Composable
private fun ReaderChrome(containerColor: Color = CardsBlack, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = ReaderChromeScheme) {
        Surface(color = containerColor) { content() }
    }
}

// Keep system insets dark without overriding the selected palette inside the page.
@Composable
internal fun ThemedPage(content: @Composable () -> Unit) = ThemedPage(Modifier.safeDrawingPadding(), content)

@Composable
private fun ThemedPage(modifier: Modifier, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.background(Background).then(modifier).fillMaxSize(),
        color = colors.background, contentColor = colors.onBackground,
        content = content
    )
}

@Composable
internal fun DarkHeader(content: @Composable ColumnScope.() -> Unit) {
    ReaderChrome(SurfaceBlack) { Column(Modifier.fillMaxWidth(), content = content) }
}

private val LightScheme = lightColorScheme(
    primary = Color(0xFFB32632), onPrimary = Color.White,
    primaryContainer = Color(0xFFFCE4E5), onPrimaryContainer = Ink,
    secondary = Color(0xFF705229), onSecondary = Color.White,
    secondaryContainer = Color(0xFFEEEAE1), onSecondaryContainer = Ink,
    background = Color(0xFFF7F6F2), onBackground = Ink,
    surface = Paper, onSurface = Ink, surfaceTint = Color.Transparent,
    surfaceVariant = Color(0xFFEEEDE9), onSurfaceVariant = Color(0xFF555552),
    outline = Color(0xFF787773), outlineVariant = LightLine,
    surfaceBright = Color.White,
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFCFCFB),
    surfaceContainer = Paper, surfaceContainerHigh = Color(0xFFFAF9F6),
    surfaceContainerHighest = Color(0xFFEDECE8),
)

private val SepiaPaper = Color(0xFFF6ECD5)
private val SepiaInk = Color(0xFF33291D)
private val SepiaScheme = lightColorScheme(
    primary = Color(0xFFAD3434), onPrimary = Color.White,
    primaryContainer = Color(0xFFF6D4BC), onPrimaryContainer = SepiaInk,
    secondary = Color(0xFF76552D), onSecondary = Color.White,
    secondaryContainer = Color(0xFFEAD6AF), onSecondaryContainer = SepiaInk,
    background = Color(0xFFEFE2C6), onBackground = SepiaInk,
    surface = SepiaPaper, onSurface = SepiaInk,
    surfaceVariant = Color(0xFFEBDDBE), onSurfaceVariant = Color(0xFF645340),
    surfaceTint = Color.Transparent,
    outline = Color(0xFF89775D), outlineVariant = Color(0xFFD5C4A4),
    surfaceBright = Color(0xFFFCF4E3), surfaceDim = Color(0xFFE1D1B1),
    surfaceContainerLowest = Color(0xFFFCF4E3), surfaceContainerLow = Color(0xFFFAF1DC),
    surfaceContainer = SepiaPaper, surfaceContainerHigh = Color(0xFFF2E6CC),
    surfaceContainerHighest = Color(0xFFEADABC),
)

internal fun readerPalette(theme: ReadingTheme) = when (theme) {
    ReadingTheme.Light -> LightScheme
    ReadingTheme.Sepia -> SepiaScheme
    ReadingTheme.Dark -> ReaderChromeScheme
}

class MainActivity : ComponentActivity() {
    private val volumeNavigation = VolumeNavigation()
    private var openDaily by mutableStateOf(false)
    private var opening by mutableStateOf<OpeningAudio?>(null)

    private fun finishOpening() {
        opening?.release()
        opening = null
    }

    override fun onPause() {
        finishOpening()
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == OPEN_DAILY) {
            finishOpening()
            openDaily = true
        }
    }

    // Let the focused view handle keys first. A volume press outside the reader
    // continues to Android, including the release of a key held before entry.
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean =
        volumeNavigation.handle(keyCode, KeyEvent.ACTION_DOWN, event.repeatCount) || super.onKeyDown(keyCode, event)

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        volumeNavigation.handle(keyCode, KeyEvent.ACTION_UP, event.repeatCount) || super.onKeyUp(keyCode, event)

    private val downloads by lazy { ViewModelProvider(this)[AudioDownloads::class.java] }
    private val player by lazy { downloads.newPlayer() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val reminder = DailyReminder(applicationContext)
        if (reminder.enabled) reminder.schedule(restoreOnly = true)
        openDaily = savedInstanceState == null && intent.action == OPEN_DAILY &&
            intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0
        if (shouldShowOpening(savedInstanceState != null, intent.action, intent.flags)) {
            opening = OpeningAudio(applicationContext)
        }
        // Keep the launch artwork out of the running activity, including during transitions.
        window.setBackgroundDrawableResource(android.R.color.black)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        val repository = downloads.mushaf.repository
        setContent {
            val settings = remember { AppPreferences(applicationContext) }
            AppTheme(settings.theme, settings.language) {
                BackupCompletionNotice()
                val intro = opening
                val frame = remember(intro) { intro?.let { mutableStateOf(openingFrame(0)) } }
                Box(Modifier.fillMaxSize()) {
                    QuranApp(repository, player, settings, window, downloads, volumeNavigation, frame, openDaily) {
                        openDaily = false
                    }
                    if (intro != null && frame != null) OpeningScreen(intro, frame, ::finishOpening)
                }
            }
        }
    }

    override fun onDestroy() {
        player.stop()
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun QuranApp(
    repository: QuranRepository, player: VersePlayer,
    settings: AppPreferences, window: Window, downloads: AudioDownloads, volumeNavigation: VolumeNavigation,
    opening: State<OpeningFrame>?, openDaily: Boolean, dailyOpened: () -> Unit
) {
    val ui = LocalUi.current
    val night = settings.theme == ReadingTheme.Dark
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("reader", Context.MODE_PRIVATE) }
    val luna = remember(repository) { LunaAccess(context.applicationContext, repository::studyWords) }
    DisposableEffect(luna) {
        val unsubscribe = luna.observeAccount()
        onDispose { unsubscribe?.invoke() }
    }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showPageJump by rememberSaveable { mutableStateOf(false) }
    // Only a launcher start can schedule the tour. A reminder takes priority.
    var showTour by rememberSaveable {
        mutableStateOf(opening != null && !preferences.getBoolean("tour_seen", false))
    }
    val hitMap = repository.hitMap
    var reciter by remember {
        mutableStateOf(Reciter.fromKey(preferences.getString("reciter", null)))
    }
    var bookmarks by remember { mutableStateOf(preferences.getStringSet("bookmarks", emptySet()).orEmpty().toSet()) }
    var lastRead by remember {
        mutableStateOf(VerseReference(
            preferences.getInt("last_surah", 0), preferences.getInt("last_ayah", 1)
        ))
    }
    var searchInput by rememberSaveable { mutableStateOf<String?>(null) }
    var searchLanguage by remember { mutableStateOf<TranslationLanguage?>(null) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var mode by remember { mutableIntStateOf(preferences.getInt("mode", 0).coerceIn(0, 1)) } // 0: Arabic page, 1: translation
    var chromeVisible by rememberSaveable { mutableStateOf(false) }
    val language = settings.translation
    var surahs by remember { mutableStateOf<List<Surah>>(emptyList()) }
    var listError by remember { mutableStateOf<UiMessage?>(null) }
    var listRetry by remember { mutableIntStateOf(0) }
    val indexTabState = rememberSaveableStateHolder()
    var selected by rememberSaveable { mutableStateOf<Surah?>(null) }
    var openRevision by remember { mutableIntStateOf(0) }
    var chapter by remember { mutableStateOf<Chapter?>(null) }
    var chapterError by remember { mutableStateOf<UiMessage?>(null) }
    var chapterRetry by remember { mutableIntStateOf(0) }
    val audioUrls = remember(selected, reciter) { selected?.let(reciter::urls).orEmpty() }
    var audioError by remember { mutableStateOf<UiMessage?>(null) }
    var currentVerse by remember { mutableIntStateOf(-1) }
    var listening by remember { mutableStateOf(false) }
    var activeRange by remember { mutableStateOf<PlaybackRange?>(null) }
    var rangeOptions by remember { mutableStateOf(emptyList<VerseReference>()) }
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
    var quickAction by remember(currentPage, mode, selected?.number, openRevision) {
        mutableStateOf<AyahActionTarget?>(null)
    }
    // The system chooser outlives the quick-action popup.
    var sharingTarget by remember(currentPage, mode, selected?.number, openRevision) {
        mutableStateOf<VerseReference?>(null)
    }
    val shareLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        sharingTarget = null
    }
    var pageTranslationRetry by remember { mutableIntStateOf(0) }
    // A shared page keeps its cards and scroll position when Listen changes surah.
    var pageTranslations by remember(currentPage, selected != null, pageTranslationRetry) {
        mutableStateOf<List<PageTranslation>>(emptyList())
    }
    var pageTranslationError by remember(currentPage, selected != null, pageTranslationRetry) {
        mutableStateOf<UiMessage?>(null)
    }
    val verseListState = key(currentPage) { rememberLazyListState() }

    fun selectRangeSurah(first: VerseReference) {
        val target = surahs.firstOrNull { it.number == first.surah } ?: return
        rangeSurah = target
        rangeStartInput = first.ayah.toString()
        rangeEndInput = (first.ayah + 1).coerceAtMost(target.ayahCount).toString()
    }

    fun markRead(surah: Int, ayah: Int) {
        val reference = VerseReference(surah, ayah)
        if (!reference.canUpdateProgress(selected != null, currentPage, hitMap::pageFor)) return
        lastRead = reference
        preferences.edit {
            putInt("last_surah", surah)
            putInt("last_ayah", ayah)
        }
    }

    fun stopPlayback() {
        pendingPlay = null
        pendingListen = null
        player.stop()
        currentVerse = -1
        listening = false
        activeRange = null
        audioError = null
    }

    fun openSurah(surah: Surah, ayah: Int = 1) {
        stopPlayback()
        rangeSurah = null
        focusedAyah = null
        searchLanguage = null
        bookmarkedTarget = null
        pendingFocusedAyah = null
        chapter = null
        chapterError = null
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
            val page = currentPage
            openReadArabic(surah, reference.ayah)
            if (reference in hitMap.versesOn(page)) currentPage = page
            pendingFocusedAyah = reference
        } else {
            bookmarkedTarget = null
            val ayah = chapter?.verses?.firstOrNull { it.number == reference.ayah }
            focusedAyah = ayah
            pendingFocusedAyah = if (ayah == null) reference else null
            markRead(reference.surah, reference.ayah)
        }
    }

    fun replaceBookmarks(updated: Set<String>) {
        bookmarkedTarget?.let { target ->
            val key = "${target.surah}:${target.ayah}"
            if (key in bookmarks && key !in updated) bookmarkedTarget = null
        }
        settings.saveBookmarks(bookmarks, updated)
        bookmarks = updated
    }

    fun toggleBookmark(surah: Int, ayah: Int) {
        val key = "$surah:$ayah"
        replaceBookmarks(if (key in bookmarks) bookmarks - key else bookmarks + key)
    }

    fun shareAyah(surah: Surah, ayah: Ayah, sourceChapter: Chapter?, choice: TranslationLanguage = language) {
        val translations = if (sourceChapter == null) "" else when (choice) {
            TranslationLanguage.English -> "${ayah.translationEn}\n${sourceChapter.translatorEn}"
            TranslationLanguage.Both -> "${ayah.translationEn}\n${sourceChapter.translatorEn}\n\n${ayah.translationId}\n${sourceChapter.translatorId}"
            TranslationLanguage.Indonesian -> "${ayah.translationId}\n${sourceChapter.translatorId}"
        }
        val text = "${surah.name} ${surah.number}:${ayah.number}\n${ayah.arabic}\n\n$translations".trimEnd()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        fun unavailable() {
            sharingTarget = null
            Toast.makeText(context, ui(R.string.share_failed), Toast.LENGTH_SHORT).show()
        }
        try {
            shareLauncher.launch(Intent.createChooser(intent, ui(R.string.share)))
        } catch (_: android.content.ActivityNotFoundException) {
            unavailable()
        } catch (_: SecurityException) {
            unavailable()
        }
    }

    LaunchedEffect(listRetry) {
        listError = null
        try {
            surahs = withContext(Dispatchers.IO) {
                val chapters = repository.surahs()
                // Parse the bundled page index off the main thread before the first tap.
                hitMap.pageFor(VerseReference(1, 1))
                chapters
            }
            // Keep legacy references consistent across the list, actions and file export.
            bookmarks = canonicalBookmarks(bookmarks, surahs)
        }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) {
            selected = null
            listError = UiMessage(R.string.surahs_error)
        }
    }
    // Local cache checks can run during the opening. Queue network work only afterwards.
    LaunchedEffect(opening == null) {
        if (opening == null) downloads.mushaf.afterOpening()
    }
    LaunchedEffect(Unit) { AutomaticBackup.get(context).restoreSchedule() }
    LaunchedEffect(downloads.mushaf.translated) {
        val ready = downloads.mushaf.translated
        if (chapterError != null && selected?.number in ready) chapterRetry++
        if (pageTranslationError != null && hitMap.versesOn(currentPage).all { it.surah in ready }) {
            pageTranslationRetry++
        }
    }
    LaunchedEffect(selected?.number, openRevision, chapterRetry, surahs) {
        val surah = selected ?: return@LaunchedEffect
        if (surahs.isEmpty()) return@LaunchedEffect
        chapter = pageTranslations.firstOrNull { it.reference.surah == surah.number }?.chapter
        chapterError = null
        if (chapter != null) return@LaunchedEffect
        try { chapter = repository.chapter(surah.number) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { chapterError = UiMessage(R.string.chapter_error) }
    }
    LaunchedEffect(audioError, player.error) {
        if (selected != null && player.error != null && player.listenOptions == null) {
            // Retrying a failed recording must still stop at the chosen end of the range.
            listening = false
            chromeVisible = true
        }
        if (audioError != null) chromeVisible = true
    }
    LaunchedEffect(mode, currentPage, selected?.number, openRevision, chapterRetry, pageTranslationRetry, surahs) {
        if (mode != 1 || surahs.isEmpty() || pageTranslations.isNotEmpty()) return@LaunchedEffect
        val selectedSurah = selected ?: return@LaunchedEffect
        pageTranslationError = null
        val references = hitMap.versesOn(currentPage)
        val chapters = availablePageChapters(references) { number ->
            // Start other surahs immediately, while the reader loads its selected chapter.
            if (number != selectedSurah.number) repository.chapter(number)
            else snapshotFlow { chapter to chapterError }.first { (ready, error) ->
                ready != null || error != null
            }.first
        }
        val cards = references.mapNotNull { reference ->
            val source = chapters[reference.surah] ?: return@mapNotNull null
            val ayah = source.verses.getOrNull(reference.ayah - 1) ?: return@mapNotNull null
            PageTranslation(reference, surahs[reference.surah - 1], ayah, source)
        }
        if (cards.isEmpty() || cards.size < references.size) {
            pageTranslationError = UiMessage(R.string.translation_error)
        }
        pageTranslations = cards
    }
    LaunchedEffect(currentPage, pageTranslations, openRevision) {
        if (pageTranslations.isNotEmpty()) {
            val index = pageTranslations.map { it.reference }.translationStart(lastRead, pageTranslationError != null)
            verseListState.scrollToItem(index)
        }
    }
    LaunchedEffect(chapter, selected?.number, pendingFocusedAyah, currentPage) {
        val reference = pendingFocusedAyah ?: return@LaunchedEffect
        if (selected?.number != reference.surah) return@LaunchedEffect
        if (reference !in hitMap.versesOn(currentPage)) {
            pendingFocusedAyah = null
            return@LaunchedEffect
        }
        // The study tools use bundled data even if the translation request stalls.
        val ayah = chapter?.verses?.getOrNull(reference.ayah - 1) ?: try {
            repository.localStudyAyah(reference)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            chromeVisible = true
            return@LaunchedEffect
        }
        focusedAyah = ayah
        markRead(reference.surah, reference.ayah)
        pendingFocusedAyah = null
    }

    // The surah index, hit map and reciter paths are local. A pending or failed
    // translation request must not block Play, Listen, or an offline range.
    fun prepareVerse(index: Int): String? {
        val surah = selected ?: return null
        if (index !in 0 until surah.ayahCount) return null
        val reference = VerseReference(surah.number, index + 1)
        val url = audioUrls[reference.ayah]
        val page = hitMap.pageFor(reference)
        if (url == null || page == null) {
            audioError = UiMessage(R.string.audio_missing, reference.ayah)
            return null
        }
        currentVerse = index
        currentPage = page
        markRead(reference.surah, reference.ayah)
        return url
    }

    fun queueFollowing(step: PlaybackStep) {
        val next = step.next(audioUrls.size - 1) ?: return
        val url = audioUrls[next.index + 1] ?: return
        player.enqueue(url) {
            // Move the page and highlight only when the previous audio has finished.
            prepareVerse(next.index)
            activeRange = next.range
            queueFollowing(next)
        }
    }

    fun playVerses(index: Int, range: PlaybackRange? = null) {
        if (range != null && index !in range.first..range.last) return
        val url = prepareVerse(index) ?: return
        listening = false
        activeRange = range
        val step = PlaybackStep(index, range)
        player.play(url) {
            val next = PlaybackStep(currentVerse, activeRange).next(audioUrls.size - 1)
            if (next != null) audioError = UiMessage(R.string.audio_missing, next.index + 1)
            activeRange = null
        }
        queueFollowing(step)
    }

    fun listenVerse(index: Int) {
        val url = prepareVerse(index) ?: return
        listening = true
        activeRange = null
        player.listen(url, keepControls = { focusedAyah?.number == index + 1 }) { listening = false }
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

    fun isListeningTo(reference: VerseReference): Boolean =
        listening && player.active && selected?.number == reference.surah && currentVerse == reference.ayah - 1

    fun stopListen(reference: VerseReference) {
        if (!isListeningTo(reference)) return
        player.stop()
        listening = false
    }

    fun toggleListen(reference: VerseReference) {
        if (isListeningTo(reference)) {
            stopListen(reference)
        } else if (selected?.number == reference.surah) {
            listenVerse(reference.ayah - 1)
        } else {
            val surah = surahs.firstOrNull { it.number == reference.surah } ?: return
            val page = currentPage
            openSurah(surah, reference.ayah)
            if (reference in hitMap.versesOn(page)) currentPage = page
            pendingListen = reference
        }
    }
    LaunchedEffect(pendingPlay, selected?.number, audioUrls) {
        val request = pendingPlay ?: return@LaunchedEffect
        val reference = request.reference
        if (selected?.number != reference.surah || audioUrls[reference.ayah] == null) return@LaunchedEffect
        pendingPlay = null
        playVerses(reference.ayah - 1, request.range)
    }
    LaunchedEffect(pendingListen, selected?.number, audioUrls) {
        val reference = pendingListen ?: return@LaunchedEffect
        if (selected?.number != reference.surah || audioUrls[reference.ayah] == null) return@LaunchedEffect
        pendingListen = null
        listenVerse(reference.ayah - 1)
    }

    fun turnPage(page: Int) {
        if (page !in 1..604) return
        val first = hitMap.firstVerseOn(page) ?: return
        pendingFocusedAyah = null
        searchLanguage = null
        pendingPlay = null
        pendingListen = null
        bookmarkedTarget = null
        // Never let the arrows resume an old page after Listen or a range has ended.
        if (!player.active) {
            currentVerse = -1
            activeRange = null
            listening = false
            audioError = null
            if (player.error != null) player.stop()
            if (first.surah != selected?.number) {
                val keepControls = chromeVisible
                surahs.firstOrNull { it.number == first.surah }?.let { openSurah(it, first.ayah) }
                chromeVisible = keepControls
            }
        }
        currentPage = page
        markRead(first.surah, first.ayah)
    }

    fun chooseReciter(next: Reciter) {
        if (reciter == next) return
        stopPlayback()
        reciter = next
        preferences.edit { putString("reciter", next.key) }
    }

    fun backToIndex() {
        stopPlayback()
        showPageJump = false
        rangeSurah = null
        selected = null
        focusedAyah = null
        searchLanguage = null
        bookmarkedTarget = null
        pendingFocusedAyah = null
    }
    fun closeSearch() {
        searchInput = null
        indexTabState.removeState("search")
    }
    BackHandler(selected != null || searchInput != null) {
        if (selected != null) backToIndex() else closeSearch()
    }

    val dailyBanner: @Composable () -> Unit = if (surahs.isEmpty()) ({}) else
        rememberDailyAyahBanner(repository, settings, surahs, downloads, reciter, luna, openDaily) {
            if (selected != null) backToIndex()
            showTour = false
            showSettings = false
            if (searchInput != null) closeSearch()
            dailyOpened()
        }
    // Retain complete results only for the current search, including a visit to the reader.
    val searchResults = remember(searchInput, language, luna.keyVersion, luna.enabled) { SearchResults() }
    val reading = selected != null && !showSettings
    val readerVisible = reading && opening == null && !showTour && !openDaily && !showPageJump &&
        quickAction == null && focusedAyah == null && rangeSurah == null && pendingFocusedAyah == null
    val section = remember(currentPage) { juzSectionForPage(currentPage) }
    if (readerVisible && section != null) JuzSectionNotice(section)
    val volumeKeys = volumeNavigation.takeIf {
        readerVisible && settings.volumeNavigation && pendingListen == null && pendingPlay == null && !player.active
    }
    SideEffect { window.decorView.keepScreenOn = reading && settings.keepAwake }

    Scaffold(
        modifier = if (opening != null || showSettings || focusedAyah != null) Modifier.clearAndSetSemantics { } else Modifier,
        containerColor = Background
    ) { padding ->
        val readerSurah = selected
        if (readerSurah == null) {
            IndexScreen(
                surahs = surahs, tab = tab, onTab = { tab = it }, bookmarks = bookmarks, lastRead = lastRead,
                error = listError,
                retry = { listRetry++ },
                repository = repository, settings = settings, searchInput = searchInput,
                dailyBanner = dailyBanner, searchResults = searchResults, luna = luna,
                changeSearch = { searchInput = it }, closeSearch = ::closeSearch,
                openVerse = { ref, matchedLanguage ->
                    openBookmarked(surahs[ref.surah - 1], ref.ayah)
                    if (matchedLanguage != null) {
                        searchLanguage = matchedLanguage
                        pendingFocusedAyah = ref
                    }
                },
                open = ::openReadArabic,
                openBookmarked = ::openBookmarked,
                openJuz = { number ->
                    val start = repository.juzStart(number)
                    openReadArabic(surahs[start.surah - 1], start.ayah)
                },
                openSettings = { showSettings = true },
                indexTabState = indexTabState, openSectionPage = ::openSectionPage,
                modifier = Modifier.padding(padding).consumeWindowInsets(padding)
            )
        } else {
            val playbackRef = currentVerse.takeIf { it in 0 until readerSurah.ayahCount }
                ?.let { VerseReference(readerSurah.number, it + 1) }
            // Lazy items outlive the composition that supplied them while a new page loads.
            val translations = pageTranslations
            val translationFailure = pageTranslationError
            fun retryTranslations() {
                pageTranslationRetry++
                if (chapterError != null) {
                    chapterError = null
                    chapterRetry++
                }
            }
            val pageChoices = remember(currentPage, readerSurah.number) {
                hitMap.versesOn(currentPage).rangeOptions(readerSurah.number)
            }
            val pageSurah = surahs.firstOrNull { it.number == pageChoices.firstOrNull()?.surah }
            val headerSurah = pageSurah ?: readerSurah
            val topControls: @Composable () -> Unit = {
                ReaderChrome {
                    Column {
                        ReaderHeader(
                            surah = headerSurah,
                            goToPage = { showPageJump = true },
                            openSettings = { showSettings = true },
                            back = ::backToIndex,
                            reciter = reciter,
                            onReciterSelect = ::chooseReciter,
                            language = language,
                            onLanguageSelect = settings::chooseTranslation,
                            rangeAvailable = pageSurah != null,
                            rangeActive = activeRange != null,
                            onSetRange = {
                                val range = activeRange
                                rangeOptions = pageChoices.rangeOptions(readerSurah.number, range)
                                rangePlays = if (range == null) 1 else range.totalPlays
                                rangeOptions.firstOrNull()?.let(::selectRangeSurah)
                                if (range != null) rangeEndInput = (range.last + 1).toString()
                            },
                            onEndRange = ::stopPlayback
                        )
                        // Align both indicators even when only one localized title wraps.
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup()) {
                            listOf(R.string.read_arabic, R.string.translation).forEachIndexed { index, label ->
                                val active = mode == index
                                Column(Modifier.weight(1f).fillMaxHeight()) {
                                    Tab(
                                        selected = active,
                                        onClick = {
                                            pendingFocusedAyah = null
                                            searchLanguage = null
                                            chromeVisible = false
                                            if (!active) {
                                                mode = index
                                                preferences.edit { putInt("mode", index) }
                                            }
                                        },
                                        selectedContentColor = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    ) {
                                        Text(
                                            ui(label), Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                    HorizontalDivider(
                                        Modifier.padding(horizontal = 22.dp),
                                        thickness = 2.dp,
                                        color = if (active) Brand else Color.Transparent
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
                                    headerSurah.displayName(ui.language), Modifier.weight(1f).padding(end = 12.dp),
                                    fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                section?.let { JuzSectionLabel(it, compact = true) }
                            }
                        }
                    }
                }
            }
            val bottomControls: @Composable () -> Unit = {
                ReaderChrome {
                    Column {
                        Text(
                            "$currentPage / 604 — ${reciter.label}",
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                            textAlign = TextAlign.Center, fontSize = 13.sp,
                            maxLines = 2, overflow = TextOverflow.Ellipsis
                        )
                        audioError?.let { message ->
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(ui(message), Modifier.weight(1f), color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                                TextButton(onClick = { audioError = null; chapterRetry++ }) { Text(ui(R.string.retry)) }
                            }
                        }
                        chapterError?.takeIf { mode == 0 && pendingFocusedAyah != null }?.let { message ->
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(ui(message), Modifier.weight(1f), color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                                TextButton(onClick = { chapterRetry++ }) { Text(ui(R.string.retry)) }
                            }
                        }
                        PlayerBar(
                            player, currentVerse, readerSurah.ayahCount, activeRange, listening,
                            audioUrls.isEmpty(),
                            onPrevious = { playVerses((currentVerse - 1).coerceAtLeast(activeRange?.first ?: 0), activeRange) },
                            onNext = { playVerses((currentVerse + 1).coerceAtMost(activeRange?.last ?: readerSurah.ayahCount - 1), activeRange) },
                            onToggle = {
                                val playingOnPage = playbackRef != null && hitMap.pageFor(playbackRef) == currentPage
                                if (player.active && !listening) {
                                    player.toggle()
                                } else if (listening && playingOnPage) {
                                    playVerses(currentVerse)
                                } else if (currentVerse < 0 || !playingOnPage) {
                                    // Several short surahs can start on the same page.
                                    val onPage = hitMap.versesOn(currentPage)
                                    (onPage.firstOrNull { it.surah == readerSurah.number }
                                        ?: onPage.firstOrNull())?.let { playReference(it) }
                                } else {
                                    playVerses(currentVerse, activeRange)
                                }
                            }
                        )
                    }
                }
            }

            // Retain the current small preview when switching to Translation.
            // The full bitmap and adjacent previews still leave with Read Arabic.
            val previews = rememberPagePreviews(downloads.mushaf, currentPage, visible = mode == 0)
            Box(Modifier.fillMaxSize().padding(padding)) {
                if (mode == 0) {
                    MushafPage(
                        currentPage, night, hitMap, previews, volumeKeys, downloads.mushaf,
                        bookmarks = bookmarks,
                        selectedAyah = quickAction?.ref
                            ?: sharingTarget
                            ?: focusedAyah?.let { VerseReference(readerSurah.number, it.number) }
                            ?: pendingFocusedAyah
                            ?: playbackRef?.takeIf { player.active }
                            ?: bookmarkedTarget,
                        chromeVisible = chromeVisible,
                        onToggleControls = { chromeVisible = !chromeVisible },
                        onPrevious = { turnPage(currentPage - 1) },
                        onNext = { turnPage(currentPage + 1) },
                        onLongPressAt = { quickAction = it },
                        modifier = Modifier.fillMaxSize()
                    )
                    quickAction?.let { target ->
                        val ref = target.ref
                        val targetSurah = surahs.getOrNull(ref.surah - 1) ?: return@let
                        var sharing by remember(target) { mutableStateOf(false) }
                        if (sharing) LaunchedEffect(target) {
                            // A page may contain several surahs. Never share a verse
                            // from the current audio chapter just because its number matches.
                            val (verse, source) = try {
                                val cached = chapter?.takeIf { readerSurah.number == ref.surah }
                                    ?: translations.firstOrNull { it.reference == ref }?.chapter
                                    ?: repository.cachedChapter(ref.surah)
                                val ayah = cached?.verses?.getOrNull(ref.ayah - 1) ?: repository.localStudyAyah(ref)
                                ayah to cached
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                Toast.makeText(context, ui(R.string.chapter_error), Toast.LENGTH_SHORT).show()
                                quickAction = null
                                return@LaunchedEffect
                            }
                            sharingTarget = ref
                            quickAction = null
                            shareAyah(targetSurah, verse, source)
                        }
                        AyahQuickActions(
                            target, "${ref.surah}:${ref.ayah}" in bookmarks,
                            dismiss = { quickAction = null },
                            bookmark = {
                                toggleBookmark(ref.surah, ref.ayah)
                                quickAction = null
                            },
                            share = { sharing = true },
                            showPanel = {
                                quickAction = null
                                openPageAyah(ref)
                            }
                        )
                    }
                } else {
                    // Loading and retry must be readable in every theme and still let
                    // the reader reveal the tabs without waiting for a network response.
                    val viewport = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                        .semantics {
                            customActions = listOf(
                                CustomAccessibilityAction(
                                    if (chromeVisible) ui(R.string.hide_controls) else ui(R.string.show_controls)
                                ) { chromeVisible = !chromeVisible; true }
                            )
                        }
                        .pointerInput(chromeVisible) {
                            detectTapGestures(onTap = { chromeVisible = !chromeVisible })
                        }
                    TranslationPages(
                        TranslationFrame(currentPage, translations, translationFailure, verseListState, pageChoices.size > 1),
                        volumeKeys, ::turnPage
                    ) { shown ->
                        if (shown.cards.isEmpty()) {
                            Box(viewport, contentAlignment = Alignment.Center) {
                                if (shown.error != null) {
                                    Failure(shown.error, ::retryTranslations)
                                } else Loading()
                            }
                        } else LazyColumn(
                            viewport,
                            // The controls overlay this fixed viewport. Toggling them must not move the cards.
                            state = shown.scroll
                        ) {
                            if (shown.error != null) {
                                item { Failure(shown.error, ::retryTranslations) }
                            }
                            items(shown.cards, key = { "${it.reference.surah}:${it.reference.ayah}" }) { item ->
                                AyahCard(
                                    item.ayah, night, language, item.chapter,
                                    label = if (shown.showSurah)
                                        "${item.surah.displayName(ui.language)} • ${ui(R.string.ayah, item.ayah.number)}" else ui(R.string.ayah, item.ayah.number),
                                    isBookmarked = "${item.surah.number}:${item.ayah.number}" in bookmarks,
                                    audioReady = if (item.surah.number == readerSurah.number)
                                        audioUrls.containsKey(item.ayah.number) else true,
                                    isListening = isListeningTo(item.reference),
                                    listen = { toggleListen(item.reference) },
                                    bookmark = { toggleBookmark(item.surah.number, item.ayah.number) },
                                    share = { shareAyah(item.surah, item.ayah, item.chapter) },
                                ) {
                                    markRead(item.surah.number, item.ayah.number)
                                    chromeVisible = !chromeVisible
                                }
                            }
                            item {
                                Text(
                                    "${ui(R.string.arabic)}: King Fahd Qur'an Printing Complex (Hafs v22) • " +
                                        ui(R.string.translation_credit, translationCredits(shown.cards.first().chapter, language)),
                                    Modifier.fillMaxWidth().padding(20.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
                AnimatedVisibility(
                    visible = chromeVisible,
                    modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
                    enter = slideInVertically(animationSpec = tween(ReaderChromeAnimationDurationMs)) { -it } + fadeIn(tween(ReaderChromeAnimationDurationMs)),
                    exit = slideOutVertically(animationSpec = tween(ReaderChromeAnimationDurationMs)) { -it } + fadeOut(tween(ReaderChromeAnimationDurationMs))
                ) { topControls() }
                AnimatedVisibility(
                    visible = chromeVisible,
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                    enter = slideInVertically(animationSpec = tween(ReaderChromeAnimationDurationMs)) { it } + fadeIn(tween(ReaderChromeAnimationDurationMs)),
                    exit = slideOutVertically(animationSpec = tween(ReaderChromeAnimationDurationMs)) { it } + fadeOut(tween(ReaderChromeAnimationDurationMs))
                ) { bottomControls() }
            }
        }
    }

    // Keep the underlying list composed so Back restores the exact reading position.
    if (showTour && opening == null && !openDaily) {
        GlossaTour {
            preferences.edit { putBoolean("tour_seen", true) }
            showTour = false
        }
    }
    // Settings overlays the Library. Its back action takes priority over an open note.
    BackHandler(showSettings) { showSettings = false }
    if (showSettings) AppSettingsPage(settings, luna, back = { showSettings = false },
        mushaf = downloads.mushaf,
        openTour = { showTour = true },
        bookmarkActions = {
            BookmarkActions(repository, bookmarks, settings.bookmarkOrder, clear = { expected ->
                check(bookmarks == expected)
                replaceBookmarks(emptySet())
            }) { imported ->
                val merged = bookmarks + imported
                val added = merged.size - bookmarks.size
                if (added > 0) replaceBookmarks(merged)
                added
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            NoteBackupActions(repository, luna.notes)
        }
    ) { close ->
        AudioDownloadsPage(
            downloads, repository, surahs, reciter, ::chooseReciter, close,
            listError, retry = { listRetry++ }
        )
    }

    if (showPageJump && selected != null && surahs.isNotEmpty()) {
        GoToPageDialog(currentPage, lastRead, surahs, hitMap, onDismiss = { showPageJump = false }) { ref ->
            showPageJump = false
            // Keep the current reading tab and use the same highlight as a bookmarked ayah.
            openSurah(surahs[ref.surah - 1], ref.ayah)
            markRead(ref.surah, ref.ayah)
            bookmarkedTarget = ref
        }
    }

    val targetSurah = rangeSurah
    if (targetSurah != null) {
        val count = targetSurah.ayahCount
        val canStart = targetSurah.number != selected?.number || audioUrls.isNotEmpty()
        val from = rangeStartInput.toIntOrNull()
        val to = rangeEndInput.toIntOrNull()
        val validRange = from != null && to != null && from in 1..count && to in from..count
        ModalBottomSheet(
            onDismissRequest = { rangeSurah = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp)) {
                Text(ui(R.string.range_title), fontWeight = FontWeight.Bold)
                val hint = ui(R.string.range_hint, targetSurah.displayName(ui.language), count)
                if (rangeOptions.size > 1) {
                    var choosing by remember { mutableStateOf(false) }
                    Box {
                        TextButton(onClick = { choosing = true }) {
                            Text(hint, Modifier.weight(1f, fill = false))
                            DisclosureArrow(tint = LocalContentColor.current)
                        }
                        DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                            rangeOptions.forEach { first ->
                                val option = surahs.first { it.number == first.surah }
                                ChoiceMenuItem(targetSurah == option,
                                    text = { Text(option.displayName(ui.language)) },
                                    onClick = { choosing = false; selectRangeSurah(first) }
                                )
                            }
                        }
                    }
                } else {
                    Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }
                Spacer(Modifier.height(12.dp))
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val start = ui(R.string.from_ayah)
                    val end = ui(R.string.to_ayah)
                    val field: @Composable (String, String, Modifier, (String) -> Unit) -> Unit =
                        { label, value, modifier, change ->
                            OutlinedTextField(
                                value = value,
                                onValueChange = { change(it.filter(Char::isDigit).take(3)) },
                                label = { Text(label) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true, modifier = modifier
                            )
                        }
                    if (labelsFit(listOf(start, end), MaterialTheme.typography.bodyLarge,
                            (maxWidth - 12.dp) / 2 - 32.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            field(start, rangeStartInput, Modifier.weight(1f)) { rangeStartInput = it }
                            field(end, rangeEndInput, Modifier.weight(1f)) { rangeEndInput = it }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            field(start, rangeStartInput, Modifier.fillMaxWidth()) { rangeStartInput = it }
                            field(end, rangeEndInput, Modifier.fillMaxWidth()) { rangeEndInput = it }
                        }
                    }
                }
                if (!validRange) {
                    Text(ui(R.string.range_error, count), color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
                Spacer(Modifier.height(8.dp))
                RangeRepeatSelector(rangePlays, onSelect = { rangePlays = it })
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                ) {
                    if (activeRange != null) {
                        TextButton(
                            onClick = {
                                stopPlayback()
                                rangeSurah = null
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text(ui(R.string.stop)) }
                    }
                    Button(
                        onClick = {
                            if (!validRange) return@Button
                            val range = PlaybackRange(from - 1, to - 1, rangePlays)
                            rangeSurah = null
                            playReference(VerseReference(targetSurah.number, range.first + 1), range)
                            // Switching surahs on a shared page hides the reader controls.
                            chromeVisible = true
                        },
                        enabled = validRange && canStart,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.actionFill),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(ui(R.string.play_range))
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    val ayah = focusedAyah?.let { local -> chapter?.verses?.getOrNull(local.number - 1) ?: local }
    val surah = selected
    if (ayah != null && surah != null) {
        val panelLanguage = if (language == TranslationLanguage.Both) language else searchLanguage ?: language
        val reference = VerseReference(surah.number, ayah.number)
        AyahDialog(onClosed = {
            // Do not leave a paused or looping recording behind when its controls disappear.
            val paused = !player.playing && !player.loading
            if (paused || player.listenOptions?.totalPlays != 1) stopListen(reference)
            focusedAyah = null
            searchLanguage = null
        }) { panelSize ->
            key(surah.number, ayah.number) {
                var showArabic by remember { mutableStateOf(false) }
                val referenceLabel = "\u2066${surah.number}:${ayah.number}\u2069"
                val label = "${surah.displayName(ui.language)} • $referenceLabel"
                Text(
                    label,
                    Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    fontWeight = FontWeight.Bold
                )
                var words by remember { mutableStateOf<List<MorphologyWord>?>(null) }
                LaunchedEffect(reference) { words = repository.studyWords(reference) }
                AyahStudyPanel(
                    words,
                    Modifier.weight(1f, fill = false),
                    panelSize = panelSize,
                    onOpenWord = { index ->
                        val title = "${surah.displayName(ui.language)} · $referenceLabel · ${ui(R.string.word, index + 1)}"
                        words?.getOrNull(index)?.let { word ->
                            context.startActivity(GrammarActivity.intent(context, title, word))
                        }
                    },
                    lunaPage = { active, viewport ->
                        key(luna.keyVersion) { LunaChat(luna, surah, ayah, active, viewport) }
                    },
                    arabic = { maxHeight ->
                        ArabicDisclosure(
                            ayah, night, maxHeight, showArabic,
                            toggle = { showArabic = !showArabic },
                            audioReady = audioUrls.containsKey(ayah.number),
                            listening = isListeningTo(reference),
                            listen = { toggleListen(reference) }
                        )
                    },
                    translationActions = {
                        player.error?.takeIf { currentVerse == ayah.number - 1 }?.let { message ->
                            Text(ui(message, ayah.number), Modifier.padding(horizontal = 20.dp),
                                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            ListenControlsSlot(player, isListeningTo(reference)) { stopListen(reference) }
                        }
                    }
                ) {
                    val source = chapter
                    when {
                        source != null -> {
                            TranslationContent(ayah, panelLanguage)
                            Text(
                                ui(R.string.translation_credit, translationCredits(source, panelLanguage)),
                                Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }
                        chapterError != null -> {
                            Text(ui(R.string.translation_missing), color = MaterialTheme.colorScheme.error)
                            TextButton(onClick = { chapterRetry++ }) { Text(ui(R.string.retry)) }
                        }
                        else -> Text(ui(R.string.loading_translation), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun RangeRepeatSelector(totalPlays: Int?, onSelect: (Int?) -> Unit) {
    val ui = LocalUi.current
    var expanded by remember { mutableStateOf(false) }
    fun label(count: Int?) = when (count) {
        null -> ui(R.string.until_stopped)
        1 -> ui(R.string.play_once)
        else -> ui(R.string.play_count, count)
    }
    val options = listOf(1, 2, 3, 5, 10, null)
    val selector: @Composable () -> Unit = {
        Box {
            TextButton(onClick = { expanded = true }) {
                Text(label(totalPlays), Modifier.weight(1f, fill = false))
                DisclosureArrow(tint = LocalContentColor.current)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { count ->
                    ChoiceMenuItem(count == totalPlays,
                        text = { Text(label(count)) },
                        onClick = {
                            onSelect(count)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
    val title = ui(R.string.repeat_range)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Reserve the longest count so choosing another repeat keeps Play in place.
        val fits = labelsFit(listOf(title), MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            maxWidth / 2 - 8.dp) && labelsFit(options.map(::label), MaterialTheme.typography.labelLarge,
            maxWidth / 2 - 44.dp)
        if (fits) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), fontWeight = FontWeight.Medium)
                selector()
            }
        } else {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                Text(title, Modifier.fillMaxWidth(), fontWeight = FontWeight.Medium)
                selector()
            }
        }
    }
}

@Composable
private fun IndexScreen(
    repository: QuranRepository, settings: AppPreferences, searchInput: String?,
    dailyBanner: @Composable () -> Unit, searchResults: SearchResults, luna: LunaAccess,
    changeSearch: (String) -> Unit, closeSearch: () -> Unit, openVerse: (VerseReference, TranslationLanguage?) -> Unit,
    surahs: List<Surah>, tab: Int, onTab: (Int) -> Unit,
    bookmarks: Set<String>, lastRead: VerseReference,
    error: UiMessage?, retry: () -> Unit,
    open: (Surah, Int) -> Unit, openBookmarked: (Surah, Int) -> Unit,
    openJuz: (Int) -> Unit, openSettings: () -> Unit,
    indexTabState: SaveableStateHolder, openSectionPage: (Int) -> Unit,
    modifier: Modifier = Modifier
) = ThemedPage(modifier) {
    val ui = LocalUi.current
    val tabs = listOf(R.string.surah_tab, R.string.juz_tab, R.string.library_tab)
    val focus = LocalFocusManager.current
    // A landscape keyboard can otherwise cover the entire list beneath the header.
    val minimum = with(LocalDensity.current) { 112.dp + 24.sp.toDp() * 5 }
    AdaptiveListColumn(Modifier.fillMaxSize().imePadding(), minimum) {
        if (searchInput != null && surahs.isNotEmpty()) {
            indexTabState.SaveableStateProvider("search") {
                SurahSearch(repository, luna, surahs, settings.translation, searchInput, searchResults, changeSearch, closeSearch, open, openVerse)
            }
            return@AdaptiveListColumn
        }
        DarkHeader {
            Row(Modifier.fillMaxWidth().padding(start = 22.dp, top = 19.dp, end = 4.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Glossa AI", color = TextWhite, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold)
                    Text(ui(R.string.index_caption), color = TextWhite.copy(alpha = 0.62f), fontSize = 11.sp, lineHeight = 16.sp)
                }
                IconButton(onClick = { changeSearch("") }, enabled = surahs.isNotEmpty()) {
                    Icon(Icons.Filled.Search, ui(R.string.search_quran), tint = TextWhite, modifier = Modifier.size(23.dp))
                }
                MenuButton(ui(R.string.settings), openSettings)
            }
            ReaderTabs(tabs, tab, home = true) { index ->
                if (index != tab) {
                    focus.clearFocus()
                    onTab(index)
                }
            }
        }
        if (error != null) { Failure(error, retry); return@AdaptiveListColumn }
        if (surahs.isEmpty()) { Loading(); return@AdaptiveListColumn }
        val readingHeader: @Composable () -> Unit = {
            Column(
                Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                dailyBanner()
                val target = readingTarget(surahs, lastRead)
                ReadingBanner(
                    title = ui(target.titleRes),
                    subtitle = ui.verseLabel(target.surah, target.ayah),
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ) { open(target.surah, target.ayah) }
            }
        }
        indexTabState.SaveableStateProvider(tab) {
            when (tab) {
                0 -> LazyColumn(Modifier.weight(1f)) {
                    item("readingHeader") { readingHeader() }
                    items(surahs, key = { it.number }) { surah -> SurahRow(surah) { open(surah, 1) } }
                }
                1 -> {
                    JuzList(openJuz, openSectionPage, Modifier.weight(1f), readingHeader)
                }
                else -> LibraryPage(luna.notes, bookmarks, surahs, settings, Modifier.weight(1f), readingHeader, openBookmarked)
            }
        }
    }
}

// Let Android place both notices at the same default position.
private fun showShortNotice(context: Context, message: String): Toast =
    Toast.makeText(context, message, Toast.LENGTH_SHORT).apply { show() }

@Composable
internal fun BackupCompletionNotice() {
    if (!LocalWindowInfo.current.isWindowFocused) return
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val ui by rememberUpdatedState(LocalUi.current)
    LaunchedEffect(context, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var toast: Toast? = null
            try {
                AutomaticBackup.get(context).completed.collect {
                    toast?.cancel()
                    toast = showShortNotice(context, ui(R.string.backup_complete))
                }
            } finally {
                toast?.cancel()
            }
        }
    }
}

@Composable
private fun JuzSectionNotice(section: JuzSection) {
    // Never replay boundaries crossed by recitation while the reader was in the background.
    if (!LocalWindowInfo.current.isWindowFocused) return
    val context = LocalContext.current
    val ui = LocalUi.current
    val tracker = remember { JuzSectionTracker() }
    DisposableEffect(section) {
        val toast = tracker.enter(section)?.let { destination ->
            val message = ui(R.string.juz_section_notice, destination.juz, destination.quarter)
            showShortNotice(context, message)
        }
        // Cancel the previous notice instead of queueing stale ones during rapid page turns.
        onDispose { toast?.cancel() }
    }
}

@Composable
private fun JuzMarker(quarter: Int, diameter: Dp, tint: Color) {
    Canvas(Modifier.size(diameter)) {
        val radius = size.minDimension / 2f
        if (quarter == 4) {
            drawCircle(tint, radius)
        } else {
            val stroke = radius * 0.18f
            drawArc(tint, startAngle = -90f, sweepAngle = 90f * quarter, useCenter = true)
            drawCircle(tint, radius - stroke / 2f, style = Stroke(stroke))
        }
    }
}

@Composable
private fun JuzSectionLabel(section: JuzSection, compact: Boolean = false) {
    val ui = LocalUi.current
    Row(
        Modifier.clearAndSetSemantics {
            contentDescription = ui(R.string.juz_section_label, section.juz, section.quarter)
        },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp)
    ) {
        Text(
            ui(R.string.juz_label, section.juz.toString()),
            fontSize = if (compact) 13.sp else LocalTextStyle.current.fontSize,
            fontWeight = if (compact) null else FontWeight.Medium
        )
        JuzMarker(section.quarter, if (compact) 12.dp else 15.dp, LocalContentColor.current)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun JuzList(
    openJuz: (Int) -> Unit, openPage: (Int) -> Unit,
    modifier: Modifier, readingHeader: @Composable () -> Unit
) {
    val ui = LocalUi.current
    var expandedJuz by rememberSaveable { mutableIntStateOf(0) }
    val listState = rememberLazyListState()

    LazyColumn(modifier, state = listState) {
        item("readingHeader") { readingHeader() }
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
                        ui(R.string.juz_label, number.toString()),
                        Modifier.weight(1f).clickable { openJuz(number) }
                            .padding(horizontal = 22.dp, vertical = 18.dp),
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(
                        onClick = { expandedJuz = if (expanded) 0 else number },
                        modifier = Modifier.padding(end = 10.dp).semantics {
                            contentDescription = ui(R.string.juz_sections, number)
                            stateDescription = if (expanded) ui(R.string.expanded) else ui(R.string.collapsed)
                        }
                    ) {
                        val tint = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        Text(ui(R.string.hizb_label), color = tint)
                        Spacer(Modifier.size(6.dp))
                        DisclosureArrow(Modifier.graphicsLayer { rotationZ = angle }, tint)
                    }
                }
                transition.AnimatedVisibility(
                    visible = { it },
                    enter = expandVertically(tween(280), expandFrom = Alignment.Top) + fadeIn(tween(200)),
                    exit = shrinkVertically(tween(220), shrinkTowards = Alignment.Top) + fadeOut(tween(150))
                ) {
                    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant)) {
                        parts.forEach { part ->
                            Row(
                                Modifier.fillMaxWidth().clickable(enabled = expanded) { openPage(part.pages.first) }
                                    .padding(start = 36.dp, end = 22.dp, top = 14.dp, bottom = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                JuzSectionLabel(part)
                                Text(
                                    ui(R.string.pages, part.pages.first, part.pages.last),
                                    Modifier.weight(1f).padding(horizontal = 12.dp),
                                    textAlign = TextAlign.End,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                                )
                                NextChevron()
                            }
                        }
                    }
                }
            }
            HorizontalDivider(Modifier.padding(horizontal = 22.dp), color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
internal fun SurahRow(surah: Surah, open: () -> Unit) {
    val ui = LocalUi.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = open).padding(horizontal = 22.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Reserve three digits so names line up across 9/10 and 99/100.
        val numberWidth = with(LocalDensity.current) { 15.sp.toDp() * 1.9f }
        Text(surah.number.toString(), Modifier.padding(end = 12.dp).widthIn(min = numberWidth),
            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp)
        BoxWithConstraints(Modifier.weight(1f)) {
            // Keep every row in the same arrangement, even for the longest surah.
            val inline = maxWidth >= with(LocalDensity.current) {
                // Scale each script at its displayed size for Android's nonlinear font scaling.
                20.sp.toDp() * 5 + 16.sp.toDp() * 8 + 8.dp
            }
            val details: @Composable (Modifier) -> Unit = { modifier ->
                Column(modifier) {
                    Text(surah.name, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Text(
                        ui(R.string.verse_count, surah.ayahCount,
                            ui(if (surah.revelationType == "Meccan") R.string.meccan else R.string.medinan)),
                        fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            val arabic: @Composable () -> Unit = {
                Text(
                    surah.arabicName, color = MaterialTheme.colorScheme.onSurface,
                    style = TextStyle(fontFamily = QuranArabicFont, textDirection = TextDirection.Rtl),
                    fontSize = 20.sp, lineHeight = 32.sp, textAlign = TextAlign.Right
                )
            }
            if (inline) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    details(Modifier.weight(1f).padding(end = 8.dp))
                    arabic()
                }
            } else {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                    details(Modifier.fillMaxWidth())
                    arabic()
                }
            }
        }
    }
    HorizontalDivider(Modifier.padding(horizontal = 22.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun ReaderTitle(surah: Surah, modifier: Modifier) {
    val latin = LocalUi.current.language != AppLanguage.Arabic
    val nameStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
    val arabicStyle = TextStyle(
        fontFamily = QuranArabicFont, fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp, letterSpacing = 0.sp, textDirection = TextDirection.Rtl
    )
    val measure = rememberTextMeasurer()
    BoxWithConstraints(modifier.semantics(mergeDescendants = true) {}, contentAlignment = Alignment.Center) {
        val name = surah.name + " —"
        val inline = latin && measure.measure(name, nameStyle, softWrap = false).size.width +
            measure.measure(surah.arabicName, arabicStyle, softWrap = false).size.width +
            with(LocalDensity.current) { 6.dp.roundToPx() } <= constraints.maxWidth
        if (inline) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(name, style = nameStyle, color = TextWhite)
                Text(surah.arabicName, style = arabicStyle, color = TextWhite)
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (latin) Text(surah.name, style = nameStyle, color = TextWhite, textAlign = TextAlign.Center)
                Text(surah.arabicName, style = arabicStyle, color = TextWhite, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun ReaderHeader(
    surah: Surah, back: () -> Unit, openSettings: () -> Unit, goToPage: () -> Unit,
    reciter: Reciter, onReciterSelect: (Reciter) -> Unit,
    language: TranslationLanguage, onLanguageSelect: (TranslationLanguage) -> Unit,
    rangeAvailable: Boolean, rangeActive: Boolean,
    onSetRange: () -> Unit, onEndRange: () -> Unit
) {
    val ui = LocalUi.current
    var expanded by remember { mutableStateOf(false) }
    var menuPage by remember { mutableIntStateOf(0) }
    fun closeMenu() { expanded = false; menuPage = 0 }
    Surface(color = SurfaceBlack) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(ui(R.string.back_to_index), back)
            ReaderTitle(surah, Modifier.weight(1f))
            Box {
                MenuButton(ui(R.string.reader_menu)) { menuPage = 0; expanded = true }
                DropdownMenu(expanded = expanded, onDismissRequest = { closeMenu() }) {
                    when (menuPage) {
                        1 -> {
                            DropdownMenuItem(text = { Text(ui(R.string.back_to_menu)) }, onClick = { menuPage = 0 })
                            Reciter.entries.forEach { item ->
                                ChoiceMenuItem(item == reciter,
                                    text = { Text(item.label) },
                                    onClick = { closeMenu(); onReciterSelect(item) }
                                )
                            }
                        }
                        2 -> {
                            DropdownMenuItem(text = { Text(ui(R.string.back_to_menu)) }, onClick = { menuPage = 0 })
                            TranslationLanguage.entries.forEach { value ->
                                val label = ui(value.label)
                                ChoiceMenuItem(value == language, text = { Text(label) },
                                    onClick = { closeMenu(); onLanguageSelect(value) })
                            }
                        }
                        else -> {
                            DropdownMenuItem(text = { Text(ui(R.string.go_to_page)) },
                                onClick = { closeMenu(); goToPage() })
                            DropdownMenuItem(text = { Text(ui(R.string.range_action)) }, enabled = rangeAvailable,
                                onClick = { closeMenu(); onSetRange() })
                            if (rangeActive) {
                                DropdownMenuItem(text = { Text(ui(R.string.end_range)) }, onClick = { closeMenu(); onEndRange() })
                            }
                            DropdownMenuItem(text = {
                                Column {
                                    Text(ui(R.string.reciter))
                                    Text(reciter.label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                                }
                            }, onClick = { menuPage = 1 })
                            val languageName = ui(language.label)
                            DropdownMenuItem(text = {
                                Column {
                                    Text(ui(R.string.translation_language))
                                    Text(languageName, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                                }
                            }, onClick = { menuPage = 2 })
                            HorizontalDivider()
                            DropdownMenuItem(text = { Text(ui(R.string.settings)) },
                                onClick = { closeMenu(); openSettings() })
                        }
                    }
                }
            }
        }
    }
}

// Serialize decodes so rapid page turns cannot start several 42 MiB allocations.
private val mushafDecoder = Dispatchers.IO.limitedParallelism(1)

@Composable
private fun rememberMushafBitmap(
    downloads: MushafDownloads, page: Int, sample: Int, load: Boolean = true
): Bitmap? {
    val context = androidx.compose.ui.platform.LocalContext.current
    if (!downloads.available(page)) return null
    return key(context, page, sample) {
        var bitmap by remember { mutableStateOf<Bitmap?>(null) }
        if (load && bitmap == null) LaunchedEffect(Unit) {
            val files = downloads.store
            val result = withContext(mushafDecoder) {
                val options = BitmapFactory.Options().apply { inSampleSize = sample }
                try {
                    if (page <= BundledPages) {
                        context.assets.open("mushaf/$page.png").use { BitmapFactory.decodeStream(it, null, options) }
                    } else {
                        val bytes = checkNotNull(files).read(page)
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                    }
                } catch (_: java.io.IOException) {
                    null
                }
            }
            if (result == null && page > BundledPages) downloads.unreadable(page)
            bitmap = result
        }
        bitmap
    }
}

@Composable
private fun rememberPagePreviews(downloads: MushafDownloads, page: Int, visible: Boolean): Map<Int, Bitmap?> {
    val pages = if (visible) listOf(page, page - 1, page + 1) else listOf(page)
    return pages.filter { it in 1..604 }.associateWith { number ->
        key(number) { rememberMushafBitmap(downloads, number, sample = 4, load = visible) }
    }
}

@Composable
private fun MushafPage(
    page: Int, night: Boolean,
    hitMap: MushafHitMap, previews: Map<Int, Bitmap?>, volumeKeys: VolumeNavigation?,
    downloads: MushafDownloads,
    bookmarks: Set<String>, selectedAyah: VerseReference?,
    chromeVisible: Boolean, onToggleControls: () -> Unit,
    onPrevious: () -> Unit, onNext: () -> Unit,
    onLongPressAt: (AyahActionTarget) -> Unit,
    modifier: Modifier = Modifier
) {
    val ui = LocalUi.current
    val available = downloads.available(page)
    LaunchedEffect(page, downloads.store) { downloads.prioritize(page) }
    val fullPage = rememberMushafBitmap(downloads, page, sample = 1)
    val bitmap = fullPage ?: previews[page]
    val image = remember(bitmap) { bitmap?.asImageBitmap() }
    val previousImage = previews[page - 1]?.asImageBitmap()
    val nextImage = previews[page + 1]?.asImageBitmap()
    val layout = hitMap.layoutFor(page)
    val pageColor = if (night) Color.Black else MaterialTheme.colorScheme.surface
    val swipeThreshold = with(LocalDensity.current) { 64.dp.toPx() }
    var pageWidth by remember { mutableIntStateOf(0) }
    var dragOffset by remember(page) { mutableFloatStateOf(0f) }
    var dragging by remember(page, pageWidth) { mutableStateOf(false) }
    var settling by remember(page) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val visiblePage by rememberUpdatedState(page)
    val keysEnabled by rememberUpdatedState(volumeKeys != null)
    val latestNext by rememberUpdatedState(onNext)
    val latestPrevious by rememberUpdatedState(onPrevious)
    fun settle(target: Float, fromKey: Boolean = false) {
        if (settling) return
        settling = true
        scope.launch {
            val animation = Animatable(dragOffset)
            animation.animateTo(target, tween(PageSwipeMillis)) { dragOffset = value }
            if (visiblePage != page) return@launch
            if (!fromKey || keysEnabled) {
                when {
                    target > 0f -> latestNext()
                    target < 0f -> latestPrevious()
                }
            }
            dragOffset = 0f
            settling = false
        }
    }
    VolumePageTurns(volumeKeys, page, busy = dragging || settling || pageWidth == 0,
        ready = { !available || !downloads.available(it) || (image != null && previews[it] != null) }
    ) { destination ->
        settle((destination - page) * pageWidth.toFloat(), fromKey = true)
    }
    val latestLongPressAt by rememberUpdatedState(onLongPressAt)
    val latestToggleControls by rememberUpdatedState(onToggleControls)
    val highlights = rememberPageHighlights(hitMap, page, bookmarks, selectedAyah, fullPage)
    val artworkPadding = 4.dp
    Surface(modifier.fillMaxWidth().padding(vertical = artworkPadding), color = pageColor) {
        Box(
            Modifier.fillMaxSize().clipToBounds().onSizeChanged {
                pageWidth = it.width
            }
                .pointerInput(page, swipeThreshold, pageWidth) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragging = true },
                        onDragEnd = {
                            dragging = false
                            val target = when {
                                dragOffset >= swipeThreshold && page < 604 -> pageWidth.toFloat()
                                dragOffset <= -swipeThreshold && page > 1 -> -pageWidth.toFloat()
                                else -> 0f
                            }
                            settle(target)
                        },
                        onDragCancel = {
                            dragging = false
                            settle(0f)
                        },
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
                MushafArtwork(
                    nextImage, hitMap.layoutFor(page + 1), night,
                    Modifier.fillMaxSize().graphicsLayer { translationX = dragOffset - pageWidth },
                    rememberPageHighlights(hitMap, page + 1, bookmarks)
                )
            }
            if (dragOffset < 0f && previousImage != null) {
                MushafArtwork(
                    previousImage, hitMap.layoutFor(page - 1), night,
                    Modifier.fillMaxSize().graphicsLayer { translationX = dragOffset + pageWidth },
                    rememberPageHighlights(hitMap, page - 1, bookmarks)
                )
            }
            Column(
                Modifier.fillMaxSize().graphicsLayer { translationX = dragOffset }
            ) {
                Box(
                    Modifier.fillMaxWidth().weight(1f)
                        .semantics {
                            contentDescription = if (available) ui(R.string.page_description, page) else ui(R.string.mushaf_page, page)
                            customActions = listOf(
                                CustomAccessibilityAction(if (chromeVisible) ui(R.string.hide_controls) else ui(R.string.show_controls)) {
                                    onToggleControls()
                                    true
                                },
                                CustomAccessibilityAction(ui(R.string.next_page)) {
                                    if (page < 604) { onNext(); true } else false
                                },
                                CustomAccessibilityAction(ui(R.string.previous_page)) {
                                    if (page > 1) { onPrevious(); true } else false
                                }
                            )
                        }
                        .pointerInput(page, image != null) {
                            detectTapGestures(
                                onTap = { latestToggleControls() },
                                onLongPress = { tap ->
                                    if (image == null) return@detectTapGestures
                                    val fit = MushafPageFit(size.width, size.height, layout)
                                    val y = fit.sourceY(tap.y) ?: return@detectTapGestures
                                    val x = fit.sourceX(tap.x)
                                    val ref = hitMap.verseAt(page, x, y, MushafWidth, MushafHeight)
                                        ?: return@detectTapGestures
                                    // The popup is anchored to the reader, outside the artwork padding.
                                    latestLongPressAt(AyahActionTarget(ref, tap.copy(y = tap.y + artworkPadding.roundToPx())))
                                }
                            )
                        }
                ) {
                    when {
                        !available -> MissingMushafPage(downloads, page)
                        image == null -> Loading()
                        else -> MushafArtwork(image, layout, night, Modifier.matchParentSize(), highlights, selectedAyah)
                    }
                }
            }
        }
    }
}

internal fun Surah.displayName(language: AppLanguage) =
    if (language == AppLanguage.Arabic) arabicName else name

internal fun translationCredits(chapter: Chapter, language: TranslationLanguage): String = when (language) {
    TranslationLanguage.English -> chapter.translatorEn
    TranslationLanguage.Both -> "${chapter.translatorEn} • ${chapter.translatorId}"
    TranslationLanguage.Indonesian -> chapter.translatorId
}

@Composable
private fun ArabicDisclosure(
    ayah: Ayah, night: Boolean, maxHeight: Dp, expanded: Boolean, toggle: () -> Unit,
    audioReady: Boolean, listening: Boolean, listen: () -> Unit
) {
    val ui = LocalUi.current
    val progress = animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = tween(if (expanded) 320 else 280, easing = EaseInOut),
        label = "Arabic disclosure"
    )
    val visible by remember(progress) { derivedStateOf { progress.value > 0f } }
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().semantics {
            stateDescription = ui(if (expanded) R.string.expanded else R.string.collapsed)
        }.clickable(role = Role.Button, onClick = toggle).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(ui(if (expanded) R.string.hide_arabic else R.string.show_arabic),
            Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = tint)
        DisclosureArrow(Modifier.graphicsLayer { rotationZ = 180f * progress.value })
    }
    if (expanded || visible) {
        val reveal = Modifier
            .graphicsLayer { clip = true; alpha = progress.value }
            .layout { measurable, constraints ->
                val passage = measurable.measure(constraints)
                val height = (passage.height * progress.value).roundToInt()
                layout(passage.width, height) { passage.placeRelative(0, 0) }
            }
        ArabicPassage(ayah.arabic, night, reveal.heightIn(max = maxHeight).verticalScroll(rememberScrollState())) {
            val canListen = audioReady || listening
            IconButton(onClick = listen, enabled = canListen) {
                Icon(
                    painterResource(R.drawable.ic_ayah_listen),
                    ui(if (listening) R.string.stop else R.string.listen),
                    Modifier.size(30.dp).background(DarkLine, CircleShape).padding(7.dp),
                    tint = if (canListen) TextWhite else TextWhite.copy(alpha = 0.55f)
                )
            }
        }
    }
}

@Composable
internal fun ArabicPassage(
    arabic: String, night: Boolean, modifier: Modifier = Modifier, endAction: (@Composable () -> Unit)? = null
) {
    Column(modifier) {
        // Inline placement follows the final RTL word as the text wraps. Keep
        // the touch target in dp even when the reader changes the font scale.
        val text = buildAnnotatedString {
            append(arabic)
            if (endAction != null) {
                append('\u2060')
                appendInlineContent("listen", "\u00A0")
            }
        }
        val inline = if (endAction == null) emptyMap() else {
            val size = with(LocalDensity.current) { 48.dp.toSp() }
            mapOf("listen" to InlineTextContent(Placeholder(size, size, PlaceholderVerticalAlign.Center)) {
                endAction()
            })
        }
        Text(
            text, Modifier.fillMaxWidth().padding(vertical = 10.dp), inlineContent = inline,
            color = if (night) TextWhite else ArabicBlack,
            textAlign = TextAlign.Right, fontSize = 29.sp, lineHeight = 53.sp,
            style = TextStyle(textDirection = TextDirection.Rtl, fontFamily = QuranArabicFont)
        )
        HorizontalDivider()
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
internal fun TranslationContent(ayah: Ayah, language: TranslationLanguage) {
    val ui = LocalUi.current
    // The translation editions are Latin-script even when the interface is Arabic.
    Column(Modifier.fillMaxWidth()) {
        val body = LocalTextStyle.current.copy(
            textDirection = TextDirection.Ltr, textAlign = TextAlign.Left, lineHeight = 25.sp
        )
        if (language != TranslationLanguage.Indonesian) {
            if (language == TranslationLanguage.Both) Text(ui(R.string.english_heading), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(ayah.translationEn, Modifier.fillMaxWidth(), style = body)
        }
        if (language == TranslationLanguage.Both) Spacer(Modifier.height(14.dp))
        if (language != TranslationLanguage.English) {
            if (language == TranslationLanguage.Both) Text(ui(R.string.indonesian_heading), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(ayah.translationId, Modifier.fillMaxWidth(), style = body)
        }
    }
}

@Composable
internal fun ReaderCard(night: Boolean, content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = if (night) CardsBlack else MaterialTheme.colorScheme.surface)
    ) {
        content()
    }
}

@Composable
private fun AyahCard(
    ayah: Ayah, night: Boolean, language: TranslationLanguage, chapter: Chapter,
    label: String, isBookmarked: Boolean, audioReady: Boolean, isListening: Boolean,
    listen: () -> Unit, bookmark: () -> Unit, share: () -> Unit, read: () -> Unit
) {
    val ui = LocalUi.current
    var actionsExpanded by remember { mutableStateOf(value = false) }
    ReaderCard(night) {
        Column(
            Modifier.fillMaxWidth().clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = read
            ).padding(vertical = 20.dp)
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
                Box {
                    MenuButton(ui(R.string.ayah_actions)) { actionsExpanded = true }
                    DropdownMenu(expanded = actionsExpanded, onDismissRequest = { actionsExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text(ui(if (isBookmarked) R.string.bookmarked else R.string.bookmark)) },
                            modifier = Modifier.semantics {
                                stateDescription = if (isBookmarked) ui(R.string.bookmarked) else ui(R.string.not_bookmarked)
                            },
                            onClick = {
                                actionsExpanded = false
                                bookmark()
                            }
                        )
                        DropdownMenuItem(text = { Text(ui(R.string.share)) }, onClick = {
                            actionsExpanded = false
                            share()
                        })
                        DropdownMenuItem(
                            text = {
                                Text(
                                    ui(if (isListening) R.string.stop else R.string.listen),
                                    color = if (audioReady || isListening) MaterialTheme.colorScheme.primary else Color.Unspecified
                                )
                            },
                            enabled = audioReady || isListening,
                            onClick = {
                                actionsExpanded = false
                                listen()
                            }
                        )
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                ArabicPassage(ayah.arabic, night)
                TranslationContent(ayah, language)
                Text(translationCredits(chapter, language), Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun PlayerBar(
    player: VersePlayer, verse: Int, count: Int, range: PlaybackRange?, listening: Boolean, audioLoading: Boolean,
    onPrevious: () -> Unit, onNext: () -> Unit, onToggle: () -> Unit
) {
    val ui = LocalUi.current
    Surface(color = SurfaceBlack, shadowElevation = 2.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            if (verse >= 0) {
                Text(
                    buildString {
                        append(ui(R.string.verse_progress, verse + 1, count))
                        range?.let {
                            append(" • ").append(ui(R.string.range_progress, it.first + 1, it.last + 1))
                            append(it.progress(ui(R.string.repeat_forever)))
                        }
                        if (player.loading) append(" • ").append(ui(R.string.loading))
                    },
                    Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, textAlign = TextAlign.Center,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            player.error?.let { message ->
                Text(
                    ui(message, verse + 1), Modifier.fillMaxWidth(), color = Color(0xFFFFA598),
                    fontSize = 12.sp, lineHeight = 17.sp, textAlign = TextAlign.Center
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                val canGoPrevious = verse > (range?.first ?: 0) && !audioLoading
                val canGoNext = verse in 0 until (range?.last ?: count - 1) && !audioLoading
                IconButton(onClick = onPrevious, enabled = canGoPrevious) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, ui(R.string.previous_verse))
                }
                Button(
                    onClick = onToggle, enabled = !audioLoading && (!player.loading || listening),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.actionFill)
                ) {
                    Text(if (player.playing && !listening) ui(R.string.pause) else ui(R.string.play))
                }
                IconButton(onClick = onNext, enabled = canGoNext) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, ui(R.string.next_verse))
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
private fun Failure(message: UiMessage, retry: () -> Unit) {
    val ui = LocalUi.current
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(ui(message), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        TextButton(onClick = retry) { Text(ui(R.string.retry)) }
    }
}

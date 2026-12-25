package com.muttaqien.glossaquran

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import android.content.res.Configuration
import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val REPOSITORY_URL = "https://github.com/muhamuttaqien/glossa-ai-quran"

internal enum class ReadingTheme(val key: String, @StringRes val label: Int) {
    Light("light", R.string.light_theme),
    Sepia("sepia", R.string.sepia_theme),
    Dark("dark", R.string.dark_theme)
}

// Keep the existing preference IDs independent of the menu order.
internal enum class TranslationLanguage(val id: Int, @StringRes val label: Int) {
    English(1, R.string.english),
    Indonesian(0, R.string.indonesian),
    Both(2, R.string.both_languages)
}

internal enum class AppLanguage(val tag: String, val label: String, val defaultTranslation: TranslationLanguage) {
    English("en", "English", TranslationLanguage.English),
    Arabic("ar", "العربية", TranslationLanguage.Both),
    Indonesian("id", "Indonesia", TranslationLanguage.Indonesian)
}

internal enum class LibrarySort(val key: String, @StringRes val label: Int) {
    DateAdded("date", R.string.library_date_added),
    Location("location", R.string.library_location)
}

internal class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("reader", Context.MODE_PRIVATE)
    var librarySort by mutableStateOf(LibrarySort.entries.find { it.key == prefs.getString("library_sort", null) }
        ?: LibrarySort.Location)
        private set
    var bookmarkOrder by mutableStateOf(prefs.getString("bookmark_order", null)
        ?.split(',')?.filter(String::isNotEmpty).orEmpty())
        private set

    fun chooseLibrarySort(value: LibrarySort) {
        librarySort = value
        prefs.edit { putString("library_sort", value.key) }
    }

    fun saveBookmarks(previous: Set<String>, updated: Set<String>) {
        bookmarkOrder = updatedBookmarkOrder(bookmarkOrder, previous, updated)
        prefs.edit {
            putStringSet("bookmarks", updated)
            putString("bookmark_order", bookmarkOrder.joinToString(","))
        }
    }

    private val storedTheme = prefs.getString("theme", null)
    private val storedLanguage = prefs.getString("app_language", null)?.let { if (it == "ja") "ar" else it }
    var theme by mutableStateOf(ReadingTheme.entries.find { it.key == storedTheme }
        ?: if (prefs.getBoolean("night", false)) ReadingTheme.Dark else ReadingTheme.Light)
        private set
    var language by mutableStateOf(AppLanguage.entries.find { it.tag == storedLanguage } ?: AppLanguage.English)
        private set
    private val storedTranslation = prefs.getInt("translation_language", language.defaultTranslation.id)
    var translation by mutableStateOf(TranslationLanguage.entries.find { it.id == storedTranslation }
        ?: language.defaultTranslation)
        private set
    var volumeNavigation by mutableStateOf(prefs.getBoolean("volume_navigation", false))
        private set
    var keepAwake by mutableStateOf(prefs.getBoolean("keep_awake", false))
        private set

    var dailyTopic by mutableStateOf(DailyTopic.fromKey(prefs.getString("daily_topic", null)))
        private set
    val dailySeed by lazy {
        if (prefs.contains("daily_seed")) prefs.getLong("daily_seed", 0L)
        else kotlin.random.Random.nextLong().also { seed -> prefs.edit { putLong("daily_seed", seed) } }
    }

    fun chooseDailyTopic(value: DailyTopic) {
        dailyTopic = value
        prefs.edit { putString("daily_topic", value.key) }
    }

    fun chooseTheme(value: ReadingTheme) {
        theme = value
        prefs.edit { putString("theme", value.key) }
    }

    fun chooseLanguage(value: AppLanguage) {
        if (value == language) return
        language = value
        translation = value.defaultTranslation
        prefs.edit {
            putString("app_language", value.tag)
            putInt("translation_language", value.defaultTranslation.id)
        }
    }

    fun chooseTranslation(value: TranslationLanguage) {
        translation = value
        prefs.edit { putInt("translation_language", value.id) }
    }

    fun chooseVolumeNavigation(value: Boolean) {
        volumeNavigation = value
        prefs.edit { putBoolean("volume_navigation", value) }
    }

    fun chooseKeepAwake(value: Boolean) {
        keepAwake = value
        prefs.edit { putBoolean("keep_awake", value) }
    }
}

// Resolve labels against the app's language without restarting the activity or its player.
internal class UiStrings(private val resources: Resources, val language: AppLanguage) {
    operator fun invoke(@StringRes id: Int, vararg args: Any) = resources.getString(id, *args)
    operator fun invoke(message: UiMessage) = message.number?.let { this(message.id, it) } ?: this(message.id)
}

internal val LocalUi = staticCompositionLocalOf<UiStrings> { error("Missing app language") }

internal fun localizedUi(context: Context, language: AppLanguage): UiStrings {
    val localized = Configuration(context.resources.configuration).apply {
        setLocale(Locale.forLanguageTag(language.tag))
    }
    return UiStrings(context.createConfigurationContext(localized).resources, language)
}

@Composable
internal fun AppTheme(theme: ReadingTheme, language: AppLanguage, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val ui = remember(context, configuration, language) {
        localizedUi(context, language)
    }
    val direction = if (language == AppLanguage.Arabic) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalUi provides ui, LocalLayoutDirection provides direction) {
        MaterialTheme(colorScheme = readerPalette(theme), content = content)
    }
}

@Composable
internal fun AppSettingsPage(
    settings: AppPreferences, luna: LunaAccess, back: () -> Unit,
    repository: QuranRepository, onTranslationsReady: () -> Unit,
    mushaf: MushafDownloads,
    openTour: () -> Unit,
    bookmarkActions: @Composable () -> Unit,
    audioPage: @Composable (close: () -> Unit) -> Unit
) {
    var audio by rememberSaveable { mutableStateOf(false) }
    if (audio) {
        BackHandler { audio = false }
        audioPage { audio = false }
        return
    }
    val ui = LocalUi.current
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    LaunchedEffect(Unit) { focus.clearFocus() }
    val version = remember(context) {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }
    var editLuna by remember { mutableStateOf(false) }
    if (editLuna) LunaSettings(luna, manageKey = true) { editLuna = false }

    ThemedPage {
        Column(Modifier.fillMaxSize()) {
            DarkHeader {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    BackButton(ui(R.string.back), back)
                    Text(ui(R.string.settings), Modifier.weight(1f).semantics { heading() },
                        textAlign = TextAlign.Center, style = type.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(48.dp))
                }
            }
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)) {
                SettingsGroup(ui(R.string.appearance)) {
                    ChoiceRow(ui(R.string.theme), ReadingTheme.entries, settings.theme,
                        { ui(it.label) }, settings::chooseTheme)
                    HorizontalDivider(Modifier.padding(vertical = 16.dp), color = colors.outlineVariant)
                    ChoiceRow(ui(R.string.app_language), AppLanguage.entries, settings.language,
                        { it.label }, settings::chooseLanguage)
                    Text(ui(R.string.language_hint), Modifier.padding(top = 8.dp),
                        style = type.bodySmall, color = colors.onSurfaceVariant)
                }
                SettingsGroup(ui(R.string.assistant)) {
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { editLuna = true }
                        .heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                        GlossaMark()
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(ui(R.string.ai_name), style = type.titleSmall)
                            val status = when {
                                luna.selection == AiSelection.Glossa && !luna.hasEndpoint -> R.string.glossa_soon
                                !luna.configured -> R.string.ai_setup
                                luna.enabled -> R.string.ai_on
                                else -> R.string.ai_off
                            }
                            Text("${luna.selection.label} · ${ui(status)}", style = type.bodySmall, color = colors.onSurfaceVariant)
                        }
                        NextChevron()
                    }
                    luna.selection.personal?.let { provider ->
                        HorizontalDivider(color = colors.outlineVariant)
                        CostEstimationSetting(provider)
                    }
                }
                SettingsGroup(ui(R.string.reading)) {
                    DailyTopicSetting(settings)
                    HorizontalDivider(color = colors.outlineVariant)
                    DailyReminderSetting(settings)
                    HorizontalDivider(color = colors.outlineVariant)
                    OfflineMushaf(mushaf)
                    HorizontalDivider(color = colors.outlineVariant)
                    OfflineTranslations(repository, onTranslationsReady)
                    HorizontalDivider(color = colors.outlineVariant)
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { audio = true }
                        .heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(ui(R.string.download_audio), Modifier.weight(1f), style = type.titleSmall)
                        NextChevron()
                    }
                    HorizontalDivider(color = colors.outlineVariant)
                    Row(
                        Modifier.fillMaxWidth().toggleable(settings.volumeNavigation, role = Role.Switch,
                            onValueChange = settings::chooseVolumeNavigation).padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(ui(R.string.volume_nav), style = type.titleSmall)
                            Text(ui(R.string.volume_nav_hint), Modifier.padding(top = 4.dp),
                                style = type.bodySmall, color = colors.onSurfaceVariant)
                        }
                        SettingSwitch(settings.volumeNavigation)
                    }
                    HorizontalDivider(color = colors.outlineVariant)
                    Row(Modifier.fillMaxWidth().toggleable(settings.keepAwake, role = Role.Switch,
                        onValueChange = settings::chooseKeepAwake).heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(ui(R.string.keep_awake), Modifier.weight(1f).padding(end = 12.dp), style = type.titleSmall)
                        SettingSwitch(settings.keepAwake)
                    }
                }
                SettingsGroup(ui(R.string.library)) { bookmarkActions() }
                SettingsGroup(ui(R.string.about)) {
                    Text(ui(R.string.about_body), style = type.bodyMedium, lineHeight = 22.sp)
                    Text(ui(R.string.version, version), Modifier.padding(top = 10.dp),
                        style = type.bodySmall, color = colors.onSurfaceVariant)
                    Text(ui(R.string.release_date), Modifier.padding(top = 2.dp),
                        style = type.bodySmall, color = colors.onSurfaceVariant)
                    HorizontalDivider(Modifier.padding(top = 12.dp), color = colors.outlineVariant)
                    Row(
                        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = openTour)
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(ui(R.string.tour_name), Modifier.weight(1f), style = type.titleSmall)
                        NextChevron()
                    }
                    HorizontalDivider(color = colors.outlineVariant)
                    Row(
                        Modifier.fillMaxWidth().clickable(role = Role.Button) {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(REPOSITORY_URL))
                            try {
                                context.startActivity(intent)
                            } catch (_: ActivityNotFoundException) {
                                Toast.makeText(context, ui(R.string.github_unavailable), Toast.LENGTH_LONG).show()
                            } catch (_: SecurityException) {
                                Toast.makeText(context, ui(R.string.github_unavailable), Toast.LENGTH_LONG).show()
                            }
                        }.heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("GitHub", Modifier.weight(1f), style = type.titleSmall)
                        Text("↗", color = colors.onSurfaceVariant, fontSize = 19.sp)
                    }
                }
            }
        }
    }
}

// Illustrative standard requests. Pricing and JISDOR references are in docs/reader.md.
internal const val COST_IDR_PER_USD = 18_442
internal enum class CostExample(@StringRes val label: Int, private val inputTokens: Int, private val outputTokens: Int) {
    Search(R.string.cost_search, 300, 200),
    Question(R.string.cost_question, 3_000, 400);

    fun amounts(language: AppLanguage, provider: AiProvider = AiProvider.OpenAI): String {
        val usd = (inputTokens * provider.inputPrice + outputTokens * provider.outputPrice) / 1_000_000
        val locale = if (language == AppLanguage.Indonesian) Locale.forLanguageTag("id-ID") else Locale.US
        return String.format(locale, "USD\u00a0%.5f  ·  IDR\u00a0%.2f", usd, usd * COST_IDR_PER_USD)
    }
}

@Composable
private fun CostEstimationSetting(provider: AiProvider) {
    val ui = LocalUi.current
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    var show by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button) { show = true }.heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Info, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(21.dp))
        }
        Text(ui(R.string.cost_info), Modifier.weight(1f).padding(horizontal = 12.dp), style = type.titleSmall)
        NextChevron()
    }
    if (show) {
        AlertDialog(
            onDismissRequest = { show = false },
            containerColor = colors.surface, tonalElevation = 0.dp,
            title = { Text(ui(R.string.cost_info), style = type.titleLarge) },
            text = {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                    Text(provider.label, Modifier.padding(bottom = 12.dp), style = type.titleMedium)
                    for (example in CostExample.entries) {
                        Text(ui(example.label), style = type.bodySmall, color = colors.onSurfaceVariant)
                        Text(example.amounts(ui.language, provider), Modifier.padding(top = 4.dp),
                            style = type.titleSmall.copy(textDirection = TextDirection.Ltr),
                            color = colors.onSurface)
                        HorizontalDivider(Modifier.padding(vertical = 12.dp), color = colors.outlineVariant)
                    }
                    Text(ui(R.string.cost_note), style = type.bodySmall, color = colors.onSurfaceVariant)
                    Text(ui(R.string.cost_rate, COST_IDR_PER_USD), Modifier.padding(top = 6.dp),
                        style = type.bodySmall, color = colors.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton(onClick = { show = false }) { Text(ui(R.string.daily_close)) } }
        )
    }
}

@Composable
private fun DailyTopicSetting(settings: AppPreferences) {
    val ui = LocalUi.current
    val topic = settings.dailyTopic
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var choosing by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button) { choosing = true }
            .heightIn(min = 56.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(ui(R.string.daily_ayah), style = MaterialTheme.typography.titleSmall)
            Text(ui(topic.label), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        NextChevron()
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
                                if (topic != option) {
                                    settings.chooseDailyTopic(option)
                                    DailyReminder(context).dismiss()
                                }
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
}

// The surrounding row owns the click and accessibility state.
@Composable
internal fun SettingSwitch(checked: Boolean, enabled: Boolean = true) {
    Switch(checked, onCheckedChange = null, enabled = enabled, modifier = Modifier.scale(0.8f),
        colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary))
}

@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, Modifier.padding(start = 4.dp).semantics { heading() },
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), content = content)
        }
    }
}

@Composable
internal fun <T> ChoiceRow(
    title: String, choices: List<T>, selected: T, label: (T) -> String, choose: (T) -> Unit,
    enabled: Boolean = true, compact: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val style = if (compact) type.labelMedium else type.labelLarge
    Text(title, style = if (compact) type.labelLarge else type.titleSmall, color = colors.onSurface)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 8.dp)
        .background(colors.onSurface.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
        .padding(4.dp).selectableGroup()) {
        val option: @Composable (T, Modifier) -> Unit = { value, modifier ->
            val active = selected == value
            Box(modifier.clip(RoundedCornerShape(9.dp))
                .background(if (active) colors.surface else Color.Transparent)
                .border(1.dp, if (active) colors.primary.copy(alpha = 0.7f) else Color.Transparent, RoundedCornerShape(9.dp))
                .selectable(active, enabled = enabled, role = Role.RadioButton) { choose(value) }
                .heightIn(min = 48.dp).padding(6.dp), contentAlignment = Alignment.Center) {
                Text(label(value), style = style, textAlign = TextAlign.Center,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    color = if (active || compact) colors.onSurface else colors.onSurfaceVariant)
            }
        }
        // Measure all labels in bold so selecting an option never changes the layout.
        val slot = maxWidth / choices.size - 12.dp
        if (!labelsFit(choices.map(label), style.copy(fontWeight = FontWeight.Bold), slot)) {
            Column {
                choices.forEach { option(it, Modifier.fillMaxWidth()) }
            }
        } else {
            Row {
                choices.forEach { option(it, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun OfflineTranslations(repository: QuranRepository, onReady: () -> Unit) {
    val ui = LocalUi.current
    val scope = rememberCoroutineScope()
    var ready by remember(repository) { mutableStateOf<Boolean?>(null) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(repository) {
        ready = try {
            repository.translationsReady()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { false }
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(ui(R.string.offline_translations), style = MaterialTheme.typography.titleSmall)
            Text(ui(when {
                failed -> R.string.translation_download_failed
                ready == true -> R.string.all_translations_saved
                else -> R.string.translation_download_hint
            }), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (busy || ready == null) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        } else if (ready == false) {
            TextButton(onClick = {
                if (busy) return@TextButton
                busy = true
                failed = false
                scope.launch {
                    try {
                        repository.downloadTranslations()
                        ready = true
                        onReady()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        failed = true
                    } finally { busy = false }
                }
            }) { Text(ui(if (failed) R.string.retry else R.string.download)) }
        }
    }
}

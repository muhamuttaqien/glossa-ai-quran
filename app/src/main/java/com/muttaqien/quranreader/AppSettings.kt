package com.muttaqien.quranreader

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import java.util.Locale

internal class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("reader", Context.MODE_PRIVATE)
    var night by mutableStateOf(prefs.getBoolean("night", false))
        private set
    var indonesian by mutableStateOf(prefs.getString("app_language", "en") == "id")
        private set
    var keepAwake by mutableStateOf(prefs.getBoolean("keep_awake", false))
        private set

    fun chooseNight(value: Boolean) {
        night = value
        prefs.edit { putBoolean("night", value) }
    }

    fun chooseIndonesian(value: Boolean) {
        indonesian = value
        prefs.edit { putString("app_language", if (value) "id" else "en") }
    }

    fun chooseKeepAwake(value: Boolean) {
        keepAwake = value
        prefs.edit { putBoolean("keep_awake", value) }
    }
}

// Resolve labels against the app's language without restarting the activity or its player.
internal class UiStrings(private val resources: Resources, val indonesian: Boolean) {
    operator fun invoke(@StringRes id: Int, vararg args: Any) = resources.getString(id, *args)
    operator fun invoke(message: UiMessage) = message.number?.let { this(message.id, it) } ?: this(message.id)
}

internal val LocalUi = staticCompositionLocalOf<UiStrings> { error("Missing app language") }

@Composable
internal fun AppTheme(night: Boolean, indonesian: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val ui = remember(context, configuration, indonesian) {
        val localized = Configuration(configuration).apply {
            setLocale(Locale.forLanguageTag(if (indonesian) "id" else "en"))
        }
        UiStrings(context.createConfigurationContext(localized).resources, indonesian)
    }
    CompositionLocalProvider(LocalUi provides ui) {
        MaterialTheme(colorScheme = readerPalette(night), content = content)
    }
}

@Composable
internal fun AppSettingsPage(settings: AppPreferences, luna: LunaAccess, back: () -> Unit) {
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
    if (editLuna) LunaSettings(luna) { editLuna = false }

    Surface(Modifier.fillMaxSize(), color = colors.background) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back, modifier = Modifier.semantics { contentDescription = ui(R.string.back) }) {
                    Text("‹", fontSize = 30.sp)
                }
                Text(ui(R.string.settings), Modifier.weight(1f).semantics { heading() },
                    textAlign = TextAlign.Center, style = type.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(48.dp))
            }
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)) {
                SettingsGroup(ui(R.string.appearance)) {
                    ChoiceRow(ui(R.string.theme), ui(R.string.light_theme), ui(R.string.dark_theme),
                        settings.night, settings::chooseNight)
                    HorizontalDivider(Modifier.padding(vertical = 16.dp), color = colors.outlineVariant)
                    ChoiceRow(ui(R.string.app_language), "English", "Bahasa Indonesia",
                        settings.indonesian, settings::chooseIndonesian)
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
                                !luna.configured -> R.string.ai_setup
                                luna.enabled -> R.string.ai_on
                                else -> R.string.ai_off
                            }
                            Text("GPT-6 Luna · ${ui(status)}", style = type.bodySmall, color = colors.onSurfaceVariant)
                        }
                        Text("›", color = colors.onSurfaceVariant, fontSize = 24.sp)
                    }
                }
                SettingsGroup(ui(R.string.reading)) {
                    Row(Modifier.fillMaxWidth().toggleable(settings.keepAwake, role = Role.Switch,
                        onValueChange = settings::chooseKeepAwake).heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(ui(R.string.keep_awake), Modifier.weight(1f).padding(end = 12.dp), style = type.bodyMedium)
                        Switch(settings.keepAwake, onCheckedChange = null, modifier = Modifier.scale(0.8f),
                            colors = SwitchDefaults.colors(checkedTrackColor = colors.primary))
                    }
                }
                SettingsGroup(ui(R.string.about)) {
                    Text(ui(R.string.about_body), style = type.bodyMedium, lineHeight = 22.sp)
                    Text(ui(R.string.version, version), Modifier.padding(top = 10.dp),
                        style = type.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }
    }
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
private fun ChoiceRow(title: String, first: String, second: String, selected: Boolean, choose: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Text(title, style = MaterialTheme.typography.titleSmall)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 8.dp)
        .background(colors.onSurface.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
        .padding(4.dp).selectableGroup()) {
        val option: @Composable (String, Boolean, Modifier) -> Unit = { label, value, modifier ->
            val active = selected == value
            Box(modifier.clip(RoundedCornerShape(9.dp))
                .background(if (active) colors.surface else Color.Transparent)
                .border(1.dp, if (active) colors.primary.copy(alpha = 0.7f) else Color.Transparent, RoundedCornerShape(9.dp))
                .selectable(active, role = Role.RadioButton) { choose(value) }
                .heightIn(min = 48.dp).padding(6.dp), contentAlignment = Alignment.Center) {
                Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    color = if (active) colors.onSurface else colors.onSurfaceVariant)
            }
        }
        if (maxWidth < 256.dp * LocalDensity.current.fontScale) {
            Column {
                option(first, false, Modifier.fillMaxWidth())
                option(second, true, Modifier.fillMaxWidth())
            }
        } else {
            Row {
                option(first, false, Modifier.weight(1f))
                option(second, true, Modifier.weight(1f))
            }
        }
    }
}

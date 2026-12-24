package com.muttaqien.quranreader

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.core.content.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class LunaAccess(context: Context) {
    private val keys = LunaKeyStore(context)
    private val prefs = context.getSharedPreferences("luna", Context.MODE_PRIVATE)
    val client = LunaClient(keys::read) {
        context.assets.open("morphology/grammar.tsv").bufferedReader().useLines { lines ->
            lines.filterNot { it.startsWith('#') }.joinToString(", ") { it.substringBefore('\t') }
        }
    }
    var configured by mutableStateOf(keys.exists())
        private set
    var enabled by mutableStateOf(configured && prefs.getBoolean("enabled", true))
        private set
    var language by mutableStateOf(LunaLanguage.entries.firstOrNull {
        it.name == prefs.getString("language", null)
    } ?: LunaLanguage.Auto)
        private set
    var suggestQuestions by mutableStateOf(prefs.getBoolean("suggest_questions", true))
        private set
    var keyVersion by mutableIntStateOf(0)
        private set

    suspend fun save(token: String, enable: Boolean, choice: LunaLanguage, suggest: Boolean) {
        if (token.isNotEmpty()) {
            withContext(Dispatchers.IO) { keys.save(token) }
            configured = true
            keyVersion++
        }
        enabled = configured && enable
        language = choice
        suggestQuestions = suggest
        prefs.edit {
            putBoolean("enabled", enabled)
            putString("language", language.name)
            putBoolean("suggest_questions", suggest)
        }
    }

    suspend fun forget() {
        withContext(Dispatchers.IO) { keys.remove() }
        enabled = false
        configured = false
        keyVersion++
    }
}

@Composable
internal fun LunaSettings(access: LunaAccess, manageKey: Boolean = false, dismiss: () -> Unit) {
    val ui = LocalUi.current
    // Deliberately keep a replacement key out of saved instance state and never prefill it.
    var draft by remember { mutableStateOf("") }
    var language by remember { mutableStateOf(access.language) }
    var suggest by remember { mutableStateOf(access.suggestQuestions) }
    var enable by remember { mutableStateOf((manageKey && !access.configured) || access.enabled) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val token = if (manageKey) draft.trim() else ""
    val canToggle = !busy && (manageKey || access.configured)
    val valid = if (token.isEmpty()) access.configured else token.startsWith("sk-") && token.all { it.code in 33..126 }
    fun runAction(testing: Boolean = false, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        notice = null
        scope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                notice = if (testing) ui(lunaNotice(e)) else ui(R.string.key_update_failed)
            } finally { busy = false }
        }
    }
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    AlertDialog(
        modifier = Modifier.padding(horizontal = 14.dp).widthIn(max = 560.dp).fillMaxWidth(),
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            securePolicy = SecureFlagPolicy.SecureOn
        ),
        onDismissRequest = { if (!busy) dismiss() },
        containerColor = colors.surface,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(22.dp),
        title = {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .toggleable(enable, enabled = canToggle, role = Role.Switch) { enable = it },
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlossaMark()
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text("Glossa AI", style = type.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("GPT-6 Luna", style = type.bodySmall, color = colors.onSurfaceVariant)
                }
                Switch(checked = enable, onCheckedChange = null, enabled = canToggle, modifier = Modifier.scale(0.78f))
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(ui(R.string.reply_language), style = type.labelLarge, color = colors.onSurface)
                LanguagePicker(language, enabled = !busy, onSelect = { language = it })
                Text(ui(R.string.auto_hint), Modifier.padding(top = 6.dp),
                    style = type.bodySmall, color = colors.onSurfaceVariant)
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp)
                        .toggleable(suggest, enabled = !busy, role = Role.Switch) { suggest = it },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(ui(R.string.suggest_questions), Modifier.weight(1f).padding(end = 8.dp),
                        style = type.labelLarge, color = colors.onSurface)
                    Switch(checked = suggest, onCheckedChange = null, enabled = !busy, modifier = Modifier.scale(0.78f))
                }
                if (manageKey) {
                    Text(ui(R.string.api_key), Modifier.padding(top = 8.dp), style = type.labelLarge, color = colors.onSurface)
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it; notice = null; removing = false },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                            .semantics { contentDescription = ui(R.string.api_key) },
                        enabled = !busy,
                        singleLine = true,
                        textStyle = type.bodyMedium,
                        shape = RoundedCornerShape(12.dp),
                        placeholder = {
                            Text(if (access.configured) ui(R.string.replace_key) else "sk-…", style = type.bodyMedium)
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        isError = draft.isNotBlank() && !valid
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(enabled = valid && !busy, onClick = {
                            removing = false
                            runAction(testing = true) {
                                access.client.test(token.ifEmpty { null })
                                notice = ui(R.string.verify_success)
                            }
                        }) { Text(ui(R.string.test_key), color = colors.onSurface.copy(alpha = if (valid && !busy) 1f else 0.38f)) }
                        if (access.configured) {
                            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                                TextButton(enabled = !busy, onClick = {
                                    if (!removing) {
                                        removing = true
                                        notice = ui(R.string.remove_prompt)
                                    } else runAction { access.forget(); dismiss() }
                                }) { Text(if (removing) ui(R.string.confirm_removal) else ui(R.string.remove_key), color = colors.error) }
                            }
                        }
                    }
                    notice?.let {
                        Text(it, Modifier.padding(bottom = 10.dp), style = type.bodySmall,
                            color = if (removing) colors.error else colors.onSurface)
                    }
                    Text(
                        ui(R.string.key_privacy),
                        style = type.bodySmall, color = colors.onSurfaceVariant
                    )
                    Text(
                        ui(R.string.ai_context),
                        Modifier.padding(top = 6.dp), style = type.bodySmall, color = colors.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy && (!manageKey || valid),
                colors = ButtonDefaults.buttonColors(containerColor = colors.onSurface, contentColor = colors.surface),
                onClick = { runAction { access.save(token, enable, language, suggest); dismiss() } }
            ) { Text(if (busy) ui(R.string.working) else ui(R.string.save)) }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = dismiss) { Text(ui(R.string.cancel), color = colors.onSurfaceVariant) }
        }
    )
}

@Composable
private fun LanguagePicker(language: LunaLanguage, enabled: Boolean, onSelect: (LunaLanguage) -> Unit) {
    val ui = LocalUi.current
    BoxWithConstraints(
        Modifier.fillMaxWidth().padding(top = 8.dp)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f), RoundedCornerShape(12.dp))
            .padding(4.dp).selectableGroup()
    ) {
        // Let the longest label keep its full width on narrow screens and with large system text.
        val stacked = maxWidth < 214.dp * LocalDensity.current.fontScale
        val option: @Composable (LunaLanguage, Modifier) -> Unit = { item, modifier ->
            val selected = item == language
            Box(
                modifier.clip(RoundedCornerShape(9.dp))
                    .background(if (selected) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f) else Color.Transparent)
                    .selectable(selected, enabled = enabled, role = Role.RadioButton) { onSelect(item) }
                    .heightIn(min = 48.dp),
                contentAlignment = Alignment.Center
            ) {
                val label = when (item) {
                    LunaLanguage.Auto -> R.string.automatic
                    LunaLanguage.English -> R.string.english
                    LunaLanguage.Indonesian -> R.string.indonesian
                }
                Text(ui(label), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
            }
        }
        if (stacked) {
            Column { LunaLanguage.entries.forEach { option(it, Modifier.fillMaxWidth()) } }
        } else {
            Row { LunaLanguage.entries.forEach { option(it, Modifier.weight(1f)) } }
        }
    }
}

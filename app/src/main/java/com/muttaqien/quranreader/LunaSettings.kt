package com.muttaqien.quranreader

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.semantics.Role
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
    var keyVersion by mutableIntStateOf(0)
        private set

    suspend fun save(token: String, enable: Boolean, choice: LunaLanguage) {
        if (token.isNotEmpty()) {
            withContext(Dispatchers.IO) { keys.save(token) }
            configured = true
            keyVersion++
        }
        enabled = configured && enable
        language = choice
        prefs.edit { putBoolean("enabled", enabled); putString("language", language.name) }
    }

    suspend fun forget() {
        withContext(Dispatchers.IO) { keys.remove() }
        enabled = false
        configured = false
        keyVersion++
    }
}

@Composable
internal fun LunaSettings(access: LunaAccess, dismiss: () -> Unit) {
    // Deliberately keep a replacement key out of saved instance state and never prefill it.
    var draft by remember { mutableStateOf("") }
    var language by remember { mutableStateOf(access.language) }
    var enable by remember { mutableStateOf(!access.configured || access.enabled) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val token = draft.trim()
    val valid = if (token.isEmpty()) access.configured else token.startsWith("sk-") && token.all { it.code in 33..126 }
    fun runAction(testing: Boolean = false, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        notice = null
        scope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                notice = if (testing) lunaNotice(e) else "Unable to update the key on this device."
            } finally { busy = false }
        }
    }
    AlertDialog(
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        onDismissRequest = { if (!busy) dismiss() },
        title = { Text("Glossa AI") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .toggleable(enable, enabled = !busy, role = Role.Switch) { enable = it },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("GPT-6 Luna", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Switch(checked = enable, onCheckedChange = null, enabled = !busy, modifier = Modifier.scale(0.78f))
                }
                Text(
                    "Use your own OpenAI API key. API usage is billed separately. The key is encrypted on this device.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it; notice = null; removing = false },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    enabled = !busy,
                    singleLine = true,
                    label = { Text(if (access.configured) "Replace API key" else "OpenAI API key") },
                    placeholder = { Text(if (access.configured) "Key saved on device" else "sk-…") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    isError = draft.isNotBlank() && !valid
                )
                Row {
                    TextButton(enabled = valid && !busy, onClick = {
                        removing = false
                        runAction(testing = true) {
                            access.client.test(token.ifEmpty { null })
                            notice = "Model access verified. No question was sent."
                        }
                    }) { Text("Test key") }
                    if (access.configured) {
                        TextButton(enabled = !busy, onClick = {
                            if (!removing) {
                                removing = true
                                notice = "Remove the saved key from this device?"
                            } else runAction { access.forget(); dismiss() }
                        }) { Text(if (removing) "Confirm removal" else "Remove key", color = MaterialTheme.colorScheme.error) }
                    }
                }
                notice?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                Text("Reply language", Modifier.padding(top = 12.dp))
                TabRow(
                    selectedTabIndex = language.ordinal,
                    modifier = Modifier.padding(top = 8.dp).clip(RoundedCornerShape(10.dp)),
                    containerColor = Color(0xFF202020),
                    contentColor = MaterialTheme.colorScheme.primary,
                    divider = {}
                ) {
                    LunaLanguage.entries.forEach { option ->
                        Tab(
                            selected = language == option,
                            onClick = { language = option },
                            enabled = !busy,
                            selectedContentColor = Color.White,
                            unselectedContentColor = Color.White,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(option.label,
                                style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                Text(
                    "Auto follows your question’s language. OpenAI receives your question, the ayah, relevant notes and up to four previous exchanges.",
                    Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && valid, onClick = {
                runAction { access.save(token, enable, language); dismiss() }
            }) { Text(if (busy) "Working…" else "Save") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = dismiss) { Text("Cancel") } }
    )
}

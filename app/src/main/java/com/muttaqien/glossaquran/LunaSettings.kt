package com.muttaqien.glossaquran

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.core.content.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class LunaAccess(context: Context) {
    private val keys = AiProvider.entries.associateWith { LunaKeyStore(context, it) }
    private val prefs = context.getSharedPreferences("luna", Context.MODE_PRIVATE)
    private var saved by mutableStateOf(keys.filterValues { it.exists() }.keys.toSet())
    var selection by mutableStateOf(AiSelection.restore(prefs.getString("provider", null), saved))
        private set
    private val terms by lazy {
        context.assets.open("morphology/grammar.tsv").bufferedReader().useLines { lines ->
            lines.filterNot { it.startsWith('#') }.joinToString(", ") { it.substringBefore('\t') }
        }
    }
    private val clients = keys.mapValues { (source, store) -> LunaClient(source, store::read) { terms } }
    val client get() = if (enabled) selection.personal?.let(clients::getValue) else null
    fun hasKey(source: AiSelection) = source.configured(saved)
    val configured get() = hasKey(selection)

    suspend fun test(source: AiProvider, token: String?) = clients.getValue(source).test(token)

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

    suspend fun save(source: AiSelection, token: String, enable: Boolean, choice: LunaLanguage, suggest: Boolean) {
        if (token.isNotEmpty()) {
            val provider = requireNotNull(source.personal)
            withContext(Dispatchers.IO) { keys.getValue(provider).save(token) }
            saved = saved + provider
        }
        if (source != selection || token.isNotEmpty()) keyVersion++
        selection = source
        enabled = configured && enable
        language = choice
        suggestQuestions = suggest
        prefs.edit {
            putString("provider", selection.id)
            putBoolean("enabled", enabled)
            putString("language", language.name)
            putBoolean("suggest_questions", suggest)
        }
    }

    suspend fun forget(source: AiProvider) {
        withContext(Dispatchers.IO) { keys.getValue(source).remove() }
        saved = saved - source
        if (source == selection.personal) {
            enabled = false
            keyVersion++
            prefs.edit { putBoolean("enabled", false) }
        }
    }
}

@Composable
internal fun LunaSettings(access: LunaAccess, manageKey: Boolean = false, dismiss: () -> Unit) {
    val ui = LocalUi.current
    // Deliberately keep a replacement key out of saved instance state and never prefill it.
    var selection by remember { mutableStateOf(access.selection) }
    val provider = selection.personal
    val configured = access.hasKey(selection)
    var draft by remember(selection) { mutableStateOf("") }
    var language by remember { mutableStateOf(access.language) }
    var suggest by remember { mutableStateOf(access.suggestQuestions) }
    var enable by remember { mutableStateOf((manageKey && !access.configured) || access.enabled) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember(selection) { mutableStateOf<String?>(null) }
    var removing by remember(selection) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val token = if (manageKey && provider != null) draft.trim() else ""
    val canToggle = provider != null && !busy && (manageKey || access.configured)
    val valid = selection.canSave(token, configured)
    fun runAction(failure: Int? = R.string.key_update_failed, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        notice = null
        scope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                notice = if (failure == null) ui(lunaNotice(e)) else ui(failure)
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
            val header = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            Row(
                if (provider == null) header else header.toggleable(
                    enable, enabled = canToggle, role = Role.Switch
                ) { enable = it },
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlossaMark()
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(if (provider == null && !manageKey) selection.label else ui(R.string.ai_name),
                        style = type.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(provider?.label ?: ui(R.string.glossa_soon),
                        style = type.bodySmall, color = colors.onSurfaceVariant)
                }
                if (provider != null) {
                    Switch(checked = enable, onCheckedChange = null, enabled = canToggle, modifier = Modifier.scale(0.78f))
                }
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (manageKey) {
                    var choosing by remember { mutableStateOf(false) }
                    Text(ui(R.string.ai_provider), style = type.labelLarge)
                    Box(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 14.dp)) {
                        OutlinedButton(onClick = { choosing = true }, enabled = !busy,
                            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                            Text(selection.name, Modifier.weight(1f), color = colors.onSurface)
                            Text("▾", color = colors.onSurface)
                        }
                        DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                            AiSelection.choices.forEach { choice ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(choice.name, style = type.titleSmall)
                                            Text(choice.personal?.label ?: ui(R.string.glossa_soon),
                                                style = type.bodySmall, color = colors.onSurfaceVariant)
                                        }
                                    },
                                    trailingIcon = { if (choice == selection) Text("✓") },
                                    onClick = { choosing = false; selection = choice }
                                )
                            }
                        }
                    }
                }
                if (provider == null && manageKey) {
                    val account = remember { googleAccount() }
                    if (account != null) {
                        val context = LocalContext.current
                        var email by remember(account) { mutableStateOf(account.email) }
                        DisposableEffect(account) {
                            val unsubscribe = account.observe { email = it }
                            onDispose { unsubscribe() }
                        }
                        email?.let {
                            Text(it, style = type.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        val signedIn = email != null
                        OutlinedButton(
                            onClick = {
                                if (signedIn) runAction(R.string.google_clear_failed) {
                                    account.signOut(context)
                                } else runAction(R.string.google_sign_in_failed) {
                                    val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
                                        .filterIsInstance<Activity>().first()
                                    account.signIn(activity)
                                }
                            },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(ui(if (signedIn) R.string.google_sign_out else R.string.google_sign_in),
                                color = colors.onSurface)
                        }
                        notice?.let {
                            Text(it, Modifier.padding(bottom = 10.dp), style = type.bodySmall, color = colors.error)
                        }
                    }
                    GlossaLimits(account != null)
                }
                ChoiceRow(
                    ui(R.string.reply_language), LunaLanguage.entries, language,
                    label = { item ->
                        ui(when (item) {
                            LunaLanguage.Auto -> R.string.automatic
                            LunaLanguage.English -> R.string.english
                            LunaLanguage.Indonesian -> R.string.indonesian
                        })
                    },
                    choose = { language = it }, enabled = !busy, compact = true
                )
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
                if (manageKey && provider != null) {
                    Text(ui(R.string.api_key, provider.company), Modifier.padding(top = 8.dp), style = type.labelLarge, color = colors.onSurface)
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it; notice = null; removing = false },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                            .semantics { contentDescription = ui(R.string.api_key, provider.company) },
                        enabled = !busy,
                        singleLine = true,
                        textStyle = type.bodyMedium,
                        shape = RoundedCornerShape(12.dp),
                        placeholder = {
                            Text(if (configured) ui(R.string.replace_key) else ui(R.string.api_key, provider.company), style = type.bodyMedium)
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        isError = draft.isNotBlank() && !valid
                    )
                    if (token.isNotEmpty() && !valid) {
                        Text(ui(R.string.provider_key_error, provider.company), color = colors.error, style = type.bodySmall)
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(enabled = valid && !busy, onClick = {
                            removing = false
                            runAction(failure = null) {
                                access.test(provider, token.ifEmpty { null })
                                notice = ui(R.string.verify_success)
                            }
                        }) { Text(ui(R.string.test_key), color = colors.onSurface.copy(alpha = if (valid && !busy) 1f else 0.38f)) }
                        if (configured) {
                            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                                TextButton(enabled = !busy, onClick = {
                                    if (!removing) {
                                        removing = true
                                        notice = ui(R.string.remove_prompt)
                                    } else runAction { access.forget(provider); dismiss() }
                                }) { Text(if (removing) ui(R.string.confirm_removal) else ui(R.string.remove_key), color = colors.error) }
                            }
                        }
                    }
                    notice?.let {
                        Text(it, Modifier.padding(bottom = 10.dp), style = type.bodySmall,
                            color = if (removing) colors.error else colors.onSurface)
                    }
                    Text(
                        ui(R.string.key_privacy, provider.company),
                        style = type.bodySmall, color = colors.onSurfaceVariant
                    )
                    Text(
                        ui(R.string.ai_context, provider.company),
                        Modifier.padding(top = 6.dp), style = type.bodySmall, color = colors.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy && (!manageKey || valid),
                colors = ButtonDefaults.buttonColors(containerColor = colors.onSurface, contentColor = colors.surface),
                onClick = { runAction { access.save(selection, token, enable, language, suggest); dismiss() } }
            ) { Text(if (busy) ui(R.string.working) else ui(R.string.save)) }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = dismiss) { Text(ui(R.string.cancel), color = colors.onSurfaceVariant) }
        }
    )
}

@Composable
private fun GlossaLimits(hasSignIn: Boolean) {
    val ui = LocalUi.current
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Surface(
        modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
        shape = RoundedCornerShape(14.dp), color = colors.onSurface.copy(alpha = 0.055f),
        contentColor = colors.onSurface
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(ui(R.string.glossa_limits), style = type.labelLarge)
            GlossaFeature.entries.forEach { feature ->
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(ui(feature.title), Modifier.weight(1f).padding(end = 8.dp), style = type.bodyMedium)
                    Text(ui(R.string.glossa_limit, feature.limit), style = type.labelLarge)
                }
            }
            Text(ui(if (hasSignIn) R.string.glossa_account_hint else R.string.glossa_invite), Modifier.padding(top = 10.dp),
                style = type.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

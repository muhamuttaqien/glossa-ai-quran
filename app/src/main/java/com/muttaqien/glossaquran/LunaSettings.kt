package com.muttaqien.glossaquran

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.Image
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.toMutableStateMap
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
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
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class LunaAccess(
    context: Context, private val studyWords: suspend (VerseReference) -> List<MorphologyWord>
) {
    val notes = StudyNotes(context)
    private val keys = AiProvider.entries.associateWith { LunaKeyStore(context, it) }
    private val prefs = context.getSharedPreferences("luna", Context.MODE_PRIVATE)
    private var saved by mutableStateOf(keys.filterValues { it.exists() }.keys.toSet())
    var selection by mutableStateOf(AiSelection.restore(prefs.getString("provider", null), saved))
        private set
    private val terms by lazy {
        try {
            context.assets.open("morphology/grammar.tsv").bufferedReader().useLines { lines ->
                lines.filterNot { it.startsWith('#') }.joinToString(", ") { it.substringBefore('\t') }
            }
        } catch (_: java.io.IOException) {
            // The glossary is optional. The selected ayah is still available.
            ""
        }
    }
    private fun ApiHealth.restoreFrom(key: String) {
        attach(prefs.getString(key, null)) { value -> prefs.edit { putString(key, value) } }
    }

    // The repository keys its in-memory search cache by the client instance.
    // A replaced or deleted key must end that session, even for the same provider.
    private fun personalClient(provider: AiProvider) =
        LunaClient(provider, keys.getValue(provider)::read, studyWords = studyWords) { terms }
            .also { it.health.restoreFrom("api_status.personal.${provider.id}") }

    private val clients = AiProvider.entries.map { it to personalClient(it) }.toMutableStateMap()

    private fun replaceClient(provider: AiProvider, tested: ApiStatus) {
        clients.getValue(provider).health.detach()
        clients[provider] = personalClient(provider).also { it.health.record(tested) }
    }
    val account = googleAccount(context)
    val hasEndpoint get() = account?.endpoint != null
    var user by mutableStateOf(account?.user)
        private set
    var hosted by mutableStateOf(clientFor(user))
        private set

    private fun clientFor(identity: GlossaUser?): GlossaClient? {
        val auth = account ?: return null
        val uid = identity?.uid ?: return null
        val endpoint = auth.endpoint ?: return null
        val scope = MessageDigest.getInstance("SHA-256").digest("$endpoint\n$uid".toByteArray())
            .joinToString("") { "%02x".format(it) }
        return GlossaClient(endpoint,
            token = { auth.idToken(uid) }, current = { auth.user?.uid == uid })
            .also { it.health.restoreFrom("api_status.hosted.$scope") }
    }

    fun observeAccount() = account?.observe(::updateAccount)

    private fun updateAccount(next: GlossaUser?) {
        if (user?.uid != next?.uid) {
            hosted?.health?.detach()
            hosted = clientFor(next)
            if (selection == AiSelection.Glossa) {
                enabled = false
                prefs.edit { putBoolean("enabled", false) }
                keyVersion++
            }
        }
        user = next
    }

    // A restored session must respect an explicit Off choice. Only an interactive
    // login with a verified invitation can turn the hosted provider on automatically.
    suspend fun signIn(activity: Activity): Pair<GlossaClient, GlossaUsage>? {
        val auth = account ?: return null
        auth.signIn(activity)
        val identity = auth.user ?: return null
        updateAccount(identity)
        val client = hosted ?: return null
        val usage = client.usage()
        if (auth.user?.uid != identity.uid || hosted !== client) return null
        activate(client)
        return client to usage
    }

    suspend fun activate(client: GlossaClient) {
        if (hosted === client && account?.user?.uid == user?.uid) {
            save(AiSelection.Glossa, "", true, language, suggestQuestions, autoNotes)
        }
    }

    val client: StudyClient? get() = when {
        !enabled -> null
        selection == AiSelection.Glossa -> hosted
        else -> clients.getValue(requireNotNull(selection.personal))
    }
    fun hasKey(source: AiSelection) = source.configured(saved)
    val configured get() = if (selection == AiSelection.Glossa) hosted != null else hasKey(selection)
    fun status(source: AiSelection, on: Boolean): ApiStatus {
        if (!on) return ApiStatus.Off
        val provider = source.personal
        if (provider == null) return hosted?.health?.status ?: ApiStatus.Off
        return if (hasKey(source)) clients.getValue(provider).health.status else ApiStatus.Off
    }
    val providerStatus get() = status(selection, enabled)
    val glossaStatus get() = when {
        !hasEndpoint -> R.string.glossa_pending
        hosted == null -> R.string.glossa_login
        else -> R.string.disabled_prompt
    }

    suspend fun test(source: AiProvider, token: String?, draftHealth: ApiHealth) {
        val client = clients.getValue(source)
        val health = if (token == null) client.health else draftHealth
        health.track { client.test(token) }
    }

    var enabled by mutableStateOf(configured && prefs.getBoolean("enabled", selection.personal != null))
        private set
    var language by mutableStateOf(LunaLanguage.entries.firstOrNull {
        it.name == prefs.getString("language", null)
    } ?: LunaLanguage.Auto)
        private set
    var suggestQuestions by mutableStateOf(prefs.getBoolean("suggest_questions", true))
        private set
    var autoNotes by mutableStateOf(prefs.getBoolean("auto_notes", true))
        private set

    var keyVersion by mutableIntStateOf(0)
        private set

    suspend fun save(source: AiSelection, token: String, enable: Boolean, choice: LunaLanguage, suggest: Boolean, saveNotes: Boolean, tested: ApiStatus = ApiStatus.Unverified) {
        if (token.isNotEmpty()) {
            val provider = requireNotNull(source.personal)
            withContext(Dispatchers.IO) { keys.getValue(provider).save(token) }
            replaceClient(provider, tested)
            saved = saved + provider
        }
        if (source != selection || token.isNotEmpty()) keyVersion++
        selection = source
        enabled = configured && enable
        language = choice
        suggestQuestions = suggest
        autoNotes = saveNotes
        prefs.edit {
            putString("provider", selection.id)
            putBoolean("enabled", enabled)
            putString("language", language.name)
            putBoolean("suggest_questions", suggest)
            putBoolean("auto_notes", saveNotes)
        }
    }

    suspend fun forget(source: AiProvider) {
        withContext(Dispatchers.IO) { keys.getValue(source).remove() }
        replaceClient(source, ApiStatus.Unverified)
        saved = saved - source
        if (source == selection.personal) {
            enabled = false
            keyVersion++
            prefs.edit { putBoolean("enabled", false) }
        }
    }
}

@Composable
internal fun ApiStatusLabel(
    label: String, state: ApiStatus, style: TextStyle, modifier: Modifier = Modifier,
    color: Color = Color.Unspecified
) {
    val status = LocalUi.current(when (state) {
        ApiStatus.Off -> R.string.ai_off
        ApiStatus.Unverified -> R.string.api_unverified
        ApiStatus.Ready -> R.string.ai_on
        ApiStatus.Problem -> R.string.api_problem
        ApiStatus.Rejected -> R.string.api_denied
    })
    Row(
        modifier.semantics(mergeDescendants = true) { stateDescription = status },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(label, Modifier.weight(1f, fill = false),
            style = style, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val light = when (state) {
            ApiStatus.Ready -> Color(0xFF35A36C)
            ApiStatus.Problem, ApiStatus.Unverified -> Color(0xFFF4C95D)
            ApiStatus.Off, ApiStatus.Rejected -> Color(0xFFEF4D4D)
        }
        val pulse = rememberInfiniteTransition(label = "API status glow")
        val intensity by pulse.animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "Glow intensity"
        )
        Box(Modifier.size(14.dp).drawBehind {
            val core = 3.dp.toPx()
            val progress = intensity
            drawCircle(light.copy(alpha = 0.1f * progress),
                radius = core + (size.minDimension / 2f - core) * progress)
            drawCircle(light, radius = core)
        })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LunaSettings(
    access: LunaAccess, manageKey: Boolean = false, lastSources: List<TafsirSource> = emptyList(), dismiss: () -> Unit
) {
    val ui = LocalUi.current
    // Deliberately keep a replacement key out of saved instance state and never prefill it.
    var selection by remember { mutableStateOf(access.selection) }
    val provider = selection.personal
    val configured = access.hasKey(selection)
    var draft by remember(selection) { mutableStateOf("") }
    var language by remember { mutableStateOf(access.language) }
    var autoNotes by remember { mutableStateOf(access.autoNotes) }
    var suggest by remember { mutableStateOf(access.suggestQuestions) }
    var enable by remember(selection, access.user, access.selection, access.enabled) {
        mutableStateOf(if (provider == null) access.selection == selection && access.enabled
            else (manageKey && !access.configured) || access.enabled)
    }
    var busy by remember { mutableStateOf(false) }
    var signingIn by remember { mutableStateOf(false) }
    var signInError by remember { mutableStateOf<Pair<GlossaClient, UiMessage>?>(null) }
    var signedInUsage by remember { mutableStateOf<Pair<GlossaClient, GlossaUsage>?>(null) }
    var notice by remember(selection) { mutableStateOf<String?>(null) }
    var removing by remember(selection) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val token = if (manageKey && provider != null) draft.trim() else ""
    val draftHealth = remember(selection, token) { ApiHealth() }
    val status = access.status(selection, enable)
    val showToggle = provider != null || access.hosted != null
    val canToggle = showToggle && !busy && (manageKey || access.configured)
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
    // Full-width dialogs can measure against the entire display. Reserve the
    // system bars and keyboard outside the surface, then cap its natural height.
    val maxPanelHeight = (LocalConfiguration.current.screenHeightDp.dp * .80f).coerceIn(340.dp, 660.dp)
    AlertDialog(
        modifier = Modifier.safeDrawingPadding().padding(horizontal = 14.dp, vertical = 12.dp)
            .widthIn(max = 560.dp).fillMaxWidth().heightIn(max = maxPanelHeight),
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            securePolicy = SecureFlagPolicy.SecureOn
        ),
        onDismissRequest = { if (!busy) dismiss() },
        containerColor = colors.surface,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(22.dp),
        title = {
            val header = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            Row(
                if (!showToggle) header else header.toggleable(
                    enable, enabled = canToggle, role = Role.Switch
                ) { enable = it },
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlossaMark()
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    if (provider == null && !manageKey) {
                        ApiStatusLabel(selection.label, status, type.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                    } else {
                        Text(ui(R.string.ai_name), style = type.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    if (provider != null && !manageKey) {
                        ApiStatusLabel(provider.label, status, type.bodySmall, color = colors.onSurfaceVariant)
                    } else {
                        Text(provider?.label ?: ui(if (access.hasEndpoint) R.string.glossa_service else R.string.glossa_soon),
                            style = type.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
                if (showToggle) {
                    SettingSwitch(enable, enabled = canToggle)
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
                            Text(selection.name, Modifier.weight(1f), style = type.labelLarge, color = colors.onSurface)
                            DisclosureArrow()
                        }
                        DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                            AiSelection.choices.forEach { choice ->
                                ChoiceMenuItem(choice == selection,
                                    text = {
                                        Column {
                                            Text(choice.name, style = type.titleSmall)
                                            Text(choice.personal?.label ?: ui(if (access.hasEndpoint) R.string.glossa_service else R.string.glossa_soon),
                                                style = type.bodySmall, color = colors.onSurfaceVariant)
                                        }
                                    },
                                    onClick = { choosing = false; selection = choice }
                                )
                            }
                        }
                    }
                }
                if (provider == null && manageKey) {
                    val account = access.account
                    if (account != null) {
                        val context = LocalContext.current
                        val email = access.user?.email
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
                                    signInError = null
                                    signingIn = true
                                    try {
                                        signedInUsage = access.signIn(activity)
                                    } catch (e: LunaFailure) {
                                        val client = access.hosted
                                        if (client == null) notice = ui(e.notice)
                                        else signInError = client to e.notice
                                    } finally {
                                        signingIn = false
                                    }
                                }
                            },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            if (!signedIn) {
                                Image(
                                    painterResource(account.signInLogo), contentDescription = null,
                                    modifier = Modifier.padding(end = 10.dp).size(18.dp)
                                )
                            }
                            Text(ui(if (signedIn) R.string.google_sign_out else R.string.google_sign_in),
                                color = colors.onSurface)
                        }
                        notice?.let {
                            Text(it, Modifier.padding(bottom = 10.dp), style = type.bodySmall, color = colors.error)
                        }
                    }
                    if (!signingIn) GlossaLimits(access, signedInUsage, signInError)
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
                    SettingSwitch(suggest, enabled = !busy)
                }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .toggleable(autoNotes, enabled = !busy, role = Role.Switch) { autoNotes = it },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(ui(R.string.auto_notes), Modifier.weight(1f).padding(end = 8.dp),
                        style = type.labelLarge, color = colors.onSurface)
                    SettingSwitch(autoNotes, enabled = !busy)
                }
                if (provider == null) {
                    if (manageKey) TafsirInfo() else TafsirSources(lastSources)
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
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(enabled = valid && !busy, onClick = {
                            removing = false
                            runAction(failure = null) {
                                access.test(provider, token.ifEmpty { null }, draftHealth)
                                notice = ui(R.string.verify_success)
                            }
                        }) { Text(ui(R.string.test_key), color = colors.onSurface.copy(alpha = if (valid && !busy) 1f else 0.38f)) }
                        if (configured) {
                            TextButton(enabled = !busy, onClick = {
                                if (!removing) {
                                    removing = true
                                    notice = ui(R.string.remove_prompt)
                                } else runAction { access.forget(provider); dismiss() }
                            }) { Text(if (removing) ui(R.string.confirm_removal) else ui(R.string.remove_key), color = colors.error) }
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
                onClick = { runAction { access.save(selection, token, enable, language, suggest, autoNotes, draftHealth.status); dismiss() } }
            ) { Text(if (busy) ui(R.string.working) else ui(R.string.save)) }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = dismiss) { Text(ui(R.string.cancel), color = colors.onSurfaceVariant) }
        }
    )
}

@Composable
private fun GlossaLimits(
    access: LunaAccess, signedIn: Pair<GlossaClient, GlossaUsage>?, failed: Pair<GlossaClient, UiMessage>?
) {
    val client = access.hosted
    var usage by remember(client) { mutableStateOf(signedIn?.takeIf { it.first === client }?.second) }
    var error by remember(client) { mutableStateOf(failed?.takeIf { it.first === client }?.second) }
    var retry by remember(client) { mutableIntStateOf(0) }
    LaunchedEffect(client, retry) {
        if (client == null || usage != null || (error != null && retry == 0)) return@LaunchedEffect
        error = null
        try {
            usage = client.usage()
            if (failed?.first === client) access.activate(client)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = if (e is LunaFailure) e.notice else UiMessage(R.string.api_unavailable)
        }
    }
    val ui = LocalUi.current
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Surface(
        modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
        shape = RoundedCornerShape(14.dp), color = colors.onSurface.copy(alpha = 0.055f),
        contentColor = colors.onSurface
    ) {
        Column(Modifier.padding(14.dp)) {
            val balance = usage
            Text(ui(if (client == null) R.string.glossa_limits else R.string.glossa_remaining), style = type.labelLarge)
            if (client != null && balance == null) {
                val failure = error
                if (failure == null) Text(ui(R.string.loading), style = type.bodySmall)
                else {
                    Text(ui(failure), color = colors.error, style = type.bodySmall)
                    TextButton(onClick = { retry++ }) { Text(ui(R.string.retry)) }
                }
                return@Column
            }
            GlossaFeature.entries.forEach { feature ->
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(ui(feature.title), Modifier.weight(1f).padding(end = 8.dp), style = type.bodyMedium)
                    val limit = balance?.limits?.getValue(feature) ?: feature.limit
                    val count = ui(R.string.glossa_balance, balance?.remaining?.getValue(feature) ?: limit, limit)
                    Text(count, style = type.labelLarge)
                }
            }
            val hint = when {
                balance?.capped == true -> ui(R.string.glossa_service_limit)
                balance != null -> ui(R.string.glossa_privacy)
                access.hasEndpoint -> ui(R.string.glossa_login)
                access.account != null -> ui(R.string.glossa_account_hint)
                else -> ui(R.string.glossa_invite)
            }
            Text(hint, Modifier.padding(top = 10.dp),
                style = type.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

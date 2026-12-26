package com.muttaqien.glossaquran

import android.animation.ValueAnimator
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun LunaChat(
    access: LunaAccess, surah: Surah, ayah: Ayah, active: Boolean, modifier: Modifier,
    dailyTopic: DailyTopic? = null, initialQuestion: String? = null, onQuestionStarted: () -> Unit = {}
) {
    val ui = LocalUi.current
    // State is scoped to this ayah sheet, never to the activity's saved state or disk.
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val list = rememberLazyListState()
    val colors = MaterialTheme.colorScheme
    val arrowRotation = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 90f else -90f
    val verse = "\u2066${surah.number}:${ayah.number}\u2069"
    var settings by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf(TextFieldValue()) }
    var turns by remember { mutableStateOf(emptyList<LunaTurn>()) }
    // Suggestions belong only to the most recent response in the selected language.
    var followUps by remember(access.language, access.suggestQuestions) { mutableStateOf(emptyList<String>()) }
    var noteWarning by remember { mutableStateOf<Int?>(null) }
    var pending by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<UiMessage?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    val busy = job != null
    val canSend = access.enabled && active && !busy && draft.text.isNotBlank()
    if (settings) LunaSettings(access, lastSources = turns.lastOrNull()?.sources.orEmpty()) { settings = false }
    LaunchedEffect(access.language) { job?.cancel() }
    LaunchedEffect(active) { if (!active) focus.clearFocus() }
    LaunchedEffect(pending, error) {
        if (pending == null && error == null) return@LaunchedEffect
        val index = turns.size
        list.scrollToItem(index)
        if (pending != null && ValueAnimator.areAnimatorsEnabled()) list.followReply(index)
    }

    fun send(question: String = draft.text.trim(), fromHold: Boolean = false) {
        val client = access.client ?: return
        if (!active || job != null || question.isBlank()) return
        if (looksLikeApiKey(question)) {
            draft = TextFieldValue()
            error = UiMessage(R.string.enter_key_settings)
            return
        }
        focus.clearFocus()
        error = null
        val savedDraft = draft.takeIf { fromHold && it.text.isNotEmpty() }
        if (fromHold) showHoldNotice(context)
        draft = savedDraft ?: TextFieldValue()
        followUps = emptyList()
        pending = question
        preview = ""
        noteWarning = null
        val autoNotes = access.autoNotes
        val language = access.language
        job = scope.launch {
            var accepted: LunaReply? = null
            try {
                val replies = client.answer(surah, ayah, language, turns, question, access.suggestQuestions, dailyTopic)
                    .onEach { if (language != access.language) throw CancellationException() }
                replies.revealAnswer(ValueAnimator.areAnimatorsEnabled(), show = { preview = it }) { reply ->
                    accepted = reply
                    val note = reply.toNote(surah, ayah.number, autoNotes && access.autoNotes, ui(R.string.note_fallback))
                    if (autoNotes && access.autoNotes && reply.legacyServer) {
                        noteWarning = R.string.notes_legacy
                    } else if (note != null) {
                        // A local write error must never trigger a second, billable chat request.
                        try {
                            withContext(NonCancellable) { access.notes.add(note) }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            noteWarning = R.string.note_error
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                if (accepted == null) draft = savedDraft ?: TextFieldValue(question, selection = TextRange(question.length))
                throw cancelled
            } catch (failure: Exception) {
                error = lunaNotice(failure)
                draft = savedDraft ?: TextFieldValue(question, selection = TextRange(question.length))
            } finally {
                // Stop cancels an open request or skips the remaining animation of a completed one.
                accepted?.let { reply ->
                    turns = turns + LunaTurn(question, reply.answer, reply.sources)
                    followUps = reply.followUps
                }
                pending = null
                preview = ""
                job = null
            }
        }
    }

    // Consume the gesture even when busy so it cannot queue a second request.
    LaunchedEffect(initialQuestion, active, access.enabled) {
        if (initialQuestion == null || !active) return@LaunchedEffect
        if (dailyTopic == null) {
            onQuestionStarted()
            if (access.enabled && job == null) send(initialQuestion, fromHold = true)
        } else if (access.enabled && job == null) {
            send(initialQuestion)
            onQuestionStarted()
        }
    }

    val minimum = with(LocalDensity.current) { 88.dp + 20.sp.toDp() * 6 }
    AdaptiveListColumn(modifier.fillMaxWidth().padding(horizontal = 20.dp), minimum) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlossaMark()
            BoxWithConstraints(Modifier.weight(1f).padding(start = 10.dp)) {
                val label = access.selection.label
                val title = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                val style = if (labelsFit(listOf(label), title, maxWidth - 18.dp)) title
                    else MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                ApiStatusLabel(label, access.providerStatus, style)
            }
            if (turns.isNotEmpty() || error != null) {
                TextButton(enabled = !busy, onClick = {
                    turns = emptyList()
                    noteWarning = null
                    followUps = emptyList()
                    draft = TextFieldValue()
                    error = null
                }) { Text(ui(R.string.clear_chat), color = colors.onSurfaceVariant.copy(alpha = if (busy) 0.38f else 1f)) }
            }
            IconButton(enabled = !busy, onClick = { settings = true }) {
                Icon(Icons.Filled.Settings, ui(R.string.ai_settings), Modifier.size(21.dp))
            }
        }
        LazyColumn(
            state = list, modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val initial = turns.isEmpty() && pending == null && error == null
            items(turns) { turn -> LunaExchange(turn) }
            pending?.let { question ->
                item { LunaExchange(LunaTurn(question, preview)) }
            }
            if (!busy) noteWarning?.let { status ->
                item { Text(ui(status), style = MaterialTheme.typography.bodySmall,
                    color = if (status == R.string.note_error) colors.error else colors.onSurfaceVariant) }
            }
            error?.let { message ->
                item { Text(ui(message), color = colors.error, style = MaterialTheme.typography.bodySmall) }
            }
            if (access.enabled && access.suggestQuestions && !busy && error == null && draft.text.isBlank()) {
                val prompts = when {
                    !initial -> followUps
                    else -> access.language.studyPrompts(ui.language)
                }
                items(prompts) { prompt ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(colors.onSurface.copy(alpha = 0.055f))
                            .clickable(enabled = active, role = Role.Button) {
                                draft = TextFieldValue(prompt, selection = TextRange(prompt.length))
                            }.heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            prompt, Modifier.weight(1f).padding(end = 8.dp),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward, null,
                            Modifier.size(17.dp).rotate(arrowRotation / 2), tint = colors.onSurfaceVariant
                        )
                    }
                }
            }
            if (initial && !access.enabled) {
                item {
                    Text(
                        ui(when {
                            access.selection == AiSelection.Glossa -> access.glossaStatus
                            access.configured -> R.string.disabled_prompt
                            else -> R.string.setup_prompt
                        }),
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant
                    )
                }
            }
        }
        if (access.enabled) {
            OutlinedTextField(
                value = draft,
                onValueChange = { if (it.text.length <= 3000) { draft = it; error = null } },
                readOnly = busy,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp)
                    .semantics { contentDescription = ui(R.string.ask_luna, verse) },
                placeholder = {
                    Text(ui(R.string.ask_placeholder, verse), style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                textStyle = MaterialTheme.typography.bodyMedium,
                shape = RoundedCornerShape(26.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = colors.onSurface.copy(alpha = 0.18f),
                    focusedBorderColor = colors.primary.copy(alpha = 0.75f)
                ),
                maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                trailingIcon = {
                    IconButton(
                        enabled = busy || canSend,
                        onClick = { if (busy) job?.cancel() else send() },
                        modifier = Modifier.semantics {
                            contentDescription = if (busy) ui(R.string.stop_reply) else ui(R.string.send_question)
                        }
                    ) {
                        val enabled = busy || canSend
                        Box(
                            Modifier.size(32.dp).background(
                                if (enabled) colors.actionFill else colors.onSurface.copy(alpha = 0.08f),
                                CircleShape
                            ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (busy) {
                                Box(Modifier.size(11.dp).background(colors.onPrimary, RoundedCornerShape(2.dp)))
                            } else {
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(19.dp).rotate(arrowRotation),
                                    tint = if (enabled) colors.onPrimary else colors.onSurfaceVariant)
                            }
                        }
                    }
                }
            )
        }
    }
}

// Follow new lines only if the previous line was still in view. A reader who
// scrolls back through the conversation keeps their position.
private suspend fun LazyListState.followReply(index: Int) {
    var previous: Int? = null
    snapshotFlow { layoutInfo.visibleItemsInfo.lastOrNull { it.index == index }?.size }.collect { size ->
        val before = previous
        previous = size
        if (size == null || before == null || size <= before || isScrollInProgress) return@collect
        val layout = layoutInfo
        val item = layout.visibleItemsInfo.lastOrNull { it.index == index } ?: return@collect
        val bottom = layout.viewportEndOffset - layout.afterContentPadding
        val overflow = item.offset + size - bottom
        if (overflow in 1..(size - before)) animateScrollBy(overflow.toFloat(), tween(90))
    }
}

@Composable
private fun LunaExchange(turn: LunaTurn) {
    val ui = LocalUi.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            turn.question,
            Modifier.align(Alignment.End)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            style = MaterialTheme.typography.bodyMedium
        )
        if (turn.answer.isBlank()) {
            Text(ui(R.string.processing), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            LunaAnswer(turn.answer)
        }
    }
}

@Composable
internal fun LunaAnswer(answer: String) {
    val lines = remember(answer) { replyLines(answer) }
    SelectionContainer {
        Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            lines.forEachIndexed { index, line ->
                val gap = when {
                    index == 0 -> 0.dp
                    line.marker != null && lines[index - 1].marker != null -> 4.dp
                    else -> 10.dp
                }
                // Keep the list marker with its paragraph, even in a different app language.
                val direction = if (line.arabic) LayoutDirection.Rtl else LayoutDirection.Ltr
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    Row(Modifier.fillMaxWidth().padding(top = gap)) {
                        if (line.marker != null) {
                            Text(line.marker, Modifier.padding(end = 8.dp),
                                style = MaterialTheme.typography.bodyMedium, lineHeight = 23.sp)
                        }
                        Text(
                            line.text, Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                textDirection = if (line.arabic) TextDirection.Rtl else TextDirection.Ltr
                            ),
                            textAlign = TextAlign.Start,
                            fontWeight = if (line.heading) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = if (line.arabic) 20.sp else 15.sp,
                            lineHeight = if (line.arabic) 34.sp else 23.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun GlossaMark() {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        Modifier.size(32.dp).clearAndSetSemantics { }
            .background(accent.copy(alpha = 0.10f), RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        GlossaGlyph(accent)
    }
}

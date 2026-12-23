package com.muttaqien.quranreader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
internal fun LunaChat(access: LunaAccess, surah: Surah, ayah: Ayah, active: Boolean, modifier: Modifier) {
    // State is scoped to this ayah sheet, never to the activity's saved state or disk.
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val list = rememberLazyListState()
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val verse = "${surah.number}:${ayah.number}"
    var settings by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf(TextFieldValue()) }
    var turns by remember { mutableStateOf(emptyList<LunaTurn>()) }
    var pending by remember { mutableStateOf<LunaTurn?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    val busy = job != null
    val canSend = access.enabled && active && !busy && draft.text.isNotBlank()
    if (settings) LunaSettings(access) { settings = false }
    LaunchedEffect(active) { if (!active) focus.clearFocus() }
    LaunchedEffect(pending?.question) {
        if (pending != null) list.scrollToItem(turns.size)
    }

    fun send() {
        if (!canSend || job != null) return
        val question = draft.text.trim()
        if (question.startsWith("sk-") && !question.contains(' ')) {
            draft = TextFieldValue()
            error = "Enter API keys only in Settings."
            return
        }
        focus.clearFocus()
        error = null
        draft = TextFieldValue()
        pending = LunaTurn(question, "")
        job = scope.launch {
            try {
                access.client.answer(surah, ayah, access.language, turns, question).collect { text ->
                    pending = LunaTurn(question, text)
                }
                turns = turns + checkNotNull(pending)
            } catch (cancelled: CancellationException) {
                draft = TextFieldValue(question, selection = TextRange(question.length))
                throw cancelled
            } catch (failure: Exception) {
                error = lunaNotice(failure)
                draft = TextFieldValue(question, selection = TextRange(question.length))
            } finally {
                pending = null
                job = null
            }
        }
    }

    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            GlossaMark()
            Text("GPT-6 Luna", Modifier.weight(1f).padding(start = 10.dp), style = typography.titleMedium)
            if (turns.isNotEmpty() || error != null) {
                TextButton(enabled = !busy, onClick = {
                    turns = emptyList()
                    draft = TextFieldValue()
                    error = null
                }) { Text("Clear") }
            }
            TextButton(enabled = !busy, onClick = { settings = true }) {
                Text(if (access.configured) "Settings" else "Set up")
            }
        }
        LazyColumn(
            state = list, modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (turns.isEmpty() && pending == null) {
                item {
                    Text(
                        when {
                            !access.configured -> "Add your OpenAI API key in Set up to ask GPT-6 Luna about this ayah."
                            !access.enabled -> "GPT-6 Luna is off. Enable it in Settings."
                            else -> "Ask about this ayah. Closing this panel clears the chat."
                        },
                        style = typography.bodySmall, color = colors.onSurfaceVariant
                    )
                }
                if (access.enabled && draft.text.isBlank()) {
                    items(access.language.prompts) { prompt ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .clickable(role = Role.Button) {
                                    draft = TextFieldValue(prompt, selection = TextRange(prompt.length))
                                }.heightIn(min = 48.dp).padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(prompt, Modifier.weight(1f).padding(end = 12.dp), style = typography.bodyMedium)
                            Text("↗", color = colors.onSurfaceVariant, fontSize = 17.sp)
                        }
                    }
                }
            }
            items(turns) { turn -> LunaExchange(turn) }
            pending?.let { item { LunaExchange(it) } }
        }
        error?.let { Text(it, color = colors.error, style = typography.bodySmall) }
        OutlinedTextField(
            value = draft,
            onValueChange = { if (it.text.length <= 3000) { draft = it; error = null } },
            enabled = access.enabled,
            readOnly = busy,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                .semantics { contentDescription = "Ask GPT-6 Luna about ayah $verse" },
            placeholder = { Text("Ask GPT-6 Luna about $verse…", style = typography.bodyMedium) },
            textStyle = typography.bodyMedium,
            shape = RoundedCornerShape(24.dp),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = colors.onSurface.copy(alpha = 0.22f),
                focusedBorderColor = colors.primary.copy(alpha = 0.75f)
            ),
            maxLines = 3,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            trailingIcon = {
                IconButton(
                    enabled = busy || canSend,
                    onClick = { if (busy) job?.cancel() else send() },
                    modifier = Modifier.semantics { contentDescription = if (busy) "Stop reply" else "Send question" }
                ) {
                    Text(if (busy) "■" else "↑", fontSize = if (busy) 15.sp else 21.sp,
                        modifier = Modifier.background(colors.onSurface.copy(alpha = 0.08f), CircleShape)
                            .padding(horizontal = 9.dp, vertical = 4.dp))
                }
            }
        )
    }
}

@Composable
private fun LunaExchange(turn: LunaTurn) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            turn.question,
            Modifier.align(Alignment.End)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            style = MaterialTheme.typography.bodyMedium
        )
        if (turn.answer.isBlank()) {
            Text("Processing…", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            LunaAnswer(turn.answer)
        }
    }
}

@Composable
private fun LunaAnswer(answer: String) {
    val lines = remember(answer) { replyLines(answer) }
    SelectionContainer {
        Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            lines.forEachIndexed { index, line ->
                val gap = when {
                    index == 0 -> 0.dp
                    line.marker != null && lines[index - 1].marker != null -> 4.dp
                    else -> 10.dp
                }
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
                        textAlign = if (line.arabic) TextAlign.Right else TextAlign.Left,
                        fontWeight = if (line.heading) FontWeight.SemiBold else FontWeight.Normal,
                        fontSize = if (line.arabic) 20.sp else 15.sp,
                        lineHeight = if (line.arabic) 34.sp else 23.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun GlossaMark() {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        Modifier.size(36.dp).background(accent.copy(alpha = 0.10f), RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text("G.", color = accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

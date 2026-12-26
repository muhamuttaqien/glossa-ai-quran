package com.muttaqien.glossaquran

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp

// Only the edited side drives the lookup. Several ayahs can share a page.
internal class PageJump private constructor(
    val page: String, val surah: Surah?, val ayah: String
) : java.io.Serializable {
    val target: VerseReference?
        get() = if (page.isEmpty() || surah == null || ayah.isEmpty()) null
            else VerseReference(surah.number, ayah.toInt())

    companion object {
        fun byPage(
            input: String, surahs: List<Surah>, firstVerseOn: (Int) -> VerseReference?
        ): PageJump {
            val ref = input.toIntOrNull()?.takeIf { it in 1..604 }?.let(firstVerseOn)
            val chapter = ref?.let { surahs.getOrNull(it.surah - 1) }
            return PageJump(input, chapter, ref?.ayah?.toString().orEmpty())
        }

        fun byAyah(
            surah: Surah, input: String, pageFor: (VerseReference) -> Int?
        ): PageJump {
            val page = input.toIntOrNull()?.takeIf { it in 1..surah.ayahCount }
                ?.let { pageFor(VerseReference(surah.number, it)) }
            return PageJump(page?.toString().orEmpty(), surah, input)
        }
    }
}

@Composable
internal fun GoToPageDialog(
    currentPage: Int, lastRead: VerseReference, surahs: List<Surah>, hitMap: MushafHitMap,
    onDismiss: () -> Unit, onGo: (VerseReference) -> Unit
) {
    val ui = LocalUi.current
    var draft by rememberSaveable {
        mutableStateOf(
            if (hitMap.pageFor(lastRead) == currentPage)
                PageJump.byAyah(surahs[lastRead.surah - 1], lastRead.ayah.toString(), hitMap::pageFor)
            else PageJump.byPage(currentPage.toString(), surahs, hitMap::firstVerseOn)
        )
    }
    var choosing by rememberSaveable { mutableStateOf(false) }
    if (choosing) {
        JumpSurahPicker(surahs, draft.surah, onDismiss = { choosing = false }) { selected ->
            if (selected != draft.surah) draft = PageJump.byAyah(selected, "1", hitMap::pageFor)
            choosing = false
        }
        return
    }
    val chapter = draft.surah
    val target = draft.target
    fun confirm() { target?.let(onGo) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(ui(R.string.go_to_page)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                JumpNumberField(ui(R.string.page_number), draft.page, 604, ::confirm) {
                    draft = PageJump.byPage(it, surahs, hitMap::firstVerseOn)
                }
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { choosing = true }
                        .heightIn(min = 56.dp).padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(ui(R.string.surah_name), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(chapter?.displayName(ui.language) ?: ui(R.string.search_surahs),
                            style = MaterialTheme.typography.bodyLarge)
                    }
                    NextChevron()
                }
                JumpNumberField(ui(R.string.ayah_number), draft.ayah, chapter?.ayahCount, ::confirm) {
                    if (chapter != null) draft = PageJump.byAyah(chapter, it, hitMap::pageFor)
                }
            }
        },
        dismissButton = {
            val palette = MaterialTheme.colorScheme
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = Color.White,
                    // White needs a contrasting surface in Light and Sepia.
                    containerColor = if (palette.background == Color.Black) Color.Transparent else palette.onSurfaceVariant
                )
            ) { Text(ui(R.string.cancel)) }
        },
        confirmButton = {
            Button(onClick = ::confirm, enabled = target != null,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.actionFill)) {
                Text(ui(R.string.jump_go))
            }
        }
    )
}

@Composable
private fun JumpNumberField(
    label: String, value: String, maximum: Int?, onGo: () -> Unit, onEdit: (String) -> Unit
) {
    val ui = LocalUi.current
    var selection by remember { mutableStateOf(TextRange(value.length)) }
    val invalid = maximum != null && value.isNotEmpty() && (value.toIntOrNull() ?: 0) !in 1..maximum
    OutlinedTextField(
        value = TextFieldValue(value, selection),
        onValueChange = { field ->
            if (field.text.all(Char::isDigit)) {
                selection = field.selection
                if (field.text != value) onEdit(field.text)
            }
        },
        modifier = Modifier.fillMaxWidth().onFocusChanged {
            if (it.isFocused) selection = TextRange(0, value.length)
        },
        label = { Text(label) },
        suffix = { if (maximum != null) Text(ui(R.string.jump_range, maximum)) },
        singleLine = true, enabled = maximum != null, isError = invalid,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onGo() })
    )
}

@Composable
private fun JumpSurahPicker(
    surahs: List<Surah>, selected: Surah?, onDismiss: () -> Unit, onSelect: (Surah) -> Unit
) {
    val ui = LocalUi.current
    var input by rememberSaveable { mutableStateOf("") }
    val names = remember(surahs) { surahs.map(::SurahSearchName) }
    val results = remember(names, input) { names.filter(SearchQuery(input)::matches) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(ui(R.string.surah_name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = input, onValueChange = { input = it }, singleLine = true,
                    label = { Text(ui(R.string.search_surahs)) }, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { results.singleOrNull()?.let { onSelect(it.surah) } })
                )
                if (results.isEmpty()) Text(ui(R.string.no_surahs))
                key(input) {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                        items(results, key = { it.surah.number }) { entry ->
                            val chapter = entry.surah
                            ChoiceMenuItem(chapter == selected,
                                text = { Text("${chapter.number}. ${chapter.displayName(ui.language)}") },
                                onClick = { onSelect(chapter) })
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(ui(R.string.cancel)) } }
    )
}

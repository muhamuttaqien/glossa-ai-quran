package com.muttaqien.glossaquran

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

private val works = mapOf(30 to "Ibn Kathir", 36 to "Al-Tahrir wa Al-Tanwir", 40 to "Al-Baghawi",
    60 to "Al-Tabari", 1195 to "Al-Razi", 1275 to "Al-Bahr Al-Muhit")
private val anchorKey = Regex("[1-9][0-9]{0,2}:[1-9][0-9]{0,2}")
private val sourceId = Regex("T[1-7]")
private val decisions = setOf("source", "adjacent", "continuation", "retain", "lexical", "parallel", "split")
private val VerseReference.key get() = surah.toString() + ":" + ayah

internal data class TafsirSource(
    val id: String, val workId: Int, val source: String, val anchor: String,
    val rule: String, val offset: Int, val excerpt: String
) {
    val work get() = works.getValue(workId)
}

// The v1 wire format links each paragraph to its verified sources. Keep those
// links for validation, then omit them from the chat, history and saved prose.
private val paragraphSources = Regex("""(?m) \[(T[1-7](?:, T[1-7])*)]$""")
internal fun String.withoutSourceLabels(sources: List<TafsirSource>, validate: Boolean = false): String {
    if (!validate && sources.isEmpty()) return this
    val ids = sources.mapTo(mutableSetOf()) { it.id }
    val cited = mutableSetOf<String>()
    val clean = paragraphSources.replace(this) { match ->
        val keys = match.groupValues[1].split(", ")
        cited.addAll(keys)
        if (ids.containsAll(keys)) "" else match.value
    }
    if (validate) require(ids.isNotEmpty() && ids == cited && clean.isNotBlank() && '[' !in clean && ']' !in clean)
    return clean
}

internal fun sourcesFrom(rows: JSONArray, ref: VerseReference): List<TafsirSource> {
    require(rows.length() <= 7)
    val seen = mutableSetOf<String>()
    return List(rows.length()) { i ->
        val row = rows.getJSONObject(i)
        require(row.getString("ref") == ref.key)
        TafsirSource(row.getString("id"), row.getInt("workId"), row.getString("source"),
            row.getString("anchor"), row.getString("rule"), row.getInt("offset"), row.getString("excerpt")).also {
            require(it.id.matches(sourceId) && seen.add(it.id) && works[it.workId] == row.getString("work"))
            require(it.source.matches(anchorKey) && it.anchor.matches(anchorKey) && it.rule in decisions)
            require(it.offset >= 0 && it.excerpt.length in 1..500 && it.excerpt.isNotBlank() &&
                '\u0000' !in it.excerpt && !looksLikeApiKey(it.excerpt))
        }
    }
}

internal fun StudyNote.sourcesJson() = JSONArray().apply {
    for (item in sources) put(JSONObject().put("ref", ref.key)
        .put("id", item.id).put("workId", item.workId).put("work", item.work)
        .put("source", item.source).put("anchor", item.anchor).put("rule", item.rule)
        .put("offset", item.offset).put("excerpt", item.excerpt))
}

private const val DisclosureMillis = 200

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TafsirDisclosure(
    label: String, revealDescription: Boolean = false, content: @Composable ColumnScope.() -> Unit
) {
    val ui = LocalUi.current
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    var expanded by remember { mutableStateOf(false) }
    val rotation = animateFloatAsState(if (expanded) 180f else 0f, tween(DisclosureMillis), label = "Tafsir arrow")
    val requester = remember { BringIntoViewRequester() }
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(requester)) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { expanded = !expanded }
                .semantics { stateDescription = ui(if (expanded) R.string.expanded else R.string.collapsed) }
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, Modifier.weight(1f).padding(end = 8.dp), style = MaterialTheme.typography.labelLarge, color = tint)
            Text("▾", Modifier.clearAndSetSemantics {}.graphicsLayer { rotationZ = rotation.value }, color = tint)
        }
        AnimatedVisibility(
            expanded,
            enter = expandVertically(tween(DisclosureMillis), expandFrom = Alignment.Top) + fadeIn(tween(DisclosureMillis)),
            exit = shrinkVertically(tween(DisclosureMillis), shrinkTowards = Alignment.Top) + fadeOut(tween(DisclosureMillis))
        ) {
            Column(Modifier.fillMaxWidth(), content = content)
            // Scroll the short description into view only after expansion has settled.
            if (revealDescription && expanded && transition.currentState == EnterExitState.Visible) {
                LaunchedEffect(Unit) { requester.bringIntoView() }
            }
        }
    }
}

@Composable
internal fun TafsirInfo() {
    val ui = LocalUi.current
    TafsirDisclosure(ui(R.string.tafsir_context_title), revealDescription = true) {
        Text(ui(R.string.tafsir_context), Modifier.padding(bottom = 8.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun TafsirSources(sources: List<TafsirSource>, original: Boolean = false) {
    if (sources.isEmpty()) return
    val ui = LocalUi.current
    val colors = MaterialTheme.colorScheme
    val title = ui(if (original) R.string.original_sources else R.string.tafsir_sources, sources.size)
    key(sources) {
        var selected by remember { mutableStateOf<String?>(null) }
        TafsirDisclosure(title) {
            for (source in sources) {
                val visible = selected == source.id
                HorizontalDivider(color = colors.outlineVariant)
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button) {
                    selected = if (visible) null else source.id
                }.heightIn(min = 48.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(source.work, style = MaterialTheme.typography.titleSmall.copy(
                            textDirection = TextDirection.Ltr))
                        val anchors = if (source.source == source.anchor) source.source
                            else source.source + " → " + source.anchor
                        val label = when (source.rule) {
                            "parallel" -> R.string.parallel_passage
                            "lexical" -> R.string.lexical_only
                            else -> R.string.source_group
                        }
                        Text(ui(label, "\u2066$anchors\u2069"), style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant)
                    }
                    Text(if (visible) "−" else "+", color = colors.onSurfaceVariant)
                }
                if (visible) SelectionContainer {
                    Text(source.excerpt.trim(), Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Rtl),
                        fontSize = 18.sp, lineHeight = 32.sp)
                }
            }
        }
    }
}

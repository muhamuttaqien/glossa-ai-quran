package com.muttaqien.quranreader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

// Keep the underlying sheet composed so Back returns to the same word and scroll offset.
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GrammarPage(
    title: String, word: MorphologyWord, night: Boolean, onBack: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Dialog(
        onDismissRequest = onBack,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(Modifier.fillMaxSize(), color = colors.background) {
            // Use the dialog's own insets, including the space for transient navigation bars.
            val safeArea = WindowInsets.safeDrawing.union(WindowInsets.navigationBarsIgnoringVisibility)
            Column(Modifier.fillMaxSize().padding(safeArea.asPaddingValues())) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 20.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.semantics {
                        contentDescription = "Back to Morphology"
                    }) { Text("‹", fontSize = 30.sp) }
                    Text(
                        title, Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium
                    )
                }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    if (word.terms.isEmpty()) {
                        item {
                            ReaderCard(night) {
                                Text(
                                    word.grammar ?: "Transliteration: ${word.gloss}",
                                    Modifier.padding(20.dp), lineHeight = 24.sp
                                )
                            }
                        }
                    }
                    items(word.terms, key = { it.name }) { term -> TermCard(term, night) }
                }
            }
        }
    }
}

@Composable
private fun TermCard(term: GrammarTerm, night: Boolean) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    ReaderCard(night) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 18.dp)) {
            Text(term.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            ArabicLine(term.arabic, Modifier.padding(vertical = 8.dp))
            HorizontalDivider(color = colors.onSurface.copy(alpha = 0.12f))
            Text(term.definition, Modifier.padding(top = 12.dp), lineHeight = 24.sp)
            Text(term.explanation, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant, lineHeight = 22.sp)
            Row(
                Modifier.fillMaxWidth().semantics {
                    stateDescription = if (expanded) "Expanded" else "Collapsed"
                }.clickable(role = Role.Button) { expanded = !expanded }.heightIn(min = 52.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Examples", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                Text(if (expanded) "−" else "+", color = colors.onSurfaceVariant, fontSize = 20.sp)
            }
            AnimatedVisibility(visible = expanded) {
                Column(Modifier.padding(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    term.examples.forEach { example ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(example.substringAfter(" — "), Modifier.weight(1f).padding(end = 8.dp),
                                style = MaterialTheme.typography.bodyMedium)
                            ArabicLine(example.substringBefore(" — "), Modifier.weight(1f))
                        }
                    }
                    HorizontalDivider(color = colors.onSurface.copy(alpha = 0.12f))
                    Text("Example in a sentence", style = MaterialTheme.typography.labelLarge)
                    ArabicLine(term.sentence.substringBefore(" — "))
                    Text(term.sentence.substringAfter(" — "), lineHeight = 24.sp)
                    Text(term.analysis, style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant, lineHeight = 22.sp)
                }
            }
        }
    }
}

@Composable
private fun ArabicLine(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier.fillMaxWidth(), textAlign = TextAlign.Right,
        style = MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.Rtl, lineHeight = 36.sp)
    )
}

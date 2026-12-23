package com.muttaqien.quranreader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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

@Composable
internal fun GrammarPage(
    title: String, word: MorphologyWord, night: Boolean, onBack: () -> Unit
) {
    val ui = LocalUi.current
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 4.dp, end = 20.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.semantics {
                    contentDescription = ui(R.string.back_to_morphology)
                }) { Text("‹", fontSize = 30.sp) }
                Text(
                    title, Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium
                )
            }
            // Only the cards scroll. Measure the trailing space with the expanded content.
            Column(
                Modifier.fillMaxWidth().weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 24.dp)
            ) {
                if (word.terms.isEmpty()) {
                    ReaderCard(night) {
                        Text(
                            word.grammar ?: ui(R.string.transliteration, word.gloss),
                            Modifier.padding(20.dp), lineHeight = 24.sp
                        )
                    }
                }
                word.terms.forEach { term -> TermCard(term, night) }
            }
        }
    }
}

@Composable
private fun TermCard(term: GrammarTerm, night: Boolean) {
    val ui = LocalUi.current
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
                    stateDescription = if (expanded) ui(R.string.expanded) else ui(R.string.collapsed)
                }.clickable(role = Role.Button) { expanded = !expanded }.heightIn(min = 52.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(ui(R.string.examples), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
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
                    Text(ui(R.string.sentence_example), style = MaterialTheme.typography.labelLarge)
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

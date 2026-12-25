package com.muttaqien.glossaquran

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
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
    title: String, word: MorphologyWord?, terms: List<GrammarTerm>?, night: Boolean, onBack: () -> Unit
) {
    val ui = LocalUi.current
    var guideOpen by rememberSaveable { mutableStateOf(false) }
    val guideState = rememberSaveableStateHolder()
    if (guideOpen) {
        ArabicStarterPanel(onDismiss = { guideOpen = false }) {
            // A reader can check a card and reopen the lesson at the same exercise.
            guideState.SaveableStateProvider("starter") { ArabicStarterLessons(word) }
        }
    }
    ThemedPage {
        Column(Modifier.fillMaxSize()) {
            DarkHeader {
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 20.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BackButton(ui(R.string.back_to_morphology), onBack)
                    Text(
                        title, Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold
                    )
                }
            }
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                item("starter") {
                    ArabicStarterBanner { guideOpen = true }
                }
                when {
                    terms == null -> item { CircularProgressIndicator(Modifier.padding(20.dp)) }
                    terms.isEmpty() -> item {
                        val fallback = word?.let {
                            it.labels(ui.language) ?: if (ui.language == AppLanguage.Arabic) it.arabicNote
                            else ui(R.string.transliteration, it.meaning(ui.language))
                        }
                        ReaderCard(night) {
                            Text(fallback ?: ui(R.string.glossary_error), Modifier.padding(20.dp), lineHeight = 24.sp)
                        }
                    }
                    else -> items(terms) { term -> TermCard(term, night) }
                }
            }
        }
    }
}

@Composable
private fun TermCard(term: GrammarTerm, night: Boolean) {
    val ui = LocalUi.current
    val localized = term.localized
    val arabic = ui.language == AppLanguage.Arabic && localized != null
    val indonesian = ui.language == AppLanguage.Indonesian && localized != null
    val definition = when {
        arabic -> localized.definitionAr
        indonesian -> localized.definitionId
        else -> term.definition
    }
    val analysis = when {
        arabic -> localized.analysisAr
        indonesian -> localized.analysisId
        else -> term.analysis
    }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    ReaderCard(night) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 18.dp)) {
            Text(
                if (arabic) term.arabic else term.name,
                Modifier.padding(bottom = if (arabic) 12.dp else 0.dp).semantics { heading() },
                style = MaterialTheme.typography.titleMedium
            )
            if (!arabic) ArabicLine(term.arabic, Modifier.padding(vertical = 8.dp))
            HorizontalDivider(color = colors.onSurface.copy(alpha = 0.12f))
            Text(definition, Modifier.padding(top = 12.dp), lineHeight = 24.sp)
            if (!arabic && !indonesian) Text(term.explanation, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant, lineHeight = 22.sp)
            if (arabic || indonesian) {
                ArabicLine(term.sentence.substringBefore(" — "), Modifier.padding(top = 8.dp))
                if (indonesian) Text(localized.sentenceId, lineHeight = 24.sp)
                Text(analysis, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant, lineHeight = 22.sp)
            }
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
                    term.examples.forEachIndexed { index, example ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (!arabic) Text(if (indonesian) localized.examplesId[index] else example.substringAfter(" — "), Modifier.weight(1f).padding(end = 8.dp),
                                style = MaterialTheme.typography.bodyMedium)
                            ArabicLine(example.substringBefore(" — "), Modifier.weight(1f))
                        }
                    }
                    if (!arabic && !indonesian) {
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
}

@Composable
private fun ArabicLine(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier.fillMaxWidth(), textAlign = TextAlign.Right,
        style = MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.Rtl, lineHeight = 36.sp)
    )
}

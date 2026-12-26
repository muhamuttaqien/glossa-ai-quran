package com.muttaqien.glossaquran

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

internal enum class StudyTab(val label: Int) {
    Translation(R.string.translation), Morphology(R.string.morphology), GlossaAI(R.string.ai_name);

    companion object {
        fun forAyah(hasMorphology: Boolean) =
            if (hasMorphology) entries else listOf(Translation, GlossaAI)

        // The pager may still expose its previous page for a frame when study data finishes loading.
        fun visibleIndex(page: Int, tabs: List<StudyTab>) = page.coerceIn(tabs.indices)
    }
}

@Composable
internal fun AyahStudyPanel(
    words: List<MorphologyWord>?,
    modifier: Modifier,
    panelSize: AyahPanelSize,
    onOpenWord: (Int) -> Unit,
    onAiHold: () -> Unit,
    lunaPage: @Composable (Boolean, Modifier) -> Unit,
    translationActions: @Composable () -> Unit,
    arabic: @Composable (maxHeight: Dp) -> Unit,
    translation: @Composable () -> Unit
) {
    val translationPage = @Composable { pageModifier: Modifier ->
        // Include the pinned actions in the height available to both study tabs.
        Column(pageModifier.fillMaxWidth()) {
            val readingLimit = LocalConfiguration.current.screenHeightDp.dp * 0.42f
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                // Landscape and split-screen can leave less space than the disclosure itself.
                // In that case keep the text reachable in a single scrolling pane.
                if (maxHeight < 140.dp) {
                    val arabicHeight = maxHeight.coerceAtLeast(112.dp)
                    Column(
                        Modifier.fillMaxWidth().height(maxHeight).onSizeChanged { panelSize.extraHeight = 0 }
                            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)
                    ) {
                        arabic(arabicHeight)
                        Column(Modifier.padding(vertical = 12.dp)) { translation() }
                    }
                    return@BoxWithConstraints
                }
                // Reserve the disclosure row and both viewports before opening the Arabic text.
                // The translation's measured height and scroll range never depend on its sibling.
                val available = (maxHeight - 48.dp).coerceAtLeast(0.dp)
                val translationLimit = minOf(readingLimit, available * 0.6f)
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                    arabic(available - translationLimit)
                    // Even a one-line translation needs enough shared height for the
                    // chat toolbar, composer and a readable portion of the answer.
                    val minimum = minOf(translationLimit, with(LocalDensity.current) { maxOf(104.dp, 26.sp.toDp() * 4) })
                    Column(
                        Modifier.fillMaxWidth().layout { measurable, constraints ->
                            // Only use space left after the handle, tabs, Arabic and audio controls.
                            // Measure once, so even a short verse can give the other tabs more room.
                            val full = constraints.maxHeight
                            val cap = minOf(translationLimit.roundToPx(), full)
                            val progress = panelSize.expansion
                            fun grow(from: Int) = from + ((full - from) * progress).roundToInt()
                            val child = measurable.measure(constraints.copy(
                                minHeight = minOf(minimum.roundToPx(), cap), maxHeight = grow(cap)
                            ))
                            val compact = minOf(cap, child.height)
                            panelSize.extraHeight = full - compact
                            layout(child.width, grow(compact)) { child.placeRelative(0, 0) }
                        }.verticalScroll(rememberScrollState()).padding(vertical = 12.dp)
                    ) { translation() }
                }
            }
            translationActions()
        }
    }

    val tabs = StudyTab.forAyah(words == null || words.isNotEmpty())
    var translationHeightPx by remember { mutableIntStateOf(0) }
    val pager = rememberPagerState(pageCount = { tabs.size })
    val scope = rememberCoroutineScope()
    val selected = StudyTab.visibleIndex(pager.currentPage, tabs)
    Column(modifier.fillMaxWidth()) {
        ReaderTabs(tabs.map { it.label }, selected, onAiHold = {
            scope.launch {
                pager.scrollToPage(tabs.indexOf(StudyTab.GlossaAI))
                onAiHold()
            }
        }) { index ->
            scope.launch { pager.animateScrollToPage(index) }
        }
        // Keep Translation measured even on the last tab so the sheet never resizes on swipe.
        HorizontalPager(
            state = pager,
            key = { tabs[it] },
            beyondViewportPageCount = tabs.lastIndex,
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            val tab = tabs[page]
            if (tab != StudyTab.Translation && translationHeightPx == 0) return@HorizontalPager
            val viewport = Modifier.height(with(LocalDensity.current) { translationHeightPx.toDp() })
            when (tab) {
                StudyTab.Translation -> translationPage(Modifier.onSizeChanged { translationHeightPx = it.height })
                StudyTab.Morphology -> if (words == null) {
                    Text(LocalUi.current(R.string.loading), viewport.padding(24.dp))
                } else MorphologyList(words, viewport, onOpenWord)
                StudyTab.GlossaAI -> lunaPage(selected == page, viewport)
            }
        }
    }
}

@Composable
private fun MorphologyList(words: List<MorphologyWord>, modifier: Modifier, onOpenWord: (Int) -> Unit) {
    val ui = LocalUi.current
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
    ) {
        itemsIndexed(words) { index, word ->
            if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = colors.onSurface.copy(alpha = 0.10f))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button, onClickLabel = ui(R.string.open_word, index + 1)) { onOpenWord(index) }
                    .padding(12.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${index + 1}.", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    BoxWithConstraints(Modifier.weight(1f)) {
                        val arabic = word.forQpcFont()
                        val style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = QuranArabicFont, textDirection = TextDirection.Rtl,
                            textAlign = TextAlign.Right, fontSize = 26.sp, lineHeight = 42.sp
                        )
                        val meaning = word.meaning(ui.language)
                        val half = (maxWidth - 12.dp) / 2
                        // Keep long vocalized words together instead of breaking them mid-word.
                        if (labelsFit(listOf(arabic), style, half) &&
                            half >= with(LocalDensity.current) { 16.sp.toDp() * 5 }) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(meaning, Modifier.weight(1f), fontWeight = FontWeight.Medium)
                                Text(arabic, Modifier.weight(1f), style = style)
                            }
                        } else {
                            Column {
                                Text(meaning, Modifier.fillMaxWidth(), fontWeight = FontWeight.Medium)
                                Text(arabic, Modifier.fillMaxWidth(), style = style)
                            }
                        }
                    }
                    NextChevron()
                }
                word.labels(ui.language)?.let {
                    Text(it, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium,
                        lineHeight = 22.sp, color = colors.onSurfaceVariant)
                }
            }
        }
        item {
            Text(ui(R.string.full_glossary),
                Modifier.fillMaxWidth().clickable(role = Role.Button) {
                    context.startActivity(GrammarActivity.glossaryIntent(context))
                }.padding(12.dp), color = colors.primary, fontWeight = FontWeight.Medium)
        }
        item {
            val links = TextLinkStyles(style = SpanStyle(textDecoration = TextDecoration.Underline))
            Text(
                buildAnnotatedString {
                    append("${ui(R.string.arabic)}: ")
                    withLink(LinkAnnotation.Url("https://tanzil.net/", links)) { append("Tanzil") }
                    append("\n${ui(R.string.study_sources)}: ")
                    withLink(LinkAnnotation.Url("https://corpus.quran.com/", links)) { append("Quranic Arabic Corpus") }
                    append(" ${ui(R.string.and_word)} ")
                    withLink(LinkAnnotation.Url("https://doi.org/10.17632/9yvrzxktmr.6", links)) { append("MASAQ") }
                },
                Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant, lineHeight = 20.sp
            )
        }
    }
}

package com.muttaqien.glossaquran

import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch

// Shade the paper under the chevron as well as the text on the left.
internal val starterShadeStops = listOf(
    0f to Color.Black,
    0.32f to Color(0xF8000000),
    0.55f to Color(0xE8000000),
    0.67f to Color(0xCC000000),
    0.83f to Color(0xAD000000),
    1f to Color(0x93000000)
)
private val starterShade = Brush.horizontalGradient(*starterShadeStops.toTypedArray())

@Composable
internal fun ArabicStarterBanner(onClick: () -> Unit) {
    val ui = LocalUi.current
    val rtl = ui.language == AppLanguage.Arabic
    val maxHeight = 86.dp
    val aspectRatio = 4.4f
    Surface(
        onClick = onClick, color = Color.Black, contentColor = Color.White,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Box {
            // A minimum set by the artwork lets enlarged text make the banner taller.
            Spacer(Modifier.heightIn(max = maxHeight).aspectRatio(aspectRatio))
            Box(
                Modifier.matchParentSize().wrapContentSize(AbsoluteAlignment.CenterRight)
                    .widthIn(max = maxHeight * aspectRatio).fillMaxSize()
            ) {
                // Keep قلم clear of the chevron when larger text makes the crop taller.
                Image(
                    painterResource(R.drawable.arabic_starter), contentDescription = null,
                    modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop,
                    alignment = BiasAbsoluteAlignment(0.76f, 0.65f)
                )
                Spacer(Modifier.matchParentSize().background(starterShade))
            }
            Column(
                Modifier.align(AbsoluteAlignment.CenterLeft).fillMaxWidth(0.68f)
                    .absolutePadding(left = if (rtl) 44.dp else 16.dp, right = 6.dp, top = 7.dp, bottom = 7.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    ui(R.string.starter_title), fontSize = 16.sp, lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleMedium.copy(lineBreak = LineBreak.Heading)
                )
                Text(
                    ui(R.string.starter_subtitle), fontSize = 13.sp, lineHeight = 18.sp,
                    fontStyle = if (rtl) FontStyle.Normal else FontStyle.Italic,
                    style = MaterialTheme.typography.bodySmall.copy(lineBreak = LineBreak.Heading, letterSpacing = 0.sp)
                )
            }
            Box(Modifier.align(Alignment.CenterEnd).padding(horizontal = 14.dp)) {
                NextChevron(Color.White)
            }
        }
    }
}

// Reopening or rotating mid-swipe should restore a whole lesson, never a partial offset.
internal val starterPagerSaver = Saver<PagerState, Int>(
    save = { it.settledPage },
    restore = { PagerState(currentPage = it.coerceIn(starterLessons.indices)) { starterLessons.size } }
)

@Composable
internal fun ArabicStarterPanel(onDismiss: () -> Unit) {
    val pager = rememberSaveable(saver = starterPagerSaver) { PagerState { starterLessons.size } }
    val ui = LocalUi.current
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier.safeDrawingPadding().padding(12.dp)
                .widthIn(max = 560.dp).fillMaxWidth().heightIn(min = 320.dp).fillMaxHeight(0.72f),
            shape = RoundedCornerShape(22.dp), color = colors.surface, contentColor = colors.onSurface
        ) {
            // Leave room to read between the header and controls in short windows with large text.
            val minimum = with(LocalDensity.current) { 88.dp + 24.sp.toDp() * 5 }
            AdaptiveListColumn(Modifier.fillMaxSize(), minimum) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        ui(R.string.starter_title), Modifier.weight(1f).semantics { heading() },
                        style = type.titleMedium, fontSize = 18.sp, fontWeight = FontWeight.SemiBold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, ui(R.string.daily_close), Modifier.size(20.dp))
                    }
                }
                HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = colors.outlineVariant)
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalAlignment = Alignment.Top,
                    reverseLayout = LocalLayoutDirection.current == LayoutDirection.Rtl
                ) { index ->
                    StarterLessonPage(starterLessons[index])
                }
                HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = colors.outlineVariant)
                StarterNavigation(pager, onDone = onDismiss)
            }
        }
    }
}

@Composable
private fun StarterNavigation(pager: PagerState, onDone: () -> Unit) {
    val ui = LocalUi.current
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val current = pager.settledPage
    val count = pager.pageCount
    val last = current == count - 1
    val progress = ui(R.string.starter_progress, current + 1, count)
    fun goTo(index: Int) {
        if (index !in 0 until count || pager.isScrollInProgress) return
        scope.launch { pager.animateScrollToPage(index, animationSpec = tween(200)) }
    }

    // Keep progress on the left and navigation on the right in every language.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${current + 1}/$count", Modifier.clearAndSetSemantics { contentDescription = progress },
                style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant
            )
            Spacer(Modifier.weight(1f))
            IconButton(enabled = current > 0, onClick = { goTo(current - 1) }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, ui(R.string.previous_page), Modifier.size(21.dp))
            }
            Spacer(Modifier.width(4.dp))
            Button(
                onClick = {
                    if (!last) goTo(current + 1)
                    else if (!pager.isScrollInProgress && pager.settledPage == current) onDone()
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.actionFill),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text(ui(if (last) R.string.tour_done else R.string.tour_next))
            }
        }
    }
}

@Composable
private fun StarterLessonPage(lesson: StarterLesson) {
    val ui = LocalUi.current
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(ui(lesson.title), Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(ui(lesson.intro), lineHeight = 25.sp)
        Surface(
            shape = RoundedCornerShape(14.dp), color = colors.surfaceVariant,
            contentColor = colors.onSurface
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                lesson.examples.forEachIndexed { i, example ->
                    if (i > 0) HorizontalDivider(color = colors.onSurface.copy(alpha = 0.12f))
                    StarterExampleRow(example)
                }
            }
        }
        Text(ui(lesson.tip), lineHeight = 25.sp)
    }
}

@Composable
private fun StarterExampleRow(example: StarterExample) {
    val ui = LocalUi.current
    val type = MaterialTheme.typography
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(ui(example.label), style = type.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(example.arabic, Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            style = type.titleLarge.copy(textDirection = TextDirection.Rtl, lineHeight = 36.sp))
        if (ui.language != AppLanguage.Arabic) {
            Text(example.reading, Modifier.fillMaxWidth().padding(bottom = 4.dp),
                textAlign = TextAlign.Center, style = type.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(ui(example.explanation), style = type.bodyMedium, lineHeight = 22.sp)
    }
}

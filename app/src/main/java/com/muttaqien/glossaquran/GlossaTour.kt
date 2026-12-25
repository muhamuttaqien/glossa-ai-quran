package com.muttaqien.glossaquran

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch

private enum class TourPage(@StringRes val title: Int, @StringRes val body: Int, @DrawableRes val image: Int) {
    Intro(R.string.ai_name, R.string.tour_intro, R.drawable.daily_theology),
    Daily(R.string.daily_ayah, R.string.tour_daily, R.drawable.daily_all),
    Search(R.string.glossa_search, R.string.tour_search, R.drawable.daily_science),
    Chat(R.string.glossa_chat, R.string.tour_chat, R.drawable.daily_philosophy),
    Notes(R.string.notes, R.string.tour_notes, R.drawable.daily_education)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GlossaTour(onFinish: () -> Unit) {
    val ui = LocalUi.current
    val pages = TourPage.entries
    val pager = rememberSettledPager(pages.size)
    val scope = rememberCoroutineScope()
    val current = pager.settledPage
    val last = current == pages.lastIndex
    val name = ui(R.string.tour_name)
    fun moveTo(index: Int) {
        if (index in pages.indices && !pager.isScrollInProgress) scope.launch { pager.animateScrollToPage(index) }
    }
    Dialog(
        onDismissRequest = { if (current == 0) onFinish() else moveTo(current - 1) },
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false)
    ) {
        val colors = MaterialTheme.colorScheme
        Surface(
            modifier = Modifier.safeDrawingPadding().padding(18.dp).widthIn(max = 420.dp).fillMaxWidth()
                .semantics { paneTitle = name },
            shape = RoundedCornerShape(24.dp),
            color = colors.surfaceContainer, contentColor = colors.onSurface
        ) {
            Column {
                // Measure all pages together. Keep the controls stationary on short screens.
                HorizontalPager(
                    state = pager, beyondViewportPageCount = pages.lastIndex,
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false)
                ) { index ->
                    TourSlide(pages[index])
                }
                Row(
                    Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                        .progressSemantics((current + 1).toFloat(), 1f..pages.size.toFloat(), pages.size - 2),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    pages.indices.forEach { index ->
                        Spacer(Modifier.weight(1f).height(3.dp).background(
                            if (index <= current) colors.primary else colors.outlineVariant,
                            RoundedCornerShape(2.dp)
                        ))
                    }
                }
                FlowRow(
                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    if (!last) {
                        TextButton(onClick = onFinish) {
                            Text(ui(R.string.tour_skip), color = colors.onSurfaceVariant)
                        }
                        Spacer(Modifier.weight(1f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (current > 0) BackButton(ui(R.string.back)) { moveTo(current - 1) }
                        Button(
                            onClick = {
                                if (!last) moveTo(current + 1)
                                else if (!pager.isScrollInProgress && pager.settledPage == current) onFinish()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.actionFill),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                        ) {
                            Text(ui(if (last) R.string.tour_done else R.string.tour_next))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TourSlide(page: TourPage) {
    val ui = LocalUi.current
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().heightIn(min = 132.dp), contentAlignment = Alignment.BottomStart) {
            Image(painterResource(page.image), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                listOf(colors.surfaceContainer.copy(alpha = 0f), colors.surfaceContainer.copy(alpha = .82f), colors.surfaceContainer)
            )))
            Text(ui(page.title), Modifier.padding(start = 24.dp, end = 24.dp, top = 52.dp, bottom = 8.dp)
                .semantics { heading() }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        }
        Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
            val text = if (page == TourPage.Search) ui(page.body, ui(R.string.ai_search_example)) else ui(page.body)
            Text(text, style = MaterialTheme.typography.bodyLarge, lineHeight = 24.sp)
            if (page == TourPage.Chat) {
                Text(ui(R.string.setup_prompt), Modifier.padding(top = 10.dp),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

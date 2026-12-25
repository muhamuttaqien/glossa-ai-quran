package com.muttaqien.glossaquran

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
internal fun ArabicStarterBanner(onClick: () -> Unit) {
    val wood = Color(0xFF24180F)
    Surface(
        onClick = onClick, color = wood, contentColor = Color.White,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        // The lettering is on the right of the photograph in every locale. Keep the
        // whole image visible and let only the label and chevron follow reading direction.
        Box {
            Box(Modifier.align(AbsoluteAlignment.CenterRight).heightIn(max = 124.dp).aspectRatio(3f)) {
                Image(painterResource(R.drawable.arabic_starter), contentDescription = null,
                    modifier = Modifier.matchParentSize(), contentScale = ContentScale.Fit)
                Spacer(Modifier.matchParentSize().background(Brush.horizontalGradient(
                    0f to wood, 0.37f to wood.copy(alpha = 0.45f),
                    0.49f to wood.copy(alpha = 0.76f), 0.56f to Color.Transparent
                )))
            }
            Row(
                Modifier.align(AbsoluteAlignment.CenterLeft).fillMaxWidth(0.5f)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(LocalUi.current(R.string.starter_title), Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.titleMedium.copy(lineBreak = LineBreak.Heading),
                    fontWeight = FontWeight.SemiBold)
                NextChevron(Color.White)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ArabicStarterPanel(scroll: LazyListState, onDismiss: () -> Unit) {
    val ui = LocalUi.current
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        sheetMaxWidth = minOf(560.dp, LocalConfiguration.current.screenWidthDp.dp * 0.92f),
        modifier = Modifier.fillMaxHeight(0.86f),
        containerColor = colors.surfaceContainerLow,
        contentColor = colors.onSurface,
        contentWindowInsets = { WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom) }
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(ui(R.string.starter_title), Modifier.weight(1f).semantics { heading() },
                style = type.titleLarge, fontWeight = FontWeight.SemiBold)
            IconButton(onClick = {
                scope.launch {
                    state.hide()
                    if (!state.isVisible) onDismiss()
                }
            }) {
                Icon(Icons.Filled.Close, ui(R.string.daily_close), Modifier.size(20.dp))
            }
        }
        LazyColumn(
            Modifier.fillMaxSize(), state = scroll,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            items(starterLessons, key = { it.title }) { lesson ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(ui(lesson.title), Modifier.semantics { heading() },
                        style = type.titleMedium, fontWeight = FontWeight.SemiBold)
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
        }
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

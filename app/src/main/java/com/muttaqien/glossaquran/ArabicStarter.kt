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
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

// The text stays on the left in all locales. Lighten the paper beyond its edge.
private val starterShade = Brush.horizontalGradient(
    0f to Color.Black,
    0.32f to Color(0xE6000000),
    0.55f to Color(0xBD000000),
    0.67f to Color(0x94000000),
    0.83f to Color(0x59000000),
    1f to Color(0x40000000)
)

@Composable
internal fun ArabicStarterBanner(onClick: () -> Unit) {
    val ui = LocalUi.current
    val rtl = ui.language == AppLanguage.Arabic
    val maxHeight = 90.dp
    val aspectRatio = 4.2f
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
                // Keep the pen tip and the bottom stroke of قلم inside the shallow crop.
                Image(
                    painterResource(R.drawable.arabic_starter), contentDescription = null,
                    modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop,
                    alignment = BiasAbsoluteAlignment(0.6f, 0.65f)
                )
                Spacer(Modifier.matchParentSize().background(starterShade))
            }
            Column(
                Modifier.align(AbsoluteAlignment.CenterLeft).fillMaxWidth(0.68f)
                    .absolutePadding(left = if (rtl) 44.dp else 16.dp, right = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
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

@Composable
internal fun ArabicStarterPanel(scroll: LazyListState, onDismiss: () -> Unit) {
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
                .widthIn(max = 560.dp).fillMaxWidth().fillMaxHeight(0.72f),
            shape = RoundedCornerShape(22.dp), color = colors.surface, contentColor = colors.onSurface
        ) {
            Column {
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
                StarterLessons(scroll, Modifier.fillMaxWidth().weight(1f))
            }
        }
    }
}

@Composable
private fun StarterLessons(scroll: LazyListState, modifier: Modifier) {
    val ui = LocalUi.current
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    LazyColumn(
        modifier, state = scroll,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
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

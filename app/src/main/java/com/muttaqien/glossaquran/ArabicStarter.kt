package com.muttaqien.glossaquran

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
internal fun ArabicStarterBanner(onClick: () -> Unit) {
    val ui = LocalUi.current
    Box(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
        ReadingBanner(
            title = ui(R.string.starter_duration, starterLessons.sumOf { it.minutes }),
            subtitle = ui(R.string.starter_title),
            containerColor = Color.Black,
            image = painterResource(R.drawable.arabic_starter),
            imageAlignment = Alignment.BottomCenter,
            onClick = onClick
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ArabicStarterPanel(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val ui = LocalUi.current
    val colors = MaterialTheme.colorScheme
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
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
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            IconButton(onClick = {
                scope.launch {
                    state.hide()
                    if (!state.isVisible) onDismiss()
                }
            }) {
                Icon(Icons.Filled.Close, ui(R.string.daily_close), Modifier.size(20.dp))
            }
        }
        content()
    }
}

@Composable
internal fun ArabicStarterLessons(word: MorphologyWord?) {
    val ui = LocalUi.current
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        itemsIndexed(starterLessons, key = { _, lesson -> lesson.title }) { index, lesson ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(ui(R.string.starter_section, index + 1, starterLessons.size, lesson.minutes),
                    style = type.labelMedium, color = colors.onSurfaceVariant)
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
                StarterCheck(lesson)
            }
        }
        item("apply") {
            HorizontalDivider(color = colors.outlineVariant)
            Text(ui(R.string.starter_apply), Modifier.padding(top = 20.dp).semantics { heading() },
                style = type.titleMedium, fontWeight = FontWeight.SemiBold)
            if (word != null) {
                Text(word.forQpcFont(), Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    style = type.titleLarge.copy(fontFamily = QuranArabicFont, fontSize = 26.sp,
                        lineHeight = 42.sp, textDirection = TextDirection.Rtl, textAlign = TextAlign.Right))
            }
            val instruction = when {
                word == null -> R.string.starter_glossary
                word.terms.isEmpty() -> R.string.starter_other_word
                else -> R.string.starter_cards
            }
            Text(ui(instruction), Modifier.padding(top = 6.dp), lineHeight = 25.sp)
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

@Composable
private fun StarterCheck(lesson: StarterLesson) {
    val ui = LocalUi.current
    val colors = MaterialTheme.colorScheme
    var expanded by rememberSaveable { mutableStateOf(false) }
    val angle by animateFloatAsState(if (expanded) 180f else 0f, label = "Practice answer")
    Text(ui(lesson.question), fontWeight = FontWeight.Medium, lineHeight = 24.sp)
    Row(
        Modifier.fillMaxWidth().semantics {
            stateDescription = ui(if (expanded) R.string.expanded else R.string.collapsed)
        }.clickable(role = Role.Button) { expanded = !expanded }.heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(ui(if (expanded) R.string.starter_hide else R.string.starter_show),
            Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = colors.primary)
        DisclosureArrow(Modifier.graphicsLayer { rotationZ = angle }, colors.primary)
    }
    AnimatedVisibility(expanded) {
        Text(ui(lesson.answer), style = MaterialTheme.typography.bodyLarge, lineHeight = 25.sp)
    }
}

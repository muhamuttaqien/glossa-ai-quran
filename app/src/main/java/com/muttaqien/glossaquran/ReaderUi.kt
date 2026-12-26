package com.muttaqien.glossaquran

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.TabPosition
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The red used for small text on dark surfaces needs a deeper shade behind white button text.
internal val ColorScheme.actionFill: Color
    get() = if (background == Color.Black) Color(0xFFCE323C) else primary

// The tour and guide reopen on a full page even if rotation interrupted a swipe.
internal fun settledPageSaver(count: Int) = Saver<PagerState, Int>(
    save = { it.settledPage },
    restore = { PagerState(currentPage = it.coerceIn(0, count - 1)) { count } }
)

@Composable
internal fun rememberSettledPager(count: Int) =
    rememberSaveable(count, saver = settledPageSaver(count)) { PagerState { count } }

// A keyboard or split screen can leave no room between pinned controls.
// Only then scroll the whole column, keeping a bounded height for its lazy list.
@Composable
internal fun AdaptiveListColumn(
    modifier: Modifier, minimum: Dp, content: @Composable ColumnScope.() -> Unit
) {
    BoxWithConstraints(modifier) {
        val viewport = if (maxHeight < minimum) {
            Modifier.verticalScroll(rememberScrollState()).height(minimum)
        } else Modifier
        Column(viewport.fillMaxSize(), content = content)
    }
}

@Composable
internal fun BackButton(description: String, onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, description)
    }
}

@Composable
internal fun MenuButton(description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(Icons.Filled.MoreVert, description, Modifier.size(23.dp))
    }
}

@Composable
internal fun NextChevron(tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(22.dp), tint)
}

@Composable
internal fun DisclosureArrow(modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Icon(Icons.Filled.ArrowDropDown, null, modifier.size(20.dp), tint)
}

@Composable
internal fun ChoiceMenuItem(
    active: Boolean, text: @Composable () -> Unit,
    contentPadding: PaddingValues = MenuDefaults.DropdownMenuItemContentPadding,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = text,
        contentPadding = contentPadding,
        modifier = Modifier.semantics { selected = active },
        trailingIcon = {
            if (active) Icon(Icons.Filled.Check, null, Modifier.size(18.dp), MaterialTheme.colorScheme.primary)
        },
        onClick = onClick
    )
}

// The logotype is an icon. Keep it within its fixed box as system text scales.
@Composable
internal fun GlossaGlyph(color: Color) {
    val density = LocalDensity.current
    Text("G.", color = color, fontWeight = FontWeight.Bold,
        fontSize = with(density) { 18.dp.toSp() }, lineHeight = with(density) { 22.dp.toSp() },
        maxLines = 1, softWrap = false)
}

// Use measured labels, including the current script and system font scaling.
@Composable
internal fun labelsFit(labels: List<String>, style: TextStyle, slot: Dp): Boolean {
    val pixels = with(LocalDensity.current) { slot.roundToPx() }
    val measurer = rememberTextMeasurer()
    return labels.all { measurer.measure(it, style, softWrap = false).size.width <= pixels }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ReaderTabs(
    labels: List<Int>, selected: Int, home: Boolean = false,
    onAiHold: (() -> Unit)? = null, onSelect: (Int) -> Unit
) {
    val ui = LocalUi.current
    val colors = MaterialTheme.colorScheme
    val titles = labels.map { ui(it) }
    val labelStyle = MaterialTheme.typography.labelLarge
    val style = if (home) labelStyle.copy(fontSize = 12.sp) else labelStyle
    BoxWithConstraints(Modifier.padding(horizontal = if (home) 0.dp else 12.dp)) {
        val slot = maxWidth / labels.size
        val scroll = !labelsFit(titles, style, slot - 8.dp)
        val tabs: @Composable () -> Unit = {
            titles.forEachIndexed { index, title ->
                val bounds = Modifier.heightIn(min = 48.dp).widthIn(min = slot)
                val label: @Composable () -> Unit = {
                    Text(title, Modifier.padding(horizontal = if (scroll) 12.dp else 4.dp, vertical = 6.dp),
                        style = style, textAlign = TextAlign.Center, maxLines = 1)
                }
                if (onAiHold != null && labels[index] == R.string.ai_name) {
                    OneSecondHold {
                        Box(
                            bounds.combinedClickable(
                                role = Role.Tab, onClick = { onSelect(index) }, onLongClick = onAiHold
                            ).semantics { this.selected = selected == index },
                            contentAlignment = Alignment.Center
                        ) {
                            androidx.compose.runtime.CompositionLocalProvider(
                                androidx.compose.material3.LocalContentColor provides
                                    if (selected == index) colors.onSurface else colors.onSurfaceVariant
                            ) { label() }
                        }
                    }
                } else {
                    Tab(
                        selected = selected == index,
                        onClick = { onSelect(index) },
                        selectedContentColor = colors.onSurface,
                        unselectedContentColor = colors.onSurfaceVariant,
                        modifier = bounds
                    ) { label() }
                }
            }
        }
        val indicator: @Composable (List<TabPosition>) -> Unit = { positions ->
            val position = positions[selected]
            // Keep the index highlight instant when switching between lists.
            val line = if (home) Modifier.wrapContentSize(Alignment.BottomStart)
                .offset(x = position.left).width(position.width)
            else Modifier.tabIndicatorOffset(position)
            TabRowDefaults.SecondaryIndicator(line, color = colors.primary)
        }
        if (scroll) {
            ScrollableTabRow(selected, containerColor = Color.Transparent, edgePadding = 0.dp,
                indicator = indicator, tabs = tabs)
        } else {
            TabRow(selected, containerColor = Color.Transparent, indicator = indicator, tabs = tabs)
        }
    }
}

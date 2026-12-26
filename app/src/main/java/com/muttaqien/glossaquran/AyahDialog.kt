package com.muttaqien.glossaquran

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

// Zero is the natural height. Above it the content grows, below it the whole sheet slides away.
internal enum class AyahAnchor(val offset: Float) { Expanded(-1f), Compact(0f), Closed(1f) }

internal class AyahPanelSize {
    var offset by mutableFloatStateOf(AyahAnchor.Closed.offset)
    val expansion get() = (-offset).coerceAtLeast(0f)
    var extraHeight by mutableIntStateOf(0)
}

// Snapshot the distances when a drag starts. The handle itself moves while the pager resizes.
internal class AyahHandleDrag(
    val start: AyahAnchor, height: Int, private val extra: Int, thresholdPx: Float
) {
    private val initial = if (start == AyahAnchor.Expanded) -extra.toFloat() else 0f
    private val compact = (height + initial).coerceAtLeast(1f)
    private val closeAt = minOf(thresholdPx, compact * 0.25f)
    private val resizeBy = minOf(thresholdPx, extra * 0.5f)
    private var distance = initial

    fun move(dy: Float): Float {
        distance = (distance + dy).coerceIn(-extra.toFloat(), compact)
        return if (distance < 0f) distance / extra else distance / compact
    }

    fun target(): AyahAnchor = when {
        distance >= closeAt -> AyahAnchor.Closed
        extra == 0 -> start
        start == AyahAnchor.Expanded && distance - initial >= resizeBy -> AyahAnchor.Compact
        start == AyahAnchor.Compact && distance <= -resizeBy -> AyahAnchor.Expanded
        else -> start
    }
}

// Only the handle owns resizing and dismissal. The surface intercepts touches outside the panel.
@Composable
internal fun AyahDialog(onClosed: () -> Unit, content: @Composable ColumnScope.(AyahPanelSize) -> Unit) {
    BackHandler { /* Keep the panel open until the handle is dragged. */ }
    // Measure inside the activity window. A full-width Compose dialog can measure itself
    // against the display height instead of the space above the system navigation bar.
    Surface(
        modifier = Modifier.fillMaxSize().semantics { dialog() },
        color = Color.Black.copy(alpha = 0.45f)
    ) {
        val scope = rememberCoroutineScope()
        var height by remember { mutableIntStateOf(0) }
        val panel = remember { AyahPanelSize() }
        val notices = LocalNotices.current
        DisposableEffect(notices) {
            onDispose { notices.sheetHeight = 0 }
        }
        val closePanel by rememberUpdatedState(onClosed)
        var anchor by remember { mutableStateOf(AyahAnchor.Compact) }
        var settling by remember { mutableStateOf(true) }
        fun settle(target: AyahAnchor) {
            settling = true
            scope.launch {
                Animatable(panel.offset).animateTo(target.offset, tween(200)) { panel.offset = value }
                if (target == AyahAnchor.Closed) closePanel() else {
                    anchor = target
                    settling = false
                }
            }
        }
        LaunchedEffect(Unit) { settle(AyahAnchor.Compact) }
        Box(
            Modifier.fillMaxSize().safeDrawingPadding().clipToBounds(),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth()
                    .onSizeChanged {
                        height = it.height
                        notices.sheetHeight = it.height
                    }
                    .graphicsLayer { translationY = size.height * panel.offset.coerceAtLeast(0f) },
                shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    val ui = LocalUi.current
                    val expanded = anchor == AyahAnchor.Expanded
                    val hint = ui(if (expanded) R.string.ayah_handle_expanded else R.string.ayah_handle)
                    Box(
                        Modifier.fillMaxWidth().height(48.dp)
                            .semantics {
                                contentDescription = hint
                                stateDescription = ui(if (expanded) R.string.expanded else R.string.collapsed)
                                if (!settling) {
                                    if (expanded) collapse { settle(AyahAnchor.Compact); true }
                                    else if (panel.extraHeight > 0) expand { settle(AyahAnchor.Expanded); true }
                                    dismiss { settle(AyahAnchor.Closed); true }
                                }
                            }
                            // Height changes on every move. Using it as a key cancels the gesture.
                            .pointerInput(settling) {
                                if (settling) return@pointerInput
                                lateinit var drag: AyahHandleDrag
                                detectVerticalDragGestures(
                                    onDragStart = {
                                        drag = AyahHandleDrag(anchor, height, panel.extraHeight, 72.dp.toPx())
                                    },
                                    onDragCancel = { settle(drag.start) },
                                    onDragEnd = { settle(drag.target()) }
                                ) { change, dy ->
                                    change.consume()
                                    panel.offset = drag.move(dy)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Spacer(Modifier.size(32.dp, 4.dp).background(
                            MaterialTheme.colorScheme.onSurfaceVariant, RoundedCornerShape(2.dp)
                        ))
                    }
                    content(panel)
                }
            }
        }
    }
}

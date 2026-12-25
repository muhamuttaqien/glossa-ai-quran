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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

// Only the handle owns dismissal. The full-screen surface intercepts touches outside the panel.
@Composable
internal fun AyahDialog(onClosed: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BackHandler { /* Keep the panel open until the handle is dragged. */ }
    // Measure inside the activity window. A full-width Compose dialog can measure itself
    // against the display height instead of the space above the system navigation bar.
    Surface(
        modifier = Modifier.fillMaxSize().semantics { dialog() },
        color = Color.Black.copy(alpha = 0.45f)
    ) {
        val scope = rememberCoroutineScope()
        var height by remember { mutableIntStateOf(0) }
        var fraction by remember { mutableFloatStateOf(1f) }
        var settling by remember { mutableStateOf(true) }
        fun settle(close: Boolean) {
            settling = true
            scope.launch {
                Animatable(fraction).animateTo(if (close) 1f else 0f, tween(if (close) 200 else 250)) {
                    fraction = value
                }
                if (close) onClosed() else settling = false
            }
        }
        LaunchedEffect(Unit) { settle(false) }
        Box(
            Modifier.fillMaxSize().safeDrawingPadding().clipToBounds(),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().onSizeChanged { height = it.height }
                    .graphicsLayer { translationY = size.height * fraction },
                shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    val hint = LocalUi.current(R.string.ayah_handle)
                    Box(
                        Modifier.fillMaxWidth().height(48.dp)
                            .semantics {
                                contentDescription = hint
                                dismiss { if (!settling) settle(true); true }
                            }
                            .pointerInput(height, settling) {
                                if (settling || height <= 0) return@pointerInput
                                detectVerticalDragGestures(
                                    onDragCancel = { settle(false) },
                                    onDragEnd = { settle(fraction * height >= minOf(72.dp.toPx(), height * 0.25f)) }
                                ) { change, dy ->
                                    change.consume()
                                    fraction = (fraction + dy / height).coerceIn(0f, 1f)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Spacer(Modifier.size(32.dp, 4.dp).background(
                            MaterialTheme.colorScheme.onSurfaceVariant, RoundedCornerShape(2.dp)
                        ))
                    }
                    content()
                }
            }
        }
    }
}

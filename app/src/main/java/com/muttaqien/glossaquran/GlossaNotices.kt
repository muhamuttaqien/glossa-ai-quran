package com.muttaqien.glossaquran

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

internal class GlossaNotice(val message: String, val durationMillis: Long)

internal class NoticeState {
    var current by mutableStateOf<GlossaNotice?>(null)
        private set
    var playerHeight by mutableIntStateOf(0)
    var sheetHeight by mutableIntStateOf(0)

    fun show(message: String, long: Boolean = false): GlossaNotice =
        GlossaNotice(message, if (long) 3500L else 2000L).also { current = it }

    // A departing screen or an older timeout must not clear a newer message.
    fun dismiss(notice: GlossaNotice?) {
        if (current === notice) current = null
    }
}

internal val LocalNotices = staticCompositionLocalOf<NoticeState> { error("Missing notice host") }

// All dimensions are pixels inside the safe drawing area. Keep the last measured
// player height when it slides away so a notice stays put while the reader is tapped.
internal fun noticeTop(
    height: Int, textHeight: Int, playerHeight: Int, sheetHeight: Int, fallback: Int, gap: Int
): Int? {
    val reserved = maxOf(playerHeight, sheetHeight)
    val free = height - textHeight
    if (free < reserved) return null // An expanded sheet can fill the entire screen.
    val bottom = if (reserved > 0) reserved else minOf(fallback, height / 4)
    return (free - bottom - gap).coerceAtLeast(0)
}

@Composable
internal fun GlossaNoticeHost(content: @Composable () -> Unit) {
    val notices = remember { NoticeState() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { notices.dismiss(notices.current) }
    CompositionLocalProvider(LocalNotices provides notices) {
        BackupCompletionNotice(notices)
        Box(Modifier.fillMaxSize()) {
            content()
            notices.current?.let { notice ->
                key(notice) { NoticeOverlay(notices, notice) }
            }
        }
    }
}

@Composable
private fun BackupCompletionNotice(notices: NoticeState) {
    if (!LocalWindowInfo.current.isWindowFocused) return
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val ui by rememberUpdatedState(LocalUi.current)
    LaunchedEffect(context, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var notice: GlossaNotice? = null
            try {
                AutomaticBackup.get(context).completed.collect {
                    notice = notices.show(ui(R.string.backup_complete))
                }
            } finally {
                notices.dismiss(notice)
            }
        }
    }
}

@Composable
private fun NoticeOverlay(notices: NoticeState, notice: GlossaNotice) {
    val accessibility = LocalAccessibilityManager.current
    val opacity = remember { Animatable(0f) }
    // A full-height ayah panel can leave no room. Start the timeout on first placement.
    var placed by remember { mutableStateOf(false) }
    if (placed) LaunchedEffect(notice) {
        val timeout = accessibility?.calculateRecommendedTimeoutMillis(
            notice.durationMillis, containsText = true
        ) ?: notice.durationMillis
        opacity.animateTo(1f, tween(100))
        delay(timeout - 250L)
        opacity.animateTo(0f, tween(150))
        notices.dismiss(notice)
    }
    // Plain text with a drawn background keeps taps and swipes available underneath.
    val shape = RoundedCornerShape(22.dp)
    Text(
        notice.message,
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp)
            .layout { measurable, constraints ->
                val label = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    val y = noticeTop(
                        constraints.maxHeight, label.height, notices.playerHeight, notices.sheetHeight,
                        104.dp.roundToPx(), 16.dp.roundToPx()
                    )
                    if (y != null) label.place((constraints.maxWidth - label.width) / 2, y)
                }
            }
            .widthIn(max = 360.dp)
            .onPlaced { placed = true }
            .graphicsLayer { alpha = opacity.value }
            .shadow(3.dp, shape)
            .background(Color(0xFF303033), shape)
            .border(1.dp, Color.White.copy(alpha = 0.16f), shape)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = 18.dp, vertical = 10.dp),
        color = Color.White, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center
    )
}

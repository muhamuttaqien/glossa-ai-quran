package com.muttaqien.glossaquran

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.isOutOfBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlin.math.roundToInt

internal data class AyahActionTarget(val ref: VerseReference, val point: Offset)

internal enum class HoldResult { Held, Released, Cancelled }

// Both deadlines use the original touch time, including time spent opening the popup.
internal suspend fun AwaitPointerEventScope.awaitAyahHold(
    down: PointerInputChange, deadlineMs: Long
): HoldResult {
    val remaining = deadlineMs - (android.os.SystemClock.uptimeMillis() - down.uptimeMillis)
    return withTimeoutOrNull(remaining.coerceAtLeast(1L)) { awaitAyahRelease(down) } ?: HoldResult.Held
}

private suspend fun AwaitPointerEventScope.awaitAyahRelease(down: PointerInputChange): HoldResult {
    while (true) {
        val change = awaitPointerEvent().changes.singleOrNull() ?: return HoldResult.Cancelled
        if (change.id != down.id || change.isConsumed || change.isOutOfBounds(size, extendedTouchPadding) ||
            (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
            return HoldResult.Cancelled
        }
        if (!change.pressed) {
            change.consume()
            return HoldResult.Released
        }
        if (awaitPointerEvent(PointerEventPass.Final).changes.any { it.isConsumed }) return HoldResult.Cancelled
    }
}

// The press is relative to the visible page, including in RTL. Prefer the space
// above the finger, then flip below it when the first lines are pressed.
internal class AyahMenuPosition(
    private val point: Offset, private val gap: Int, private val inset: Int
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize
    ): IntOffset {
        val bounds = anchorBounds.intersect(IntRect(IntOffset.Zero, windowSize))
        val x = anchorBounds.left + point.x.roundToInt() - popupContentSize.width / 2
        val y = anchorBounds.top + point.y.roundToInt()
        val above = y - gap - popupContentSize.height
        val top = if (above >= bounds.top + inset) above else y + gap
        return IntOffset(
            x.coerceIn(bounds.left + inset, maxOf(bounds.left + inset, bounds.right - inset - popupContentSize.width)),
            top.coerceIn(bounds.top + inset, maxOf(bounds.top + inset, bounds.bottom - inset - popupContentSize.height))
        )
    }
}

@Composable
internal fun AyahQuickActions(
    target: AyahActionTarget, bookmarked: Boolean,
    dismiss: () -> Unit, bookmark: () -> Unit, share: () -> Unit, showPanel: () -> Unit
) {
    val ui = LocalUi.current
    val density = LocalDensity.current
    val position = remember(target, density) {
        with(density) { AyahMenuPosition(target.point, 32.dp.roundToPx(), 8.dp.roundToPx()) }
    }
    Popup(position, onDismissRequest = dismiss, properties = PopupProperties(focusable = true)) {
        val colors = MaterialTheme.colorScheme
        Surface(
            modifier = Modifier.semantics { paneTitle = ui(R.string.ayah_actions) },
            shape = CircleShape, color = colors.surfaceContainerHigh, contentColor = colors.onSurface,
            border = BorderStroke(0.5.dp, colors.outlineVariant), shadowElevation = 3.dp
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(Modifier.padding(horizontal = 2.dp)) {
                    IconToggleButton(checked = bookmarked, onCheckedChange = { bookmark() }) {
                        Icon(
                            painterResource(if (bookmarked) R.drawable.ic_ayah_saved else R.drawable.ic_ayah_bookmark),
                            ui(if (bookmarked) R.string.remove_bookmark else R.string.bookmark),
                            Modifier.size(if (bookmarked) 18.dp else 20.dp), tint = colors.onSurface
                        )
                    }
                    IconButton(onClick = share) {
                        Icon(Icons.Outlined.Share, ui(R.string.share), Modifier.size(19.dp))
                    }
                    IconButton(onClick = showPanel) {
                        Icon(painterResource(R.drawable.ic_ayah_panel), ui(R.string.show_panel), Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

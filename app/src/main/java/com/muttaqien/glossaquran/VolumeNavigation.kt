package com.muttaqien.glossaquran

import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember

// Own both halves of a handled press. An Android auto-repeat never turns a
// second page or takes over a key that was already adjusting the volume.
internal class VolumeNavigation {
    var turn: ((delta: Int) -> Unit)? = null
    private val held = mutableSetOf<Int>()

    fun handle(key: Int, action: Int, repeats: Int): Boolean {
        if (key != KeyEvent.KEYCODE_VOLUME_DOWN && key != KeyEvent.KEYCODE_VOLUME_UP) return false
        return when (action) {
            KeyEvent.ACTION_UP -> held.remove(key)
            KeyEvent.ACTION_DOWN -> {
                if (repeats > 0) return key in held
                held.remove(key)
                val navigate = turn ?: return false
                navigate(if (key == KeyEvent.KEYCODE_VOLUME_DOWN) 1 else -1)
                held.add(key)
            }
            else -> false
        }
    }
}

internal const val PageSwipeMillis = 200

// Increasing Mushaf page numbers move the current sheet to the right in every UI language.
internal fun volumeDestination(page: Int, delta: Int): Int? =
    (page + delta).takeIf { it in 1..604 && (delta == 1 || delta == -1) }

// Process distinct presses in order, one per completed transition. Leaving the
// reader, switching modes or starting playback discards any pending presses.
@Composable
internal fun VolumePageTurns(
    keys: VolumeNavigation?, page: Int, busy: Boolean,
    ready: (Int) -> Boolean = { true }, start: (Int) -> Unit
) {
    if (keys == null) return
    val presses = remember(keys) { mutableStateListOf<Int>() }
    DisposableEffect(keys) {
        keys.turn = { presses.add(it) }
        onDispose { keys.turn = null }
    }
    if (busy || presses.isEmpty()) return
    val destination = volumeDestination(page, presses.first())
    if (destination != null && !ready(destination)) return
    SideEffect {
        presses.removeAt(0)
        if (destination != null) start(destination)
    }
}

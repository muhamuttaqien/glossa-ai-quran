package com.muttaqien.glossaquran

import android.view.KeyEvent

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

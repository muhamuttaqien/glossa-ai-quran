package com.muttaqien.quranreader

/** The current rendition counts as the first play when a repeat count is selected. */
internal data class ListenOptions(
    val totalPlays: Int? = 1,
    val pass: Int = 1,
    val speed: Float = 1f
) {
    fun nextPass(): ListenOptions? = when {
        totalPlays == null -> this
        pass < totalPlays -> copy(pass = pass + 1)
        else -> null
    }

    companion object {
        val counts = listOf(1, 2, 3, 5, 10, null)
        val speeds = listOf(1f, 1.25f, 1.5f, 0.5f, 0.75f)
        const val seekSeconds = 3

        fun seekTarget(positionMs: Int, durationMs: Int, forward: Boolean): Int? {
            if (durationMs <= 0 || positionMs < 0) return null
            val offset = seekSeconds * if (forward) 1000L else -1000L
            return (positionMs + offset).coerceIn(0L, durationMs - 1L).toInt()
        }
    }
}

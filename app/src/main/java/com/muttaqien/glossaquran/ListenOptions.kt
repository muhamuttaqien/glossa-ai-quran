package com.muttaqien.glossaquran

/** The current rendition counts as the first play when a repeat count is selected. */
internal data class ListenOptions(
    val totalPlays: Int? = 1,
    val pass: Int = 1,
    val speed: Float = 1f
) {
    fun cycleRepeat() = copy(totalPlays = counts[(counts.indexOf(totalPlays) + 1) % counts.size], pass = 1)

    fun repeatForever() = copy(totalPlays = null, pass = 1)

    fun cycleSpeed() = copy(speed = speeds[(speeds.indexOf(speed) + 1) % speeds.size])

    fun nextPass(): ListenOptions? = when {
        totalPlays == null -> this
        pass < totalPlays -> copy(pass = pass + 1)
        else -> null
    }

    companion object {
        val counts = listOf(1, 2, 3, 5, 10, null)
        val speeds = listOf(1f, 1.25f, 1.5f, 0.5f, 0.75f)
        const val seekSeconds = 3

        fun progress(positionMs: Int, durationMs: Int): Float =
            if (durationMs <= 0) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)

        fun seekTarget(positionMs: Int, durationMs: Int, forward: Boolean): Int? {
            if (durationMs <= 0 || positionMs < 0) return null
            val offset = seekSeconds * if (forward) 1000L else -1000L
            return (positionMs + offset).coerceIn(0L, durationMs - 1L).toInt()
        }
    }
}

package com.muttaqien.glossaquran

/** Inclusive, zero-based ayah indices. A null play count repeats until End range. */
internal data class PlaybackRange(
    val first: Int,
    val last: Int,
    val totalPlays: Int?,
    val pass: Int = 1
) {
    init {
        require(first >= 0 && first <= last)
        require(pass >= 1 && (totalPlays == null || pass <= totalPlays))
    }

    fun progress(repeatLabel: String): String = when (totalPlays) {
        1 -> ""
        null -> " • $repeatLabel"
        else -> " • $pass/$totalPlays"
    }
}

/** Compute the next track without moving the reader or the current highlight. */
internal data class PlaybackStep(val index: Int, val range: PlaybackRange?) {
    fun next(lastIndex: Int): PlaybackStep? = when {
        index < (range?.last ?: lastIndex) -> copy(index = index + 1)
        range == null -> null
        range.totalPlays == null -> copy(index = range.first)
        range.pass < range.totalPlays -> PlaybackStep(range.first, range.copy(pass = range.pass + 1))
        else -> null
    }
}

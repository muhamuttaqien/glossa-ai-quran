package com.muttaqien.glossaquran

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

private data class AnswerFrame(val text: String, val complete: Boolean)

// Both streaming and one-shot providers emit cumulative snapshots. Keep reading at
// network speed and only pace the copy on screen. A failed flow never calls onReady.
internal suspend fun Flow<LunaReply>.revealAnswer(
    animate: Boolean,
    show: (String) -> Unit,
    onReady: suspend (LunaReply) -> Unit
) {
    if (!animate) {
        onReady(last())
        return
    }
    coroutineScope {
        val frames = Channel<AnswerFrame>(Channel.CONFLATED)
        launch {
            var shown = ""
            for ((text, complete) in frames) {
                // The final, validated text wins even if a provider revised a preview.
                var cursor = if (text.startsWith(shown)) shown.length else 0
                while (cursor < text.length) {
                    val end = nextReplyWord(text, cursor, complete) ?: break
                    shown = text.substring(0, end)
                    show(shown)
                    cursor = end
                    if (complete && end == text.length) break
                    delay(wordPause(text[end - 1], text.length - end))
                }
            }
        }
        val reply = onEach { frames.trySend(AnswerFrame(it.answer.trimStart(), false)) }.last()
        frames.trySend(AnswerFrame(reply.answer, true))
        frames.close()
        // Persist a complete reply immediately, even if the sheet closes mid-animation.
        onReady(reply)
    }
}

private val standaloneMarker = Regex("""#{1,6}|[-*•]|\d{1,3}[.)]""")

// Never slice a streamed word (including Arabic vowel marks or surrogate pairs).
// Display a list marker or heading prefix together with the word that follows it.
internal fun nextReplyWord(text: String, cursor: Int, complete: Boolean): Int? {
    var end = cursor
    while (end < text.length) {
        while (end < text.length && text[end].isWhitespace()) end++
        if (end == text.length) return null
        val start = end
        while (end < text.length && !text[end].isWhitespace()) end++
        if (end == text.length) return if (complete) end else null
        if (!standaloneMarker.matches(text.substring(start, end))) return end
    }
    return null
}

// Catch up gently on long buffered replies and let punctuation breathe.
internal fun wordPause(last: Char, remaining: Int): Long {
    val base = when {
        remaining > 900 -> 25L
        remaining > 360 -> 34L
        else -> 46L
    }
    return base + when (last) {
        '.', '!', '?', '؟', '…' -> 48L
        ',', '،', ':', ';', '؛' -> 20L
        else -> 0L
    }
}

package com.muttaqien.glossaquran

import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class ReplyRevealTest {
    @Test fun bufferedRepliesRevealOnlyTheAnswerBeforeTheTwoSuggestions() = runBlocking {
        val questions = listOf("What is the main message?", "How is the Arabic word used?")
        val reply = LunaReply("Seek help,\n\n• with patience.", questions, noteTitle = "Patience")
        val saved = mutableListOf<LunaReply>()
        val visible = mutableListOf<String>()
        flowOf(reply).revealAnswer(true, { visible.add(it) }, { saved.add(it) })
        assertEquals(listOf("Seek", "Seek help,", "Seek help,\n\n• with", reply.answer), visible)
        assertEquals(listOf(reply), saved)
        assertEquals(questions, saved.single().followUps)
    }

    @Test fun cumulativeStreamStartsEarlyWithoutDuplicatingWordsOrBreakingVowelMarks() = runBlocking {
        val firstWord = CompletableDeferred<Unit>()
        val seen = mutableListOf<String>()
        val final = LunaReply("Arti  نَعْبُدُ adalah menyembah.")
        var calls = 0
        val stream = flow {
            calls++
            emit(LunaReply("Arti  نَ"))
            firstWord.await()
            emit(LunaReply("Arti  نَعْبُدُ ada"))
            emit(LunaReply(final.answer))
            emit(final)
        }
        withTimeout(3000) {
            stream.revealAnswer(true, { seen += it; firstWord.complete(Unit) }, { assertEquals(final, it) })
        }
        assertEquals(1, calls)
        assertEquals(listOf("Arti", "Arti  نَعْبُدُ", "Arti  نَعْبُدُ adalah", final.answer), seen)
    }

    @Test fun fragmentsAndStandaloneFormattingWaitForACompleteWord() {
        assertNull(nextReplyWord("نَعْ", 0, false))
        assertNull(nextReplyWord("🌱", 0, false))
        assertNull(nextReplyWord("1. ", 0, false))
        val line = "## Makna ayat"
        assertEquals("## Makna", line.take(requireNotNull(nextReplyWord(line, 0, false))))
        assertEquals(line.length, nextReplyWord(line, "## Makna".length, true))
    }

    @Test fun interruptedStreamDoesNotCommitOrContinueRevealing() = runBlocking {
        val firstWord = CompletableDeferred<Unit>()
        val seen = mutableListOf<String>()
        val job = launch {
            flow {
                emit(LunaReply("One two three "))
                awaitCancellation()
            }.revealAnswer(true, { seen += it; firstWord.complete(Unit) }, { fail("Partial reply committed") })
        }
        withTimeout(3000) { firstWord.await() }
        job.cancelAndJoin()
        assertEquals(listOf("One"), seen)
    }

    @Test fun aClosedStreamCannotSaveOrPublishSuggestions() = runBlocking {
        try {
            flow {
                emit(LunaReply("Pending text", listOf("Next?"), noteTitle = "Pending"))
                throw IOException("Interrupted")
            }.revealAnswer(true, {}, { fail("Unexpected complete reply") })
            fail("Expected an error")
        } catch (expected: IOException) {
            assertEquals("Interrupted", expected.message)
        }
    }

    @Test fun stoppingTheAnimationRetainsTheAlreadyCompletedAnswer() = runBlocking {
        val ready = CompletableDeferred<LunaReply>()
        val first = CompletableDeferred<String>()
        val reply = LunaReply("One two three", noteTitle = "Complete")
        val job = launch {
            flowOf(reply).revealAnswer(true, { first.complete(it) }, { ready.complete(it) })
        }
        assertEquals("One", withTimeout(3000) { first.await() })
        job.cancelAndJoin()
        assertTrue(ready.isCompleted)
        assertEquals(reply, ready.await())
    }

    @Test fun disabledAnimationUsesTheFinalResponseOnly() = runBlocking {
        val reply = LunaReply("One two", listOf("Next?", "What wording?"))
        val received = mutableListOf<LunaReply>()
        flowOf(LunaReply("O"), reply).revealAnswer(false, { fail("Unexpected preview") }, { received += it })
        assertEquals(listOf(reply), received)
    }

    @Test fun punctuationSlowsThePaceAndLongBacklogsCatchUp() {
        assertTrue(wordPause('؟', 50) > wordPause('،', 50))
        assertTrue(wordPause(',', 50) > wordPause('a', 50))
        assertTrue(wordPause('a', 1500) < wordPause('a', 50))
    }
}

package com.muttaqien.glossaquran

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class DailyAyahTest {
    private val rows = File("src/main/assets/daily_ayah.csv").readLines()

    @Test fun dailyPreviewCannotReplaceContinueReadingEvenOnTheSamePage() {
        val saved = VerseReference(2, 84)
        val onSamePage = VerseReference(2, 85)
        val anotherPage = VerseReference(2, 20)
        val pages = mapOf(saved to 13, onSamePage to 13, anotherPage to 4, VerseReference(114, 1) to 604)
        assertFalse(onSamePage.canUpdateProgress(false, 13, pages::get))
        assertFalse(anotherPage.canUpdateProgress(false, 4, pages::get))
        assertFalse(anotherPage.canUpdateProgress(true, 13, pages::get))
        assertTrue(onSamePage.canUpdateProgress(true, 13, pages::get))
        assertTrue(anotherPage.canUpdateProgress(true, 4, pages::get))
        assertTrue(VerseReference(114, 1).canUpdateProgress(true, 604, pages::get))
    }

    @Test fun curatedTopicsHaveDistinctCombinedPool() {
        val sizes = listOf(1270, 369, 91, 149, 90, 146, 108, 120, 191, 158)
        assertEquals(DailyTopic.All, DailyTopic.fromKey(null))
        assertEquals(DailyTopic.All, DailyTopic.fromKey("unknown"))
        val pools = DailyTopic.entries.map { topic ->
            assertEquals(topic, DailyTopic.fromKey(topic.key))
            dailyPool(rows.asSequence(), topic).map { it.ref }.toSet()
        }
        assertEquals(sizes, pools.map { it.size })
        assertEquals(pools.first(), pools.drop(1).flatten().toSet())
        assertTrue(VerseReference(57, 7) in pools[DailyTopic.Economics.ordinal])
        assertTrue(VerseReference(57, 18) in pools[DailyTopic.Economics.ordinal])
        assertFalse(VerseReference(57, 8) in pools[DailyTopic.Economics.ordinal])
    }

    @Test fun dailyQuestionUsesTheSourceTopicAndKeepsTheChosenVerse() {
        val example = listOf("ethics,2,20,20", "education,2,20,20")
        val first = pickDailyAyah(example.asSequence(), DailyTopic.All, 2L, 1L)
        val specific = pickDailyAyah(example.asSequence(), DailyTopic.Education, 2L, 1L)
        assertEquals(VerseReference(2, 20), first.ref)
        assertEquals(first.ref, specific.ref)
        assertEquals("What is the main message of this ayah, and what is its relation to Ethics?", first.question)
        assertEquals("What is the main message of this ayah, and what is its relation to Education?", specific.question)
        val pools = DailyTopic.entries.drop(1).associateWith { topic ->
            dailyPool(rows.asSequence(), topic).map { it.ref }.toSet()
        }
        dailyPool(rows.asSequence(), DailyTopic.All).forEach {
            assertTrue(it.ref in pools.getValue(it.topic))
        }
    }

    @Test fun dailyImagesRotateWithoutRepeatsAtBlockBoundaries() {
        val images = DailyTopic.entries.flatMap { it.backgrounds.toList() }
        assertEquals(30, images.distinct().size)
        for (topic in DailyTopic.entries) {
            for (seed in listOf(0L, 1L, -95L)) {
                val picks = (20700L..21059L).map { day -> topic.background(seed, day) }
                assertTrue(picks.zipWithNext().none { (a, b) -> a == b })
                assertTrue(picks.chunked(3).all { it.toSet() == topic.backgrounds.toSet() })
                assertEquals(picks[51], topic.background(seed, 20751L))
            }
        }
    }

    @Test fun sameTopicAndLocalDateKeepTheSameVerse() {
        DailyTopic.entries.forEach { topic ->
            fun pick(day: Long) = pickDailyAyah(rows.asSequence(), topic, 235L, day)
            val today = pick(20777)
            assertTrue(today in dailyPool(rows.asSequence(), topic))
            assertNotEquals(today, pick(20778))
            assertEquals(today, pick(20777))
        }
    }

    @Test fun shuffleCoversEveryVerseBeforeRepeating() {
        val example = listOf("arts,54,17,17", "arts,54,22,22", "arts,54,32,32", "arts,54,40,40")
        fun pick(day: Long) = pickDailyAyah(example.asSequence(), DailyTopic.Arts, 12L, day)
        assertEquals(setOf(17, 22, 32, 40), (0L..3L).map { pick(it).ref.ayah }.toSet())
        assertEquals(pick(0), pick(4))
    }
}

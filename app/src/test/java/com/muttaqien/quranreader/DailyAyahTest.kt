package com.muttaqien.quranreader

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class DailyAyahTest {
    private val rows = File("src/main/assets/daily_ayah.csv").readLines()

    @Test fun curatedTopicsHaveDistinctCombinedPool() {
        val sizes = listOf(1270, 369, 91, 149, 90, 146, 108, 120, 191, 158)
        assertEquals(DailyTopic.All, DailyTopic.fromKey(null))
        assertEquals(DailyTopic.All, DailyTopic.fromKey("unknown"))
        val pools = DailyTopic.entries.map { topic ->
            assertEquals(topic, DailyTopic.fromKey(topic.key))
            dailyPool(rows.asSequence(), topic).toSet()
        }
        assertEquals(sizes, pools.map { it.size })
        assertEquals(pools.first(), pools.drop(1).flatten().toSet())
        assertTrue(VerseReference(57, 7) in pools[DailyTopic.Economics.ordinal])
        assertTrue(VerseReference(57, 18) in pools[DailyTopic.Economics.ordinal])
        assertFalse(VerseReference(57, 8) in pools[DailyTopic.Economics.ordinal])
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
        assertEquals(setOf(17, 22, 32, 40), (0L..3L).map { pick(it).ayah }.toSet())
        assertEquals(pick(0), pick(4))
    }
}

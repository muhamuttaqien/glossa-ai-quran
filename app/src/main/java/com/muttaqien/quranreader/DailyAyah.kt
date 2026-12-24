package com.muttaqien.quranreader

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import java.util.Collections
import java.util.Random

internal enum class DailyTopic(val key: String, @StringRes val label: Int, @DrawableRes val background: Int) {
    All("all", R.string.daily_all, R.drawable.daily_all),
    Theology("theology", R.string.daily_theology, R.drawable.daily_theology),
    Philosophy("philosophy", R.string.daily_philosophy, R.drawable.daily_philosophy),
    Ethics("ethics", R.string.daily_ethics, R.drawable.daily_ethics),
    Education("education", R.string.daily_education, R.drawable.daily_education),
    Science("science", R.string.daily_science, R.drawable.daily_science),
    Health("health", R.string.daily_health, R.drawable.daily_health),
    Economics("economics", R.string.daily_economics, R.drawable.daily_economics),
    Politics("politics", R.string.daily_politics, R.drawable.daily_politics),
    Arts("arts", R.string.daily_arts, R.drawable.daily_arts);

    companion object {
        fun fromKey(key: String?) = entries.find { it.key == key } ?: All
    }
}

// The curated CSV contains topic, surah, first ayah, last ayah (inclusive).
internal fun dailyPool(rows: Sequence<String>, topic: DailyTopic): List<VerseReference> {
    val pool = linkedSetOf<VerseReference>()
    rows.forEach { row ->
        val (key, surah, first, last) = row.split(',')
        if (topic == DailyTopic.All || key == topic.key) {
            val number = surah.toInt()
            for (ayah in first.toInt()..last.toInt()) pool.add(VerseReference(number, ayah))
        }
    }
    return pool.toList()
}

internal fun pickDailyAyah(rows: Sequence<String>, topic: DailyTopic, seed: Long, day: Long): VerseReference {
    // Each installation has a stable shuffle per topic. Advance by local calendar
    // day, so reopening or switching topics cannot draw again or repeat yesterday.
    val deck = dailyPool(rows, topic).toMutableList()
    require(deck.isNotEmpty())
    Collections.shuffle(deck, Random(seed xor topic.key.hashCode().toLong()))
    return deck[Math.floorMod(day, deck.size.toLong()).toInt()]
}

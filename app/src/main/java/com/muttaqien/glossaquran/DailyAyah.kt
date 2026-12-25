package com.muttaqien.glossaquran

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import java.util.Collections
import java.util.Random

internal enum class DailyTopic(val key: String, @StringRes val label: Int, @DrawableRes vararg val backgrounds: Int) {
    All("all", R.string.daily_all, R.drawable.daily_all, R.drawable.daily_all_2, R.drawable.daily_all_3),
    Theology("theology", R.string.daily_theology, R.drawable.daily_theology, R.drawable.daily_theology_2, R.drawable.daily_theology_3),
    Philosophy("philosophy", R.string.daily_philosophy, R.drawable.daily_philosophy, R.drawable.daily_philosophy_2, R.drawable.daily_philosophy_3),
    Ethics("ethics", R.string.daily_ethics, R.drawable.daily_ethics, R.drawable.daily_ethics_2, R.drawable.daily_ethics_3),
    Education("education", R.string.daily_education, R.drawable.daily_education, R.drawable.daily_education_2, R.drawable.daily_education_3),
    Science("science", R.string.daily_science, R.drawable.daily_science, R.drawable.daily_science_2, R.drawable.daily_science_3),
    Health("health", R.string.daily_health, R.drawable.daily_health, R.drawable.daily_health_2, R.drawable.daily_health_3),
    Economics("economics", R.string.daily_economics, R.drawable.daily_economics, R.drawable.daily_economics_2, R.drawable.daily_economics_3),
    Politics("politics", R.string.daily_politics, R.drawable.daily_politics, R.drawable.daily_politics_2, R.drawable.daily_politics_3),
    Arts("arts", R.string.daily_arts, R.drawable.daily_arts, R.drawable.daily_arts_2, R.drawable.daily_arts_3);

    @DrawableRes
    fun background(seed: Long, day: Long): Int {
        // Swap only the first two slots at a block boundary, so the previous
        // block's last image stays predictable without storing a date history.
        val block = Math.floorDiv(day, 3L)
        fun order(n: Long) = backgrounds.indices.shuffled(kotlin.random.Random(seed xor key.hashCode().toLong() xor n))
        val slots = order(block).toMutableList()
        if (slots.first() == order(block - 1).last()) Collections.swap(slots, 0, 1)
        return backgrounds[slots[Math.floorMod(day, 3L).toInt()]]
    }

    companion object {
        fun fromKey(key: String?) = entries.find { it.key == key } ?: All
    }
}

internal data class DailyPick(val ref: VerseReference, val topic: DailyTopic) {
    init { require(topic != DailyTopic.All) }
}

// Auto follows the app for generated prompts. Typed questions still determine their own language.
internal fun LunaLanguage.promptLanguage(app: AppLanguage): AppLanguage = when (this) {
    LunaLanguage.Auto -> app
    LunaLanguage.English -> AppLanguage.English
    LunaLanguage.Indonesian -> AppLanguage.Indonesian
}

// The curated CSV contains topic, surah, first ayah, last ayah (inclusive).
internal fun dailyPool(rows: Sequence<String>, topic: DailyTopic): List<DailyPick> {
    val pool = linkedMapOf<VerseReference, DailyTopic>()
    rows.forEach { row ->
        val (key, surah, first, last) = row.split(',')
        if (topic == DailyTopic.All || key == topic.key) {
            val number = surah.toInt()
            val source = DailyTopic.fromKey(key)
            // In All topics, retain the first matching theme without weighting shared ayahs twice.
            for (ayah in first.toInt()..last.toInt()) pool.putIfAbsent(VerseReference(number, ayah), source)
        }
    }
    return pool.map { (ref, source) -> DailyPick(ref, source) }
}

internal fun pickDailyAyah(rows: Sequence<String>, topic: DailyTopic, seed: Long, day: Long): DailyPick {
    // Each installation has a stable shuffle per topic. Advance by local calendar
    // day, so reopening or switching topics cannot draw again or repeat yesterday.
    val deck = dailyPool(rows, topic).toMutableList()
    require(deck.isNotEmpty())
    Collections.shuffle(deck, Random(seed xor topic.key.hashCode().toLong()))
    return deck[Math.floorMod(day, deck.size.toLong()).toInt()]
}

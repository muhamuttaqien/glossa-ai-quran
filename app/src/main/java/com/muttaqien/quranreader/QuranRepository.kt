package com.muttaqien.quranreader

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

data class Surah(
    val number: Int,
    val name: String,
    val arabicName: String,
    val ayahCount: Int,
    val revelationType: String
) : java.io.Serializable

data class Ayah(
    val number: Int,
    val globalNumber: Int,
    val page: Int,
    val juz: Int,
    val arabic: String,
    val translationId: String,
    val translationEn: String,
    val morphology: List<MorphologyWord> = emptyList(),
    val precedingArabic: List<String> = emptyList(),
    val followingArabic: List<String> = emptyList()
)

data class Chapter(val verses: List<Ayah>, val translatorId: String, val translatorEn: String)
data class VerseReference(val surah: Int, val ayah: Int)

enum class Reciter(val label: String, val key: String, private val directory: String) {
    Sudais("Abdurrahman As-Sudais", "ar.sudais", "Abdurrahmaan_As-Sudais_192kbps"),
    Shatri("Abu Bakr Ash-Shatri", "ar.shaatree", "Abu_Bakr_Ash-Shaatree_128kbps"),
    Rifai("Hani Ar-Rifai", "ar.hanirifai", "Hani_Rifai_192kbps"),
    Muaiqly("Maher Al Muaiqly", "ar.mahermuaiqly", "MaherAlMuaiqly128kbps"),
    Afasy("Mishary Al-Afasy", "ar.alafasy", "Alafasy_128kbps"),
    Ghamdi("Saad Al-Ghamdi", "ar.ghamdi", "Ghamadi_40kbps");

    // EveryAyah uses a three-digit surah and a three-digit local ayah, always ASCII.
    fun urls(surah: Surah): Map<Int, String> {
        val prefix = "https://everyayah.com/data/$directory/" + surah.number.toString().padStart(3, '0')
        return (1..surah.ayahCount).associateWith { ayah -> prefix + ayah.toString().padStart(3, '0') + ".mp3" }
    }

    companion object {
        // Keys are stable local preferences, independent of the recording folder or display name.
        fun fromKey(key: String?): Reciter = entries.firstOrNull { it.key == key } ?: Afasy
    }
}

/** API responses are cached verbatim; the bundled QPC Hafs text is never transformed. */
class QuranRepository(private val context: Context) {
    @Volatile private var index: List<Surah>? = null
    private val morphology = Morphology { context.assets.open(it) }
    private val qpcHafsVerses: List<String> by lazy {
        val records = GZIPInputStream(context.assets.open("qpc_hafs_v22.dat")).bufferedReader().use {
            JSONArray(it.readText())
        }
        require(records.length() == 6236) { "Incomplete QPC Hafs text" }
        (0 until records.length()).map { index ->
            val entry = records.getJSONArray(index)
            require(entry.length() == 2 && entry.getInt(1) == index + 1)
            entry.getString(0).also { require(it.isNotBlank()) }
        }
    }

    suspend fun juzStart(juz: Int): VerseReference = withContext(Dispatchers.IO) {
        require(juz in 1..30)
        fetch("juz/$juz/quran-uthmani?limit=1", "juz-start-$juz.json") { root ->
            val first = root.getJSONObject("data").getJSONArray("ayahs").getJSONObject(0)
            val surah = first.getJSONObject("surah").getInt("number")
            val ayah = first.getInt("numberInSurah")
            require(first.optInt("juz", juz) == juz && surah in 1..114 && ayah > 0)
            VerseReference(surah, ayah)
        }
    }

    suspend fun surahs(): List<Surah> = index ?: withContext(Dispatchers.IO) {
        fetch("surah", "surahs.json") { root ->
            val data = root.getJSONArray("data")
            require(data.length() == 114)
            List(data.length()) { i ->
                val item = data.getJSONObject(i)
                require(item.getInt("number") == i + 1 && item.getInt("numberOfAyahs") > 0)
                Surah(
                    i + 1, item.getString("englishName"),
                    item.getString("name"), item.getInt("numberOfAyahs"),
                    item.getString("revelationType")
                )
            }.also { require(it.sumOf(Surah::ayahCount) == 6236) }
        }.also { index = it }
    }

    internal suspend fun prepareOfflineChapter(number: Int) = withContext(Dispatchers.IO) {
        chapter(number)
        val cache = context.filesDir.resolve("quran-cache")
        if (cache.resolve("surahs.json").length() == 0L ||
            cache.resolve("chapter-bilingual-$number.json").length() == 0L
        ) throw IOException("Could not save chapter for offline playback")
    }

    // Tie every edition and recording to the same local QPC row before exposing it to the reader.
    private suspend fun verseNumbers(surah: Int): IntRange {
        require(surah in 1..114)
        val chapters = surahs()
        val offset = chapters.take(surah - 1).sumOf(Surah::ayahCount)
        return (offset + 1)..(offset + chapters[surah - 1].ayahCount)
    }

    private fun JSONObject.verifiedAyahs(surah: Int, numbers: IntRange): JSONArray {
        require(getInt("number") == surah)
        val rows = getJSONArray("ayahs")
        require(rows.length() == numbers.count())
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            require(row.getInt("numberInSurah") == i + 1 && row.getInt("number") == numbers.first + i)
        }
        return rows
    }

    suspend fun chapter(surah: Int): Chapter = withContext(Dispatchers.IO) {
        val numbers = verseNumbers(surah)
        fetch("surah/$surah/editions/quran-uthmani,id.indonesian,en.sahih", "chapter-bilingual-$surah.json") { root ->
            val editions = root.getJSONArray("data")
            val indonesian = editions.findEdition("id.indonesian")
            val english = editions.findEdition("en.sahih")
            val arabic = editions.findEdition("quran-uthmani").verifiedAyahs(surah, numbers)
            val id = indonesian.verifiedAyahs(surah, numbers)
            val en = english.verifiedAyahs(surah, numbers)
            // Restrict context to this surah, independent of page and juz boundaries.
            val hafs = qpcHafsVerses.subList(numbers.first - 1, numbers.last)
            val verses = List(arabic.length()) { i ->
                val a = arabic.getJSONObject(i)
                val juz = a.getInt("juz")
                val page = a.getInt("page")
                require(juz in 1..30 && page in 1..604)
                val global = numbers.first + i
                Ayah(
                    i + 1, global, page, juz, hafs[i],
                    id.translationAt(i), en.translationAt(i),
                    morphology.words(juz, VerseReference(surah, i + 1)),
                    precedingArabic = hafs.subList(maxOf(0, i - 2), i),
                    followingArabic = hafs.subList(i + 1, minOf(i + 3, hafs.size))
                )
            }
            Chapter(
                verses,
                indonesian.getJSONObject("edition").getString("name"),
                english.getJSONObject("edition").getString("name")
            )
        }
    }

    private fun JSONArray.translationAt(index: Int): String {
        val row = getJSONObject(index)
        require(!row.isNull("text"))
        return row.getString("text").also { require(it.isNotBlank()) }
    }

    private fun JSONArray.findEdition(identifier: String): JSONObject {
        for (i in 0 until length()) {
            val item = getJSONObject(i)
            if (item.getJSONObject("edition").getString("identifier") == identifier) return item
        }
        error("Edition $identifier is unavailable")
    }

    private fun <T> fetch(path: String, cacheName: String, decode: (JSONObject) -> T): T {
        val directory = context.filesDir.resolve("quran-cache").apply { mkdirs() }
        val cache = directory.resolve(cacheName)
        if (cache.isFile) {
            try {
                return decode(verified(cache.readText()))
            } catch (_: Exception) {
                // An incomplete response may still carry code 200. Retry from the network.
            }
        }
        val connection = (URL("https://api.alquran.cloud/v1/$path").openConnection() as HttpURLConnection)
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("Accept", "application/json")
            if (connection.responseCode != 200) error("HTTP ${connection.responseCode}")
            val raw = connection.inputStream.bufferedReader().use { it.readText() }
            val result = decode(verified(raw))
            // Concurrent loads must see either complete response, never a partial write.
            try {
                val temp = File.createTempFile("response-", ".tmp", directory)
                try {
                    temp.writeText(raw)
                    temp.renameTo(cache)
                } finally { temp.delete() }
            } catch (_: IOException) {
                // A full cache should not prevent reading a successfully decoded response.
            }
            return result
        } finally {
            connection.disconnect()
        }
    }

    private fun verified(raw: String): JSONObject = JSONObject(raw).also {
        require(it.getInt("code") == 200) { "AlQuran Cloud returned an unsuccessful response" }
    }
}

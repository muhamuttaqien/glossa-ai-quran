package com.muttaqien.glossaquran

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.onEmpty
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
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
    // Keep morphology off the translation path. Only the selected ayah needs word notes.
    internal suspend fun studyWords(ref: VerseReference) = withContext(Dispatchers.IO) {
        morphology.words(studyJuz(ref), ref)
    }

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

    fun juzStart(juz: Int): VerseReference {
        require(juz in 1..30)
        return juzStarts[juz - 1]
    }

    suspend fun surahs(): List<Surah> = index ?: withContext(Dispatchers.IO) {
        val data = context.assets.open("surahs.json").bufferedReader().use { JSONArray(it.readText()) }
        require(data.length() == 114)
        List(data.length()) { i ->
            val item = data.getJSONObject(i)
            require(item.getInt("number") == i + 1 && item.getInt("numberOfAyahs") > 0)
            Surah(
                i + 1, item.getString("englishName"),
                item.getString("name"), item.getInt("numberOfAyahs"),
                item.getString("revelationType")
            )
        }.also {
            require(it.sumOf(Surah::ayahCount) == 6236)
            index = it
        }
    }

    private val arabicIndex by lazy { qpcHafsVerses.map { SearchText(it) } }
    private val concepts by lazy {
        // Callers load the chapter list before accessing this lazy value.
        context.assets.open("concepts.dat").use { ConceptIndex.read(it, requireNotNull(index), qpcHafsVerses) }
    }
    // Each client is scoped to one provider or signed-in session. Never reuse a
    // previous account's results or keep the old session alive via its cache.
    private val finders = java.util.WeakHashMap<StudyClient?, AyahFinder>()

    private fun hasConnection(): Boolean {
        // If Android cannot report network state, let the request handle connectivity.
        return try {
            val manager = context.getSystemService(ConnectivityManager::class.java) ?: return true
            val network = manager.activeNetwork ?: return false
            manager.getNetworkCapabilities(network)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) != false
        } catch (_: SecurityException) {
            true
        }
    }

    internal suspend fun findAyahs(query: String, client: StudyClient?): AyahMatches = withContext(Dispatchers.IO) {
        val chapters = surahs()
        val finder = synchronized(finders) {
            finders.getOrPut(client) { AyahFinder(chapters, { arabicIndex }, { concepts }, ::hasConnection) }
        }
        finder.find(query, {
            savedTranslations() ?: localSearchTranslations(chapters, { savedChapters(chapters) }) { id ->
                translations.read("search-$id.json") { decodeEdition(it, id, chapters) }
            }
        }, client?.let { it::findAyahs })
    }

    private val translations = TranslationCache(context.filesDir.resolve("quran-cache"), ::hasConnection)
    private val recent = RecentChapters()
    private val searchLock = Mutex()
    @Volatile private var translationIndex: SearchIndex? = null

    // Warm only local data while the search field opens. A missing optional index
    // must not prevent the other tabs from working or start a network request.
    internal suspend fun prepareLocalSearch() = withContext(Dispatchers.Default) {
        surahs()
        fun prepare(rows: List<SearchText?>?) {
            rows?.forEachIndexed { i, row ->
                if (i % 64 == 0) coroutineContext.ensureActive()
                row?.prepare()
            }
        }
        try {
            concepts
            prepare(arabicIndex)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Lookup reports an error only if the affected tab is requested.
        }
        val index = translationIndex
        prepare(index?.english?.texts)
        prepare(index?.indonesian?.texts)
    }

    internal fun searchIndexes(kind: SearchKind): Flow<SearchIndex> = flow {
        val chapters = surahs()
        if (kind == SearchKind.Arabic) {
            emit(SearchIndex(chapters, arabic = arabicIndex))
            return@flow
        }
        if (kind == SearchKind.Concept) {
            emit(SearchIndex(chapters, concepts = concepts))
            return@flow
        }
        require(kind == SearchKind.Translation)
        sharedTranslationSearch(searchLock, ::savedTranslations, { savedChapters(chapters) }) { cached ->
            translationSearch(chapters, cached) { id ->
                fetchEdition(id, chapters, requireSaved = false)
            }
        }.collect { ready ->
            if (ready.complete) translationIndex = ready
            emit(ready)
        }
    }.flowOn(Dispatchers.IO)

    private fun decodeEdition(root: JSONObject, identifier: String, chapters: List<Surah>): TranslationBook {
        val data = root.getJSONObject("data")
        val edition = data.getJSONObject("edition")
        require(edition.getString("identifier") == identifier)
        val source = edition.translationName()
        val surahs = data.getJSONArray("surahs")
        require(surahs.length() == chapters.size)
        val texts = ArrayList<SearchText>(6236)
        for ((i, chapter) in chapters.withIndex()) {
            val start = texts.size + 1
            val rows = surahs.getJSONObject(i).verifiedAyahs(chapter.number, start until start + chapter.ayahCount)
            for (j in 0 until rows.length()) texts.add(SearchText(rows.translationAt(j)))
        }
        return TranslationBook(source, texts)
    }

    // Search persists complete editions separately from individual surahs. Restore the
    // pair once after restart, without initiating a search or requiring connectivity.
    private val restoreLock = Mutex()
    private var checkedEditions = false
    private suspend fun savedTranslations(): SearchIndex? = restoreLock.withLock {
        translationIndex?.let { return@withLock it }
        // Avoid re-parsing a damaged multi-megabyte file on every page. Search
        // and explicit downloads publish a fresh index after a successful retry.
        if (checkedEditions) return@withLock null
        if (!translations.file("search-en.sahih.json").isFile ||
            !translations.file("search-id.indonesian.json").isFile) return@withLock null
        val chapters = surahs()
        checkedEditions = true
        fun read(id: String) = translations.read("search-$id.json") { decodeEdition(it, id, chapters) }
        val en = read("en.sahih") ?: return@withLock null
        val id = read("id.indonesian") ?: return@withLock null
        SearchIndex(chapters, english = en, indonesian = id).also {
            translationIndex = it
        }
    }

    internal suspend fun translationsReady(): Boolean = withContext(Dispatchers.IO) {
        val index = savedTranslations()
        index?.english?.savedEdition == true && index.indonesian?.savedEdition == true
    }

    // Share the same validated files with search. A retry skips any successful edition.
    internal suspend fun downloadTranslations(connect: (String) -> HttpURLConnection) = withContext(Dispatchers.IO) {
        searchLock.withLock {
            if (translationsReady()) return@withLock
            val chapters = surahs()
            translationIndex = coroutineScope {
                val en = async { fetchEdition("en.sahih", chapters, connect = connect) }
                val id = async { fetchEdition("id.indonesian", chapters, connect = connect) }
                SearchIndex(chapters, english = en.await(), indonesian = id.await())
            }
        }
    }

    private suspend fun fetchEdition(
        identifier: String, chapters: List<Surah>, requireSaved: Boolean = true,
        connect: ((String) -> HttpURLConnection)? = null
    ) =
        translations.fetch("quran/$identifier", "search-$identifier.json", download = connect,
            timeoutMillis = 30_000L, onUnsaved = { book, failure ->
                // Search can use verified results in memory, but never promise offline access.
                if (requireSaved) throw failure
                book.copy(savedEdition = false)
            }) { decodeEdition(it, identifier, chapters) }

    private suspend fun savedChapters(chapters: List<Surah>): SearchIndex? {
        val en = MutableList<SearchText?>(6236) { null }
        val id = MutableList<SearchText?>(6236) { null }
        var credits: ChapterTranslations? = null
        var start = 1
        for (chapter in chapters) {
            currentCoroutineContext().ensureActive()
            val range = start until start + chapter.ayahCount
            val pair = translations.read("chapter-bilingual-${chapter.number}.json") {
                chapterTranslations(it, chapter.number, range)
            }
            if (pair != null) {
                credits = pair
                for (i in pair.english.indices) {
                    en[start - 1 + i] = SearchText(pair.english[i])
                    id[start - 1 + i] = SearchText(pair.indonesian[i])
                }
            }
            start += chapter.ayahCount
        }
        val source = credits ?: return null
        return SearchIndex(chapters, english = TranslationBook(source.translatorEn, en, savedEdition = false),
            indonesian = TranslationBook(source.translatorId, id, savedEdition = false))
    }

    internal suspend fun savedTranslationSurahs(): Set<Int> = withContext(Dispatchers.IO) {
        if (translationsReady()) return@withContext (1..114).toSet()
        val saved = mutableSetOf<Int>()
        for (chapter in surahs()) {
            currentCoroutineContext().ensureActive()
            val number = chapter.number
            val numbers = verseNumbers(number)
            if (translations.read("chapter-bilingual-$number.json") {
                    chapterTranslations(it, number, numbers)
                } != null) saved.add(number)
        }
        saved
    }

    internal suspend fun prepareOfflineChapter(number: Int, connect: (String) -> HttpURLConnection) = withContext(Dispatchers.IO) {
        if (translationsReady()) return@withContext
        fetchChapter(number, download = connect)
        Unit
    }

    // Tie every edition and recording to the same local QPC row before exposing it to the reader.
    private suspend fun verseNumbers(surah: Int): IntRange {
        require(surah in 1..114)
        val chapters = surahs()
        val offset = chapters.take(surah - 1).sumOf(Surah::ayahCount)
        return (offset + 1)..(offset + chapters[surah - 1].ayahCount)
    }

    // Resolve the daily verse locally, even when translations have not been cached.
    internal suspend fun dailyPick(topic: DailyTopic, seed: Long, day: Long) = withContext(Dispatchers.IO) {
        context.assets.open("daily_ayah.csv").bufferedReader().useLines { rows ->
            pickDailyAyah(rows, topic, seed, day)
        }
    }

    internal suspend fun dailyAyah(topic: DailyTopic, seed: Long, day: Long) = withContext(Dispatchers.IO) {
        val pick = dailyPick(topic, seed, day)
        val ref = pick.ref
        val numbers = verseNumbers(ref.surah)
        require(ref.ayah in 1..numbers.count())
        pick to qpcHafsVerses[numbers.first + ref.ayah - 2]
    }

    // The daily chat can start before the bilingual chapter is available.
    internal suspend fun localStudyAyah(ref: VerseReference): Ayah = withContext(Dispatchers.IO) {
        val numbers = verseNumbers(ref.surah)
        require(ref.ayah in 1..numbers.count())
        makeAyah(ref, numbers.first + ref.ayah - 1, numbers, checkNotNull(hitMap.pageFor(ref)),
            studyJuz(ref), indonesian = "", english = "")
    }

    suspend fun chapter(surah: Int): Chapter = withContext(Dispatchers.IO) {
        require(surah in 1..114)
        recent.get(surah, { localChapter(surah) }) { fetchChapter(surah) }
    }

    // A quick share may target another surah on the same page. Never start a
    // translation download for it. The bundled Arabic is always available.
    internal suspend fun cachedChapter(surah: Int): Chapter? = withContext(Dispatchers.IO) {
        recent.peek(surah) ?: localChapter(surah)
    }

    private suspend fun localChapter(surah: Int): Chapter? {
        val numbers = verseNumbers(surah)
        // A small saved chapter can be used while full editions are still being restored.
        if (translationIndex == null) {
            translations.read("chapter-bilingual-$surah.json") {
                decodeChapter(it, surah, numbers)
            }?.let { return it }
        }
        val index = savedTranslations() ?: return null
        val en = checkNotNull(index.english)
        val id = checkNotNull(index.indonesian)
        val verses = numbers.mapIndexed { i, global ->
            val ref = VerseReference(surah, i + 1)
            val page = checkNotNull(hitMap.pageFor(ref))
            makeAyah(ref, global, numbers, page, studyJuz(ref),
                checkNotNull(id.texts[global - 1]).text, checkNotNull(en.texts[global - 1]).text)
        }
        return Chapter(verses, id.source, en.source)
    }

    internal val hitMap by lazy { MushafHitMap(context) }

    private fun makeAyah(
        ref: VerseReference, global: Int, numbers: IntRange, page: Int, juz: Int,
        indonesian: String, english: String
    ): Ayah {
        // Restrict context to this surah, independent of page and juz boundaries.
        val hafs = qpcHafsVerses.subList(numbers.first - 1, numbers.last)
        val i = ref.ayah - 1
        return Ayah(
            ref.ayah, global, page, juz, hafs[i], indonesian, english,
            precedingArabic = hafs.subList(maxOf(0, i - 2), i),
            followingArabic = hafs.subList(i + 1, minOf(i + 3, hafs.size))
        )
    }

    private suspend fun fetchChapter(
        surah: Int, download: ((String) -> HttpURLConnection)? = null
    ): Chapter = withContext(Dispatchers.IO) {
        val numbers = verseNumbers(surah)
        translations.fetch("surah/$surah/editions/id.indonesian,en.sahih", "chapter-bilingual-$surah.json", download) { root ->
            decodeChapter(root, surah, numbers)
        }
    }

    private fun decodeChapter(root: JSONObject, surah: Int, numbers: IntRange): Chapter {
        val pair = chapterTranslations(root, surah, numbers)
        // Both legacy three-edition files and new bilingual files use the local Hafs map.
        val verses = numbers.mapIndexed { i, global ->
            val ref = VerseReference(surah, i + 1)
            makeAyah(ref, global, numbers, checkNotNull(hitMap.pageFor(ref)), studyJuz(ref),
                pair.indonesian[i], pair.english[i])
        }
        return Chapter(verses, pair.translatorId, pair.translatorEn)
    }
}

// A background sync can hold the network lock for seconds. Show local hits
// immediately and reuse the completed editions once that writer releases it.
internal fun sharedTranslationSearch(
    lock: Mutex, restored: suspend () -> SearchIndex?, cached: suspend () -> SearchIndex?,
    refresh: (suspend () -> SearchIndex?) -> Flow<SearchIndex>
): Flow<SearchIndex> = flow {
    val preview = if (lock.isLocked) restored() ?: cached() else null
    if (preview != null) {
        emit(preview)
        if (preview.complete) return@flow
    }
    lock.withLock {
        val ready = restored()
        if (ready != null) emit(ready)
        else emitAll(refresh { preview ?: cached() })
    }
}

// One edition may have finished before a download stopped. Use it independently
// in AI search, while the bilingual reader still requires both languages.
internal suspend fun localSearchTranslations(
    chapters: List<Surah>, cached: suspend () -> SearchIndex?, read: (String) -> TranslationBook?
): SearchIndex? {
    val en = read("en.sahih")
    val id = read("id.indonesian")
    if (en == null && id == null) return cached()
    val packs = if (en == null || id == null) cached() else null
    return SearchIndex(chapters, english = en ?: packs?.english, indonesian = id ?: packs?.indonesian)
}

// Search cached chapters during the two full-edition downloads. Each language
// replaces its partial results independently. A failed download stays retryable.
internal fun translationSearch(
    chapters: List<Surah>, cached: suspend () -> SearchIndex?, fetch: suspend (String) -> TranslationBook
): Flow<SearchIndex> {
    fun edition(id: String) = flow<TranslationBook?> {
        emit(null)
        val book = try {
            fetch(id)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return@flow
        }
        emit(book)
    }.flowOn(Dispatchers.IO)
    val local = flow<SearchIndex?> {
        emit(null)
        cached()?.let { emit(it) }
    }.flowOn(Dispatchers.IO)
    return combine(edition("en.sahih"), edition("id.indonesian"), local) { en, id, saved ->
        if (en == null && id == null) saved
        else SearchIndex(chapters, english = en ?: saved?.english, indonesian = id ?: saved?.indonesian)
    }.filterNotNull().onEmpty { emit(SearchIndex(chapters)) }
}

internal data class ChapterTranslations(
    val indonesian: List<String>, val english: List<String>, val translatorId: String, val translatorEn: String
)

internal fun chapterTranslations(root: JSONObject, surah: Int, numbers: IntRange): ChapterTranslations {
    val editions = root.getJSONArray("data")
    val id = editions.findEdition("id.indonesian")
    val en = editions.findEdition("en.sahih")
    fun texts(edition: JSONObject): List<String> {
        val rows = edition.verifiedAyahs(surah, numbers)
        return List(rows.length()) { rows.translationAt(it) }
    }
    return ChapterTranslations(texts(id), texts(en),
        id.getJSONObject("edition").translationName(), en.getJSONObject("edition").translationName())
}

private fun JSONObject.translationName() = (get("name") as String).also { require(it.isNotBlank()) }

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

private fun JSONArray.translationAt(index: Int): String {
    val row = getJSONObject(index)
    return (row.get("text") as String).also { require(it.isNotBlank()) }
}

private fun JSONArray.findEdition(identifier: String): JSONObject {
    for (i in 0 until length()) {
        val item = getJSONObject(i)
        if (item.getJSONObject("edition").getString("identifier") == identifier) return item
    }
    error("Edition $identifier is unavailable")
}

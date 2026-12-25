package com.muttaqien.glossaquran

import android.content.Context
import android.database.DatabaseUtils
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.util.UUID

internal data class StudyNote(
    val ref: VerseReference, val title: String, val body: String,
    val id: String = UUID.randomUUID().toString(), val sources: List<TafsirSource> = emptyList()
)
// A legacy citation can be hidden in the heading. A body-only edit must preserve the stored title.
internal fun StudyNote.edited(heading: String, newTitle: String, newBody: String): StudyNote {
    require(validNoteText(newTitle, newBody))
    // A title-only edit must not rewrite legacy source links hidden from the editor.
    val originalBody = newBody == body.withoutSourceLabels(sources)
    return copy(title = if (newTitle == heading) title else newTitle.trim(),
        body = if (originalBody) body else newBody.trim())
}

internal data class NoteGroup(val ref: VerseReference, val count: Int, val lastAdded: Long)

internal fun List<NoteGroup>.orderedBy(sort: LibrarySort): List<NoteGroup> = when (sort) {
    LibrarySort.DateAdded -> sortedByDescending { it.lastAdded }
    LibrarySort.Location -> this // groups() already uses numeric surah and ayah order.
}

// Match only the selected ayah at a title boundary. Keep original wording and
// diacritics in the topic, even when an older provider included a citation.
private val titleWord = Regex("""[\p{L}\p{M}\p{Nd}]+""")
private val titleJoiner = Regex("""(?i)\s+(?:in|on|of|from|dalam|pada|dari|في|من)\s*$""")
private val citationPrefix = Regex("""^(?:qs|quran|surat|surah|sura|سورة)""")
private val verseLabel = Regex("""(?:verse|ayah|ayat|الاية|اية)$""")
private val longVowel = Regex("""([aiu])\1""")

private fun String.chapterKey() = replace(longVowel, "$1").removeSuffix("h")

internal fun StudyNote.topic(surah: Surah): String {
    if (title.none(Char::isDigit)) return title
    val words = titleWord.findAll(title).toList()
    val number = ref.ayah.toString()
    val latin = surah.name.searchKey().filter(Char::isLetter).chapterKey()
    val arabic = surah.arabicName.searchKey().filter(Char::isLetter).removePrefix("سورة")
    fun citation(text: String): Boolean {
        val key = text.searchKey().filter { it.isLetterOrDigit() || it == ':' || it == '：' }
            .replace('：', ':').replaceFirst(citationPrefix, "")
        if (key == "${ref.surah}:$number") return true
        val name = key.takeWhile(Char::isLetter)
        val label = name.replace(verseLabel, "").chapterKey()
        val suffix = key.dropWhile(Char::isLetter).removePrefix(":")
        if (label.isEmpty()) return verseLabel.matches(name) && suffix == number
        return (label == latin || label == arabic) && (suffix == number || suffix == "${ref.surah}:$number")
    }
    if (citation(title)) return ""
    for (i in 1 until words.size) {
        val start = words[i].range.first
        if (citation(title.substring(start))) {
            return title.substring(0, words[i - 1].range.last + 1).replace(titleJoiner, "")
        }
    }
    for (i in words.size - 2 downTo 0) {
        val rest = title.substring(words[i + 1].range.first)
        if (rest.first().isLetter() && citation(title.substring(0, words[i].range.last + 1))) return rest
    }
    return title
}

internal fun validNoteText(title: String, body: String) =
    title.length in 1..100 && title.isNotBlank() && title.none(Char::isISOControl) &&
        body.length in 1..16000 && body.isNotBlank() && '\u0000' !in body &&
        !looksLikeApiKey(title) && !looksLikeApiKey(body)

private val titleSpaces = Regex("""[\s\p{Z}]+""")
private val trailingConnectors = setOf(
    "and", "or", "of", "the", "a", "an", "to", "in", "for", "with", "on", "from",
    "dan", "atau", "di", "dalam", "dari", "untuk", "yang", "dengan", "pada", "في", "من", "على", "و"
)

// Only automatically generated titles are shortened. Keep edits and backups intact.
private fun String.shortTopic(): String {
    val words = trim().split(titleSpaces)
    var end = minOf(5, words.size)
    while (end > 0 && words.take(end).joinToString(" ").length > 40) end--
    if (end < words.size) {
        while (end > 0 && words[end - 1].lowercase() in trailingConnectors) end--
    }
    return words.take(end).joinToString(" ").trimEnd { it in ".,،:;؛–—-" }
}

internal fun LunaReply.toNote(surah: Surah, ayah: Int, enabled: Boolean, fallback: String): StudyNote? {
    if (!enabled || noteTitle == null || !validNoteText(noteTitle, answer)) return null
    val note = StudyNote(VerseReference(surah.number, ayah), noteTitle, answer, sources = sources)
    val title = note.topic(surah).shortTopic().ifBlank { fallback }
    return note.copy(title = title)
}

// No chat turns, suggestions, account identifiers or credentials in the file.
internal object NotesBackup {
    private const val HEADER = "Glossa AI Quran notes v1"
    fun write(output: OutputStream, notes: Sequence<StudyNote>): Int {
        val writer = output.bufferedWriter()
        writer.appendLine(HEADER)
        var count = 0
        for (note in notes) {
            writer.appendLine(JSONObject().put("id", note.id).put("surah", note.ref.surah)
                .put("ayah", note.ref.ayah).put("title", note.title).put("body", note.body)
                .put("references", note.sourcesJson()).toString())
            count++
        }
        writer.appendLine("End $count")
        writer.flush()
        return count
    }

    // Consume one bounded record at a time inside a transaction, including the final count check.
    fun read(input: InputStream, chapters: List<Surah>, accept: (StudyNote) -> Unit) {
        val reader = InputStreamReader(input, Charsets.UTF_8.newDecoder()).buffered()
        fun line(): String {
            val out = StringBuilder()
            while (out.length <= 130_000) {
                val c = reader.read()
                require(c >= 0)
                if (c == 10) return out.toString().removeSuffix("\r")
                out.append(c.toChar())
            }
            error("Oversized entry")
        }
        require(line() == HEADER)
        var count = 0
        while (true) {
            val row = line()
            if (row == "End $count") {
                require(reader.read() == -1)
                return
            }
            val json = JSONObject(row)
            val id = json.get("id") as String
            require(UUID.fromString(id).toString() == id)
            val s = json.get("surah") as Int
            val a = json.get("ayah") as Int
            val chapter = requireNotNull(chapters.getOrNull(s - 1))
            require(chapter.number == s && a in 1..chapter.ayahCount)
            val title = (json.get("title") as String).trim()
            val body = (json.get("body") as String).trim()
            require(validNoteText(title, body))
            val ref = VerseReference(s, a)
            val sources = if (json.has("references")) sourcesFrom(json.getJSONArray("references"), ref) else emptyList()
            accept(StudyNote(ref, title, body, id, sources))
            count++
        }
    }
}

internal data class NoteInventory(val count: Int, val revision: Long) {
    fun canClear(current: NoteInventory) = count > 0 && this == current
}

internal class StudyNotes(context: Context) {
    // Multiple screens can access the same database during an import or automatic save.
    private companion object { val databaseLock = Mutex() }
    private val file = File(context.noBackupFilesDir, "study-notes.db")
    val revision = MutableStateFlow(0L)

    private suspend fun <T> db(write: Boolean = false, action: (SQLiteDatabase) -> T): T =
        databaseLock.withLock {
            withContext(Dispatchers.IO) {
                SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
                    db.execSQL("""CREATE TABLE IF NOT EXISTS notes(
                        id TEXT NOT NULL UNIQUE, s INTEGER NOT NULL, a INTEGER NOT NULL,
                        title TEXT NOT NULL, body TEXT NOT NULL, UNIQUE(s,a,body))""")
                    db.execSQL("CREATE TABLE IF NOT EXISTS note_sources(note_id TEXT PRIMARY KEY, payload TEXT NOT NULL)")
                    if (!write) return@use action(db)
                    db.beginTransaction()
                    val result = try {
                        action(db).also { db.setTransactionSuccessful() }
                    } finally {
                        db.endTransaction()
                    }
                    revision.update { it + 1 }
                    result
                }
            }
        }

    private fun insert(db: SQLiteDatabase, note: StudyNote): Boolean {
        require(validNoteText(note.title, note.body))
        db.execSQL("INSERT OR IGNORE INTO notes(id,s,a,title,body) VALUES(?,?,?,?,?)",
            arrayOf(note.id, note.ref.surah, note.ref.ayah, note.title, note.body))
        val added = db.compileStatement("SELECT changes()").use { it.simpleQueryForLong() == 1L }
        if (added && note.sources.isNotEmpty()) {
            db.execSQL("INSERT INTO note_sources(note_id,payload) VALUES(?,?)",
                arrayOf(note.id, note.sourcesJson().toString()))
        }
        return added
    }

    suspend fun add(note: StudyNote) = db(true) { insert(it, note) }

    suspend fun update(note: StudyNote) = db(true) { db ->
        require(validNoteText(note.title, note.body))
        db.compileStatement("UPDATE notes SET title=?, body=? WHERE id=?").use {
            it.bindString(1, note.title)
            it.bindString(2, note.body)
            it.bindString(3, note.id)
            check(it.executeUpdateDelete() == 1)
        }
    }

    suspend fun remove(note: StudyNote) = db(true) {
        it.delete("note_sources", "note_id=?", arrayOf(note.id))
        it.delete("notes", "id=?", arrayOf(note.id))
    }

    private fun inventory(db: SQLiteDatabase) =
        NoteInventory(DatabaseUtils.queryNumEntries(db, "notes").toInt(), revision.value)

    suspend fun inventory() = db { inventory(it) }

    suspend fun clear(expected: NoteInventory) = db(true) { db ->
        // An automatic save may have completed while the confirmation was open.
        check(expected.canClear(inventory(db)))
        db.delete("note_sources", null, null)
        // Use an explicit predicate so Android reports the affected row count.
        check(db.delete("notes", "1", null) == expected.count)
    }

    suspend fun groups() = db { db ->
        // Insertion order also works for existing notes. Editing a card leaves its rowid unchanged.
        db.rawQuery("SELECT s,a,count(*),max(rowid) FROM notes GROUP BY s,a ORDER BY s,a", null).use {
            buildList {
                while (it.moveToNext()) {
                    add(NoteGroup(VerseReference(it.getInt(0), it.getInt(1)), it.getInt(2), it.getLong(3)))
                }
            }
        }
    }

    private fun <T> records(db: SQLiteDatabase, ref: VerseReference?, consume: (Sequence<StudyNote>) -> T): T {
        val where = if (ref == null) "" else "WHERE s=? AND a=?"
        val args = ref?.let { arrayOf(it.surah.toString(), it.ayah.toString()) }
        return db.rawQuery("""SELECT s,a,title,body,id,payload FROM notes
            LEFT JOIN note_sources ON note_id=id $where ORDER BY notes.rowid""", args).use { c ->
            consume(sequence {
                while (c.moveToNext()) {
                    val verse = VerseReference(c.getInt(0), c.getInt(1))
                    val sources = if (c.isNull(5)) emptyList() else sourcesFrom(JSONArray(c.getString(5)), verse)
                    yield(StudyNote(verse, c.getString(2), c.getString(3), c.getString(4), sources))
                }
            })
        }
    }

    suspend fun forVerse(ref: VerseReference) = db { records(it, ref) { rows -> rows.toList().asReversed() } }
    suspend fun export(output: OutputStream) = db { records(it, null) { rows -> NotesBackup.write(output, rows) } }
    suspend fun restore(input: InputStream, chapters: List<Surah>): Int {
        val caller = currentCoroutineContext()
        return db(true) { db ->
            var added = 0
            NotesBackup.read(input, chapters) {
                caller.ensureActive()
                if (insert(db, it)) added++
            }
            caller.ensureActive()
            added
        }
    }
}

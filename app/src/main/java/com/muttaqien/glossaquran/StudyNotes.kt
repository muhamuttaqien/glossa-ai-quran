package com.muttaqien.glossaquran

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.util.UUID

internal data class StudyNote(
    val ref: VerseReference, val title: String, val body: String,
    val id: String = UUID.randomUUID().toString()
)
internal data class NoteGroup(val ref: VerseReference, val count: Int)

internal fun validNoteText(title: String, body: String) =
    title.length in 1..100 && title.isNotBlank() && title.none(Char::isISOControl) &&
        body.length in 1..16000 && body.isNotBlank() && '\u0000' !in body &&
        !looksLikeApiKey(title) && !looksLikeApiKey(body)

internal fun LunaReply.toNote(ref: VerseReference, enabled: Boolean): StudyNote? =
    if (enabled && noteTitle != null && validNoteText(noteTitle, answer)) StudyNote(ref, noteTitle, answer)
    else null

// No chat turns, suggestions, account identifiers or credentials in the file.
internal object NotesBackup {
    private const val HEADER = "Glossa AI Quran notes v1"
    fun write(output: OutputStream, notes: Sequence<StudyNote>): Int {
        val writer = output.bufferedWriter()
        writer.appendLine(HEADER)
        var count = 0
        for (note in notes) {
            writer.appendLine(JSONObject().put("id", note.id).put("surah", note.ref.surah)
                .put("ayah", note.ref.ayah).put("title", note.title).put("body", note.body).toString())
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
            while (out.length <= 100_000) {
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
            accept(StudyNote(VerseReference(s, a), title, body, id))
            count++
        }
    }
}

internal class StudyNotes(context: Context) {
    private val file = File(context.noBackupFilesDir, "study-notes.db")
    val revision = MutableStateFlow(0L)

    private suspend fun <T> db(write: Boolean = false, action: (SQLiteDatabase) -> T): T =
        withContext(Dispatchers.IO) {
            SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
                db.execSQL("""CREATE TABLE IF NOT EXISTS notes(
                    id TEXT NOT NULL UNIQUE, s INTEGER NOT NULL, a INTEGER NOT NULL,
                    title TEXT NOT NULL, body TEXT NOT NULL, UNIQUE(s,a,body))""")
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

    private fun insert(db: SQLiteDatabase, note: StudyNote): Boolean {
        require(validNoteText(note.title, note.body))
        db.execSQL("INSERT OR IGNORE INTO notes(id,s,a,title,body) VALUES(?,?,?,?,?)",
            arrayOf(note.id, note.ref.surah, note.ref.ayah, note.title, note.body))
        return db.compileStatement("SELECT changes()").use { it.simpleQueryForLong() == 1L }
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

    suspend fun remove(note: StudyNote) = db(true) { it.delete("notes", "id=?", arrayOf(note.id)) }

    suspend fun groups() = db { db ->
        db.rawQuery("SELECT s,a,count(*) FROM notes GROUP BY s,a ORDER BY s,a", null).use {
            buildList {
                while (it.moveToNext()) add(NoteGroup(VerseReference(it.getInt(0), it.getInt(1)), it.getInt(2)))
            }
        }
    }

    private fun <T> records(db: SQLiteDatabase, ref: VerseReference?, consume: (Sequence<StudyNote>) -> T): T {
        val where = if (ref == null) "" else "WHERE s=? AND a=?"
        val args = ref?.let { arrayOf(it.surah.toString(), it.ayah.toString()) }
        return db.rawQuery("SELECT s,a,title,body,id FROM notes $where ORDER BY rowid", args).use { c ->
            consume(sequence {
                while (c.moveToNext()) yield(StudyNote(VerseReference(c.getInt(0), c.getInt(1)),
                    c.getString(2), c.getString(3), c.getString(4)))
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

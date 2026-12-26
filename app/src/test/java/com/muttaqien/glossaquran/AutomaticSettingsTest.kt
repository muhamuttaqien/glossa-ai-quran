package com.muttaqien.glossaquran

import android.content.res.Configuration
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.OutputStream
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AutomaticSettingsTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun languageDefaultsToAutoAndFollowsSupportedPhoneLanguages() {
        assertNull(savedLanguage(null))
        for (tag in listOf("id-ID", "in-ID")) {
            assertEquals(AppLanguage.Indonesian, deviceLanguage(Locale.forLanguageTag(tag)))
        }
        assertEquals(AppLanguage.Arabic, deviceLanguage(Locale.forLanguageTag("ar-EG")))
        for (tag in listOf("en-AU", "ja-JP", "fr", "und")) {
            assertEquals(AppLanguage.English, deviceLanguage(Locale.forLanguageTag(tag)))
        }
        assertEquals(AppLanguage.English, deviceLanguage(null))
    }

    @Test fun explicitLanguageAndLegacySelectionArePreserved() {
        for (choice in AppLanguage.entries) {
            assertEquals(choice, savedLanguage(choice.tag))
        }
        assertEquals(AppLanguage.Arabic, savedLanguage("ja"))
    }

    @Test fun themeDefaultsToAutoAndFollowsPhoneNightMode() {
        val dark = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL
        assertNull(savedTheme(null, null))
        assertEquals(ReadingTheme.Dark, deviceTheme(dark))
        assertEquals(ReadingTheme.Light, deviceTheme(Configuration.UI_MODE_NIGHT_NO))
        assertEquals(ReadingTheme.Light, deviceTheme(Configuration.UI_MODE_NIGHT_UNDEFINED))
    }

    @Test fun savedReadingThemeWinsOverLegacyPreferences() {
        assertEquals(ReadingTheme.Light, savedTheme(null, false))
        assertEquals(ReadingTheme.Dark, savedTheme(null, true))
        for (theme in ReadingTheme.entries) {
            assertEquals(theme, savedTheme(theme.key, false))
            assertEquals(theme, savedTheme(theme.key, true))
        }
    }

    @Test fun automaticBackupChecksOncePerLocalDayAfterOptIn() {
        val start = LocalDate.of(2028, 1, 31)
        val off = BackupPlan()
        assertFalse(off.due(start))
        val enabled = off.copy(folder = "folder")
        assertTrue(enabled.due(start))
        assertFalse(enabled.copy(lastCheck = start).due(start))
        assertTrue(enabled.copy(lastCheck = start).due(start.plusDays(1)))
        val saved = enabled.copy(lastCheck = start, hadData = true)
        assertFalse(saved.due(start))
        assertTrue(saved.due(start.plusDays(1)))
        assertTrue(saved.due(start.plusDays(8)))
        assertTrue(saved.due(start.minusDays(1))) // A clock correction must not block future backups.
        assertFalse(saved.copy(folder = null).due(start.plusDays(1)))
    }

    private class Folder(val cache: File) : BackupFolder {
        val files = mutableMapOf<String, ByteArray>()
        var history = emptyList<BackupCopy>()
        var truncate = false
        var blocked = false
        private var sequence = 0
        override fun create(name: String): String {
            if (blocked) throw SecurityException()
            return "${++sequence}-$name"
        }
        override fun write(uri: String) = object : ByteArrayOutputStream() {
            override fun close() {
                files[uri] = if (truncate) byteArrayOf() else toByteArray()
                super.close()
            }
        }
        override fun read(uri: String) = files[uri]?.inputStream() ?: throw FileNotFoundException()
        override fun delete(uri: String) { files.remove(uri) }

        suspend fun save(write: suspend (OutputStream) -> Int) =
            exportCopy(cache, "backup.txt", history, { history = it }, write)

        suspend fun bookmarks(vararg keys: String) = save {
            it.write(BookmarkBackup.encode(keys.toSet(), keys.toList()))
            keys.size
        }
    }

    private val chapters = listOf(Surah(1, "Al-Faatiha", "", 7, "Meccan"))

    @Test fun automatedFilesRoundTripUsingManualRestore() = runBlocking {
        val folder = Folder(temp.root)
        assertEquals(BackupResult.Saved, folder.bookmarks("1:3", "1:1"))
        val bookmarks = folder.read(folder.history.first().uri).use { BookmarkBackup.read(it, chapters) }
        assertEquals(listOf("1:3", "1:1"), bookmarks.toList())
        val note = StudyNote(VerseReference(1, 1), "Reflection", "Catatan pribadi\nملاحظة")
        assertEquals(BackupResult.Saved, folder.save { NotesBackup.write(it, sequenceOf(note)) })
        val restored = mutableListOf<StudyNote>()
        folder.read(folder.history.first().uri).use { NotesBackup.read(it, chapters, restored::add) }
        assertEquals(listOf(note), restored)
        assertTrue(temp.root.listFiles()!!.isEmpty())
    }

    @Test fun emptyAndUnchangedExportsDoNotAgeOutUsefulCopies() = runBlocking {
        val folder = Folder(temp.root)
        folder.files["manual.txt"] = "manual".toByteArray()
        assertEquals(BackupResult.Saved, folder.bookmarks("1:1"))
        val first = folder.history.single()
        assertEquals(BackupResult.Unchanged, folder.bookmarks("1:1"))
        assertEquals(BackupResult.Empty, folder.bookmarks())
        assertEquals(BackupResult.Empty, folder.save { NotesBackup.write(it, emptySequence()) })
        assertEquals(listOf(first), folder.history)
        assertEquals(BackupResult.Saved, folder.bookmarks("1:2"))
        folder.bookmarks("1:3")
        assertEquals(2, folder.history.size)
        assertFalse(first.uri in folder.files)
        assertEquals(folder.history.map { it.uri }.toSet() + "manual.txt", folder.files.keys)
    }

    @Test fun onlyNewCopiesTriggerACompletionForTheWholeBackup() {
        val empty = BackupResult.Empty
        val unchanged = BackupResult.Unchanged
        val saved = BackupResult.Saved
        assertFalse(LibraryBackupResult(empty, empty).hadData)
        for (bookmarks in listOf(empty, unchanged)) {
            for (notes in listOf(empty, unchanged)) {
                assertFalse(LibraryBackupResult(bookmarks, notes).savedNewCopy)
            }
            assertTrue(LibraryBackupResult(bookmarks, unchanged).hadData)
            assertTrue(LibraryBackupResult(unchanged, bookmarks).hadData)
        }
        for (other in BackupResult.entries) {
            assertTrue(LibraryBackupResult(saved, other).savedNewCopy)
            assertTrue(LibraryBackupResult(other, saved).savedNewCopy)
        }
    }

    @Test fun truncatedWriteLostPermissionAndFailedExportPreservePreviousFiles() = runBlocking {
        val folder = Folder(temp.root)
        folder.bookmarks("1:1")
        folder.bookmarks("1:2")
        val saved = folder.history
        folder.truncate = true
        assertTrue(runCatching { folder.bookmarks("1:3") }.exceptionOrNull() is IllegalStateException)
        folder.blocked = true
        assertTrue(runCatching { folder.bookmarks("1:4") }.exceptionOrNull() is SecurityException)
        assertTrue(runCatching { folder.save { throw IOException() } }.exceptionOrNull() is IOException)
        assertEquals(saved, folder.history)
        assertEquals(saved.map { it.uri }.toSet(), folder.files.keys)
        assertTrue(temp.root.listFiles()!!.isEmpty())
    }

    @Test fun aMissingOrModifiedFileNeverDisplacesTheLastGoodCopy() = runBlocking {
        val folder = Folder(temp.root)
        folder.bookmarks("1:1")
        val good = folder.history.single()
        folder.bookmarks("1:2")
        val edited = folder.history.first()
        folder.files[edited.uri] = "edited".toByteArray()
        assertEquals(BackupResult.Saved, folder.bookmarks("1:3"))
        assertEquals(good, folder.history.last())
        assertEquals("edited", folder.files[edited.uri]!!.decodeToString())
        folder.files.remove(folder.history.first().uri)
        assertEquals(BackupResult.Saved, folder.bookmarks("1:3"))
        assertEquals(good, folder.history.last())
        assertTrue(folder.history.all { it.uri in folder.files })
    }
}

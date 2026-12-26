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

    @Test fun initialLanguageUsesPhoneWhenNoChoiceWasSaved() {
        for (tag in listOf("id-ID", "in-ID")) {
            assertEquals(AppLanguage.Indonesian, initialLanguage(null, Locale.forLanguageTag(tag)))
        }
        assertEquals(AppLanguage.Arabic, initialLanguage(null, Locale.forLanguageTag("ar-EG")))
        for (tag in listOf("en-AU", "ja-JP", "fr", "und")) {
            assertEquals(AppLanguage.English, initialLanguage(null, Locale.forLanguageTag(tag)))
        }
        assertEquals(AppLanguage.English, initialLanguage(null, null))
    }

    @Test fun savedAppLanguageSurvivesPhoneLanguageChanges() {
        for (choice in AppLanguage.entries) {
            for (phone in AppLanguage.entries) {
                assertEquals(choice, initialLanguage(choice.tag, Locale.forLanguageTag(phone.tag)))
            }
        }
        assertEquals(AppLanguage.Arabic, initialLanguage("ja", Locale.ENGLISH))
    }

    @Test fun savedReadingThemeWinsOverPhoneAndLegacyPreferences() {
        val dark = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL
        val light = Configuration.UI_MODE_NIGHT_NO
        assertEquals(ReadingTheme.Dark, initialTheme(null, null, dark))
        assertEquals(ReadingTheme.Light, initialTheme(null, null, light))
        assertEquals(ReadingTheme.Light, initialTheme(null, null, Configuration.UI_MODE_NIGHT_UNDEFINED))
        assertEquals(ReadingTheme.Light, initialTheme(null, false, dark))
        assertEquals(ReadingTheme.Dark, initialTheme(null, true, light))
        for (theme in ReadingTheme.entries) {
            assertEquals(theme, initialTheme(theme.key, false, dark))
            assertEquals(theme, initialTheme(theme.key, true, light))
        }
    }

    @Test fun optInFirstRunAndCalendarFrequency() {
        val start = LocalDate.of(2028, 1, 31)
        val off = BackupPlan()
        assertFalse(off.due(start))
        assertEquals(BackupFrequency.Weekly, off.frequency)
        val enabled = off.copy(folder = "folder")
        assertTrue(enabled.due(start))
        assertFalse(enabled.copy(lastCheck = start).due(start))
        assertTrue(enabled.copy(lastCheck = start).due(start.plusDays(1)))
        val weekly = enabled.copy(lastCheck = start, hadData = true)
        assertFalse(weekly.due(start.plusDays(6)))
        assertTrue(weekly.due(start.plusDays(7)))
        assertTrue(weekly.due(start.plusDays(8)))
        assertFalse(weekly.copy(folder = null).due(start.plusDays(9)))
        val daily = weekly.copy(frequency = BackupFrequency.Daily)
        assertFalse(daily.due(start))
        assertTrue(daily.due(start.plusDays(1)))
        val monthly = weekly.copy(frequency = BackupFrequency.Monthly)
        assertFalse(monthly.due(LocalDate.of(2028, 2, 28)))
        assertTrue(monthly.due(LocalDate.of(2028, 2, 29)))
        assertTrue(monthly.copy(lastCheck = start.minusYears(1)).due(LocalDate.of(2027, 2, 28)))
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
        assertTrue(folder.bookmarks("1:3", "1:1"))
        val bookmarks = folder.read(folder.history.first().uri).use { BookmarkBackup.read(it, chapters) }
        assertEquals(listOf("1:3", "1:1"), bookmarks.toList())
        val note = StudyNote(VerseReference(1, 1), "Reflection", "Catatan pribadi\nملاحظة")
        assertTrue(folder.save { NotesBackup.write(it, sequenceOf(note)) })
        val restored = mutableListOf<StudyNote>()
        folder.read(folder.history.first().uri).use { NotesBackup.read(it, chapters, restored::add) }
        assertEquals(listOf(note), restored)
        assertTrue(temp.root.listFiles()!!.isEmpty())
    }

    @Test fun emptyAndUnchangedExportsDoNotAgeOutUsefulCopies() = runBlocking {
        val folder = Folder(temp.root)
        folder.files["manual.txt"] = "manual".toByteArray()
        folder.bookmarks("1:1")
        val first = folder.history.single()
        folder.bookmarks("1:1")
        assertFalse(folder.bookmarks())
        assertFalse(folder.save { NotesBackup.write(it, emptySequence()) })
        assertEquals(listOf(first), folder.history)
        folder.bookmarks("1:2")
        folder.bookmarks("1:3")
        assertEquals(2, folder.history.size)
        assertFalse(first.uri in folder.files)
        assertEquals(folder.history.map { it.uri }.toSet() + "manual.txt", folder.files.keys)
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
        folder.bookmarks("1:3")
        assertEquals(good, folder.history.last())
        assertEquals("edited", folder.files[edited.uri]!!.decodeToString())
        folder.files.remove(folder.history.first().uri)
        folder.bookmarks("1:3")
        assertEquals(good, folder.history.last())
        assertTrue(folder.history.all { it.uri in folder.files })
    }
}

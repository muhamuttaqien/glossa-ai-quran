package com.muttaqien.glossaquran

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class BackupPlan(
    val folder: String? = null,
    val lastCheck: LocalDate? = null,
    val folderName: String = "",
    val hadData: Boolean = false,
    val failed: Boolean = false
) {
    fun due(today: LocalDate): Boolean = folder != null && lastCheck != today
}

private fun InputStream.digest(): String {
    val hash = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val count = read(buffer)
        if (count < 0) break
        hash.update(buffer, 0, count)
    }
    return hash.digest().joinToString("") { "%02x".format(it) }
}

// Only rotate documents created by this installation. Never scan or delete by filename.
internal data class BackupCopy(val uri: String, val digest: String)

internal enum class BackupResult { Empty, Unchanged, Saved }

internal data class LibraryBackupResult(val bookmarks: BackupResult, val notes: BackupResult) {
    val hadData get() = bookmarks != BackupResult.Empty || notes != BackupResult.Empty
    val savedNewCopy get() = bookmarks == BackupResult.Saved || notes == BackupResult.Saved
}

internal interface BackupFolder {
    fun create(name: String): String
    fun write(uri: String): OutputStream
    fun read(uri: String): InputStream
    fun delete(uri: String)
}

// Finish the database read before doing potentially slow document provider I/O.
internal suspend fun BackupFolder.exportCopy(
    cache: File, name: String, history: List<BackupCopy>, record: (List<BackupCopy>) -> Unit,
    write: suspend (OutputStream) -> Int
): BackupResult {
    val file = File.createTempFile("glossa-", ".tmp", cache)
    try {
        if (file.outputStream().use { write(it) } == 0) return BackupResult.Empty
        return saveCopy(name, file, history, record)
    } finally {
        file.delete()
    }
}

private suspend fun BackupFolder.saveCopy(
    name: String, source: File, history: List<BackupCopy>, record: (List<BackupCopy>) -> Unit
): BackupResult {
    val digest = source.inputStream().use { it.digest() }
    fun intact(copy: BackupCopy) = try {
        read(copy.uri).use { it.digest() } == copy.digest
    } catch (_: java.io.FileNotFoundException) {
        false
    }
    // If the latest file was removed or edited, protect the older good copy instead.
    val latest = history.firstOrNull(::intact)
    if (latest?.digest == digest && latest == history.firstOrNull()) return BackupResult.Unchanged
    currentCoroutineContext().ensureActive()
    val created = BackupCopy(create(name), digest)
    check(history.none { it.uri == created.uri })
    try {
        write(created.uri).use { out -> source.inputStream().use { it.copyTo(out) } }
        check(intact(created))
        currentCoroutineContext().ensureActive()
        record(listOfNotNull(created, latest))
    } catch (failure: Exception) {
        runCatching { delete(created.uri) }
        throw failure
    }
    // A changed file now belongs to the user. A failed cleanup must not invalidate a good backup.
    history.getOrNull(1)?.takeIf { it != latest }?.let { old ->
        runCatching { if (intact(old)) delete(old.uri) }
    }
    return BackupResult.Saved
}

internal class LocalBackupFolder(private val resolver: ContentResolver, tree: Uri) : BackupFolder {
    private val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))

    fun label(): String = resolver.query(parent, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: error("Folder unavailable")

    override fun create(name: String) = checkNotNull(
        DocumentsContract.createDocument(resolver, parent, "text/plain", name)
    ).toString()

    override fun write(uri: String) = checkNotNull(resolver.openOutputStream(Uri.parse(uri), "wt"))
    override fun read(uri: String) = checkNotNull(resolver.openInputStream(Uri.parse(uri)))
    override fun delete(uri: String) { DocumentsContract.deleteDocument(resolver, Uri.parse(uri)) }
}

internal const val FolderAccess = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

internal suspend fun exportLibrary(context: Context, folder: String): LibraryBackupResult {
    val destination = LocalBackupFolder(context.contentResolver, Uri.parse(folder))
    destination.label() // Detect missing folders even before there is anything to export.
    val history = context.getSharedPreferences("backup_copies", Context.MODE_PRIVATE)
    val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss", Locale.ROOT))
    suspend fun export(kind: String, write: suspend (OutputStream) -> Int): BackupResult {
        val key = "$folder/$kind"
        fun copy(slot: Int): BackupCopy? {
            val uri = history.getString("$key/$slot/uri", null) ?: return null
            return BackupCopy(uri, history.getString("$key/$slot/hash", null) ?: return null)
        }
        fun record(copies: List<BackupCopy>) {
            val editor = history.edit()
            for (i in 0..1) {
                editor.putString("$key/$i/uri", copies.getOrNull(i)?.uri)
                editor.putString("$key/$i/hash", copies.getOrNull(i)?.digest)
            }
            check(editor.commit())
        }
        return destination.exportCopy(context.cacheDir, "Glossa-$kind-$stamp.txt",
            listOfNotNull(copy(0), copy(1)), ::record, write)
    }
    val reader = context.getSharedPreferences("reader", Context.MODE_PRIVATE).all
    val keys = (reader["bookmarks"] as? Set<*>)?.filterIsInstance<String>().orEmpty().toSet()
    val order = (reader["bookmark_order"] as? String)?.split(',').orEmpty()
    val bookmarks = canonicalBookmarks(keys, QuranRepository(context).surahs())
    val savedBookmarks = export("bookmarks") {
        it.write(BookmarkBackup.encode(bookmarks, order))
        bookmarks.size
    }
    val savedNotes = export("notes", StudyNotes(context)::export)
    return LibraryBackupResult(savedBookmarks, savedNotes)
}

package com.muttaqien.glossaquran

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject

internal const val BundledPages = 3
private const val Edition = "mushaf-2600-v1"
private const val ReleaseUrl =
    "https://github.com/muhamuttaqien/glossa-ai-quran/releases/download/$Edition/"

internal data class PagePack(val file: String, val pages: IntRange, val size: Long, val digest: String)
internal class BadMushafData : IOException()
internal class StorageFull : IOException()

// Only the APK's build-verified index can name files or supply checksums.
internal class MushafIndex(json: String) {
    val packs: List<PagePack>
    private val pages: List<Pair<Int, String>>

    init {
        val data = JSONObject(json)
        require(data.getInt("schema") == 1 && data.getString("version") == Edition)
        require(data.getString("baseUrl") == ReleaseUrl && data.getInt("bundledThrough") == BundledPages)
        require(data.getInt("width") == 2600 && data.getInt("height") == 4206)
        val entries = data.getJSONArray("pages")
        require(entries.length() == 604)
        pages = List(entries.length()) { i ->
            val p = entries.getJSONObject(i)
            require(p.getInt("page") == i + 1)
            p.getInt("size") to p.getString("sha256")
        }
        val packages = data.getJSONArray("packages")
        packs = List(packages.length()) { i ->
            val p = packages.getJSONObject(i)
            val range = p.getInt("first")..p.getInt("last")
            val name = p.getString("file")
            require(name == "pages-${range.first.toString().padStart(3, '0')}-${range.last.toString().padStart(3, '0')}.zip")
            PagePack(name, range, p.getLong("size"), p.getString("sha256"))
        }
        require(packs.flatMap { it.pages } == (BundledPages + 1..604).toList())
    }

    fun pack(page: Int) = packs.first { page in it.pages }

    fun checkPage(page: Int, bytes: ByteArray) {
        val (size, hash) = pages[page - 1]
        if (bytes.size != size || !MessageDigest.getInstance("SHA-256").digest(bytes).matchesHash(hash)) {
            throw BadMushafData()
        }
    }
}

private fun ByteArray.matchesHash(hex: String) = size * 2 == hex.length && indices.all { i ->
    this[i].toInt() and 255 == hex.substring(2 * i, 2 * i + 2).toInt(16)
}

// One writer. Completed ZIPs are immutable and are read in place, even during another download.
internal class MushafStore(
    val index: MushafIndex, parent: File, private val connect: (String) -> HttpURLConnection
) {
    private val directory = parent.resolve(Edition)
    private fun target(pack: PagePack) = directory.resolve(pack.file)
    private fun partial(pack: PagePack) = directory.resolve(pack.file + ".part")

    fun saved() = index.packs.filterTo(mutableSetOf()) { target(it).length() == it.size }
    fun pending() = index.packs.associateWith { partial(it).length().coerceIn(0, it.size) }

    fun read(page: Int): ByteArray {
        val pack = index.pack(page)
        val file = target(pack)
        try {
            if (file.length() != pack.size) throw BadMushafData()
            return ZipFile(file).use { archive ->
                val entry = archive.getEntry("$page.png") ?: throw BadMushafData()
                if (entry.method != ZipEntry.STORED || entry.size != entry.compressedSize ||
                    entry.size !in 1L..2_000_000L) throw BadMushafData()
                val bytes = archive.getInputStream(entry).use { it.readBytes() }
                index.checkPage(page, bytes)
                bytes
            }
        } catch (e: Exception) {
            // A damaged central directory can also cause malformed name decoding.
            // Invalidate only confirmed corruption. Leave transient I/O failures retryable.
            if (e !is BadMushafData && e !is ZipException && e !is IllegalArgumentException) throw e
            file.delete()
            throw BadMushafData()
        }
    }

    fun remove(pack: PagePack) {
        for (file in listOf(target(pack), partial(pack))) {
            if (file.exists() && !file.delete()) throw IOException()
        }
    }

    suspend fun install(pack: PagePack, report: suspend (Long) -> Unit) {
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException()
        val file = partial(pack)
        try {
            if (file.length() > pack.size) throw BadMushafData()
            if (file.length() < pack.size) download(pack, file, report)
            currentCoroutineContext().ensureActive()
            val sha = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(65536)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    sha.update(buffer, 0, n)
                }
            }
            if (file.length() != pack.size || !sha.digest().matchesHash(pack.digest)) throw BadMushafData()
            currentCoroutineContext().ensureActive()
            if (!file.renameTo(target(pack))) throw IOException()
        } catch (e: BadMushafData) {
            file.delete()
            throw e
        }
    }

    private suspend fun download(pack: PagePack, file: File, report: suspend (Long) -> Unit) {
        var offset = file.length()
        if (directory.usableSpace < pack.size - offset + 1_048_576) throw StorageFull()
        val connection = connect(ReleaseUrl + pack.file)
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("Accept-Encoding", "identity")
            if (offset > 0) connection.setRequestProperty("Range", "bytes=$offset-")
            when (connection.responseCode) {
                HttpURLConnection.HTTP_PARTIAL -> {
                    val range = connection.getHeaderField("Content-Range")
                    if (range != "bytes $offset-${pack.size - 1}/${pack.size}") throw BadMushafData()
                }
                HttpURLConnection.HTTP_OK -> offset = 0 // Mirror ignored Range. Never append a full response.
                416 -> throw BadMushafData()
                else -> throw IOException()
            }
            if (connection.url.protocol != "https") throw IOException()
            val length = connection.contentLengthLong
            if (length >= 0 && length != pack.size - offset) throw IOException()
            connection.inputStream.use { input ->
                java.io.FileOutputStream(file, offset > 0).use { output ->
                    val buffer = ByteArray(65536)
                    var last = offset
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (offset + count > pack.size) throw BadMushafData()
                        output.write(buffer, 0, count)
                        offset += count
                        if (offset - last >= 131072 || offset == pack.size) {
                            report(offset)
                            last = offset
                        }
                    }
                    if (offset != pack.size) throw IOException()
                }
            }
        } finally {
            connection.disconnect()
        }
    }
}

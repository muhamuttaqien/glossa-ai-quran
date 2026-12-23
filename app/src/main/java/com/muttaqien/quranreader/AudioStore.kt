package com.muttaqien.quranreader

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Keys come exclusively from Reciter.urls. Each recording has a separate directory. */
internal class AudioStore(
    private val root: File,
    private val connect: (String) -> HttpURLConnection = { URL(it).openConnection() as HttpURLConnection }
) {
    private fun target(url: String): File {
        val path = url.removePrefix("https://everyayah.com/data/")
        require(path != url && recording.matches(path))
        return File(root, path)
    }

    fun local(url: String): File? = target(url).takeIf { it.length() > 0 }

    fun counts(reciter: Reciter, surahs: List<Surah>): Map<Int, Int> {
        if (surahs.isEmpty()) return emptyMap()
        val folder = target(reciter.urls(surahs.first()).getValue(1)).parentFile ?: return emptyMap()
        val counts = mutableMapOf<Int, Int>()
        val limits = surahs.associate { it.number to it.ayahCount }
        folder.listFiles()?.forEach { file ->
            val name = file.name
            if (!filename.matches(name)) return@forEach
            val number = name.take(3).toInt()
            val ayah = name.substring(3, 6).toInt()
            if (ayah in 1..(limits[number] ?: 0) && file.length() > 0) {
                counts[number] = counts.getOrDefault(number, 0) + 1
            }
        }
        return counts
    }

    suspend fun download(url: String) {
        val file = target(url)
        if (file.length() > 0) return
        val folder = checkNotNull(file.parentFile)
        if (!folder.isDirectory && !folder.mkdirs()) throw IOException()
        val part = File(folder, file.name + ".part")
        val connection = connect(url)
        try {
            connection.connectTimeout = 12_000
            connection.readTimeout = 15_000
            connection.useCaches = false
            connection.setRequestProperty("Accept-Encoding", "identity")
            if (connection.responseCode != 200) throw IOException()
            val expected = connection.contentLengthLong
            if (expected > maxBytes) throw IOException()
            connection.inputStream.buffered().use { input ->
                val buffer = ByteArray(32 * 1024)
                var size = 0L
                part.outputStream().use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        size += n
                        if (size > maxBytes) throw IOException()
                        output.write(buffer, 0, n)
                    }
                }
                if (size < 512 || (expected >= 0 && size != expected)) throw IOException()
            }
            // A successful HTTP response can still be a proxy's HTML error page.
            part.inputStream().buffered().use {
                val a = it.read()
                val b = it.read()
                val c = it.read()
                val id3 = a == 0x49 && b == 0x44 && c == 0x33
                val mp3 = a == 0xff && (b and 0xe0) == 0xe0 && (b and 6) == 2
                if (!id3 && !mp3) throw IOException()
            }
            currentCoroutineContext().ensureActive()
            if (!part.renameTo(file)) throw IOException()
        } finally {
            part.delete()
            connection.disconnect()
        }
    }

    fun remove(url: String) {
        val file = target(url)
        if (file.exists() && !file.delete()) throw IOException()
        File(file.parentFile, file.name + ".part").delete()
    }

    private companion object {
        val recording = Regex("""[A-Za-z0-9_-]+/[0-9]{6}\.mp3""")
        val filename = Regex("""[0-9]{6}\.mp3""")
        const val maxBytes = 32L * 1024 * 1024
    }
}

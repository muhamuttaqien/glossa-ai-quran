package com.muttaqien.glossaquran

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class DownloadWifiRequired : IOException()

internal data class AudioTask(
    val reciter: Reciter, val surah: Surah, val deleting: Boolean, val total: Int,
    val done: Int = 0, val saved: Map<Int, Int> = emptyMap()
) {
    val bulk get() = total > surah.ayahCount
}

private val fatihahPaths = Reciter.entries.flatMap {
    it.urls(Surah(1, "", "", 7, "")).values
}.associateWith { "fatihah/" + it.removePrefix("https://everyayah.com/data/") }

internal fun bundledFatihah(url: String): String? = fatihahPaths[url]

/** Keys come exclusively from Reciter.urls. Each recording has a separate directory. */
internal class AudioStore(
    private val root: File,
    private val includeFatihah: Boolean = false,
    private val connect: (String) -> HttpURLConnection
) {
    private fun target(url: String): File {
        val path = url.removePrefix("https://everyayah.com/data/")
        require(path != url && recording.matches(path))
        return File(root, path)
    }

    private val writer = Mutex()

    // Ignore an optional ID3v2 tag, then check two complete Layer III frames.
    // A tag alone, HTML response or partial frame must never count as a recording.
    private fun valid(file: File): Boolean {
        val length = file.length()
        if (length !in 512L..maxBytes) return false
        return try {
            RandomAccessFile(file, "r").use { input ->
                var offset = 0L
                if (input.readInt() ushr 8 == 0x494433) {
                    input.seek(5)
                    val flags = input.readUnsignedByte()
                    var size = 0L
                    repeat(4) {
                        val value = input.readUnsignedByte()
                        if (value >= 128) return false
                        size = size * 128 + value
                    }
                    offset = 10 + size + (if ((flags and 16) != 0) 10 else 0)
                }
                repeat(2) {
                    input.seek(offset)
                    val header = input.readInt()
                    val version = (header ushr 19) and 3
                    val rate = (header ushr 10) and 3
                    val bitrate = (header ushr 12) and 15
                    if ((header ushr 21) != 2047 || ((header ushr 17) and 3) != 1 ||
                        version == 1 || rate == 3 || bitrate !in 1..14
                    ) return false
                    val hz = sampleRates[rate] / when (version) { 3 -> 1; 2 -> 2; else -> 4 }
                    val bytes = if (version == 3) 144000 * mpeg1[bitrate] else 72000 * mpeg2[bitrate]
                    offset += bytes / hz + ((header ushr 9) and 1)
                }
                offset <= length
            }
        } catch (_: IOException) { false }
    }

    fun local(url: String): File? = target(url).takeIf(::valid)

    fun hasFile(url: String) = target(url).isFile

    // Serialize repairs with bulk downloads and deletion. Never restore a deleted file.
    suspend fun repair(url: String, rejectedByPlayer: Boolean) = writer.withLock {
        val file = target(url)
        if (!file.isFile || (!rejectedByPlayer && valid(file))) return@withLock
        if (rejectedByPlayer) {
            // Quarantine a file that passed the header check but failed decoding.
            if (!file.renameTo(File(file.path + ".bad"))) throw IOException()
        }
        download(url)
    }

    fun counts(reciter: Reciter, surahs: List<Surah>): Map<Int, Int> {
        if (surahs.isEmpty()) return emptyMap()
        val folder = target(reciter.urls(surahs.first()).getValue(1)).parentFile ?: return emptyMap()
        val counts = mutableMapOf<Int, Int>()
        val limits = surahs.associate { it.number to it.ayahCount }
        if (includeFatihah && 1 in limits) counts[1] = 7
        folder.listFiles()?.forEach { file ->
            val name = file.name
            if (!filename.matches(name)) return@forEach
            val number = name.take(3).toInt()
            if (includeFatihah && number == 1) return@forEach
            val ayah = name.substring(3, 6).toInt()
            if (ayah in 1..(limits[number] ?: 0) && valid(file)) {
                counts[number] = counts.getOrDefault(number, 0) + 1
            }
        }
        return counts
    }

    // One writer per queue. Start from the actual files, including non-contiguous
    // downloads from earlier sessions, so resuming never resets overall progress.
    suspend fun transfer(
        reciter: Reciter, surahs: List<Surah>, deleting: Boolean,
        prepareChapter: suspend (Int) -> Unit, report: suspend (AudioTask) -> Unit
    ) = writer.withLock {
        require(surahs.isNotEmpty() && (!deleting || surahs.size == 1))
        val total = surahs.sumOf { it.ayahCount }
        var cacheTranslations = !deleting
        var saved = counts(reciter, surahs)
        var done = if (deleting) 0 else saved.values.sum()
        for (surah in surahs) {
            currentCoroutineContext().ensureActive()
            if (includeFatihah && surah.number == 1) continue
            var count = saved[surah.number] ?: 0
            if (!deleting && count == surah.ayahCount) continue
            report(AudioTask(reciter, surah, deleting, total, done, saved))
            // The separate translation service is optional. Avoid repeating its
            // timeout for every remaining surah in the same download queue.
            if (cacheTranslations) {
                try {
                    prepareChapter(surah.number)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (offline: DownloadWifiRequired) {
                    throw offline
                } catch (_: Exception) {
                    cacheTranslations = false
                }
            }
            for (url in reciter.urls(surah).values) {
                currentCoroutineContext().ensureActive()
                if (deleting) {
                    if (local(url) != null) count--
                    remove(url)
                } else {
                    if (local(url) != null) continue
                    try {
                        download(url)
                    } catch (failure: IOException) {
                        if (failure is DownloadWifiRequired || surahs.size == 1) throw failure
                        delay(1500)
                        download(url)
                    }
                    count++
                }
                done++
                saved = saved + (surah.number to count)
                report(AudioTask(reciter, surah, deleting, total, done, saved))
            }
        }
    }

    suspend fun download(url: String) {
        val file = target(url)
        if (valid(file)) return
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
            if (!valid(part)) throw IOException()
            currentCoroutineContext().ensureActive()
            if (!part.renameTo(file)) throw IOException()
            File(file.path + ".bad").delete()
        } finally {
            part.delete()
            connection.disconnect()
        }
    }

    fun remove(url: String) {
        val file = target(url)
        if (file.exists() && !file.delete()) throw IOException()
        File(file.parentFile, file.name + ".part").delete()
        File(file.path + ".bad").delete()
    }

    private companion object {
        val sampleRates = intArrayOf(44100, 48000, 32000)
        val mpeg1 = intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320)
        val mpeg2 = intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160)
        val recording = Regex("""[A-Za-z0-9_-]+/[0-9]{6}\.mp3""")
        val filename = Regex("""[0-9]{6}\.mp3""")
        const val maxBytes = 32L * 1024 * 1024
    }
}

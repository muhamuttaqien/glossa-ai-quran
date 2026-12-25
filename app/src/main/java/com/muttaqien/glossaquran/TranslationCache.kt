package com.muttaqien.glossaquran

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

// Serialize only loads for the same surah. A slow download for one must never
// hold up a different surah on the same page. Failures and cancellations are retryable.
internal class RecentChapters {
    private val locks = List(114) { Mutex() }
    private val chapters = LinkedHashMap<Int, Chapter>(8, 0.75f, true)

    @Synchronized fun peek(number: Int): Chapter? = chapters[number]

    suspend fun get(
        number: Int, local: suspend () -> Chapter? = { null }, load: suspend () -> Chapter
    ): Chapter {
        peek(number)?.let { return it }
        return locks[number - 1].withLock {
            peek(number)?.let { return@withLock it }
            val loaded = local() ?: try {
                load()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Offline sync may have saved the chapter while this request was in flight.
                currentCoroutineContext().ensureActive()
                local() ?: throw e
            }
            currentCoroutineContext().ensureActive()
            synchronized(this) {
                chapters[number] = loaded
                if (chapters.size > 8) chapters.remove(chapters.keys.first())
            }
            loaded
        }
    }
}

// All callers run on IO. Read and validate the local copy before checking connectivity.
internal class TranslationCache(
    private val directory: File,
    private val connected: () -> Boolean,
    private val open: (String) -> HttpURLConnection = { URL(it).openConnection() as HttpURLConnection }
) {
    fun file(name: String) = directory.resolve(name)

    fun <T> read(name: String, decode: (JSONObject) -> T): T? {
        val cache = file(name)
        if (!cache.isFile) return null
        return try {
            decode(verified(cache.readText()))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null // Never expose a truncated file or a response for another edition.
        }
    }

    suspend fun <T : Any> fetch(
        path: String, name: String, download: ((String) -> HttpURLConnection)? = null,
        timeoutMillis: Long = 8_000L, onUnsaved: (T, IOException) -> T = { data, _ -> data },
        decode: (JSONObject) -> T
    ): T {
        read(name, decode)?.let { return it }
        if (download == null && !connected()) throw IOException("Offline")
        val raw = readResponse(timeoutMillis) { (download ?: open)("https://api.alquran.cloud/v1/$path") }
        val result = decode(verified(raw))
        currentCoroutineContext().ensureActive()
        try {
            directory.mkdirs()
            val temp = File.createTempFile("response-", ".tmp", directory)
            try {
                temp.writeText(raw)
                if (!temp.renameTo(file(name))) throw IOException("Could not save translations")
            } finally { temp.delete() }
        } catch (failure: IOException) {
            // Ordinary reading can still use a verified response when storage is full.
            if (download != null) throw failure
            return onUnsaved(result, failure)
        }
        return result
    }

    private fun verified(raw: String) = JSONObject(raw).also { require(it.getInt("code") == 200) }
}

// Socket timeouts apply to each read, not the whole transfer. A slow trickle of
// bytes or a stalled DNS lookup must not leave the sheet waiting indefinitely.
private suspend fun readResponse(timeoutMillis: Long, open: () -> HttpURLConnection): String =
    withTimeoutOrNull(timeoutMillis) {
        suspendCancellableCoroutine<String> { result ->
            Dispatchers.IO.dispatch(EmptyCoroutineContext) {
                if (!result.isActive) return@dispatch
                val response = runCatching {
                    val connection = open()
                    result.invokeOnCancellation {
                        // Some Android implementations block while closing a stream.
                        Dispatchers.IO.dispatch(EmptyCoroutineContext) { runCatching { connection.disconnect() } }
                    }
                    try {
                        result.context.ensureActive()
                        connection.connectTimeout = 5_000
                        connection.readTimeout = 8_000
                        connection.setRequestProperty("Accept", "application/json")
                        val status = connection.responseCode
                        if (status != 200) throw IOException("HTTP $status")
                        connection.inputStream.bufferedReader().use { input ->
                            val buffer = CharArray(8192)
                            buildString {
                                while (true) {
                                    result.context.ensureActive()
                                    val n = input.read(buffer)
                                    if (n < 0) break
                                    if (length + n > 16 * 1024 * 1024) throw IOException("Oversized translation")
                                    append(buffer, 0, n)
                                }
                            }
                        }
                    } finally {
                        connection.disconnect()
                    }
                }
                result.resumeWith(response)
            }
        }
    } ?: throw SocketTimeoutException("Translation request timed out")

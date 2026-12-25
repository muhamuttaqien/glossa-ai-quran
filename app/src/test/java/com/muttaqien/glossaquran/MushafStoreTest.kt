package com.muttaqien.glossaquran

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class MushafStoreTest {
    private val assets = File("src/main/assets/mushaf")
    private val manifest = assets.resolve("manifest.json").readText()
    private val page = assets.resolve("4.png").readBytes()
    private val zip = ByteArrayOutputStream().apply {
        ZipOutputStream(this).use { out ->
            out.putNextEntry(ZipEntry("4.png").apply {
                method = ZipEntry.STORED
                size = page.size.toLong()
                crc = CRC32().apply { update(page) }.value
            })
            out.write(page)
            out.closeEntry()
        }
    }.toByteArray()
    private val index = MushafIndex(JSONObject(manifest).apply {
        val first = getJSONArray("packages").getJSONObject(0)
        first.put("size", zip.size)
        first.put("sha256", MessageDigest.getInstance("SHA-256").digest(zip).joinToString("") { "%02x".format(it) })
    }.toString())
    private val pack = index.pack(4)

    private class Response(url: String, val body: ByteArray, val start: Int = 0) : HttpURLConnection(URL(url)) {
        override fun connect() {}
        override fun disconnect() {}
        override fun usingProxy() = false
        override fun getInputStream() = body.inputStream()
        override fun getResponseCode() = if (start > 0) HTTP_PARTIAL else HTTP_OK
        override fun getContentLengthLong() = -1L
        override fun getHeaderField(name: String) =
            if (name == "Content-Range") "bytes $start-${start + body.size - 1}/${start + body.size}" else null
    }

    private fun temp(block: suspend (File) -> Unit) = runBlocking {
        val root = Files.createTempDirectory("mushaf").toFile()
        try { block(root) } finally { root.deleteRecursively() }
    }

    @Test fun releaseCoversEveryPageAndMatchesTheReader() {
        val real = MushafIndex(manifest)
        assertEquals(20, real.packs.size)
        assertEquals(4..33, real.pack(4).pages)
        assertEquals(34..63, real.pack(34).pages)
        assertEquals(574..604, real.pack(604).pages)
        for (n in 1..604) real.checkPage(n, assets.resolve("$n.png").readBytes())
        assertThrows(BadMushafData::class.java) { real.checkPage(5, page) }
    }

    @Test fun resumesAcrossRestartsAndReadsWithoutNetwork() = temp { root ->
        val start = 100_000
        val first = MushafStore(index, root) { Response(it, zip.copyOf(start)) }
        try {
            first.install(pack) {}
            fail("Truncated file published")
        } catch (_: IOException) {}
        assertTrue(first.saved().isEmpty())
        assertEquals(start.toLong(), first.pending()[pack])
        lateinit var response: Response
        val resumed = MushafStore(index, root) {
            assertTrue(it.endsWith("/mushaf-2600-v1/pages-004-033.zip"))
            Response(it, zip.copyOfRange(start, zip.size), start).also { r -> response = r }
        }
        resumed.install(pack) {}
        assertEquals("bytes=$start-", response.getRequestProperty("Range"))
        val offline = MushafStore(index, root) { error("Network request") }
        assertEquals(setOf(pack), offline.saved())
        assertArrayEquals(page, offline.read(4))

        offline.remove(pack)
        assertTrue(offline.saved().isEmpty())
    }

    @Test fun damagedOfflineFileIsNotCountedAgainAfterRestart() = temp { root ->
        val store = MushafStore(index, root) { Response(it, zip) }
        store.install(pack) {}
        val path = root.walk().single { it.name == pack.file }
        val damaged = path.readBytes()
        damaged[100] = damaged[100].inc()
        path.writeBytes(damaged)
        assertThrows(IOException::class.java) { store.read(4) }
        val restarted = MushafStore(index, root) { Response(it, zip) }
        assertTrue(restarted.saved().isEmpty())
        restarted.install(pack) {}
        assertArrayEquals(page, restarted.read(4))
    }

    @Test fun pauseThenFullResponseRestartsOnlyThisPack() = temp { root ->
        val store = MushafStore(index, root) { Response(it, zip) }
        try {
            store.install(pack) { throw CancellationException() }
            fail("Cancellation swallowed")
        } catch (_: CancellationException) {}
        assertTrue(store.pending().getValue(pack) in 1 until pack.size)
        assertTrue(store.saved().isEmpty())
        store.install(pack) {}
        assertArrayEquals(page, store.read(4))
    }

    @Test fun wrongRangesAndCorruptBytesNeverBecomeReadable() = temp { root ->
        val bad = zip.clone().apply { this[100] = this[100].inc() }
        for (response in listOf(Response("https://github.com", bad),
            Response("https://github.com", zip.copyOfRange(20, zip.size), 20))) {
            val store = MushafStore(index, root) { response }
            try {
                store.install(pack) {}
                fail("Accepted untrusted bytes")
            } catch (_: BadMushafData) {}
            assertTrue(store.saved().isEmpty())
            assertEquals(0L, store.pending()[pack])
        }
    }
}

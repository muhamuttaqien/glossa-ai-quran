package com.muttaqien.glossaquran

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.net.HttpURLConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One writer shared by Settings and the reader. The Activity's ViewModel survives rotation. */
internal class MushafDownloads(
    app: Application, private val scope: CoroutineScope, val wifi: () -> Boolean,
    connect: (String) -> HttpURLConnection
) {
    var store by mutableStateOf<MushafStore?>(null)
        private set
    var saved by mutableStateOf(emptySet<PagePack>())
        private set
    var partial by mutableStateOf(emptyMap<PagePack, Long>())
        private set
    var active by mutableStateOf<PagePack?>(null)
        private set
    var removing by mutableStateOf(false)
        private set
    var problem by mutableStateOf<Int?>(null)
        private set
    private var job: Job? = null
    private var priority: PagePack? = null
    private var invalid = emptySet<PagePack>()
    val busy get() = active != null || removing

    init {
        scope.launch {
            try {
                val files = withContext(Dispatchers.IO) {
                    val json = app.assets.open("mushaf/manifest.json").bufferedReader().use { it.readText() }
                    MushafStore(MushafIndex(json), app.noBackupFilesDir, connect)
                }
                refresh(files)
                store = files
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                problem = R.string.mushaf_index_error
            }
        }
    }

    private suspend fun refresh(files: MushafStore) {
        val (available, pending) = withContext(Dispatchers.IO) { files.saved() to files.pending() }
        saved = available - invalid
        partial = pending
    }

    fun available(page: Int) = page <= BundledPages || store?.index?.pack(page) in saved

    fun unreadable(page: Int) {
        val pack = store?.index?.pack(page) ?: return
        if (pack !in saved) return
        invalid = invalid + pack
        saved = saved - pack
        problem = R.string.mushaf_invalid
    }

    fun prioritize(page: Int) {
        priority = if (page > BundledPages) store?.index?.pack(page) else null
    }

    fun pause() { job?.cancel() }

    fun download(only: PagePack? = null) {
        val files = store ?: return
        if (busy || !wifi()) return
        val queue = files.index.packs.filter { it !in saved && (only == null || it == only) }.toMutableList()
        if (queue.isEmpty()) return
        problem = null
        active = queue.first()
        job = scope.launch {
            try {
                while (queue.isNotEmpty()) {
                    ensureActive()
                    val pack = queue.firstOrNull { it == priority } ?: queue.first()
                    queue.remove(pack)
                    active = pack
                    withContext(Dispatchers.IO) {
                        files.install(pack) { bytes ->
                            withContext(Dispatchers.Main.immediate) { partial = partial + (pack to bytes) }
                        }
                    }
                    invalid = invalid - pack
                    saved = saved + pack
                    partial = partial - pack
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: StorageFull) {
                problem = R.string.mushaf_storage
            } catch (_: BadMushafData) {
                problem = R.string.mushaf_invalid
            } catch (_: Exception) {
                problem = R.string.mushaf_interrupted
            } finally {
                withContext(NonCancellable) { refresh(files) }
                active = null
                job = null
            }
        }
    }

    fun clear() {
        val files = store ?: return
        if (busy) return
        removing = true
        problem = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) { files.index.packs.forEach(files::remove) }
                invalid = emptySet()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                problem = R.string.mushaf_remove_failed
            } finally {
                withContext(NonCancellable) { refresh(files) }
                removing = false
            }
        }
    }
}

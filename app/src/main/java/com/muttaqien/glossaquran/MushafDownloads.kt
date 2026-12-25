package com.muttaqien.glossaquran

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import androidx.compose.runtime.*
import androidx.core.content.edit
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** App-scoped so a scheduled transfer and the reader always share one writer and one cache. */
internal class MushafDownloads private constructor(private val app: Application) {
    companion object {
        private var instance: MushafDownloads? = null
        @Synchronized fun get(app: Application) = instance ?: MushafDownloads(app).also { instance = it }
    }

    val repository = QuranRepository(app)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val scheduler = OfflineScheduler(app)
    private val manager = app.getSystemService(ConnectivityManager::class.java)
    private val prefs = app.getSharedPreferences("offline", Context.MODE_PRIVATE)
    private val writer = Mutex()
    private var opened = false
    @Volatile private var assigned: Network? = null
    private var priority by mutableStateOf<Int?>(null)
    private var worker: Job? = null
    private var invalid = emptySet<PagePack>()
    private var target by mutableIntStateOf(prefs.getInt("target", NoRequest))
    var automatic by mutableStateOf(prefs.getBoolean("automatic", true))
        private set
    val requested get() = target != NoRequest
    var wifi by mutableStateOf(false)
        private set
    var store by mutableStateOf<MushafStore?>(null)
        private set
    var groups by mutableStateOf(emptyList<OfflineGroup>())
        private set
    var saved by mutableStateOf(emptySet<PagePack>())
        private set
    var translated by mutableStateOf(emptySet<Int>())
        private set
    var partial by mutableStateOf(emptyMap<PagePack, Long>())
        private set
    var active by mutableStateOf<PagePack?>(null)
        private set
    var translating by mutableStateOf(false)
        private set
    var removing by mutableStateOf(false)
        private set
    var problem by mutableStateOf<Int?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    private fun connect(url: String) = manager.openWifi(url, assigned)

    private val loaded = scope.async {
        try {
            val (files, sections) = withContext(Dispatchers.IO) {
                val json = app.assets.open("mushaf/manifest.json").bufferedReader().use { it.readText() }
                val index = MushafIndex(json)
                MushafStore(index, app.noBackupFilesDir, ::connect) to
                    offlineGroups(index, repository.hitMap::pageFor, repository.hitMap::versesOn)
            }
            refresh(files)
            groups = sections
            store = files
            translated = repository.savedTranslationSurahs()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            problem = R.string.mushaf_index_error
        }
    }

    private suspend fun refresh(files: MushafStore) {
        val (available, pending) = withContext(Dispatchers.IO) { files.saved() to files.pending() }
        saved = available - invalid
        partial = pending
    }

    fun available(page: Int) = page <= BundledPages || store?.index?.pack(page) in saved
    fun prioritize(page: Int) { priority = page }
    fun prioritized(group: OfflineGroup) = groups.forRequest(target).firstOrNull { priority?.let(it.pages::contains) == true } == group
    fun prioritize(group: OfflineGroup) { priority = group.pages.first + 1 }
    fun includes(group: OfflineGroup) = target == AllGroups || target == group.number

    fun unreadable(page: Int) {
        val pack = store?.index?.pack(page) ?: return
        if (pack !in saved) return
        invalid = invalid + pack
        saved = saved - pack
        problem = R.string.mushaf_invalid
        if (automatic && !requested) request(AllGroups)
    }

    suspend fun afterOpening() {
        loaded.await()
        if (opened || store == null) return
        opened = true
        if (automatic && groups.any { !it.ready(saved, translated) }) {
            request(AllGroups, replace = false)
        } else if (requested) enqueue(false)
    }

    fun onWifiChanged(available: Boolean) {
        val reconnect = available && !wifi
        wifi = available
        if (reconnect && opened && requested && !busy) enqueue(true)
    }

    private fun enqueue(replace: Boolean) {
        if (!scheduler.enqueue(replace)) {
            problem = R.string.mushaf_interrupted
            request(NoRequest)
        }
    }

    private fun request(number: Int, replace: Boolean = true) {
        target = number
        prefs.edit { putInt("target", number) }
        if (requested && (!busy || worker?.isActive != true)) enqueue(replace)
    }

    fun pause() {
        automatic = false
        prefs.edit { putBoolean("automatic", false) }
        request(NoRequest)
        worker?.cancel()
        scheduler.cancel()
        problem = null
    }

    fun retry() {
        if (requested && !busy && wifi && problem != null) {
            problem = null
            enqueue(true)
        }
    }

    fun enableAuto() {
        automatic = true
        prefs.edit { putBoolean("automatic", true) }
        if (groups.any { !it.ready(saved, translated) }) download()
    }

    fun download(group: OfflineGroup? = null, page: Int? = null) {
        if (removing || store == null) return
        priority = page ?: group?.pages?.first ?: priority
        problem = null
        request(if (automatic || group == null) AllGroups else group.number)
    }

    // Run on Main for observable state, dispatch all file and network work to IO.
    // A stopped JobService releases this lock only after the old writer has closed its files.
    suspend fun runPending(network: Network?): Boolean = writer.withLock {
        loaded.await()
        val files = store ?: return@withLock false
        if (!requested) return@withLock false
        val requestId = target
        val selection = groups.forRequest(requestId)
        if (selection.isEmpty()) return@withLock false
        worker = currentCoroutineContext()[Job]
        assigned = network
        busy = true
        problem = null
        try {
            coroutineScope {
                // Full sync takes two edition requests instead of 114 chapter requests.
                // A selected five-juz group only needs the chapters touching those pages.
                launch {
                    translating = true
                    try {
                        if (translated.size < 114) {
                            if (selection.size == groups.size || repository.translationsReady()) {
                                repository.downloadTranslations(::connect)
                                translated = (1..114).toSet()
                            } else {
                                for (number in selection.single().surahs) {
                                    ensureActive()
                                    if (number in translated) continue
                                    repository.prepareOfflineChapter(number, ::connect)
                                    translated = translated + number
                                }
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        problem = R.string.translation_download_failed
                    } finally {
                        translating = false
                    }
                }
                while (target == requestId) {
                    ensureActive()
                    val pack = selection.nextPack(saved, priority) ?: break
                    active = pack
                    withContext(Dispatchers.IO) {
                        files.install(pack) { bytes ->
                            withContext(Dispatchers.Main.immediate) { partial = partial + (pack to bytes) }
                        }
                    }
                    invalid = invalid - pack
                    saved = saved + pack
                    partial = partial - pack
                    active = null
                }
            }
            if (target == requestId && selection.all { it.ready(saved, translated) }) request(NoRequest)
        } catch (e: CancellationException) {
            throw e
        } catch (_: StorageFull) {
            problem = R.string.mushaf_storage
            request(NoRequest)
        } catch (_: BadMushafData) {
            problem = R.string.mushaf_invalid
        } catch (_: Exception) {
            problem = R.string.mushaf_interrupted
        } finally {
            try {
                withContext(NonCancellable) { refresh(files) }
            } finally {
                active = null
                assigned = null
                worker = null
                busy = false
            }
        }
        requested
    }

    fun clear() {
        val files = store ?: return
        if (busy || removing) return
        pause()
        removing = true
        scope.launch {
            try {
                writer.withLock {
                    withContext(Dispatchers.IO) { files.index.packs.forEach(files::remove) }
                    invalid = emptySet()
                }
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

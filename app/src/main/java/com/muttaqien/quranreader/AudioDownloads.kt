package com.muttaqien.quranreader

import android.app.Application
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Activity-scoped so navigating back to the reader or rotating the phone keeps the job.
internal class AudioDownloads(app: Application) : AndroidViewModel(app) {
    val store = AudioStore(app.noBackupFilesDir.resolve("recitations"))
    var task by mutableStateOf<AudioTask?>(null)
        private set
    var failure by mutableStateOf<AudioTask?>(null)
        private set
    var revision by mutableIntStateOf(0)
        private set
    private var job: Job? = null

    private val repairing = mutableSetOf<String>()

    // The reader and daily dialog share downloaded files, never playback state.
    fun newPlayer() = VersePlayer(
        onUnreadable = { repair(it, true) },
        localPath = ::playbackPath,
        streamError = ::streamError
    )

    // Only consult network state after a stream fails. Never gate offline files or playback.
    private fun streamError(url: String): Int {
        if (store.hasFile(url) && store.local(url) == null) return R.string.playback_unreadable
        val manager = getApplication<Application>().getSystemService(ConnectivityManager::class.java)
            ?: return R.string.playback_error
        return try {
            val network = manager.activeNetwork ?: return R.string.playback_offline
            val capabilities = manager.getNetworkCapabilities(network)
            if (capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == false) {
                R.string.playback_offline
            } else R.string.playback_error
        } catch (_: SecurityException) {
            R.string.playback_error
        }
    }

    fun playbackPath(url: String): String? {
        val file = store.local(url)
        if (file == null && store.hasFile(url)) repair(url, false)
        return file?.absolutePath
    }

    fun repair(url: String, rejectedByPlayer: Boolean) {
        if (!repairing.add(url)) return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { store.repair(url, rejectedByPlayer) }
            } catch (_: IOException) {
                // Offline: the invalid track remains eligible for Resume.
            } finally {
                repairing.remove(url)
                revision++
            }
        }
    }

    fun cancel() { if (task?.deleting == false) job?.cancel() }

    fun run(reciter: Reciter, surah: Surah, repository: QuranRepository, deleting: Boolean = false) {
        start(reciter, listOf(surah), repository, deleting)
    }

    fun downloadAll(reciter: Reciter, surahs: List<Surah>, repository: QuranRepository) {
        if (surahs.size != 114 || surahs.sumOf { it.ayahCount } != 6236) return
        start(reciter, surahs.toList(), repository, deleting = false)
    }

    private fun start(reciter: Reciter, surahs: List<Surah>, repository: QuranRepository, deleting: Boolean) {
        if (task != null) return
        failure = null
        task = AudioTask(reciter, surahs.first(), deleting, surahs.sumOf { it.ayahCount })
        job = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    store.transfer(reciter, surahs, deleting, repository::prepareOfflineChapter) { progress ->
                        withContext(Dispatchers.Main.immediate) { task = progress }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failure = task
            } finally {
                revision++
                task = null
            }
        }
    }
}

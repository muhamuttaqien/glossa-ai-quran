package com.muttaqien.glossaquran

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun allowsAudioDownload(wifi: Boolean, cellular: Boolean, internet: Boolean, validated: Boolean) =
    wifi && !cellular && internet && validated

private fun NetworkCapabilities.canDownload() = allowsAudioDownload(
    hasTransport(NetworkCapabilities.TRANSPORT_WIFI),
    hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR),
    hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
    hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
)

// Activity-scoped so navigating back to the reader or rotating the phone keeps the job.
internal class AudioDownloads(app: Application) : AndroidViewModel(app) {
    private val manager = app.getSystemService(ConnectivityManager::class.java)
    val store = AudioStore(app.noBackupFilesDir.resolve("recitations"), ::openDownload)
    val mushaf = MushafDownloads(app, viewModelScope, { wifiAvailable }, ::openDownload)
    var wifiAvailable by mutableStateOf(false)
        private set
    var interrupted by mutableStateOf<Reciter?>(null)
        private set
    var task by mutableStateOf<AudioTask?>(null)
        private set
    var failure by mutableStateOf<AudioTask?>(null)
        private set
    var revision by mutableIntStateOf(0)
        private set
    private var job: Job? = null

    private val repairing = mutableSetOf<String>()

    // Callbacks run on the main thread with the rest of the queue state. Keep
    // observing while the user reads or rotates away from Audio downloads.
    private val observer = object : ConnectivityManager.NetworkCallback() {
        private var current: Network? = null

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            current = network
            updateWifi(capabilities.canDownload())
        }

        override fun onLost(network: Network) {
            if (network == current) {
                current = null
                updateWifi(false)
            }
        }
    }

    private val observing = try {
        manager?.registerDefaultNetworkCallback(observer, Handler(Looper.getMainLooper())) != null
    } catch (_: RuntimeException) {
        false // No permission or no callback slots. Keep downloads disabled.
    }

    override fun onCleared() {
        if (observing) manager?.unregisterNetworkCallback(observer)
        super.onCleared()
    }

    private fun updateWifi(available: Boolean) {
        wifiAvailable = available
        if (!available) mushaf.pause()
        val running = task ?: return
        if (!available && !running.deleting && running.done < running.total) {
            interrupted = running.reciter
            job?.cancel()
        }
    }

    // Recheck every request and pin its socket to the eligible network. A
    // default URL connection could switch to cellular after the initial check.
    private fun openDownload(url: String): HttpURLConnection = try {
        val network = manager?.activeNetwork ?: throw DownloadWifiRequired()
        if (manager.getNetworkCapabilities(network)?.canDownload() != true) throw DownloadWifiRequired()
        network.openConnection(URL(url)) as HttpURLConnection
    } catch (_: SecurityException) {
        throw DownloadWifiRequired()
    }

    // The reader and daily dialog share downloaded files, never playback state.
    fun newPlayer() = VersePlayer(
        onUnreadable = { repair(it, true) },
        localPath = ::playbackPath,
        streamError = ::streamError
    )

    // Only consult network state after a stream fails. Never gate offline files or playback.
    private fun streamError(url: String): Int {
        if (store.hasFile(url) && store.local(url) == null) return R.string.playback_unreadable
        val manager = this.manager ?: return R.string.playback_error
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
        if (task != null || (!deleting && !wifiAvailable)) return
        failure = null
        interrupted = null
        task = AudioTask(reciter, surahs.first(), deleting, surahs.sumOf { it.ayahCount })
        job = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    store.transfer(reciter, surahs, deleting, { number ->
                        repository.prepareOfflineChapter(number, ::openDownload)
                    }) { progress ->
                        withContext(Dispatchers.Main.immediate) { task = progress }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: DownloadWifiRequired) {
                interrupted = reciter
            } catch (_: Exception) {
                if (interrupted == null) failure = task
            } finally {
                revision++
                task = null
            }
        }
    }
}

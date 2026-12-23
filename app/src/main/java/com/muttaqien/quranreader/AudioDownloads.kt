package com.muttaqien.quranreader

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class AudioTask(val reciter: Reciter, val surah: Surah, val deleting: Boolean, val done: Int = 0)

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

    fun cancel() { if (task?.deleting == false) job?.cancel() }

    fun run(reciter: Reciter, surah: Surah, repository: QuranRepository, deleting: Boolean = false) {
        if (task != null) return
        val request = AudioTask(reciter, surah, deleting)
        failure = null
        task = request
        job = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    // Play also needs the chapter and index when the phone is offline.
                    if (!deleting) repository.prepareOfflineChapter(surah.number)
                    for ((ayah, url) in reciter.urls(surah)) {
                        ensureActive()
                        if (deleting) store.remove(url) else store.download(url)
                        withContext(Dispatchers.Main.immediate) { task = request.copy(done = ayah) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failure = request
            } finally {
                revision++
                task = null
            }
        }
    }
}

package com.muttaqien.glossaquran

import android.app.Application
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val DailyCheck = 605
private const val CheckNow = 606

// Serialize folder changes, startup recovery and jobs, including the first immediate check.
internal class AutomaticBackup private constructor(private val app: Application) {
    companion object {
        private var instance: AutomaticBackup? = null
        @Synchronized fun get(context: Context) = instance
            ?: AutomaticBackup(context.applicationContext as Application).also { instance = it }
    }

    private val lock = Mutex()
    private val prefs = app.getSharedPreferences("automatic_backup", Context.MODE_PRIVATE)
    private val scheduler = app.getSystemService(JobScheduler::class.java)
    private val state = MutableStateFlow(BackupPlan(
        folder = prefs.getString("folder", null),
        folderName = prefs.getString("name", null).orEmpty(),
        lastCheck = prefs.getString("last", null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        hadData = prefs.getBoolean("had_data", false),
        failed = prefs.getBoolean("failed", false)
    ))
    val plan = state.asStateFlow()

    // No replay: a background backup must stay silent when the app is reopened.
    private val completions = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val completed = completions.asSharedFlow()

    private fun store(value: BackupPlan) {
        check(prefs.edit().putString("folder", value.folder).putString("name", value.folderName)
            .remove("frequency").putString("last", value.lastCheck?.toString())
            .putBoolean("had_data", value.hadData).putBoolean("failed", value.failed).commit())
        state.value = value
    }

    // Keep the daily job and catch up on launch if today’s check is still due.
    private fun schedule(plan: BackupPlan) {
        val jobs = checkNotNull(scheduler)
        fun enqueue(id: Int, daily: Boolean) {
            if (jobs.getPendingJob(id) != null) return
            val job = JobInfo.Builder(id, ComponentName(app, BackupJob::class.java)).setPersisted(true)
            if (daily) job.setPeriodic(TimeUnit.DAYS.toMillis(1), TimeUnit.HOURS.toMillis(1))
            else job.setMinimumLatency(0)
            check(jobs.schedule(job.build()) == JobScheduler.RESULT_SUCCESS)
        }
        enqueue(DailyCheck, true)
        if (plan.due(LocalDate.now())) enqueue(CheckNow, false)
    }

    suspend fun restoreSchedule() = withContext(Dispatchers.IO) {
        lock.withLock {
            val current = plan.value
            if (current.folder != null) {
                try {
                    schedule(current)
                } catch (_: RuntimeException) {
                    state.value = current.copy(failed = true)
                }
            }
        }
    }

    private fun release(folder: String) {
        runCatching { app.contentResolver.releasePersistableUriPermission(Uri.parse(folder), FolderAccess) }
    }

    suspend fun selectFolder(uri: Uri) = withContext(Dispatchers.IO) {
        lock.withLock {
            val old = plan.value
            val resolver = app.contentResolver
            resolver.takePersistableUriPermission(uri, FolderAccess)
            try {
                val name = LocalBackupFolder(resolver, uri).label()
                val next = BackupPlan(folder = uri.toString(), folderName = name)
                schedule(next)
                store(next)
            } catch (e: Exception) {
                if (old.folder != uri.toString()) release(uri.toString())
                if (old.folder == null) cancelJobs()
                throw e
            }
            old.folder?.takeIf { it != uri.toString() }?.let(::release)
        }
    }

    private fun cancelJobs() {
        scheduler?.cancel(DailyCheck)
        scheduler?.cancel(CheckNow)
    }

    suspend fun disable() = withContext(Dispatchers.IO) {
        lock.withLock {
            val old = plan.value
            store(BackupPlan())
            cancelJobs()
            old.folder?.let(::release)
        }
    }

    suspend fun runIfDue() = withContext(Dispatchers.IO) {
        lock.withLock {
            val current = plan.value
            val folder = current.folder ?: return@withLock
            val today = LocalDate.now()
            if (!current.due(today)) return@withLock
            try {
                val result = exportLibrary(app, folder)
                ensureActive()
                store(current.copy(lastCheck = today, hadData = result.hadData, failed = false))
                ensureActive()
                if (result.savedNewCopy) completions.tryEmit(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Leave the previous success intact. Check again on launch or the next daily job.
                val failed = current.copy(failed = true)
                state.value = failed
                prefs.edit().putBoolean("failed", true).apply()
            }
        }
    }
}

class BackupJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val running = mutableMapOf<Int, Job>()

    override fun onStartJob(params: JobParameters): Boolean {
        running[params.jobId] = scope.launch {
            yield()
            AutomaticBackup.get(application).runIfDue()
            ensureActive()
            running.remove(params.jobId)
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running.remove(params.jobId)?.cancel()
        return AutomaticBackup.get(application).plan.value.folder != null
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
